package com.example

import com.example.core.agent.DecisionEngine
import com.example.core.agent.SafetyGate
import com.example.core.ai.DemoOfflineProvider
import com.example.core.automation.ActionExecutor
import com.example.core.automation.SimulatedScreenEnvironment
import com.example.core.database.ProviderConfigEntity
import com.example.core.datastore.FreefallSettings
import com.example.core.model.AgentCommand
import com.example.core.model.DecisionVerdict
import com.example.core.model.ExecutionMode
import com.example.core.model.GlobalActionType
import com.example.core.model.ProviderType
import com.example.core.model.RiskCategory
import com.example.core.model.ScreenNode
import com.example.core.model.ScrollDirection
import com.example.core.protocol.CommandParser
import com.example.core.protocol.McpRegistry
import com.example.core.protocol.ParseResult
import com.example.core.screen.FrameChangeDetector
import com.example.core.security.EndpointSecurityValidator
import com.example.core.security.PrivacyRedactor
import com.example.core.security.UrlValidationResult
import com.example.core.voice.StopPhraseDetector
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreefallCoreTests {

    @Test
    fun commandParserParsesAllCoreVerbs() {
        val tap = CommandParser.parseLine("""TAP x=540 y=1200 label="Send Button"""")
        assertTrue(tap is ParseResult.Ok)
        assertEquals(AgentCommand.Tap::class, (tap as ParseResult.Ok).command::class)

        val scroll = CommandParser.parseLine("SCROLL direction=up amount=0.5")
        assertEquals(ScrollDirection.UP, ((scroll as ParseResult.Ok).command as AgentCommand.Scroll).direction)

        val global = CommandParser.parseLine("GLOBAL action=BACK")
        assertEquals(GlobalActionType.BACK, ((global as ParseResult.Ok).command as AgentCommand.GlobalAction).action)

        val type = CommandParser.parseLine("""TYPE text="Hello world" field="Message" sensitive=false""")
        assertEquals("Hello world", ((type as ParseResult.Ok).command as AgentCommand.TypeText).text)

        val ask = CommandParser.parseLine("""ASK question="Delete photo?" risk=DELETE_FILE""")
        assertEquals(RiskCategory.DELETE_FILE, ((ask as ParseResult.Ok).command as AgentCommand.AskConfirm).risk)

        val done = CommandParser.parseLine("""DONE summary="Finished task"""")
        assertTrue(done is ParseResult.Ok)
    }

    @Test
    fun commandParserRejectsInvalidLines() {
        assertTrue(CommandParser.parseLine("TAP x=-10 y=50") is ParseResult.Error)
        assertTrue(CommandParser.parseLine("FLY x=1 y=2") is ParseResult.Error)
        assertTrue(CommandParser.parseLine("FIND_TEXT") is ParseResult.Error)
        assertTrue(CommandParser.parseLine("GLOBAL action=REBOOT") is ParseResult.Error)
    }

    @Test
    fun safetyGateBlocksMandatoryRiskyCategories() {
        val settings = FreefallSettings()
        val msg = (CommandParser.parseLine("""TAP x=100 y=200 label="Send WhatsApp message"""") as ParseResult.Ok).command
        assertTrue(SafetyGate.evaluate(msg, settings).second)

        val deleteCmd = (CommandParser.parseLine("""TAP x=100 y=200 label="Delete file"""") as ParseResult.Ok).command
        assertEquals(RiskCategory.DELETE_FILE, SafetyGate.evaluate(deleteCmd, settings).first)
        assertTrue(SafetyGate.evaluate(deleteCmd, settings).second)

        val payCmd = (CommandParser.parseLine("""TAP x=100 y=200 label="Pay now"""") as ParseResult.Ok).command
        assertEquals(RiskCategory.PAYMENT, SafetyGate.evaluate(payCmd, settings).first)
        assertTrue(SafetyGate.evaluate(payCmd, settings).second)

        val credCmd = AgentCommand.TypeText("secret123", "Password", isSensitive = true, raw = "TYPE sensitive=true")
        assertEquals(RiskCategory.CREDENTIAL_ENTRY, SafetyGate.evaluate(credCmd, settings).first)
        assertTrue(SafetyGate.evaluate(credCmd, settings).second)

        val safeCmd = AgentCommand.Scroll(ScrollDirection.DOWN, 0.6f, "SCROLL direction=down")
        assertFalse(SafetyGate.evaluate(safeCmd, settings).second)
    }

    @Test
    fun stopPhraseDetectorSupportsMultilingualCommands() {
        assertTrue(StopPhraseDetector.isStopCommand("Emergency stop"))
        assertTrue(StopPhraseDetector.isStopCommand("stop"))
        assertTrue(StopPhraseDetector.isStopCommand("நிறுத்து"))
        assertTrue(StopPhraseDetector.isStopCommand("रुको"))
        assertTrue(StopPhraseDetector.isStopCommand("ఆపు"))
        assertTrue(StopPhraseDetector.isStopCommand("നിർത്തുക"))
        assertTrue(StopPhraseDetector.isStopCommand("ನಿಲ್ಲಿಸು"))
        assertFalse(StopPhraseDetector.isStopCommand("open settings please"))
    }

    @Test
    fun frameChangeDetectorSkipsIdenticalAndCatchesChanges() {
        val gridA = IntArray(64) { it }
        val gridSame = IntArray(64) { it }
        val gridDifferent = IntArray(64) { 64 - it }

        val hashA = FrameChangeDetector.computeDHash(gridA)
        val hashSame = FrameChangeDetector.computeDHash(gridSame)
        val hashDiff = FrameChangeDetector.computeDHash(gridDifferent)

        assertTrue(FrameChangeDetector.shouldTransmit(null, hashA, 0.04f))
        assertFalse(FrameChangeDetector.shouldTransmit(hashA, hashSame, 0.04f))
        assertTrue(FrameChangeDetector.shouldTransmit(hashA, hashDiff, 0.04f))
    }

    @Test
    fun privacyRedactorMasksPasswordsAndSecrets() {
        val nodes = listOf(
            ScreenNode("1", "mySecretPass", "Password", "EditText", 10f, 20f, isPassword = true),
            ScreenNode("2", "api_key=sk-1234567890", "Token", "TextView", 10f, 40f, isPassword = false)
        )
        val (redacted, count) = PrivacyRedactor.redactNodes(nodes, maskPasswords = true)
        assertEquals(2, count)
        assertEquals("[REDACTED_PASSWORD]", redacted[0].text)
        assertTrue(redacted[1].text.contains("[REDACTED]"))
    }

    @Test
    fun endpointValidatorEnforcesHttpsAndLocalOnlyHttp() {
        assertTrue(EndpointSecurityValidator.validateBaseUrl("https://api.openai.com/v1", true) is UrlValidationResult.Valid)
        assertTrue(EndpointSecurityValidator.validateBaseUrl("http://192.168.1.50:11434/v1", true) is UrlValidationResult.Valid)
        assertTrue(EndpointSecurityValidator.validateBaseUrl("http://example.com/v1", true) is UrlValidationResult.Invalid)
        assertTrue(EndpointSecurityValidator.validateBaseUrl("ftp://192.168.1.50/v1", true) is UrlValidationResult.Invalid)
    }

    @Test
    fun simulatedSandboxAndModesWorkSafely() = runTest {
        val sandbox = SimulatedScreenEnvironment()
        val executor = ActionExecutor(sandbox)
        val tap = AgentCommand.Tap(540f, 420f, "Search", "TAP x=540 y=420 label=\"Search\"")

        val guideResult = executor.execute(tap, ExecutionMode.GUIDE, forceSandbox = true)
        assertTrue(guideResult.success)
        assertTrue(guideResult.isSimulated)
        assertEquals("com.freefall.sandbox.home", sandbox.currentScreen)

        val dryResult = executor.execute(tap, ExecutionMode.DRY_RUN, forceSandbox = true)
        assertTrue(dryResult.success)
        assertEquals("com.freefall.sandbox.home", sandbox.currentScreen)

        val driveResult = executor.execute(tap, ExecutionMode.DRIVE, forceSandbox = true)
        assertTrue(driveResult.success)
        assertTrue(driveResult.verified)
        assertEquals("com.freefall.sandbox.search", sandbox.currentScreen)

        val credResult = executor.execute(
            AgentCommand.TypeText("1234", "PIN", isSensitive = true, raw = "TYPE sensitive=true"),
            ExecutionMode.DRIVE,
            forceSandbox = true
        )
        assertFalse(credResult.success)
    }

    @Test
    fun demoProviderStreamsScriptAndDecisionEngineVerifies() = runTest {
        val demoConfig = ProviderConfigEntity(
            providerId = ProviderType.DEMO.id,
            displayName = "Demo Mode",
            baseUrl = "local://demo",
            plannerModel = "demo-scripted",
            decisionModel = "demo-heuristic"
        )
        val provider = DemoOfflineProvider(demoConfig)
        val chunks = provider.streamPlan("send a message", ExecutionMode.DRY_RUN, null, "English").toList()
        val combined = chunks.joinToString("") { it.textDelta }
        assertTrue(combined.contains("ASK"))
        assertTrue(combined.contains("DONE"))

        val engine = DecisionEngine()
        val waitEval = engine.evaluate(
            provider = provider,
            goal = "open settings",
            command = AgentCommand.Scroll(ScrollDirection.DOWN, 0.6f, "SCROLL direction=down"),
            snapshot = null,
            userSpeaking = true,
            settings = FreefallSettings()
        )
        assertEquals(DecisionVerdict.WAIT_USER_SPEAKING, waitEval.verdict)

        val doneEval = engine.evaluate(
            provider = provider,
            goal = "open settings",
            command = AgentCommand.Done("Done", "DONE summary=\"Done\""),
            snapshot = null,
            userSpeaking = false,
            settings = FreefallSettings()
        )
        assertEquals(DecisionVerdict.COMPLETE, doneEval.verdict)
    }

    @Test
    fun mcpRegistryExposesExpectedTools() {
        val names = McpRegistry.tools.map { it.name }
        assertTrue("freefall_watch_screen" in names)
        assertTrue("freefall_plan_task" in names)
        assertTrue("freefall_emergency_stop" in names)
    }

    @Test
    fun cloudDocIdSanitizerProducesRulesSafeIds() {
        val idRegex = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
        val packageId = com.example.core.firebase.FreefallCloudRepository.sanitizeDocId("com.google.android.apps.walletnfcrel")
        assertTrue(idRegex.matches(packageId))
        assertEquals("com_google_android_apps_walletnfcrel", packageId)

        val emptyFallback = com.example.core.firebase.FreefallCloudRepository.sanitizeDocId("...")
        assertEquals("doc", emptyFallback)

        val truncated = com.example.core.firebase.FreefallCloudRepository.sanitizeDocId("a".repeat(200))
        assertEquals(128, truncated.length)
        assertTrue(idRegex.matches(truncated))
    }

    @Test
    fun endpointValidatorRejectsLanHttpWhenDisallowed() {
        assertTrue(
            EndpointSecurityValidator.validateBaseUrl("http://192.168.1.50:11434/v1", allowLocalHttp = false)
                is UrlValidationResult.Invalid
        )
        assertTrue(
            EndpointSecurityValidator.validateBaseUrl("https://api.anthropic.com/v1", allowLocalHttp = false)
                is UrlValidationResult.Valid
        )
    }
}

