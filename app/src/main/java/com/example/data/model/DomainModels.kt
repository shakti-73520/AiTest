package com.example.data.model

import android.graphics.Bitmap

enum class ProviderType(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val supportsVision: Boolean,
    val requiresApiKey: Boolean,
    val supportsBridge: Boolean,
    val sourceOrigin: String
) {
    GEMINI_CLOUD(
        id = "gemini_cloud",
        displayName = "Aether Cloud (Gemini)",
        subtitle = "Zero-key Firebase AI Logic • Multimodal • Auto-failover",
        defaultBaseUrl = "firebase://ai-logic",
        defaultModel = "gemini-4-hydrogen",
        supportsVision = true,
        requiresApiKey = false,
        supportsBridge = false,
        sourceOrigin = "Native Firebase AI Logic"
    ),
    ANTIGRAVITY(
        id = "antigravity",
        displayName = "Google Antigravity",
        subtitle = "agy CLI & local agent bridge • Plan quota • MCP native",
        defaultBaseUrl = "http://127.0.0.1:8787",
        defaultModel = "agy-default",
        supportsVision = true,
        requiresApiKey = false,
        supportsBridge = true,
        sourceOrigin = "AntiGem (GPLv3)"
    ),
    CLAUDE_CODE(
        id = "claude_code",
        displayName = "Claude Code",
        subtitle = "Anthropic Messages API or claude CLI bridge",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-sonnet-4-5",
        supportsVision = true,
        requiresApiKey = true,
        supportsBridge = true,
        sourceOrigin = "AntiGem (GPLv3)"
    ),
    CODEX(
        id = "codex",
        displayName = "Codex (OpenAI)",
        subtitle = "OpenAI Responses/Chat API or codex CLI bridge",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4.1",
        supportsVision = true,
        requiresApiKey = true,
        supportsBridge = true,
        sourceOrigin = "AntiGem (GPLv3)"
    ),
    OPENCODE(
        id = "opencode",
        displayName = "OpenCode",
        subtitle = "200+ models via OpenRouter, Ollama, LM Studio, or custom URL",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "openai/gpt-4.1-mini",
        supportsVision = false,
        requiresApiKey = false,
        supportsBridge = true,
        sourceOrigin = "AntiGem (GPLv3)"
    ),
    DEEPSEEK_HARNESS(
        id = "deepseek_harness",
        displayName = "DeepSeek Harness",
        subtitle = "DeepSeek API (chat/reasoner) or dsh local bridge",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        supportsVision = false,
        requiresApiKey = true,
        supportsBridge = true,
        sourceOrigin = "AntiGem (GPLv3)"
    );

    companion object {
        fun fromId(id: String): ProviderType = entries.firstOrNull { it.id == id } ?: GEMINI_CLOUD
    }
}

enum class AssistantMode(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    EXECUTING("Acting on Device"),
    SPEAKING("Speaking"),
    WAITING_CONFIRM("Confirmation Required"),
    ERROR("Attention Needed")
}

enum class RiskPolicy(val label: String, val description: String) {
    ASK_SENSITIVE("Ask on Sensitive", "Auto-run safe reads/navigation; confirm messages, deletes, shell writes & system changes."),
    ALWAYS_ASK("Always Ask", "Require explicit user confirmation before executing any device action or MCP tool."),
    TRUSTED_LOW_RISK("Autonomous (Low-Risk)", "Allow navigation, UI reading, and safe device intents automatically; still block destructive actions.")
}

enum class ScreenShareState {
    OFF,
    REQUESTING,
    SHARING,
    PAUSED,
    STOPPED_BY_SYSTEM,
    ERROR
}

enum class LogLevel {
    INFO,
    WARN,
    ERROR,
    TOOL,
    SECURITY
}

enum class PermissionState(val label: String) {
    GRANTED("Granted"),
    DENIED("Denied"),
    OPTIONAL("Optional"),
    SYSTEM_ROLE("System Setting"),
    UNAVAILABLE("Unavailable")
}

data class PermissionItem(
    val id: String,
    val title: String,
    val description: String,
    val state: PermissionState,
    val category: String,
    val actionHint: String
)

data class UiNodeInfo(
    val index: Int,
    val className: String,
    val text: String,
    val contentDesc: String,
    val viewId: String,
    val bounds: String,
    val centerX: Int,
    val centerY: Int,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean
)

data class ScreenSnapshot(
    val packageName: String = "",
    val activityName: String = "",
    val nodes: List<UiNodeInfo> = emptyList(),
    val visibleTextSummary: String = "",
    val lastEventType: String = "Idle",
    val timestamp: Long = 0L
)

data class LiveScreenFrame(
    val bitmap: Bitmap,
    val width: Int,
    val height: Int,
    val changePercent: Float,
    val frameNumber: Int,
    val timestamp: Long,
    val modeLabel: String = "Sampled Live Frames + UI Hierarchy"
)

data class McpToolInfo(
    val serverId: String,
    val serverName: String,
    val name: String,
    val description: String,
    val inputSchemaJson: String = "{}",
    val isSensitive: Boolean = false
)

data class ToolCallSpec(
    val toolName: String,
    val arguments: Map<String, String> = emptyMap(),
    val reason: String = "",
    val sensitive: Boolean = false
)

data class ToolExecutionResult(
    val toolName: String,
    val success: Boolean,
    val output: String,
    val verificationNote: String = ""
)

data class PlannedTaskStep(
    val title: String,
    val toolName: String,
    val arguments: Map<String, String>,
    val expectedOutcome: String,
    val sensitive: Boolean = false
)

data class AutonomousPlan(
    val goal: String,
    val summary: String,
    val steps: List<PlannedTaskStep>,
    val directReply: String
)

data class PendingConfirmation(
    val id: String,
    val title: String,
    val toolName: String,
    val argumentsSummary: String,
    val riskReason: String,
    val onConfirm: () -> Unit,
    val onDeny: () -> Unit
)

data class BackendDiagnostics(
    val accessibilityEnabled: Boolean = false,
    val accessibilityNodeCount: Int = 0,
    val foregroundPackage: String = "",
    val overlayGranted: Boolean = false,
    val isDefaultAssistant: Boolean = false,
    val shizukuInstalled: Boolean = false,
    val shizukuStatus: String = "Not installed",
    val rootAvailable: Boolean = false,
    val rootStatus: String = "Not detected",
    val adbHost: String = "127.0.0.1",
    val adbPort: Int = 5555,
    val adbReachable: Boolean = false,
    val adbStatus: String = "Disconnected",
    val taskerInstalled: Boolean = false,
    val macroDroidInstalled: Boolean = false,
    val automateInstalled: Boolean = false
)

data class SourceMappingItem(
    val module: String,
    val sourceOrigin: String,
    val destination: String,
    val licenseNote: String
)

val AETHER_SOURCE_MAP = listOf(
    SourceMappingItem(
        "AI Providers (Antigravity, Claude, Codex, OpenCode, DeepSeek)",
        "AntiGem (github.com/antigem/antigem)",
        "core/ai/AiProviderEngine.kt",
        "GPLv3 architecture adapted with native HTTPS + bridge clients"
    ),
    SourceMappingItem(
        "Jarvis Conversation, Voice & Task Engine",
        "AntiGem Jarvis + Panda (Ayush0Chaudhary/blurr)",
        "core/jarvis/JarvisOrchestrator.kt & core/voice/VoiceEngine.kt",
        "GPLv3 / Open-source concepts adapted natively for Android"
    ),
    SourceMappingItem(
        "MCP Server Manager & mcp_config.json",
        "AntiGem MCP Infrastructure",
        "core/mcp/McpClientManager.kt",
        "Model Context Protocol JSON-RPC 2.0 HTTP/Bridge client"
    ),
    SourceMappingItem(
        "Accessibility UI Agent & Gesture Execution",
        "zerotap (github.com/zerotap-app) & Panda",
        "core/control/AetherAccessibilityService.kt",
        "Zero-trust user-authorized Android AccessibilityService"
    ),
    SourceMappingItem(
        "ADB, Shizuku & Root Execution Backends",
        "AntiGem Device Control Layer",
        "core/control/ExecutionBackends.kt",
        "Optional user-authorized privileged diagnostics & shell"
    ),
    SourceMappingItem(
        "Live Screen Intelligence & Multimodal AI",
        "Native Android MediaProjection + Firebase AI Logic",
        "core/control/ScreenShareService.kt",
        "Adaptive frame sampling + Accessibility tree fusion"
    ),
    SourceMappingItem(
        "Floating Orb, Quick Tile & RoleManager Assist",
        "zerotap + Android System APIs",
        "core/control/FloatingOrbService.kt & AetherQuickTileService.kt",
        "Compliant foreground services & RoleManager integration"
    )
)
