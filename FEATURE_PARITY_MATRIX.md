# Feature Parity Matrix

Status legend: **Implemented** (real Android code + unit/sandbox coverage),
**Adapted** (Android-native equivalent within OS limits), **Partial** (honest
platform restriction documented in `ANDROID_LIMITATIONS.md`).

| Feature | Upstream Freefall | Freefall Android | Permissions | Status | Test Procedure |
|---|---|---|---|---|---|
| Voice input (PTT / Hold / Tap / Live) | macOS hotkey + mic | `SpeechRecognizer` + `AudioRecord` RMS VAD + 4 input modes | `RECORD_AUDIO` | Implemented | Unit test state machine + UI test on Live/Home |
| Multilingual STT (6 languages) | Cloud / Whisper | English, Tamil, Hindi, Telugu, Malayalam, Kannada + local Whisper URL | `RECORD_AUDIO`, `INTERNET` | Implemented | Language config & locale mapping tests |
| Spoken AI replies & barge-in | TTS + interrupt | Android `TextToSpeech` with speed/voice + instant stop | None | Implemented | Voice pipeline state transition tests |
| Screen capture & change detection | ScreenCaptureKit | `MediaProjection` service + perceptual luminance hash diff | `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Implemented | `FrameChangeDetectorTest` (identical vs changed) |
| Adaptive resolution & privacy masking | Display capture | Configurable scale/JPEG quality, app exclusions, password redaction | `MediaProjection` | Implemented | Redaction & compression policy tests |
| UI automation actions | CGEvent mouse/keys | `AccessibilityService` (tap, long press, scroll, swipe, drag, type, global actions, find, read tree) | Accessibility Settings toggle | Adapted | `SimulatedScreenEnvironmentTest` |
| Planner + Decision two-model loop | Python brain | `PlannerEngine` + `DecisionEngine` streaming one step at a time | `INTERNET` (cloud) | Implemented | `AgentOrchestratorTest` |
| 4 Execution Modes | Guide/Dry Run/Background/Drive | `ExecutionMode` enforced in orchestrator & executor | Mode-dependent | Implemented | Mode enforcement tests |
| Safety Gate & mandatory confirm | Risk intercept | `SafetyGate` covering messages, emails, deletes, payments, credentials, forms, irreversible | None | Implemented | `SafetyGateTest` (all mandatory categories) |
| Emergency Stop | Double-`Esc` | Pinned crimson button + voice stop phrases + immediate cancellation | None | Implemented | `TaskCancellationTest` |
| 8 AI Providers | Thin HTTP clients | Built-in Gemini (Firebase AI Logic) + OpenAI, Anthropic, OpenRouter, Ollama, LM Studio, vLLM, Custom | `INTERNET` | Implemented | Provider payload/URL validation tests |
| Live Mode | Full-duplex WS | Continuous session + adaptive screen updates + fallback to Planner loop | `RECORD_AUDIO`, `MediaProjection` | Adapted | Orchestrator live-loop test |
| WebSocket Bridge & MCP registry | Local WS + MCP server | OkHttp WS client + event grammar + MCP tool schema registry | `INTERNET` | Adapted | `ProtocolEventTest` |
| Offline Demo Mode | N/A | Scripted clearly labeled `SIMULATED` flows + offline instant commands | None | Implemented | Demo engine unit tests |
| Encrypted API Key Vault | OS keychain / env | Android Keystore (`AES/GCM/NoPadding`) | None | Implemented | `KeyVaultTest` (round-trip & fallback) |
| Local Room Task/Log DB | Task JSON store | Room + KSP + DataStore + retention cleanup | None | Implemented | Robolectric DAO/Repository tests |
| 9 Studio M3 Screens | Menu-bar + overlay | Home, Live, Screen, Tasks, AI Models, Automation, Voice, Privacy, Diagnostics | None | Implemented | Compose UI navigation tests |
| CI APK Build & Release | GitHub Actions | `.github/workflows/android-build.yml` | N/A | Implemented | Workflow syntax review |
