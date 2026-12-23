package com.example.core.model

enum class ExecutionMode(val label: String, val subtitle: String) {
    GUIDE("Guide", "Explain & highlight without acting"),
    DRY_RUN("Dry Run", "Plan & preview steps only"),
    BACKGROUND("Background", "Use node actions without focus theft"),
    DRIVE("Drive", "Execute approved gestures & input")
}

enum class AssistantState(val label: String) {
    IDLE("Idle"),
    LISTENING("Listening"),
    PROCESSING("Processing"),
    AWAITING_CONFIRMATION("Confirm Required"),
    EXECUTING("Executing"),
    SPEAKING("Speaking"),
    PAUSED("Paused"),
    ERROR("Error")
}

enum class VoiceInputMode(val label: String) {
    TAP_TO_TALK("Tap to Talk"),
    HOLD_TO_TALK("Hold to Talk"),
    PUSH_TO_TALK("Push to Talk"),
    LIVE_CONTINUOUS("Live Mode")
}

enum class SpeechEngine(val label: String) {
    ANDROID_NATIVE("Android SpeechRecognizer"),
    LOCAL_WHISPER("Local Whisper Server")
}

enum class SupportedLanguage(
    val code: String,
    val bcp47: String,
    val displayName: String,
    val nativeName: String
) {
    ENGLISH("en", "en-US", "English", "English"),
    TAMIL("ta", "ta-IN", "Tamil", "தமிழ்"),
    HINDI("hi", "hi-IN", "Hindi", "हिन्दी"),
    TELUGU("te", "te-IN", "Telugu", "తెలుగు"),
    MALAYALAM("ml", "ml-IN", "Malayalam", "മലയാളം"),
    KANNADA("kn", "kn-IN", "Kannada", "ಕನ್ನಡ")
}

enum class ProviderType(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultPlannerModel: String,
    val defaultDecisionModel: String,
    val requiresApiKey: Boolean,
    val isLocal: Boolean,
    val supportsVision: Boolean,
    val supportsLiveFallback: Boolean
) {
    GEMINI_BUILTIN(
        id = "gemini_builtin",
        displayName = "Gemini (Built-in)",
        defaultBaseUrl = "firebase://ai-logic",
        defaultPlannerModel = "gemini-4-hydrogen",
        defaultDecisionModel = "gemini-3.5-flash-lite",
        requiresApiKey = false,
        isLocal = false,
        supportsVision = true,
        supportsLiveFallback = true
    ),
    OPENAI(
        id = "openai",
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultPlannerModel = "gpt-4o-mini",
        defaultDecisionModel = "gpt-4o-mini",
        requiresApiKey = true,
        isLocal = false,
        supportsVision = true,
        supportsLiveFallback = true
    ),
    ANTHROPIC(
        id = "anthropic",
        displayName = "Anthropic Claude",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultPlannerModel = "claude-3-5-sonnet-latest",
        defaultDecisionModel = "claude-3-5-haiku-latest",
        requiresApiKey = true,
        isLocal = false,
        supportsVision = true,
        supportsLiveFallback = true
    ),
    OPENROUTER(
        id = "openrouter",
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultPlannerModel = "google/gemini-2.5-flash",
        defaultDecisionModel = "openai/gpt-4o-mini",
        requiresApiKey = true,
        isLocal = false,
        supportsVision = true,
        supportsLiveFallback = true
    ),
    OLLAMA(
        id = "ollama",
        displayName = "Ollama (LAN)",
        defaultBaseUrl = "http://192.168.1.100:11434/v1",
        defaultPlannerModel = "llama3.2-vision",
        defaultDecisionModel = "llama3.2",
        requiresApiKey = false,
        isLocal = true,
        supportsVision = true,
        supportsLiveFallback = true
    ),
    LM_STUDIO(
        id = "lm_studio",
        displayName = "LM Studio",
        defaultBaseUrl = "http://192.168.1.100:1234/v1",
        defaultPlannerModel = "local-model",
        defaultDecisionModel = "local-model",
        requiresApiKey = false,
        isLocal = true,
        supportsVision = true,
        supportsLiveFallback = true
    ),
    VLLM(
        id = "vllm",
        displayName = "vLLM",
        defaultBaseUrl = "http://192.168.1.100:8000/v1",
        defaultPlannerModel = "Qwen/Qwen2.5-VL-7B-Instruct",
        defaultDecisionModel = "Qwen/Qwen2.5-7B-Instruct",
        requiresApiKey = false,
        isLocal = true,
        supportsVision = true,
        supportsLiveFallback = true
    ),
    CUSTOM(
        id = "custom",
        displayName = "Custom OpenAI-Compatible",
        defaultBaseUrl = "https://your-endpoint.example/v1",
        defaultPlannerModel = "custom-planner",
        defaultDecisionModel = "custom-decision",
        requiresApiKey = false,
        isLocal = false,
        supportsVision = true,
        supportsLiveFallback = true
    ),
    DEMO(
        id = "demo",
        displayName = "Demo Mode (Offline)",
        defaultBaseUrl = "local://demo-sandbox",
        defaultPlannerModel = "demo-scripted-planner",
        defaultDecisionModel = "demo-heuristic-decision",
        requiresApiKey = false,
        isLocal = true,
        supportsVision = false,
        supportsLiveFallback = false
    );

    companion object {
        fun fromId(id: String): ProviderType =
            entries.firstOrNull { it.id == id } ?: GEMINI_BUILTIN
    }
}

enum class RiskCategory(val label: String, val requiresConfirmation: Boolean) {
    SAFE("Safe", false),
    NAVIGATION("Navigation", false),
    SEND_MESSAGE("Send Message", true),
    SEND_EMAIL("Send Email", true),
    DELETE_FILE("Delete Data", true),
    PAYMENT("Payment / Transfer", true),
    PURCHASE("Purchase", true),
    CREDENTIAL_ENTRY("Credential Entry", true),
    SENSITIVE_FORM("Sensitive Form", true),
    IRREVERSIBLE("Irreversible Action", true)
}

enum class GlobalActionType { BACK, HOME, RECENTS }

enum class ScrollDirection { UP, DOWN }

sealed interface AgentCommand {
    val raw: String
    val summary: String

    data class Tap(
        val x: Float,
        val y: Float,
        val label: String = "",
        override val raw: String
    ) : AgentCommand {
        override val summary: String
            get() = if (label.isNotBlank()) "Tap \"$label\" (${x.toInt()}, ${y.toInt()})"
            else "Tap (${x.toInt()}, ${y.toInt()})"
    }

    data class LongPress(
        val x: Float,
        val y: Float,
        val durationMs: Long = 700L,
        val label: String = "",
        override val raw: String
    ) : AgentCommand {
        override val summary: String
            get() = "Long press ${label.ifBlank { "(${x.toInt()}, ${y.toInt()})" }} (${durationMs}ms)"
    }

    data class Scroll(
        val direction: ScrollDirection,
        val amount: Float = 0.6f,
        override val raw: String
    ) : AgentCommand {
        override val summary: String
            get() = "Scroll ${direction.name.lowercase()} (${(amount * 100).toInt()}%)"
    }

    data class Swipe(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val durationMs: Long = 320L,
        override val raw: String
    ) : AgentCommand {
        override val summary: String
            get() = "Swipe (${x1.toInt()},${y1.toInt()}) → (${x2.toInt()},${y2.toInt()})"
    }

    data class Drag(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val durationMs: Long = 500L,
        override val raw: String
    ) : AgentCommand {
        override val summary: String
            get() = "Drag (${x1.toInt()},${y1.toInt()}) → (${x2.toInt()},${y2.toInt()})"
    }

    data class TypeText(
        val text: String,
        val fieldLabel: String = "",
        val isSensitive: Boolean = false,
        override val raw: String
    ) : AgentCommand {
        override val summary: String
            get() = "Type ${if (isSensitive) "••••••" else "\"$text\""}" +
                if (fieldLabel.isNotBlank()) " into $fieldLabel" else ""
    }

    data class FindText(
        val query: String,
        override val raw: String
    ) : AgentCommand {
        override val summary: String get() = "Find text \"$query\""
    }

    data class FindDesc(
        val query: String,
        override val raw: String
    ) : AgentCommand {
        override val summary: String get() = "Find description \"$query\""
    }

    data class Focus(
        val label: String,
        override val raw: String
    ) : AgentCommand {
        override val summary: String get() = "Focus \"$label\""
    }

    data class ReadTree(override val raw: String = "READ_TREE") : AgentCommand {
        override val summary: String get() = "Read accessible UI hierarchy"
    }

    data class GlobalAction(
        val action: GlobalActionType,
        override val raw: String
    ) : AgentCommand {
        override val summary: String get() = "System ${action.name}"
    }

    data class Wait(
        val durationMs: Long,
        override val raw: String
    ) : AgentCommand {
        override val summary: String get() = "Wait ${durationMs}ms"
    }

    data class AskConfirm(
        val question: String,
        val risk: RiskCategory,
        override val raw: String
    ) : AgentCommand {
        override val summary: String get() = "Confirm: $question"
    }

    data class Guide(
        val message: String,
        override val raw: String
    ) : AgentCommand {
        override val summary: String get() = "Guide: $message"
    }

    data class Done(
        val message: String,
        override val raw: String
    ) : AgentCommand {
        override val summary: String get() = "Done: $message"
    }
}

enum class DecisionVerdict {
    CONTINUE,
    CONFIRM,
    REPLAN,
    COMPLETE,
    WAIT_USER_SPEAKING,
    BLOCKED_RISK
}

data class DecisionEvaluation(
    val verdict: DecisionVerdict,
    val isUserStillSpeaking: Boolean,
    val isTaskComplete: Boolean,
    val isScreenStateCorrect: Boolean,
    val isActionRisky: Boolean,
    val isPlanOutdated: Boolean,
    val shouldAskConfirmation: Boolean,
    val riskCategory: RiskCategory,
    val reason: String,
    val latencyMs: Long = 0L
)

data class PendingConfirmation(
    val taskId: Long,
    val stepIndex: Int,
    val command: AgentCommand,
    val riskCategory: RiskCategory,
    val reason: String
)

data class ScreenNode(
    val id: String,
    val text: String,
    val contentDescription: String,
    val className: String,
    val centerX: Float,
    val centerY: Float,
    val isClickable: Boolean = true,
    val isEditable: Boolean = false,
    val isPassword: Boolean = false
)

data class ScreenSnapshot(
    val timestampMs: Long,
    val packageName: String,
    val width: Int,
    val height: Int,
    val jpegBytes: ByteArray?,
    val perceptualHash: Long,
    val changedRatio: Float,
    val redactedCount: Int,
    val isPrivateMasked: Boolean,
    val nodes: List<ScreenNode> = emptyList()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ScreenSnapshot) return false
        return timestampMs == other.timestampMs &&
            packageName == other.packageName &&
            perceptualHash == other.perceptualHash
    }

    override fun hashCode(): Int =
        (timestampMs.hashCode() * 31 + packageName.hashCode()) * 31 + perceptualHash.hashCode()
}

data class ActionExecutionResult(
    val success: Boolean,
    val verified: Boolean,
    val message: String,
    val attempts: Int = 1,
    val latencyMs: Long = 0L,
    val isSimulated: Boolean = false,
    val osLimitationNote: String? = null
)

data class UsageMetrics(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = 0,
    val latencyMs: Long = 0L
)

data class FreefallEvent(
    val type: String,
    val payload: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class McpToolSpec(
    val name: String,
    val description: String,
    val inputSchemaSummary: String,
    val safetyGated: Boolean
)
