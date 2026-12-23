# Original Freefall Architecture Reference

This document summarizes the architectural design of the upstream
[walidboulanouar/freefall](https://github.com/walidboulanouar/freefall) desktop
agent that guided Freefall Android.

## 1. Hybrid Desktop Topology

```text
┌──────────────────────────────────┐       Local WebSocket        ┌───────────────────────────────────┐
│     Swift macOS Menu-Bar App     │◄────────────────────────────►│        Python Brain (.venv)       │
│  • Audio capture & PTT hotkey    │   audio / frames / actions   │  • Planner model (command stream) │
│  • ScreenCaptureKit snapshots    │                              │  • Decision model (fast checks)   │
│  • Visual overlay & highlight    │                              │  • Safety gate & confirmation     │
│  • Accessibility mouse/keyboard  │                              │  • Provider HTTP/WS adapters      │
│  • Double-Esc emergency stop     │                              │  • Task list & MCP server         │
└──────────────────────────────────┘                              └───────────────────────────────────┘
```

## 2. Core Principles Preserved in Android

1. **Two-Model Separation of Concerns**:
   - The **Planner** handles multimodal comprehension (user intent + screen context) and emits one executable step at a time.
   - The **Decision Model** performs low-latency, bounded checks: *Is the user still speaking? Is the task done? Is the screen stale? Is the next step risky? Does this require confirmation?*
2. **Four Explicit Trust Modes**:
   - **Guide**: Advisory only — highlights and explains what to tap.
   - **Dry Run**: Plans and logs actions without dispatching any OS input.
   - **Background**: Executes inside the target app context where the OS allows multitasking.
   - **Drive**: Full approved gesture and accessibility automation.
3. **Vendor-Agnostic Provider Layer**:
   - Thin HTTP/streaming clients avoid locking the core loop to any single SDK, allowing cloud models (OpenAI, Anthropic, Gemini, OpenRouter) and local inference (Ollama, LM Studio, vLLM, custom OpenAI-compatible servers) to swap seamlessly.
4. **Deterministic Safety Gate**:
   - Commands pass through deterministic risk checks *and* model-assisted checks before execution. Emergency stop immediately drains queued commands and cancels active streams.
5. **External Tooling / MCP Exposure**:
   - Exposes screen observation, task dispatch, and safety-gated execution as structured tool definitions compatible with Model Context Protocol clients.
