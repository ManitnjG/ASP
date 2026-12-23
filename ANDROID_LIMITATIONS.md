# Android OS Limitations & Honest Alternatives

Android imposes stricter sandboxing than macOS desktop. Freefall Android never
uses root access, hidden recording, or security bypasses.

| Desktop Capability | Android OS Restriction | Legitimate Alternative Implemented |
|---|---|---|
| Global mouse hover / arbitrary pointer warp | Android has no unrestricted desktop cursor layer for normal apps | `AccessibilityService.dispatchGesture` for tap, long press, swipe, drag, scroll |
| Silent background control of another app while user clicks elsewhere | Android touch & focus belong to the single foreground window | **Background Mode** performs supported global/node-based `ACTION_CLICK` / `ACTION_SCROLL` / `ACTION_SET_TEXT` without stealing focus when the target app exposes accessible nodes; otherwise falls back with an explicit warning |
| Reading password fields or `FLAG_SECURE` windows | Blocked by OS (`isPassword`, `FLAG_SECURE` blackouts) for privacy | Explicitly redacted before leaving the device; flagged as protected in Screen Control & Safety Gate |
| Persistent background screen capture across reboots | Android 10–15+ requires explicit per-session `MediaProjection` consent | One-tap consent flow with visible foreground-service notification and pause/resume |
| Bundling offline Whisper large/medium models inside APK | Multi-hundred-MB `.bin` models break mobile APK/RAM budgets | On-device Android `SpeechRecognizer` (6 languages) + configurable local Whisper HTTP server endpoint (`whisper.cpp` / Faster-Whisper on LAN) |
| Unrestricted cleartext LAN connections in release builds | Android blocks HTTP cleartext by default | Explicit `network_security_config.xml` allows HTTPS everywhere and warns clearly when connecting to local LAN HTTP servers (Ollama, LM Studio, vLLM) |
| Hardware-level double-`Esc` global hotkey | Phones lack dedicated global `Esc` keys | Always-accessible crimson **Emergency Stop** button + multilingual voice stop commands (`stop`, `cancel`, `halt`, `emergency stop`) |
| Cloud Gemini Live full-duplex WebRTC inside standard Android builds | Certain third-party providers lack full-duplex multimodal sockets | Supports continuous voice+frame streaming with automatic documented fallback to the single-step Planner + Decision loop |
| Local MCP server accepting external inbound TCP connections | Background sockets are killed by Doze/OEM battery savers | Embedded MCP-compatible JSON-RPC tool registry + outbound OkHttp WebSocket bridge for connecting to a developer machine |
| Automated OnePlus 11R hardware test in cloud container | Cloud build environment has no physical USB phone / ADB emulator | Automated JVM + Robolectric tests + Simulated Android Screen Sandbox; hardware checklist documented in `INSTALLATION_GUIDE.md` |
