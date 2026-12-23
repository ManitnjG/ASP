package com.example.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.ExecutionMode
import com.example.core.model.ProviderType
import com.example.core.model.SpeechEngine
import com.example.core.model.SupportedLanguage
import com.example.core.model.VoiceInputMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.freefallDataStore: DataStore<Preferences> by preferencesDataStore(name = "freefall_settings")

data class FreefallSettings(
    val executionMode: ExecutionMode = ExecutionMode.DRY_RUN,
    val activePlannerProviderId: String = ProviderType.GEMINI_BUILTIN.id,
    val activeDecisionProviderId: String = ProviderType.GEMINI_BUILTIN.id,
    val language: SupportedLanguage = SupportedLanguage.ENGLISH,
    val voiceInputMode: VoiceInputMode = VoiceInputMode.TAP_TO_TALK,
    val speechEngine: SpeechEngine = SpeechEngine.ANDROID_NATIVE,
    val localWhisperUrl: String = "http://192.168.1.100:8080/inference",
    val wakeWordEnabled: Boolean = false,
    val wakeWordPhrase: String = "Hey Freefall",
    val ttsEnabled: Boolean = true,
    val ttsSpeechRate: Float = 1.0f,
    val ttsVoiceName: String = "",
    val captureIntervalMs: Long = 1500L,
    val captureMaxWidth: Int = 720,
    val captureJpegQuality: Int = 70,
    val changeDiffThreshold: Float = 0.04f,
    val privateMode: Boolean = false,
    val maskPasswords: Boolean = true,
    val maskSensitiveScreens: Boolean = true,
    val confirmMessages: Boolean = true,
    val confirmDeletes: Boolean = true,
    val confirmPayments: Boolean = true,
    val confirmCredentials: Boolean = true,
    val confirmIrreversible: Boolean = true,
    val maxRetriesPerAction: Int = 2,
    val actionTimeoutMs: Long = 5000L,
    val retentionDays: Int = 14,
    val wsBridgeUrl: String = "ws://192.168.1.100:8765/freefall",
    val exclusionsSeeded: Boolean = false,
    val allowLocalHttp: Boolean = true
)

class PreferencesManager(private val context: Context) {
    private object Keys {
        val EXECUTION_MODE = stringPreferencesKey("execution_mode")
        val PLANNER_PROVIDER = stringPreferencesKey("planner_provider_id")
        val DECISION_PROVIDER = stringPreferencesKey("decision_provider_id")
        val LANGUAGE = stringPreferencesKey("language_code")
        val VOICE_MODE = stringPreferencesKey("voice_input_mode")
        val SPEECH_ENGINE = stringPreferencesKey("speech_engine")
        val WHISPER_URL = stringPreferencesKey("local_whisper_url")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_WORD_PHRASE = stringPreferencesKey("wake_word_phrase")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val TTS_RATE = floatPreferencesKey("tts_speech_rate")
        val TTS_VOICE = stringPreferencesKey("tts_voice_name")
        val CAPTURE_INTERVAL = intPreferencesKey("capture_interval_ms")
        val CAPTURE_MAX_WIDTH = intPreferencesKey("capture_max_width")
        val CAPTURE_JPEG_QUALITY = intPreferencesKey("capture_jpeg_quality")
        val DIFF_THRESHOLD = floatPreferencesKey("change_diff_threshold")
        val PRIVATE_MODE = booleanPreferencesKey("private_mode")
        val MASK_PASSWORDS = booleanPreferencesKey("mask_passwords")
        val MASK_SENSITIVE = booleanPreferencesKey("mask_sensitive_screens")
        val CONFIRM_MESSAGES = booleanPreferencesKey("confirm_messages")
        val CONFIRM_DELETES = booleanPreferencesKey("confirm_deletes")
        val CONFIRM_PAYMENTS = booleanPreferencesKey("confirm_payments")
        val CONFIRM_CREDENTIALS = booleanPreferencesKey("confirm_credentials")
        val CONFIRM_IRREVERSIBLE = booleanPreferencesKey("confirm_irreversible")
        val MAX_RETRIES = intPreferencesKey("max_retries")
        val ACTION_TIMEOUT = intPreferencesKey("action_timeout_ms")
        val RETENTION_DAYS = intPreferencesKey("retention_days")
        val WS_BRIDGE_URL = stringPreferencesKey("ws_bridge_url")
        val EXCLUSIONS_SEEDED = booleanPreferencesKey("exclusions_seeded")
        val ALLOW_LOCAL_HTTP = booleanPreferencesKey("allow_local_http")
    }

    val settings: Flow<FreefallSettings> = context.freefallDataStore.data.map { p ->
        FreefallSettings(
            executionMode = p[Keys.EXECUTION_MODE]?.let { name ->
                ExecutionMode.entries.firstOrNull { it.name == name }
            } ?: ExecutionMode.DRY_RUN,
            activePlannerProviderId = p[Keys.PLANNER_PROVIDER] ?: ProviderType.GEMINI_BUILTIN.id,
            activeDecisionProviderId = p[Keys.DECISION_PROVIDER] ?: ProviderType.GEMINI_BUILTIN.id,
            language = p[Keys.LANGUAGE]?.let { code ->
                SupportedLanguage.entries.firstOrNull { it.code == code }
            } ?: SupportedLanguage.ENGLISH,
            voiceInputMode = p[Keys.VOICE_MODE]?.let { name ->
                VoiceInputMode.entries.firstOrNull { it.name == name }
            } ?: VoiceInputMode.TAP_TO_TALK,
            speechEngine = p[Keys.SPEECH_ENGINE]?.let { name ->
                SpeechEngine.entries.firstOrNull { it.name == name }
            } ?: SpeechEngine.ANDROID_NATIVE,
            localWhisperUrl = p[Keys.WHISPER_URL] ?: "http://192.168.1.100:8080/inference",
            wakeWordEnabled = p[Keys.WAKE_WORD_ENABLED] ?: false,
            wakeWordPhrase = p[Keys.WAKE_WORD_PHRASE] ?: "Hey Freefall",
            ttsEnabled = p[Keys.TTS_ENABLED] ?: true,
            ttsSpeechRate = p[Keys.TTS_RATE] ?: 1.0f,
            ttsVoiceName = p[Keys.TTS_VOICE] ?: "",
            captureIntervalMs = (p[Keys.CAPTURE_INTERVAL] ?: 1500).toLong(),
            captureMaxWidth = p[Keys.CAPTURE_MAX_WIDTH] ?: 720,
            captureJpegQuality = p[Keys.CAPTURE_JPEG_QUALITY] ?: 70,
            changeDiffThreshold = p[Keys.DIFF_THRESHOLD] ?: 0.04f,
            privateMode = p[Keys.PRIVATE_MODE] ?: false,
            maskPasswords = p[Keys.MASK_PASSWORDS] ?: true,
            maskSensitiveScreens = p[Keys.MASK_SENSITIVE] ?: true,
            confirmMessages = p[Keys.CONFIRM_MESSAGES] ?: true,
            confirmDeletes = p[Keys.CONFIRM_DELETES] ?: true,
            confirmPayments = p[Keys.CONFIRM_PAYMENTS] ?: true,
            confirmCredentials = p[Keys.CONFIRM_CREDENTIALS] ?: true,
            confirmIrreversible = p[Keys.CONFIRM_IRREVERSIBLE] ?: true,
            maxRetriesPerAction = p[Keys.MAX_RETRIES] ?: 2,
            actionTimeoutMs = (p[Keys.ACTION_TIMEOUT] ?: 5000).toLong(),
            retentionDays = p[Keys.RETENTION_DAYS] ?: 14,
            wsBridgeUrl = p[Keys.WS_BRIDGE_URL] ?: "ws://192.168.1.100:8765/freefall",
            exclusionsSeeded = p[Keys.EXCLUSIONS_SEEDED] ?: false,
            allowLocalHttp = p[Keys.ALLOW_LOCAL_HTTP] ?: true
        )
    }

    suspend fun update(block: suspend (FreefallSettings) -> FreefallSettings) {
        context.freefallDataStore.edit { p ->
            val current = FreefallSettings(
                executionMode = p[Keys.EXECUTION_MODE]?.let { n -> ExecutionMode.entries.firstOrNull { it.name == n } } ?: ExecutionMode.DRY_RUN,
                activePlannerProviderId = p[Keys.PLANNER_PROVIDER] ?: ProviderType.GEMINI_BUILTIN.id,
                activeDecisionProviderId = p[Keys.DECISION_PROVIDER] ?: ProviderType.GEMINI_BUILTIN.id,
                language = p[Keys.LANGUAGE]?.let { c -> SupportedLanguage.entries.firstOrNull { it.code == c } } ?: SupportedLanguage.ENGLISH,
                voiceInputMode = p[Keys.VOICE_MODE]?.let { n -> VoiceInputMode.entries.firstOrNull { it.name == n } } ?: VoiceInputMode.TAP_TO_TALK,
                speechEngine = p[Keys.SPEECH_ENGINE]?.let { n -> SpeechEngine.entries.firstOrNull { it.name == n } } ?: SpeechEngine.ANDROID_NATIVE,
                localWhisperUrl = p[Keys.WHISPER_URL] ?: "http://192.168.1.100:8080/inference",
                wakeWordEnabled = p[Keys.WAKE_WORD_ENABLED] ?: false,
                wakeWordPhrase = p[Keys.WAKE_WORD_PHRASE] ?: "Hey Freefall",
                ttsEnabled = p[Keys.TTS_ENABLED] ?: true,
                ttsSpeechRate = p[Keys.TTS_RATE] ?: 1.0f,
                ttsVoiceName = p[Keys.TTS_VOICE] ?: "",
                captureIntervalMs = (p[Keys.CAPTURE_INTERVAL] ?: 1500).toLong(),
                captureMaxWidth = p[Keys.CAPTURE_MAX_WIDTH] ?: 720,
                captureJpegQuality = p[Keys.CAPTURE_JPEG_QUALITY] ?: 70,
                changeDiffThreshold = p[Keys.DIFF_THRESHOLD] ?: 0.04f,
                privateMode = p[Keys.PRIVATE_MODE] ?: false,
                maskPasswords = p[Keys.MASK_PASSWORDS] ?: true,
                maskSensitiveScreens = p[Keys.MASK_SENSITIVE] ?: true,
                confirmMessages = p[Keys.CONFIRM_MESSAGES] ?: true,
                confirmDeletes = p[Keys.CONFIRM_DELETES] ?: true,
                confirmPayments = p[Keys.CONFIRM_PAYMENTS] ?: true,
                confirmCredentials = p[Keys.CONFIRM_CREDENTIALS] ?: true,
                confirmIrreversible = p[Keys.CONFIRM_IRREVERSIBLE] ?: true,
                maxRetriesPerAction = p[Keys.MAX_RETRIES] ?: 2,
                actionTimeoutMs = (p[Keys.ACTION_TIMEOUT] ?: 5000).toLong(),
                retentionDays = p[Keys.RETENTION_DAYS] ?: 14,
                wsBridgeUrl = p[Keys.WS_BRIDGE_URL] ?: "ws://192.168.1.100:8765/freefall",
                exclusionsSeeded = p[Keys.EXCLUSIONS_SEEDED] ?: false,
                allowLocalHttp = p[Keys.ALLOW_LOCAL_HTTP] ?: true
            )
            val updated = block(current)
            p[Keys.EXECUTION_MODE] = updated.executionMode.name
            p[Keys.PLANNER_PROVIDER] = updated.activePlannerProviderId
            p[Keys.DECISION_PROVIDER] = updated.activeDecisionProviderId
            p[Keys.LANGUAGE] = updated.language.code
            p[Keys.VOICE_MODE] = updated.voiceInputMode.name
            p[Keys.SPEECH_ENGINE] = updated.speechEngine.name
            p[Keys.WHISPER_URL] = updated.localWhisperUrl
            p[Keys.WAKE_WORD_ENABLED] = updated.wakeWordEnabled
            p[Keys.WAKE_WORD_PHRASE] = updated.wakeWordPhrase
            p[Keys.TTS_ENABLED] = updated.ttsEnabled
            p[Keys.TTS_RATE] = updated.ttsSpeechRate.coerceIn(0.5f, 2.0f)
            p[Keys.TTS_VOICE] = updated.ttsVoiceName
            p[Keys.CAPTURE_INTERVAL] = updated.captureIntervalMs.toInt().coerceIn(500, 10_000)
            p[Keys.CAPTURE_MAX_WIDTH] = updated.captureMaxWidth.coerceIn(360, 1440)
            p[Keys.CAPTURE_JPEG_QUALITY] = updated.captureJpegQuality.coerceIn(30, 95)
            p[Keys.DIFF_THRESHOLD] = updated.changeDiffThreshold.coerceIn(0.01f, 0.5f)
            p[Keys.PRIVATE_MODE] = updated.privateMode
            p[Keys.MASK_PASSWORDS] = updated.maskPasswords
            p[Keys.MASK_SENSITIVE] = updated.maskSensitiveScreens
            p[Keys.CONFIRM_MESSAGES] = updated.confirmMessages
            p[Keys.CONFIRM_DELETES] = updated.confirmDeletes
            p[Keys.CONFIRM_PAYMENTS] = updated.confirmPayments
            p[Keys.CONFIRM_CREDENTIALS] = updated.confirmCredentials
            p[Keys.CONFIRM_IRREVERSIBLE] = updated.confirmIrreversible
            p[Keys.MAX_RETRIES] = updated.maxRetriesPerAction.coerceIn(0, 5)
            p[Keys.ACTION_TIMEOUT] = updated.actionTimeoutMs.toInt().coerceIn(1000, 20_000)
            p[Keys.RETENTION_DAYS] = updated.retentionDays.coerceIn(1, 365)
            p[Keys.WS_BRIDGE_URL] = updated.wsBridgeUrl
            p[Keys.EXCLUSIONS_SEEDED] = updated.exclusionsSeeded
            p[Keys.ALLOW_LOCAL_HTTP] = updated.allowLocalHttp
        }
    }
}
