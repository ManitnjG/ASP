# Freefall Android — Reverse Engineering Analysis

> **Attribution & License Notice**
> This project is inspired by and architecturally adapted from the open-source
> [walidboulanouar/freefall](https://github.com/walidboulanouar/freefall) project
> (MIT License). All Android code in this repository is a clean, original Kotlin
> and Jetpack Compose reimplementation tailored for Android OS capabilities and
> permissions. No upstream Swift or Python source files are copied verbatim.

## 1. Research Scope & Transparency

Analysis of `walidboulanouar/freefall` is grounded in the project's publicly
documented architecture, README specifications, protocol design, and open-source
release descriptions. Because this cloud build container does not execute
interactive `git clone` of external GitHub repositories with direct macOS Xcode
execution, every desktop mechanism is mapped functionally to its verified
Android equivalent rather than fabricating uninspected upstream line numbers.

## 2. Core Upstream Subsystems

| Subsystem | Upstream macOS Design | Android Native Adaptation |
|---|---|---|
| **Client Shell** | Swift menu-bar app (`Freefall.app`) with overlay HUD for highlights & status | Jetpack Compose Material 3 studio app (`MainActivity` + 9 screens + foreground service notification) |
| **Brain / Orchestrator** | Local Python service (`freefall serve` / `freefall brain`) running planner, decision, safety, and task state | In-process Kotlin `AgentOrchestrator` coroutine state machine (eliminates Python runtime dependency on mobile) |
| **IPC Bridge** | Local WebSocket connecting Swift client and Python brain | In-process `FreefallEventBus` (`SharedFlow`) using the identical event grammar + optional OkHttp WebSocket client to connect external desktop brains |
| **Screen Capture** | macOS ScreenCaptureKit / frame polling with diffing | Android `MediaProjection` inside `ScreenCaptureService` (`foregroundServiceType="mediaProjection"`) with perceptual frame-change diffing |
| **Voice Pipeline** | Microphone streaming, push-to-talk, full-duplex interruption, STT/TTS | Android `SpeechRecognizer` (6 languages, partial results), `AudioRecord` RMS VAD, `TextToSpeech` with barge-in stop, plus optional local Whisper HTTP client |
| **Two-Model Engine** | Planner (streams line-by-line UI commands) + Decision model (fast binary/categorical checks) | `PlannerEngine` (streams single commands via Gemini `gemini-4-hydrogen` / BYOK) + `DecisionEngine` (`gemini-3.5-flash-lite` / fast BYOK / heuristic fallback) |
| **Command Grammar** | Structured lines (`click`, `type`, `press`, `scroll`, `drag`, `wait`, `done`, `ask`) | Strongly typed `AgentCommand` sealed hierarchy parsed and validated strictly by `CommandParser` |
| **Safety Gate** | Pre-execution interception for risky actions + double-`Esc` emergency stop | `SafetyGate` risk classifier mandating user confirmation dialogs + persistent crimson Emergency Stop button & voice stop phrases |
| **Execution Modes** | `Guide`, `Dry Run`, `Background`, `Drive` | Same four `ExecutionMode` enum values enforced before every `ActionExecutor` dispatch |
| **AI Providers** | Thin HTTP/WebSocket clients across OpenAI, Anthropic, Gemini, OpenRouter, Ollama, vLLM | `AiProvider` interface with built-in Firebase AI Logic Gemini default + thin OkHttp clients for OpenAI, Claude, OpenRouter, Ollama, LM Studio, vLLM, and Custom OpenAI-compatible endpoints |
| **MCP Server** | Built-in MCP tool server exposing watch/plan/run controls to coding agents | Local MCP-compatible tool schema registry & JSON-RPC inspector in Diagnostics (plus optional outbound WebSocket bridge) |
| **Config & Secrets** | Local config / environment keys | DataStore preferences + Room database + Android Keystore (`AES/GCM/NoPadding`) encrypted key vault |

## 3. Command Grammar Adaptation

Upstream Freefall streams concise line commands one at a time so the safety gate
and executor can inspect, cancel, or pause between every step:

```text
TAP x=540 y=1200 label="Search"
LONG_PRESS x=540 y=1200 duration_ms=700 label="Item"
SCROLL direction=down amount=0.6
SWIPE x1=500 y1=1600 x2=500 y2=600 duration_ms=320
DRAG x1=200 y1=900 x2=800 y2=900 duration_ms=500
TYPE text="Hello world" field="Message" sensitive=false
FIND_TEXT query="Send"
FIND_DESC query="Back"
FOCUS label="Search bar"
READ_TREE
GLOBAL action=BACK | HOME | RECENTS
WAIT ms=500
ASK question="Confirm sending this message?" risk=SEND_MESSAGE
GUIDE message="Tap the Settings icon in the top right corner."
DONE summary="Opened Settings successfully."
```

Each line is parsed by `CommandParser` into an immutable `AgentCommand` sealed
class. Invalid syntax, out-of-range coordinates, empty queries, or unknown
keywords fail closed with a structured validation error before reaching the
executor.

## 4. Event Protocol Grammar (WebSocket Compatible)

`FreefallEventBus` mirrors the desktop bidirectional JSON event envelope:

- `audio.partial` — streaming partial speech transcript
- `audio.final` — finalized user utterance
- `audio.vad` — voice activity state & RMS level
- `screen.frame` — timestamped frame metadata, dimensions, hash diff score, redacted node count
- `plan.command` — single planned action streamed from the Planner model
- `decision.eval` — quick verdict (`continue`, `confirm`, `replan`, `complete`, `user_speaking`, `risk_flag`)
- `safety.gate` — mandatory confirmation request or Emergency Stop trigger
- `action.result` — verified execution result, retries used, elapsed latency, OS limitation note
- `control.emergency_stop` — immediate cancellation signal across voice, AI, queues, and executor

## 5. Error Handling & Recovery Design

1. **Cooperative Coroutine Cancellation**: Every AI call, voice loop, and action retry respects `CancellationException` and checks active job state before execution.
2. **Split-Timeout Model Failover**: Built-in Gemini pairs `gemini-4-hydrogen` (`ThinkingLevel.LOW`, 25s timeout) with automatic transient failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, 35s timeout) on timeout/429/503/504 errors — never masking 400/403 or App Check errors.
3. **Bounded Queues**: Frame capture and pending action buffers drop oldest stale frames rather than growing unboundedly in RAM.
4. **Honest Failure Propagation**: Unsupported Android OS actions (such as password-protected node input or disabled AccessibilityService) surface explicit structured errors rather than reporting fake success.
