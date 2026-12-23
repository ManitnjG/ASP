# Android Porting Plan

This plan translates Freefall's desktop architecture into an Android-native
Kotlin + Jetpack Compose application without requiring root access, WebView, or
a companion desktop runtime.

## 1. Module & Layer Mapping

| Layer | Responsibility | Android Technologies |
|---|---|---|
| `core/model` | Domain enums, `AgentCommand`, `ExecutionMode`, `AssistantState`, `RiskCategory`, `FreefallEvent` | Pure Kotlin data/sealed classes |
| `core/security` | Encrypt/decrypt BYOK keys, base URL validation, password-node redaction | Android Keystore (`AES/GCM/NoPadding`), `Uri` parsing |
| `core/database` | Local persistence for tasks, steps, logs, provider configs, excluded apps | Room + KSP + Coroutines `Flow` |
| `core/datastore` | User settings (mode, language, TTS speed, retention, FPS, URLs) | Jetpack DataStore Preferences |
| `core/protocol` | Command grammar parser, WebSocket event bridge, MCP tool schema registry | Pure Kotlin parser + OkHttp WebSocket |
| `core/ai` | `AiProvider` interface, built-in Gemini (Firebase AI Logic + failover), BYOK HTTP/SSE adapters, Demo Mode | Firebase AI Logic, OkHttp, org.json |
| `core/voice` | Multilingual STT, partial transcripts, RMS VAD, TTS playback, barge-in stop, local Whisper client | `SpeechRecognizer`, `AudioRecord`, `TextToSpeech`, OkHttp |
| `core/screen` | Consent-based capture, perceptual change diffing, compression, adaptive sampling, privacy masking | `MediaProjection`, `ImageReader`, `Bitmap`, Foreground Service |
| `core/automation` | Gesture/node execution, validation, retry, verification, Simulated Screen Sandbox | `AccessibilityService` (`dispatchGesture`, `AccessibilityNodeInfo`) |
| `core/agent` | Two-model `PlannerEngine`, `DecisionEngine`, `SafetyGate`, `AgentOrchestrator` | Kotlin Coroutines, `StateFlow`, bounded `Channel` |
| `ui/*` | 9 Material 3 Compose screens + adaptive NavigationBar / NavigationRail + shared studio components | Jetpack Compose, M3, Navigation Compose |

## 2. Dependency Injection Strategy

Lightweight **Constructor Injection** via `AppContainer` keeps startup
deterministic, simplifies unit/Robolectric testing with fake providers and the
Simulated Screen Sandbox, and avoids unnecessary annotation-processor conflicts
while preserving strict Clean Architecture boundaries.

## 3. Permissions Strategy (Least Privilege)

| Permission | Purpose | Flow |
|---|---|---|
| `INTERNET` | AI provider calls & optional WebSocket/Whisper | Install-time (normal) |
| `ACCESS_NETWORK_STATE` | Connectivity checks for Diagnostics & recovery | Install-time (normal) |
| `RECORD_AUDIO` | Voice assistant & VAD | Runtime request on mic tap |
| `POST_NOTIFICATIONS` | Visible foreground service notification (Android 13+) | Runtime request before service start |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PROJECTION` / `FOREGROUND_SERVICE_MICROPHONE` | Compliant active screen/voice sessions (Android 14+) | Manifest + explicit user consent |
| `AccessibilityService` | Supported UI gestures & node reading | System Settings intent (user toggle) |
| `MediaProjection` | Approved screen snapshots | System consent dialog every session |
| `VIBRATE` | Haptic cue on Emergency Stop / confirmation | Install-time (normal) |

No broad storage permissions (`READ_MEDIA_IMAGES`, `READ_EXTERNAL_STORAGE`),
no `SYSTEM_ALERT_WINDOW` abuse, no root access, and zero WebView usage.
