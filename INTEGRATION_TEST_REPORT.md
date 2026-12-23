# Integration Test Report — Freefall Android

## Automated Integration Coverage Verified Locally
- **Gradle Build & KSP/Room/Compose Compilation**: Passed cleanly via `compile_applet` (includes Firebase AI Logic, App Check, Room KSP, DataStore, Navigation Compose, OkHttp/Retrofit/Moshi).
- **Simulated Android Screen Sandbox Integration**: Verified end-to-end inside `FreefallCoreTests.simulatedSandboxAndModesWorkSafely` (Guide no-op, Dry Run preview no-op, Drive node navigation + verification, credential entry block).
- **Offline Demo Orchestration & Decision Integration**: Verified inside `FreefallCoreTests.demoProviderStreamsScriptAndDecisionEngineVerifies` (command stream emission, `ASK` safety gate prompt, `WAIT_USER_SPEAKING`, `COMPLETE`).
- **Robolectric Runtime Context Check**: Passed inside `ExampleRobolectricTest` (9.814s).

## Pending Physical Hardware Verification (Outside Cloud Container)
This cloud environment has no physical USB phone or ADB emulator attached.
Before shipping publicly, run the hardware checklist in `INSTALLATION_GUIDE.md` on a OnePlus 11R and a lower-end Android 10+ device covering:
1. Live `MediaProjection` consent + ongoing notification + real frame skip percentage.
2. Live `AccessibilityService` tap, long press, scroll, swipe, drag, text entry, and global actions.
3. Live microphone speech recognition across English, Tamil, Hindi, Telugu, Malayalam, and Kannada.
4. Network disconnection/reconnect recovery against live OpenAI/Anthropic/Ollama/LM Studio/vLLM servers.
