package com.example.core.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.core.model.ActionExecutionResult
import com.example.core.model.AgentCommand
import com.example.core.model.ExecutionMode
import com.example.core.model.GlobalActionType
import com.example.core.model.ScreenNode
import com.example.core.model.ScrollDirection
import com.example.core.security.PrivacyRedactor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

class FreefallAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        var instance: FreefallAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activePackage = MutableStateFlow("unknown")
        val activePackage: StateFlow<String> = _activePackage.asStateFlow()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.let { pkg ->
            if (pkg.isNotBlank()) _activePackage.value = pkg
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        instance = null
        _isConnected.value = false
        super.onDestroy()
    }

    fun readAccessibleNodes(maskPasswords: Boolean = true): Pair<List<ScreenNode>, Int> {
        val root = rootInActiveWindow ?: return emptyList<ScreenNode>() to 0
        val collected = mutableListOf<ScreenNode>()
        traverseNode(root, collected, maxNodes = 45)
        return PrivacyRedactor.redactNodes(collected, maskPasswords)
    }

    private fun traverseNode(node: AccessibilityNodeInfo?, out: MutableList<ScreenNode>, maxNodes: Int) {
        if (node == null || out.size >= maxNodes) return
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val text = node.text?.toString().orEmpty()
        val desc = node.contentDescription?.toString().orEmpty()
        if (text.isNotBlank() || desc.isNotBlank() || node.isClickable || node.isEditable) {
            out += ScreenNode(
                id = "${node.viewIdResourceName ?: "node"}_${out.size}",
                text = text,
                contentDescription = desc,
                className = node.className?.toString()?.substringAfterLast('.') ?: "View",
                centerX = rect.exactCenterX(),
                centerY = rect.exactCenterY(),
                isClickable = node.isClickable,
                isEditable = node.isEditable,
                isPassword = node.isPassword
            )
        }
        for (i in 0 until node.childCount) {
            if (out.size >= maxNodes) break
            traverseNode(node.getChild(i), out, maxNodes)
        }
    }

    suspend fun dispatchTap(x: Float, y: Float, durationMs: Long = 80L): Boolean =
        dispatchPath(Path().apply { moveTo(x, y) }, durationMs)

    suspend fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 320L): Boolean =
        dispatchPath(Path().apply { moveTo(x1, y1); lineTo(x2, y2) }, durationMs)

    private suspend fun dispatchPath(path: Path, durationMs: Long): Boolean =
        suspendCancellableCoroutine { cont ->
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(50L, 4000L)))
                .build()
            val ok = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            }, null)
            if (!ok && cont.isActive) cont.resume(false)
        }

    fun performTextEntry(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        if (focused.isPassword) return false // Never inject credentials automatically without direct user focus.
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun focusNodeByLabel(label: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(label)
        val target = matches?.firstOrNull { it.isEditable || it.isFocusable || it.isClickable } ?: return false
        return target.performAction(AccessibilityNodeInfo.ACTION_FOCUS) ||
            target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun clickNodeByTextOrDesc(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByText(query)
        val node = matches?.firstOrNull { it.isClickable } ?: return false
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun performSystemAction(action: GlobalActionType): Boolean = when (action) {
        GlobalActionType.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
        GlobalActionType.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
        GlobalActionType.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
    }
}

/**
 * Safe simulated Android screen used by Demo Mode, Dry Run verification,
 * and automated Robolectric tests without touching live user apps.
 */
class SimulatedScreenEnvironment {
    var currentScreen: String = "com.freefall.sandbox.home"
        private set
    var scrollOffset: Int = 0
        private set
    var lastTypedText: String = ""
        private set
    var lastActionSummary: String = "Sandbox ready"
        private set

    val nodes: MutableList<ScreenNode> = mutableListOf(
        ScreenNode("search", "Search", "Search apps and items", "EditText", 540f, 420f, isClickable = true, isEditable = true),
        ScreenNode("message", "Message", "Open messages", "Button", 270f, 920f, isClickable = true),
        ScreenNode("settings", "Settings", "Open settings", "Button", 810f, 920f, isClickable = true),
        ScreenNode("checkout", "Checkout", "Proceed to payment", "Button", 540f, 1340f, isClickable = true),
        ScreenNode("delete", "Delete", "Delete selected item", "Button", 540f, 1560f, isClickable = true),
        ScreenNode("password", "••••", "Password input", "EditText", 540f, 1780f, isClickable = true, isEditable = true, isPassword = true)
    )

    fun reset() {
        currentScreen = "com.freefall.sandbox.home"
        scrollOffset = 0
        lastTypedText = ""
        lastActionSummary = "Sandbox ready"
    }

    fun execute(command: AgentCommand): ActionExecutionResult {
        val start = System.currentTimeMillis()
        return when (command) {
            is AgentCommand.Tap -> {
                val hit = nodes.minByOrNull { (it.centerX - command.x) * (it.centerX - command.x) + (it.centerY - command.y) * (it.centerY - command.y) }
                currentScreen = "com.freefall.sandbox.${hit?.id ?: "canvas"}"
                lastActionSummary = "Tapped ${command.label.ifBlank { hit?.text ?: "point" }}"
                ActionExecutionResult(true, true, lastActionSummary, latencyMs = System.currentTimeMillis() - start, isSimulated = true)
            }
            is AgentCommand.LongPress -> {
                lastActionSummary = "Long-pressed ${command.label.ifBlank { "target" }} (${command.durationMs}ms)"
                ActionExecutionResult(true, true, lastActionSummary, latencyMs = 10L, isSimulated = true)
            }
            is AgentCommand.Scroll -> {
                scrollOffset += if (command.direction == ScrollDirection.DOWN) 1 else -1
                lastActionSummary = "Scrolled ${command.direction.name.lowercase()} (offset=$scrollOffset)"
                ActionExecutionResult(true, true, lastActionSummary, latencyMs = 8L, isSimulated = true)
            }
            is AgentCommand.Swipe -> {
                lastActionSummary = "Swiped across sandbox canvas"
                ActionExecutionResult(true, true, lastActionSummary, latencyMs = 8L, isSimulated = true)
            }
            is AgentCommand.Drag -> {
                lastActionSummary = "Dragged item inside sandbox"
                ActionExecutionResult(true, true, lastActionSummary, latencyMs = 10L, isSimulated = true)
            }
            is AgentCommand.TypeText -> {
                if (command.isSensitive) {
                    return ActionExecutionResult(false, false, "Blocked automated credential entry.", isSimulated = true)
                }
                lastTypedText = command.text
                lastActionSummary = "Typed \"${command.text}\""
                ActionExecutionResult(true, true, lastActionSummary, latencyMs = 6L, isSimulated = true)
            }
            is AgentCommand.FindText -> {
                val found = nodes.firstOrNull { it.text.contains(command.query, ignoreCase = true) }
                if (found != null) {
                    ActionExecutionResult(true, true, "Found \"${found.text}\" @(${found.centerX.toInt()},${found.centerY.toInt()})", isSimulated = true)
                } else {
                    ActionExecutionResult(false, false, "Text \"${command.query}\" not found in sandbox.", isSimulated = true)
                }
            }
            is AgentCommand.FindDesc -> {
                val found = nodes.firstOrNull { it.contentDescription.contains(command.query, ignoreCase = true) }
                if (found != null) {
                    ActionExecutionResult(true, true, "Found description \"${found.contentDescription}\"", isSimulated = true)
                } else {
                    ActionExecutionResult(false, false, "Description \"${command.query}\" not found.", isSimulated = true)
                }
            }
            is AgentCommand.Focus -> {
                lastActionSummary = "Focused \"${command.label}\""
                ActionExecutionResult(true, true, lastActionSummary, isSimulated = true)
            }
            is AgentCommand.ReadTree -> {
                val (redacted, count) = PrivacyRedactor.redactNodes(nodes, maskPasswords = true)
                ActionExecutionResult(true, true, "Read ${redacted.size} nodes ($count sensitive redacted).", isSimulated = true)
            }
            is AgentCommand.GlobalAction -> {
                currentScreen = when (command.action) {
                    GlobalActionType.HOME -> "com.freefall.sandbox.home"
                    GlobalActionType.BACK -> "com.freefall.sandbox.previous"
                    GlobalActionType.RECENTS -> "com.freefall.sandbox.recents"
                }
                lastActionSummary = "Performed ${command.action.name}"
                ActionExecutionResult(true, true, lastActionSummary, isSimulated = true)
            }
            is AgentCommand.Wait -> ActionExecutionResult(true, true, "Waited ${command.durationMs}ms", isSimulated = true)
            is AgentCommand.AskConfirm -> ActionExecutionResult(true, true, "Awaiting user approval", isSimulated = true)
            is AgentCommand.Guide -> ActionExecutionResult(true, true, command.message, isSimulated = true)
            is AgentCommand.Done -> ActionExecutionResult(true, true, command.message, isSimulated = true)
        }
    }
}

class ActionExecutor(
    val sandbox: SimulatedScreenEnvironment = SimulatedScreenEnvironment()
) {
    suspend fun execute(
        command: AgentCommand,
        mode: ExecutionMode,
        forceSandbox: Boolean,
        timeoutMs: Long = 5000L,
        maxRetries: Int = 2
    ): ActionExecutionResult {
        val start = System.currentTimeMillis()

        // Guide and Dry Run never dispatch OS input.
        if (mode == ExecutionMode.GUIDE) {
            return ActionExecutionResult(
                success = true,
                verified = true,
                message = "Guide mode: ${command.summary}",
                latencyMs = System.currentTimeMillis() - start,
                isSimulated = true
            )
        }
        if (mode == ExecutionMode.DRY_RUN) {
            return ActionExecutionResult(
                success = true,
                verified = true,
                message = "Dry run preview: ${command.summary}",
                latencyMs = System.currentTimeMillis() - start,
                isSimulated = true
            )
        }

        if (forceSandbox) {
            return sandbox.execute(command)
        }

        val service = FreefallAccessibilityService.instance
            ?: return ActionExecutionResult(
                success = false,
                verified = false,
                message = "AccessibilityService is not enabled. Enable Freefall in Android Accessibility settings or run Demo Mode.",
                latencyMs = System.currentTimeMillis() - start,
                osLimitationNote = "Android requires explicit user opt-in for Accessibility automation."
            )

        var lastResult = ActionExecutionResult(false, false, "Execution did not run.")
        val attemptsAllowed = (maxRetries + 1).coerceIn(1, 4)

        for (attempt in 1..attemptsAllowed) {
            val outcome = withTimeoutOrNull(timeoutMs.coerceIn(1000L, 15_000L)) {
                runOnService(service, mode, command, attempt, start)
            } ?: ActionExecutionResult(
                success = false,
                verified = false,
                message = "Action timed out after ${timeoutMs}ms.",
                attempts = attempt,
                latencyMs = System.currentTimeMillis() - start
            )
            lastResult = outcome
            if (outcome.success) return outcome
            if (attempt < attemptsAllowed) delay(250L)
        }
        return lastResult
    }

    private suspend fun runOnService(
        service: FreefallAccessibilityService,
        mode: ExecutionMode,
        command: AgentCommand,
        attempt: Int,
        startMs: Long
    ): ActionExecutionResult {
        val elapsed = { System.currentTimeMillis() - startMs }
        return when (command) {
            is AgentCommand.Tap -> {
                if (mode == ExecutionMode.BACKGROUND && command.label.isNotBlank()) {
                    val ok = service.clickNodeByTextOrDesc(command.label)
                    ActionExecutionResult(
                        success = ok,
                        verified = ok,
                        message = if (ok) "Background node click on \"${command.label}\"." else "Target node not exposed for focus-free click.",
                        attempts = attempt,
                        latencyMs = elapsed(),
                        osLimitationNote = if (!ok) "Android Background mode only clicks nodes exposed via AccessibilityNodeInfo." else null
                    )
                } else {
                    val ok = service.dispatchTap(command.x, command.y)
                    ActionExecutionResult(ok, ok, if (ok) "Dispatched tap (${command.x.toInt()}, ${command.y.toInt()})." else "Gesture rejected by OS.", attempt, elapsed())
                }
            }
            is AgentCommand.LongPress -> {
                val ok = service.dispatchTap(command.x, command.y, command.durationMs)
                ActionExecutionResult(ok, ok, if (ok) "Dispatched long press." else "Long press cancelled.", attempt, elapsed())
            }
            is AgentCommand.Scroll -> {
                val startY = if (command.direction == ScrollDirection.DOWN) 1600f else 700f
                val endY = if (command.direction == ScrollDirection.DOWN) 700f else 1600f
                val ok = service.dispatchSwipe(540f, startY, 540f, endY, 340L)
                ActionExecutionResult(ok, ok, if (ok) "Scrolled ${command.direction.name.lowercase()}." else "Scroll gesture failed.", attempt, elapsed())
            }
            is AgentCommand.Swipe -> {
                val ok = service.dispatchSwipe(command.x1, command.y1, command.x2, command.y2, command.durationMs)
                ActionExecutionResult(ok, ok, if (ok) "Swipe completed." else "Swipe cancelled.", attempt, elapsed())
            }
            is AgentCommand.Drag -> {
                val ok = service.dispatchSwipe(command.x1, command.y1, command.x2, command.y2, command.durationMs)
                ActionExecutionResult(ok, ok, if (ok) "Drag completed." else "Drag cancelled.", attempt, elapsed())
            }
            is AgentCommand.TypeText -> {
                if (command.isSensitive) {
                    return ActionExecutionResult(false, false, "Blocked automated credential entry.", attempt, elapsed(), osLimitationNote = "Sensitive fields require manual entry.")
                }
                val ok = service.performTextEntry(command.text)
                ActionExecutionResult(ok, ok, if (ok) "Text entered into focused field." else "No editable non-password field focused.", attempt, elapsed())
            }
            is AgentCommand.FindText -> {
                val (nodes, _) = service.readAccessibleNodes(maskPasswords = true)
                val hit = nodes.firstOrNull { it.text.contains(command.query, ignoreCase = true) }
                ActionExecutionResult(hit != null, hit != null, if (hit != null) "Found \"${hit.text}\"" else "Text \"${command.query}\" not found.", attempt, elapsed())
            }
            is AgentCommand.FindDesc -> {
                val (nodes, _) = service.readAccessibleNodes(maskPasswords = true)
                val hit = nodes.firstOrNull { it.contentDescription.contains(command.query, ignoreCase = true) }
                ActionExecutionResult(hit != null, hit != null, if (hit != null) "Found desc \"${hit.contentDescription}\"" else "Description not found.", attempt, elapsed())
            }
            is AgentCommand.Focus -> {
                val ok = service.focusNodeByLabel(command.label)
                ActionExecutionResult(ok, ok, if (ok) "Focused \"${command.label}\"." else "Target field not focusable.", attempt, elapsed())
            }
            is AgentCommand.ReadTree -> {
                val (nodes, redacted) = service.readAccessibleNodes(maskPasswords = true)
                ActionExecutionResult(true, true, "Read ${nodes.size} accessible nodes ($redacted redacted).", attempt, elapsed())
            }
            is AgentCommand.GlobalAction -> {
                val ok = service.performSystemAction(command.action)
                ActionExecutionResult(ok, ok, if (ok) "Executed ${command.action.name}." else "System action failed.", attempt, elapsed())
            }
            is AgentCommand.Wait -> {
                delay(command.durationMs.coerceIn(50L, 10_000L))
                ActionExecutionResult(true, true, "Waited ${command.durationMs}ms.", attempt, elapsed())
            }
            is AgentCommand.AskConfirm -> ActionExecutionResult(true, true, "Confirmation required.", attempt, elapsed())
            is AgentCommand.Guide -> ActionExecutionResult(true, true, command.message, attempt, elapsed())
            is AgentCommand.Done -> ActionExecutionResult(true, true, command.message, attempt, elapsed())
        }
    }
}
