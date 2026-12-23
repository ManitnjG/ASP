package com.example.core.agent

import com.example.core.ai.AiProvider
import com.example.core.ai.AiProviderFactory
import com.example.core.automation.ActionExecutor
import com.example.core.automation.FreefallAccessibilityService
import com.example.core.database.FreefallRepository
import com.example.core.database.TaskEntity
import com.example.core.database.TaskStepEntity
import com.example.core.datastore.FreefallSettings
import com.example.core.model.AgentCommand
import com.example.core.model.AssistantState
import com.example.core.model.DecisionEvaluation
import com.example.core.model.DecisionVerdict
import com.example.core.model.ExecutionMode
import com.example.core.model.PendingConfirmation
import com.example.core.model.ProviderType
import com.example.core.model.RiskCategory
import com.example.core.model.ScreenSnapshot
import com.example.core.protocol.CommandParser
import com.example.core.protocol.FreefallEventBus
import com.example.core.protocol.ParseResult
import com.example.core.screen.ScreenCaptureHub
import com.example.core.voice.StopPhraseDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

object SafetyGate {
    private val sendMessageRegex = Regex("\\b(send|reply|whatsapp|sms|text message|post|tweet|publish)\\b", RegexOption.IGNORE_CASE)
    private val emailRegex = Regex("\\b(email|gmail|mail|compose)\\b", RegexOption.IGNORE_CASE)
    private val deleteRegex = Regex("\\b(delete|remove|erase|uninstall|wipe|factory reset|clear all)\\b", RegexOption.IGNORE_CASE)
    private val paymentRegex = Regex("\\b(pay|payment|transfer|upi|wire|send money|bank)\\b", RegexOption.IGNORE_CASE)
    private val purchaseRegex = Regex("\\b(buy|purchase|checkout|place order|confirm order|subscribe)\\b", RegexOption.IGNORE_CASE)
    private val credentialRegex = Regex("\\b(password|passcode|otp|pin|cvv|card number|login|sign in|credential)\\b", RegexOption.IGNORE_CASE)
    private val sensitiveFormRegex = Regex("\\b(submit|ssn|aadhaar|pan card|passport|tax|medical|consent)\\b", RegexOption.IGNORE_CASE)

    fun evaluate(command: AgentCommand, settings: FreefallSettings): Pair<RiskCategory, Boolean> {
        if (command is AgentCommand.AskConfirm) {
            return command.risk to true
        }
        if (command is AgentCommand.TypeText && command.isSensitive) {
            return RiskCategory.CREDENTIAL_ENTRY to true
        }
        val text = "${command.summary} ${command.raw}"
        val category = when {
            paymentRegex.containsMatchIn(text) -> RiskCategory.PAYMENT
            purchaseRegex.containsMatchIn(text) -> RiskCategory.PURCHASE
            deleteRegex.containsMatchIn(text) -> RiskCategory.DELETE_FILE
            credentialRegex.containsMatchIn(text) -> RiskCategory.CREDENTIAL_ENTRY
            emailRegex.containsMatchIn(text) && command is AgentCommand.Tap -> RiskCategory.SEND_EMAIL
            sendMessageRegex.containsMatchIn(text) -> RiskCategory.SEND_MESSAGE
            sensitiveFormRegex.containsMatchIn(text) -> RiskCategory.SENSITIVE_FORM
            command is AgentCommand.GlobalAction || command is AgentCommand.Scroll -> RiskCategory.NAVIGATION
            else -> RiskCategory.SAFE
        }

        val mustConfirm = when (category) {
            RiskCategory.SEND_MESSAGE, RiskCategory.SEND_EMAIL -> settings.confirmMessages
            RiskCategory.DELETE_FILE -> settings.confirmDeletes
            RiskCategory.PAYMENT, RiskCategory.PURCHASE -> settings.confirmPayments
            RiskCategory.CREDENTIAL_ENTRY, RiskCategory.SENSITIVE_FORM -> settings.confirmCredentials
            RiskCategory.IRREVERSIBLE -> settings.confirmIrreversible
            RiskCategory.SAFE, RiskCategory.NAVIGATION -> false
        }
        return category to mustConfirm
    }
}

class DecisionEngine {
    suspend fun evaluate(
        provider: AiProvider?,
        goal: String,
        command: AgentCommand,
        snapshot: ScreenSnapshot?,
        userSpeaking: Boolean,
        settings: FreefallSettings
    ): DecisionEvaluation {
        val start = System.currentTimeMillis()
        val (deterministicRisk, mustConfirm) = SafetyGate.evaluate(command, settings)

        if (userSpeaking) {
            return DecisionEvaluation(
                verdict = DecisionVerdict.WAIT_USER_SPEAKING,
                isUserStillSpeaking = true,
                isTaskComplete = false,
                isScreenStateCorrect = true,
                isActionRisky = mustConfirm,
                isPlanOutdated = false,
                shouldAskConfirmation = mustConfirm,
                riskCategory = deterministicRisk,
                reason = "User appears to still be speaking.",
                latencyMs = System.currentTimeMillis() - start
            )
        }

        if (mustConfirm) {
            return DecisionEvaluation(
                verdict = DecisionVerdict.CONFIRM,
                isUserStillSpeaking = false,
                isTaskComplete = false,
                isScreenStateCorrect = true,
                isActionRisky = true,
                isPlanOutdated = false,
                shouldAskConfirmation = true,
                riskCategory = deterministicRisk,
                reason = "Mandatory Safety Gate for ${deterministicRisk.label}.",
                latencyMs = System.currentTimeMillis() - start
            )
        }

        if (command is AgentCommand.Done) {
            return DecisionEvaluation(
                verdict = DecisionVerdict.COMPLETE,
                isUserStillSpeaking = false,
                isTaskComplete = true,
                isScreenStateCorrect = true,
                isActionRisky = false,
                isPlanOutdated = false,
                shouldAskConfirmation = false,
                riskCategory = RiskCategory.SAFE,
                reason = command.message,
                latencyMs = System.currentTimeMillis() - start
            )
        }

        if (provider == null) {
            return DecisionEvaluation(
                verdict = DecisionVerdict.CONTINUE,
                isUserStillSpeaking = false,
                isTaskComplete = false,
                isScreenStateCorrect = true,
                isActionRisky = false,
                isPlanOutdated = false,
                shouldAskConfirmation = false,
                riskCategory = deterministicRisk,
                reason = "Heuristic check passed.",
                latencyMs = System.currentTimeMillis() - start
            )
        }

        return try {
            val (rawJson, _) = provider.decideJson(goal, command.raw, snapshot, userSpeaking)
            val obj = JSONObject(rawJson.trim())
            val risk = RiskCategory.entries.firstOrNull {
                it.name.equals(obj.optString("riskCategory", deterministicRisk.name), ignoreCase = true)
            } ?: deterministicRisk
            val risky = obj.optBoolean("isActionRisky", false) || mustConfirm
            val confirm = obj.optBoolean("shouldAskConfirmation", false) || mustConfirm
            val verdict = if (confirm) DecisionVerdict.CONFIRM else {
                DecisionVerdict.entries.firstOrNull {
                    it.name.equals(obj.optString("verdict", "CONTINUE"), ignoreCase = true)
                } ?: DecisionVerdict.CONTINUE
            }
            DecisionEvaluation(
                verdict = verdict,
                isUserStillSpeaking = obj.optBoolean("isUserStillSpeaking", false),
                isTaskComplete = obj.optBoolean("isTaskComplete", false),
                isScreenStateCorrect = obj.optBoolean("isScreenStateCorrect", true),
                isActionRisky = risky,
                isPlanOutdated = obj.optBoolean("isPlanOutdated", false),
                shouldAskConfirmation = confirm,
                riskCategory = risk,
                reason = obj.optString("reason", "Decision model check passed."),
                latencyMs = System.currentTimeMillis() - start
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            DecisionEvaluation(
                verdict = DecisionVerdict.CONTINUE,
                isUserStillSpeaking = false,
                isTaskComplete = false,
                isScreenStateCorrect = true,
                isActionRisky = false,
                isPlanOutdated = false,
                shouldAskConfirmation = false,
                riskCategory = deterministicRisk,
                reason = "Decision model unavailable; deterministic Safety Gate passed.",
                latencyMs = System.currentTimeMillis() - start
            )
        }
    }
}

class AgentOrchestrator(
    private val repository: FreefallRepository,
    private val eventBus: FreefallEventBus,
    val actionExecutor: ActionExecutor = ActionExecutor(),
    private val decisionEngine: DecisionEngine = DecisionEngine()
) {
    var onTaskChanged: ((TaskEntity) -> Unit)? = null

    private val _state = MutableStateFlow(AssistantState.IDLE)
    val state: StateFlow<AssistantState> = _state.asStateFlow()

    private val _streamingResponse = MutableStateFlow("")
    val streamingResponse: StateFlow<String> = _streamingResponse.asStateFlow()

    private val _currentActionLabel = MutableStateFlow("")
    val currentActionLabel: StateFlow<String> = _currentActionLabel.asStateFlow()

    private val _lastDecision = MutableStateFlow<DecisionEvaluation?>(null)
    val lastDecision: StateFlow<DecisionEvaluation?> = _lastDecision.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _activeTaskId = MutableStateFlow<Long?>(null)
    val activeTaskId: StateFlow<Long?> = _activeTaskId.asStateFlow()

    private val _isCurrentRunSimulated = MutableStateFlow(false)
    val isCurrentRunSimulated: StateFlow<Boolean> = _isCurrentRunSimulated.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var activeJob: Job? = null
    private var confirmDeferred: CompletableDeferred<Boolean>? = null
    private var paused = false

    fun setListening() {
        _lastError.value = null
        _state.value = AssistantState.LISTENING
    }

    fun clearError() {
        _lastError.value = null
        if (_state.value == AssistantState.ERROR) {
            _state.value = AssistantState.IDLE
        }
    }

    fun setSpeaking(speaking: Boolean) {
        if (_state.value == AssistantState.IDLE || _state.value == AssistantState.SPEAKING) {
            _state.value = if (speaking) AssistantState.SPEAKING else AssistantState.IDLE
        }
    }

    fun togglePause() {
        paused = !paused
        if (_state.value == AssistantState.EXECUTING || _state.value == AssistantState.PAUSED) {
            _state.value = if (paused) AssistantState.PAUSED else AssistantState.EXECUTING
        }
    }

    fun resolveConfirmation(approved: Boolean) {
        _pendingConfirmation.value = null
        confirmDeferred?.complete(approved)
        confirmDeferred = null
    }

    fun emergencyStop(scope: CoroutineScope, reason: String = "Emergency stop triggered") {
        val taskId = _activeTaskId.value
        activeJob?.cancel()
        activeJob = null
        confirmDeferred?.complete(false)
        confirmDeferred = null
        _pendingConfirmation.value = null
        paused = false
        _currentActionLabel.value = ""
        _state.value = AssistantState.IDLE
        eventBus.emit("control.emergency_stop", reason)
        scope.launch {
            repository.log("SAFETY", "EMERGENCY_STOP", reason, taskId)
            if (taskId != null) {
                repository.getTask(taskId)?.let { t ->
                    val updated = t.copy(
                        status = "CANCELLED",
                        summary = reason,
                        updatedAt = System.currentTimeMillis()
                    )
                    repository.updateTask(updated)
                    onTaskChanged?.invoke(updated)
                }
            }
            _activeTaskId.value = null
        }
    }

    fun runGoal(
        scope: CoroutineScope,
        goal: String,
        settings: FreefallSettings,
        forceDemo: Boolean = false,
        onSpeak: ((String) -> Unit)? = null
    ) {
        val trimmed = goal.trim()
        if (trimmed.isEmpty()) return

        if (StopPhraseDetector.isStopCommand(trimmed)) {
            emergencyStop(scope, "Voice stop command: \"$trimmed\"")
            return
        }

        activeJob?.cancel()
        paused = false
        _lastError.value = null
        _streamingResponse.value = ""
        _currentActionLabel.value = "Preparing plan…"
        _state.value = AssistantState.PROCESSING

        activeJob = scope.launch {
            val plannerId = if (forceDemo) ProviderType.DEMO.id else settings.activePlannerProviderId
            val decisionId = if (forceDemo) ProviderType.DEMO.id else settings.activeDecisionProviderId
            val plannerConfig = repository.getProvider(plannerId)
                ?: repository.getProvider(ProviderType.DEMO.id)!!
            val decisionConfig = repository.getProvider(decisionId)

            val planner = AiProviderFactory.create(
                config = plannerConfig,
                plainApiKey = repository.decryptApiKey(plannerConfig),
                allowLocalHttp = settings.allowLocalHttp
            )
            val decisionProvider = decisionConfig?.let {
                AiProviderFactory.create(
                    config = it,
                    plainApiKey = repository.decryptApiKey(it),
                    allowLocalHttp = settings.allowLocalHttp
                )
            }
            _isCurrentRunSimulated.value = planner.isSimulated

            val newTask = TaskEntity(
                prompt = trimmed,
                providerId = plannerConfig.providerId,
                modelName = plannerConfig.plannerModel,
                executionMode = settings.executionMode.name,
                status = "RUNNING",
                isSimulated = planner.isSimulated
            )
            val taskId = repository.createTask(newTask)
            onTaskChanged?.invoke(newTask.copy(id = taskId))
            _activeTaskId.value = taskId
            repository.log("INFO", "PLANNER", "Started task with ${plannerConfig.displayName} (${settings.executionMode.label})", taskId)

            try {
                // Handle instant offline commands immediately without burning cloud tokens.
                val offlineCommand = matchOfflineInstantCommand(trimmed)
                val plannedLines = if (offlineCommand != null) {
                    _streamingResponse.value = offlineCommand
                    listOf(offlineCommand)
                } else {
                    val snapshot = buildSnapshotForPlanner(settings)
                    val buffer = StringBuilder()
                    var tokens = 0
                    planner.streamPlan(trimmed, settings.executionMode, snapshot, settings.language.displayName)
                        .collect { chunk ->
                            if (chunk.textDelta.isNotEmpty()) {
                                buffer.append(chunk.textDelta)
                                _streamingResponse.value = buffer.toString()
                            }
                            chunk.usage?.let { usage ->
                                tokens += usage.totalTokens
                            }
                        }
                    if (tokens > 0) {
                        repository.recordTokenUsage(plannerConfig.providerId, tokens)
                    }
                    buffer.toString()
                        .lineSequence()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && !it.startsWith("```") }
                        .toList()
                }

                if (plannedLines.isEmpty()) {
                    throw IllegalStateException("Planner returned no executable commands.")
                }

                var finalSummary = "Plan finished."
                var stepIdx = 0
                val forceSandbox = planner.isSimulated || FreefallAccessibilityService.instance == null

                for (rawLine in plannedLines) {
                    while (paused) {
                        kotlinx.coroutines.delay(150L)
                    }
                    val parsed = CommandParser.parseLine(rawLine)
                    if (parsed is ParseResult.Error) {
                        repository.log("WARN", "PARSER", "Skipped invalid line: ${parsed.reason}", taskId)
                        continue
                    }
                    val cmd = (parsed as ParseResult.Ok).command
                    eventBus.emit("plan.command", cmd.raw)
                    _currentActionLabel.value = cmd.summary

                    val eval = decisionEngine.evaluate(
                        provider = decisionProvider,
                        goal = trimmed,
                        command = cmd,
                        snapshot = ScreenCaptureHub.latestSnapshot.value,
                        userSpeaking = false,
                        settings = settings
                    )
                    _lastDecision.value = eval
                    eventBus.emit("decision.eval", "${eval.verdict.name}: ${eval.reason}")

                    var stepId = repository.addStep(
                        TaskStepEntity(
                            taskId = taskId,
                            stepIndex = stepIdx++,
                            commandRaw = cmd.raw,
                            commandSummary = cmd.summary,
                            decisionVerdict = eval.verdict.name,
                            riskCategory = eval.riskCategory.name,
                            status = "PLANNED"
                        )
                    )

                    if (eval.shouldAskConfirmation) {
                        _state.value = AssistantState.AWAITING_CONFIRMATION
                        val prompt = if (cmd is AgentCommand.AskConfirm) cmd.question else "Approve: ${cmd.summary}?"
                        _pendingConfirmation.value = PendingConfirmation(taskId, stepIdx - 1, cmd, eval.riskCategory, prompt)
                        eventBus.emit("safety.gate", "${eval.riskCategory.name}: $prompt")
                        repository.log("SAFETY", "GATE", "Awaiting confirmation: $prompt", taskId)

                        val deferred = CompletableDeferred<Boolean>()
                        confirmDeferred = deferred
                        val approved = deferred.await()
                        if (!approved) {
                            repository.updateStep(
                                TaskStepEntity(
                                    id = stepId,
                                    taskId = taskId,
                                    stepIndex = stepIdx - 1,
                                    commandRaw = cmd.raw,
                                    commandSummary = cmd.summary,
                                    decisionVerdict = eval.verdict.name,
                                    riskCategory = eval.riskCategory.name,
                                    status = "BLOCKED",
                                    verificationNote = "User declined confirmation."
                                )
                            )
                            finalSummary = "Cancelled at safety confirmation."
                            repository.getTask(taskId)?.let {
                                val updated = it.copy(status = "CANCELLED", summary = finalSummary, updatedAt = System.currentTimeMillis())
                                repository.updateTask(updated)
                                onTaskChanged?.invoke(updated)
                            }
                            _state.value = AssistantState.IDLE
                            _currentActionLabel.value = ""
                            onSpeak?.invoke("Action cancelled.")
                            return@launch
                        }
                    }

                    _state.value = AssistantState.EXECUTING
                    val result = actionExecutor.execute(
                        command = cmd,
                        mode = settings.executionMode,
                        forceSandbox = forceSandbox,
                        timeoutMs = settings.actionTimeoutMs,
                        maxRetries = settings.maxRetriesPerAction
                    )
                    eventBus.emit("action.result", "${if (result.success) "OK" else "FAIL"}: ${result.message}")

                    repository.updateStep(
                        TaskStepEntity(
                            id = stepId,
                            taskId = taskId,
                            stepIndex = stepIdx - 1,
                            commandRaw = cmd.raw,
                            commandSummary = cmd.summary,
                            decisionVerdict = eval.verdict.name,
                            riskCategory = eval.riskCategory.name,
                            status = if (result.success) "VERIFIED" else "FAILED",
                            verificationNote = result.osLimitationNote ?: result.message,
                            latencyMs = result.latencyMs
                        )
                    )
                    if (cmd is AgentCommand.Done) {
                        finalSummary = cmd.message
                    } else if (cmd is AgentCommand.Guide) {
                        finalSummary = cmd.message
                    }
                }

                repository.getTask(taskId)?.let {
                    val updated = it.copy(
                        status = "COMPLETED",
                        summary = finalSummary,
                        updatedAt = System.currentTimeMillis()
                    )
                    repository.updateTask(updated)
                    onTaskChanged?.invoke(updated)
                }
                repository.log("INFO", "DONE", finalSummary, taskId)
                _currentActionLabel.value = ""
                _state.value = AssistantState.IDLE
                if (settings.ttsEnabled) {
                    onSpeak?.invoke(finalSummary)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "Agent execution failed."
                _lastError.value = msg
                _state.value = AssistantState.ERROR
                _currentActionLabel.value = ""
                repository.log("ERROR", "ORCHESTRATOR", msg, taskId)
                repository.getTask(taskId)?.let {
                    val updated = it.copy(status = "FAILED", summary = msg, updatedAt = System.currentTimeMillis())
                    repository.updateTask(updated)
                    onTaskChanged?.invoke(updated)
                }
            } finally {
                _activeTaskId.value = null
            }
        }
    }

    private fun buildSnapshotForPlanner(settings: FreefallSettings): ScreenSnapshot? {
        val current = ScreenCaptureHub.latestSnapshot.value
        val a11yNodes = FreefallAccessibilityService.instance?.readAccessibleNodes(settings.maskPasswords)
        if (current != null) {
            return if (a11yNodes != null) {
                current.copy(nodes = a11yNodes.first, redactedCount = current.redactedCount + a11yNodes.second)
            } else {
                current
            }
        }
        return ScreenSnapshot(
            timestampMs = System.currentTimeMillis(),
            packageName = FreefallAccessibilityService.activePackage.value,
            width = 1080,
            height = 2400,
            jpegBytes = null,
            perceptualHash = 0L,
            changedRatio = 0f,
            redactedCount = a11yNodes?.second ?: 0,
            isPrivateMasked = settings.privateMode,
            nodes = a11yNodes?.first ?: actionExecutor.sandbox.nodes
        )
    }

    private fun matchOfflineInstantCommand(input: String): String? =
        when (input.trim().lowercase().trimEnd('.', '!')) {
            "go back", "back" -> "GLOBAL action=BACK"
            "go home", "home" -> "GLOBAL action=HOME"
            "recent apps", "recents" -> "GLOBAL action=RECENTS"
            "scroll down" -> "SCROLL direction=down amount=0.6"
            "scroll up" -> "SCROLL direction=up amount=0.6"
            "read screen" -> "READ_TREE"
            else -> null
        }
}
