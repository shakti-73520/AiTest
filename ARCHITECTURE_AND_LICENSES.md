# Aether — Architecture, Source-to-Destination Map & License Compliance

## Overview
**Aether** (`com.aistudio.aetherassistant.kqrvmx`) is an original, Gemini-inspired, voice-first autonomous Android AI assistant built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, Firebase AI Logic, Android AccessibilityService, MediaProjection, RoleManager, and Model Context Protocol (MCP).

## Source-to-Destination Mapping

| Subsystem | Source / Reference Origin | Aether Implementation | Notes & License |
| :--- | :--- | :--- | :--- |
| AI Providers (Gemini Cloud, Antigravity, Claude Code, Codex, OpenCode, DeepSeek Harness) | AntiGem (`github.com/antigem/antigem`) | `app/src/main/java/com/example/core/ai/AiProviderEngine.kt` | Independent provider configs, real HTTPS/bridge clients, Firebase AI Logic zero-key Gemini default with automatic split-timeout failover (`gemini-4-hydrogen` -> `gemini-3.5-flash-lite`). |
| Jarvis Autonomous Task Engine | AntiGem Jarvis + Panda (`Ayush0Chaudhary/blurr`) | `app/src/main/java/com/example/core/jarvis/JarvisOrchestrator.kt` | Structured JSON multi-step planning, MCP tool execution, retries, post-action UI verification, cancellation, and zero-trust confirmation gates. |
| MCP Server Manager & `mcp_config.json` | AntiGem MCP Infrastructure | `app/src/main/java/com/example/core/mcp/McpClientManager.kt` | 21 built-in Android device tools + real HTTP JSON-RPC 2.0 MCP client (`tools/list`, `tools/call`) + `mcp_config.json` import/export. |
| Voice Input & Speech Output | AntiGem + Panda | `app/src/main/java/com/example/core/voice/VoiceEngine.kt` | Android `SpeechRecognizer` (partial transcripts + RMS waveform) and `TextToSpeech` (adjustable rate/pitch, barge-in interruption, continuous loop). |
| Accessibility UI Automation | zerotap (`github.com/zerotap-app`) & Panda | `app/src/main/java/com/example/service/AetherAccessibilityService.kt` | Real `AccessibilityService` with UI hierarchy traversal, click-by-text/id, gesture tap/swipe, scroll, text entry, and global navigation actions. |
| Live Screen Intelligence | Android MediaProjection + Firebase AI Logic | `app/src/main/java/com/example/service/ScreenShareService.kt` | Foreground service (`mediaProjection`), adaptive change detection skipping redundant frames, Pause/Resume/Stop notification controls, revocation handling. |
| ADB, Shizuku & Root Backends | AntiGem Device Control Layer | `app/src/main/java/com/example/core/control/ExecutionBackends.kt` | Wireless/TCP ADB reachability probe, Shizuku package/status detection, optional non-mandatory Root (`su`) checker & gated execution, native Android APIs. |
| Floating Orb & Quick Access | zerotap + Android System APIs | `FloatingOrbService.kt` & `AetherQuickTileService.kt` | Optional draggable overlay (`SYSTEM_ALERT_WINDOW`), Quick Settings Tile, launcher shortcuts, `RoleManager.ROLE_ASSISTANT` integration. |
| Persistence & Memory | Native Android Architecture | `data/local/AetherDatabase.kt` & `AetherPreferences.kt` | Local Room DB (8 tables) and DataStore Preferences. |

## Setup Instructions
1. **Default AI (Zero-Key):** Aether Cloud (Gemini) works out-of-the-box via Firebase AI Logic & App Check.
2. **External Providers:** Open **AI & MCP → Providers**, select a provider (Antigravity, Claude Code, Codex, OpenCode, or DeepSeek Harness), enter your endpoint/bridge URL or API key, and tap **Test**.
3. **Accessibility Service:** Open **Control → Backends → Open Accessibility Settings** and enable **Aether**.
4. **Live Screen Understanding:** Tap **Live → Start Live Screen Understanding** and approve Android's MediaProjection prompt.
5. **Default Assistant:** Tap **Control → Backends → Set as Default Assistant** (`RoleManager`).
6. **ADB / Shizuku:** Enable Developer Options & Wireless Debugging, probe your endpoint in **Control → Backends**, or install Shizuku (`moe.shizuku.privileged.api`) for elevated binder APIs.

## Known Android Platform Limitations
- **Always-on background wake-word DSP:** Restricted by Android OEM battery/audio policies; Aether uses foreground `SpeechRecognizer` and optional headset/assist/tile triggers instead of claiming unrestricted background hotword detection.
- **Screen Capture Mode:** Uses official Android `MediaProjection` sampled live frames with adaptive pixel-diff gating combined with the Accessibility UI hierarchy (explicitly labeled in-app — not Google's proprietary Gemini Live video stream).
- **Protected Content (`FLAG_SECURE`):** Banking, DRM, and lock-screen windows cannot be captured by Android MediaProjection.
- **Remote CLI Bridges:** Antigravity (`agy`), Claude Code CLI, Codex CLI, and DeepSeek Harness CLI require a reachable local/remote HTTP bridge endpoint running on the host/Termux environment.

## GPLv3 & Third-Party License Compliance
- Aether's multi-provider, Jarvis, and MCP architecture draws conceptual inspiration from **AntiGem** (GPLv3), **zerotap**, and **Panda (`Ayush0Chaudhary/blurr`)**; all code inside this repository is freshly written for Aether's original Gemini-inspired Android interface and carries no private signing keys, account tokens, or proprietary assets.
- If distributing binaries linked with or derived from GPLv3 code, preserve original copyright notices and provide corresponding source code per GPLv3 requirements.
