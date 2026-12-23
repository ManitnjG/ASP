package com.example.core.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.core.database.ProviderConfigEntity
import com.example.core.model.ExecutionMode
import com.example.core.model.ProviderType
import com.example.core.model.ScreenSnapshot
import com.example.core.model.UsageMetrics
import com.example.core.security.EndpointSecurityValidator
import com.example.core.security.UrlValidationResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ProviderTestResult(
    val ok: Boolean,
    val message: String,
    val latencyMs: Long,
    val availableModels: List<String> = emptyList()
)

data class AiStreamChunk(
    val textDelta: String,
    val usage: UsageMetrics? = null
)

interface AiProvider {
    val providerType: ProviderType
    val config: ProviderConfigEntity
    val isSimulated: Boolean get() = false

    fun streamPlan(
        goal: String,
        mode: ExecutionMode,
        snapshot: ScreenSnapshot?,
        languageName: String
    ): Flow<AiStreamChunk>

    suspend fun decideJson(
        goal: String,
        nextCommand: String,
        snapshot: ScreenSnapshot?,
        userSpeaking: Boolean
    ): Pair<String, UsageMetrics>

    suspend fun testConnection(): ProviderTestResult
}

internal const val PLANNER_SYSTEM_PROMPT = """
You are Freefall Android, a precise screen-and-voice automation planner.
Emit concise executable commands one per line using ONLY this grammar:
TAP x=<px> y=<px> label="<name>"
LONG_PRESS x=<px> y=<px> duration_ms=700 label="<name>"
SCROLL direction=up|down amount=0.6
SWIPE x1=<px> y1=<px> x2=<px> y2=<px> duration_ms=320
DRAG x1=<px> y1=<px> x2=<px> y2=<px> duration_ms=500
TYPE text="<value>" field="<name>" sensitive=true|false
FIND_TEXT query="<text>"
FIND_DESC query="<desc>"
FOCUS label="<field>"
READ_TREE
GLOBAL action=BACK|HOME|RECENTS
WAIT ms=500
ASK question="<confirm prompt>" risk=SEND_MESSAGE|SEND_EMAIL|DELETE_FILE|PAYMENT|PURCHASE|CREDENTIAL_ENTRY|SENSITIVE_FORM|IRREVERSIBLE
GUIDE message="<clear spoken instruction>"
DONE summary="<concise final summary>"

Rules:
- Emit 1 to 6 lines total, no markdown fences, no commentary.
- Always honor the requested ExecutionMode. In GUIDE mode emit GUIDE lines plus DONE.
- Never request password capture. Redact sensitive inputs.
- Emit ASK before sending messages/emails, deleting data, payments, purchases, credential entry, or irreversible actions.
"""

private const val TAG = "FreefallAiProvider"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class GeminiBuiltInProvider(
    override val config: ProviderConfigEntity
) : AiProvider {
    override val providerType: ProviderType = ProviderType.GEMINI_BUILTIN

    private val decisionSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "verdict" to Schema.enumeration(
                    listOf("CONTINUE", "CONFIRM", "REPLAN", "COMPLETE", "WAIT_USER_SPEAKING", "BLOCKED_RISK")
                ),
                "isUserStillSpeaking" to Schema.boolean(),
                "isTaskComplete" to Schema.boolean(),
                "isScreenStateCorrect" to Schema.boolean(),
                "isActionRisky" to Schema.boolean(),
                "isPlanOutdated" to Schema.boolean(),
                "shouldAskConfirmation" to Schema.boolean(),
                "riskCategory" to Schema.enumeration(
                    listOf(
                        "SAFE", "NAVIGATION", "SEND_MESSAGE", "SEND_EMAIL", "DELETE_FILE",
                        "PAYMENT", "PURCHASE", "CREDENTIAL_ENTRY", "SENSITIVE_FORM", "IRREVERSIBLE"
                    )
                ),
                "reason" to Schema.string()
            )
        )
    }

    private fun buildModel(modelName: String, level: ThinkingLevel, jsonSchema: Schema? = null): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = if (jsonSchema == null) content { text(PLANNER_SYSTEM_PROMPT) } else null,
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                if (jsonSchema != null) {
                    responseMimeType = "application/json"
                    responseSchema = jsonSchema
                }
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryPlanner by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency bounded.
        buildModel(config.plannerModel.ifBlank { "gemini-4-hydrogen" }, ThinkingLevel.LOW)
    }

    private val fallbackPlanner by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val primaryDecision by lazy {
        val modelId = config.decisionModel.ifBlank { "gemini-3.5-flash-lite" }
        val level = if ("flash-lite" in modelId.lowercase()) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
        buildModel(modelId, level, decisionSchema)
    }

    private val fallbackDecision by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, decisionSchema)
    }

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransient(e)) throw e
            Log.w(TAG, "Primary Gemini transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override fun streamPlan(
        goal: String,
        mode: ExecutionMode,
        snapshot: ScreenSnapshot?,
        languageName: String
    ): Flow<AiStreamChunk> = flow {
        val startMs = System.currentTimeMillis()
        val nodesSummary = snapshot?.nodes?.take(20)?.joinToString("\n") { n ->
            "- ${n.className} text=\"${n.text}\" desc=\"${n.contentDescription}\" @(${n.centerX.toInt()},${n.centerY.toInt()}) clickable=${n.isClickable} password=${n.isPassword}"
        } ?: "No live screen nodes attached."
        val promptText = buildString {
            appendLine("User language: $languageName")
            appendLine("ExecutionMode: ${mode.name}")
            appendLine("User goal: $goal")
            appendLine("Visible package: ${snapshot?.packageName ?: "unknown"} (${snapshot?.width ?: 1080}x${snapshot?.height ?: 2400})")
            appendLine("Accessible nodes (redacted):")
            appendLine(nodesSummary)
        }
        val bitmap: Bitmap? = snapshot?.jpegBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
        val inputContent = content {
            if (bitmap != null && !snapshot.isPrivateMasked) {
                image(bitmap)
            }
            text(promptText)
        }
        try {
            runWithFallback(primaryPlanner, fallbackPlanner) { model ->
                model.generateContentStream(inputContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        emit(AiStreamChunk(delta))
                    }
                }
            }
            emit(AiStreamChunk("", UsageMetrics(latencyMs = System.currentTimeMillis() - startMs)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            val msg = e.message.orEmpty()
            if (msg.contains("FirebaseApp", ignoreCase = true) || msg.contains("not initialized", ignoreCase = true)) {
                throw IllegalStateException(
                    "Built-in Gemini requires Firebase configuration (google-services.json). Use Run Demo or switch to a BYOK provider in AI Models.",
                    e
                )
            }
            throw e
        } finally {
            bitmap?.recycle()
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun decideJson(
        goal: String,
        nextCommand: String,
        snapshot: ScreenSnapshot?,
        userSpeaking: Boolean
    ): Pair<String, UsageMetrics> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val prompt = """
            Evaluate this single automation step before execution.
            Goal: $goal
            Next command: $nextCommand
            User still speaking: $userSpeaking
            Screen package: ${snapshot?.packageName ?: "sandbox"}
            Return structured decision JSON.
        """.trimIndent()
        val json = runWithFallback(primaryDecision, fallbackDecision) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }
        json to UsageMetrics(latencyMs = System.currentTimeMillis() - start)
    }

    override suspend fun testConnection(): ProviderTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val reply = runWithFallback(primaryDecision, fallbackDecision) { model ->
                val sb = StringBuilder()
                model.generateContentStream("Reply with JSON verifying readiness for goal: ping").collect { c ->
                    sb.append(c.text.orEmpty())
                }
                sb.toString()
            }
            val elapsed = System.currentTimeMillis() - start
            if (reply.isNotBlank()) {
                ProviderTestResult(
                    ok = true,
                    message = "Firebase AI Logic online (${elapsed}ms)",
                    latencyMs = elapsed,
                    availableModels = listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash")
                )
            } else {
                ProviderTestResult(false, "Gemini returned an empty response.", elapsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val raw = e.message.orEmpty()
            val message = if (e is IllegalStateException &&
                (raw.contains("FirebaseApp", ignoreCase = true) || raw.contains("not initialized", ignoreCase = true))
            ) {
                "Firebase is not bundled in this build (google-services.json missing). Use Demo Mode or a BYOK provider."
            } else {
                e.localizedMessage ?: "Firebase AI Logic connection failed."
            }
            ProviderTestResult(
                ok = false,
                message = message,
                latencyMs = System.currentTimeMillis() - start
            )
        }
    }
}

class OpenAiCompatibleProvider(
    override val providerType: ProviderType,
    override val config: ProviderConfigEntity,
    private val apiKey: String,
    private val allowLocalHttp: Boolean
) : AiProvider {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun validatedBaseUrl(): String {
        val check = EndpointSecurityValidator.validateBaseUrl(config.baseUrl, allowLocalHttp)
        return when (check) {
            is UrlValidationResult.Valid -> check.normalizedUrl
            is UrlValidationResult.Invalid -> throw IllegalArgumentException(check.reason)
        }
    }

    override fun streamPlan(
        goal: String,
        mode: ExecutionMode,
        snapshot: ScreenSnapshot?,
        languageName: String
    ): Flow<AiStreamChunk> = flow {
        val start = System.currentTimeMillis()
        val baseUrl = validatedBaseUrl()
        if (providerType.requiresApiKey && apiKey.isBlank()) {
            throw IllegalStateException("API key required for ${providerType.displayName}.")
        }
        val userParts = JSONArray().apply {
            val nodesInfo = snapshot?.nodes?.take(16)?.joinToString("\n") {
                "${it.className}: \"${it.text}\" @(${it.centerX.toInt()},${it.centerY.toInt()})"
            } ?: "No screen nodes attached."
            put(
                JSONObject().put("type", "text").put(
                    "text",
                    "Language: $languageName\nMode: ${mode.name}\nGoal: $goal\nNodes:\n$nodesInfo"
                )
            )
            if (providerType.supportsVision && snapshot?.jpegBytes != null && !snapshot.isPrivateMasked) {
                val b64 = Base64.encodeToString(snapshot.jpegBytes, Base64.NO_WRAP)
                put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                )
            }
        }
        val bodyJson = JSONObject()
            .put("model", config.plannerModel)
            .put("temperature", 0.2)
            .put(
                "messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", PLANNER_SYSTEM_PROMPT))
                    .put(JSONObject().put("role", "user").put("content", userParts))
            )

        val reqBuilder = Request.Builder()
            .url("$baseUrl/chat/completions")
            .post(bodyJson.toString().toRequestBody(jsonMedia))
            .header("Content-Type", "application/json")
        if (apiKey.isNotBlank()) reqBuilder.header("Authorization", "Bearer $apiKey")
        if (providerType == ProviderType.OPENROUTER) {
            reqBuilder.header("HTTP-Referer", "https://freefall.android")
            reqBuilder.header("X-Title", "Freefall Android")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("${providerType.displayName} HTTP ${resp.code}: ${raw.take(220)}")
            }
            val parsed = JSONObject(raw)
            val contentText = parsed.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .optString("content", "")
            val usageObj = parsed.optJSONObject("usage")
            val usage = UsageMetrics(
                promptTokens = usageObj?.optInt("prompt_tokens", 0) ?: 0,
                completionTokens = usageObj?.optInt("completion_tokens", 0) ?: 0,
                totalTokens = usageObj?.optInt("total_tokens", 0) ?: 0,
                latencyMs = System.currentTimeMillis() - start
            )
            emit(AiStreamChunk(contentText, usage))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun decideJson(
        goal: String,
        nextCommand: String,
        snapshot: ScreenSnapshot?,
        userSpeaking: Boolean
    ): Pair<String, UsageMetrics> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val baseUrl = validatedBaseUrl()
        val bodyJson = JSONObject()
            .put("model", config.decisionModel.ifBlank { config.plannerModel })
            .put("temperature", 0.0)
            .put(
                "messages", JSONArray()
                    .put(
                        JSONObject().put("role", "system").put(
                            "content",
                            "Return ONLY compact JSON with keys: verdict, isUserStillSpeaking, isTaskComplete, isScreenStateCorrect, isActionRisky, isPlanOutdated, shouldAskConfirmation, riskCategory, reason."
                        )
                    )
                    .put(
                        JSONObject().put("role", "user").put(
                            "content",
                            "Goal: $goal\nNext command: $nextCommand\nUser speaking: $userSpeaking\nScreen: ${snapshot?.packageName ?: "sandbox"}"
                        )
                    )
            )
        val reqBuilder = Request.Builder()
            .url("$baseUrl/chat/completions")
            .post(bodyJson.toString().toRequestBody(jsonMedia))
        if (apiKey.isNotBlank()) reqBuilder.header("Authorization", "Bearer $apiKey")
        client.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("${providerType.displayName} decision HTTP ${resp.code}")
            }
            val parsed = JSONObject(raw)
            val text = parsed.getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").optString("content", "{}")
            val usageObj = parsed.optJSONObject("usage")
            text to UsageMetrics(
                promptTokens = usageObj?.optInt("prompt_tokens", 0) ?: 0,
                completionTokens = usageObj?.optInt("completion_tokens", 0) ?: 0,
                totalTokens = usageObj?.optInt("total_tokens", 0) ?: 0,
                latencyMs = System.currentTimeMillis() - start
            )
        }
    }

    override suspend fun testConnection(): ProviderTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val baseUrl = validatedBaseUrl()
            if (providerType.requiresApiKey && apiKey.isBlank()) {
                return@withContext ProviderTestResult(false, "API key is missing.", 0L)
            }
            val reqBuilder = Request.Builder().url("$baseUrl/models").get()
            if (apiKey.isNotBlank()) reqBuilder.header("Authorization", "Bearer $apiKey")
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - start
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext ProviderTestResult(
                        false,
                        "HTTP ${resp.code} from $baseUrl",
                        elapsed
                    )
                }
                val models = mutableListOf<String>()
                runCatching {
                    val data = JSONObject(raw).optJSONArray("data")
                    if (data != null) {
                        for (i in 0 until minOf(data.length(), 12)) {
                            models += data.getJSONObject(i).optString("id")
                        }
                    }
                }
                ProviderTestResult(
                    ok = true,
                    message = "Connected (${elapsed}ms, ${models.size} models listed)",
                    latencyMs = elapsed,
                    availableModels = models.filter { it.isNotBlank() }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProviderTestResult(
                false,
                e.localizedMessage ?: "Connection failed.",
                System.currentTimeMillis() - start
            )
        }
    }
}

class AnthropicProvider(
    override val config: ProviderConfigEntity,
    private val apiKey: String
) : AiProvider {
    override val providerType: ProviderType = ProviderType.ANTHROPIC
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    override fun streamPlan(
        goal: String,
        mode: ExecutionMode,
        snapshot: ScreenSnapshot?,
        languageName: String
    ): Flow<AiStreamChunk> = flow {
        val start = System.currentTimeMillis()
        if (apiKey.isBlank()) throw IllegalStateException("Anthropic API key is required.")
        val baseUrl = when (val r = EndpointSecurityValidator.validateBaseUrl(config.baseUrl, allowLocalHttp = false)) {
            is UrlValidationResult.Valid -> r.normalizedUrl
            is UrlValidationResult.Invalid -> throw IllegalArgumentException(r.reason)
        }
        val contentBlocks = JSONArray().apply {
            if (snapshot?.jpegBytes != null && !snapshot.isPrivateMasked) {
                put(
                    JSONObject().put("type", "image").put(
                        "source", JSONObject()
                            .put("type", "base64")
                            .put("media_type", "image/jpeg")
                            .put("data", Base64.encodeToString(snapshot.jpegBytes, Base64.NO_WRAP))
                    )
                )
            }
            put(
                JSONObject().put("type", "text").put(
                    "text",
                    "Language: $languageName\nMode: ${mode.name}\nGoal: $goal\nNodes: ${snapshot?.nodes?.size ?: 0}"
                )
            )
        }
        val body = JSONObject()
            .put("model", config.plannerModel)
            .put("max_tokens", 1024)
            .put("system", PLANNER_SYSTEM_PROMPT)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", contentBlocks)))

        val req = Request.Builder()
            .url("$baseUrl/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Anthropic HTTP ${resp.code}: ${raw.take(200)}")
            val parsed = JSONObject(raw)
            val arr = parsed.getJSONArray("content")
            val text = (0 until arr.length()).joinToString("") { idx ->
                arr.getJSONObject(idx).optString("text", "")
            }
            val usageObj = parsed.optJSONObject("usage")
            val inTok = usageObj?.optInt("input_tokens", 0) ?: 0
            val outTok = usageObj?.optInt("output_tokens", 0) ?: 0
            emit(AiStreamChunk(text, UsageMetrics(inTok, outTok, inTok + outTok, System.currentTimeMillis() - start)))
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun decideJson(
        goal: String,
        nextCommand: String,
        snapshot: ScreenSnapshot?,
        userSpeaking: Boolean
    ): Pair<String, UsageMetrics> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val baseUrl = when (val r = EndpointSecurityValidator.validateBaseUrl(config.baseUrl, allowLocalHttp = false)) {
            is UrlValidationResult.Valid -> r.normalizedUrl
            is UrlValidationResult.Invalid -> throw IllegalArgumentException(r.reason)
        }
        val body = JSONObject()
            .put("model", config.decisionModel.ifBlank { config.plannerModel })
            .put("max_tokens", 512)
            .put("system", "Return ONLY JSON with verdict, isUserStillSpeaking, isTaskComplete, isScreenStateCorrect, isActionRisky, isPlanOutdated, shouldAskConfirmation, riskCategory, reason.")
            .put(
                "messages", JSONArray().put(
                    JSONObject().put("role", "user")
                        .put("content", "Goal: $goal\nCommand: $nextCommand\nSpeaking: $userSpeaking")
                )
            )
        val req = Request.Builder()
            .url("$baseUrl/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Anthropic decision HTTP ${resp.code}")
            val text = JSONObject(raw).getJSONArray("content").getJSONObject(0).optString("text", "{}")
            text to UsageMetrics(latencyMs = System.currentTimeMillis() - start)
        }
    }

    override suspend fun testConnection(): ProviderTestResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        if (apiKey.isBlank()) return@withContext ProviderTestResult(false, "API key is missing.", 0L)
        try {
            val baseUrl = when (val r = EndpointSecurityValidator.validateBaseUrl(config.baseUrl, allowLocalHttp = false)) {
                is UrlValidationResult.Valid -> r.normalizedUrl
                is UrlValidationResult.Invalid -> return@withContext ProviderTestResult(false, r.reason, 0L)
            }
            val req = Request.Builder()
                .url("$baseUrl/models")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val elapsed = System.currentTimeMillis() - start
                if (resp.isSuccessful) {
                    ProviderTestResult(true, "Anthropic endpoint reachable (${elapsed}ms)", elapsed)
                } else {
                    ProviderTestResult(false, "Anthropic returned HTTP ${resp.code}", elapsed)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProviderTestResult(false, e.localizedMessage ?: "Anthropic test failed.", System.currentTimeMillis() - start)
        }
    }
}

class DemoOfflineProvider(
    override val config: ProviderConfigEntity
) : AiProvider {
    override val providerType: ProviderType = ProviderType.DEMO
    override val isSimulated: Boolean = true

    override fun streamPlan(
        goal: String,
        mode: ExecutionMode,
        snapshot: ScreenSnapshot?,
        languageName: String
    ): Flow<AiStreamChunk> = flow {
        val lower = goal.lowercase()
        val script = when {
            mode == ExecutionMode.GUIDE -> listOf(
                "GUIDE message=\"[DEMO] Open the target control highlighted on screen for: $goal\"",
                "FIND_TEXT query=\"Settings\"",
                "DONE summary=\"[SIMULATED] Guide instructions ready.\""
            )
            "message" in lower || "send" in lower || "email" in lower -> listOf(
                "READ_TREE",
                "FIND_TEXT query=\"Message\"",
                "TYPE text=\"On my way — sent via Freefall demo\" field=\"Message\" sensitive=false",
                "ASK question=\"Send this message to the selected contact?\" risk=SEND_MESSAGE",
                "DONE summary=\"[SIMULATED] Message workflow verified through Safety Gate.\""
            )
            "delete" in lower || "clear" in lower || "remove" in lower -> listOf(
                "FIND_TEXT query=\"Delete\"",
                "ASK question=\"Permanently delete the selected item?\" risk=DELETE_FILE",
                "DONE summary=\"[SIMULATED] Delete workflow protected by confirmation gate.\""
            )
            "pay" in lower || "buy" in lower || "order" in lower -> listOf(
                "FIND_TEXT query=\"Checkout\"",
                "ASK question=\"Proceed with payment confirmation?\" risk=PAYMENT",
                "DONE summary=\"[SIMULATED] Payment confirmation gate demonstrated.\""
            )
            "scroll" in lower -> listOf(
                "SCROLL direction=down amount=0.7",
                "WAIT ms=300",
                "DONE summary=\"[SIMULATED] Scrolled feed downward.\""
            )
            "back" in lower -> listOf(
                "GLOBAL action=BACK",
                "DONE summary=\"[SIMULATED] Navigated back.\""
            )
            "home" in lower -> listOf(
                "GLOBAL action=HOME",
                "DONE summary=\"[SIMULATED] Returned to home screen.\""
            )
            else -> listOf(
                "READ_TREE",
                "FIND_TEXT query=\"Search\"",
                "TAP x=540 y=420 label=\"Search bar\"",
                "TYPE text=\"$goal\" field=\"Search\" sensitive=false",
                "DONE summary=\"[SIMULATED] Planned and verified sandbox workflow offline.\""
            )
        }
        script.forEach { line ->
            kotlinx.coroutines.delay(140L)
            emit(AiStreamChunk("$line\n"))
        }
    }

    override suspend fun decideJson(
        goal: String,
        nextCommand: String,
        snapshot: ScreenSnapshot?,
        userSpeaking: Boolean
    ): Pair<String, UsageMetrics> {
        val isRisky = nextCommand.startsWith("ASK")
        val verdict = when {
            userSpeaking -> "WAIT_USER_SPEAKING"
            nextCommand.startsWith("DONE") -> "COMPLETE"
            isRisky -> "CONFIRM"
            else -> "CONTINUE"
        }
        val json = JSONObject()
            .put("verdict", verdict)
            .put("isUserStillSpeaking", userSpeaking)
            .put("isTaskComplete", nextCommand.startsWith("DONE"))
            .put("isScreenStateCorrect", true)
            .put("isActionRisky", isRisky)
            .put("isPlanOutdated", false)
            .put("shouldAskConfirmation", isRisky)
            .put("riskCategory", if (isRisky) "IRREVERSIBLE" else "SAFE")
            .put("reason", "[SIMULATED] Deterministic offline check.")
            .toString()
        return json to UsageMetrics(latencyMs = 12L)
    }

    override suspend fun testConnection(): ProviderTestResult =
        ProviderTestResult(
            ok = true,
            message = "Offline Demo sandbox ready (no network or API key required)",
            latencyMs = 5L,
            availableModels = listOf("demo-scripted-planner", "demo-heuristic-decision")
        )
}

object AiProviderFactory {
    fun create(
        config: ProviderConfigEntity,
        plainApiKey: String,
        allowLocalHttp: Boolean
    ): AiProvider {
        val type = ProviderType.fromId(config.providerId)
        return when (type) {
            ProviderType.GEMINI_BUILTIN -> GeminiBuiltInProvider(config)
            ProviderType.ANTHROPIC -> AnthropicProvider(config, plainApiKey)
            ProviderType.DEMO -> DemoOfflineProvider(config)
            ProviderType.OPENAI,
            ProviderType.OPENROUTER,
            ProviderType.OLLAMA,
            ProviderType.LM_STUDIO,
            ProviderType.VLLM,
            ProviderType.CUSTOM -> OpenAiCompatibleProvider(type, config, plainApiKey, allowLocalHttp)
        }
    }
}
