package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val providerId: String,
    val modelName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val messageCount: Int = 0
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val role: String, // "user", "assistant", "tool", "system"
    val content: String,
    val providerUsed: String = "",
    val modelUsed: String = "",
    val toolName: String? = null,
    val toolSuccess: Boolean? = null,
    val hasScreenContext: Boolean = false,
    val hasImageAttachment: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "memory_entries")
data class MemoryEntryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val category: String, // "Preference", "Instruction", "Context", "Fact"
    val title: String,
    val content: String,
    val enabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "task_runs")
data class TaskRunEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val goal: String,
    val status: String, // "PLANNING", "RUNNING", "PAUSED", "WAITING_CONFIRM", "COMPLETED", "FAILED", "CANCELLED"
    val providerId: String,
    val summary: String = "",
    val currentStepIndex: Int = 0,
    val totalSteps: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "task_steps")
data class TaskStepEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val taskRunId: String,
    val orderIndex: Int,
    val title: String,
    val toolName: String,
    val argumentsJson: String,
    val expectedOutcome: String,
    val status: String, // "PENDING", "RUNNING", "VERIFIED", "FAILED", "SKIPPED", "AWAITING_CONFIRM"
    val output: String = "",
    val verificationNote: String = "",
    val isSensitive: Boolean = false,
    val retryCount: Int = 0
)

@Entity(tableName = "provider_configs")
data class ProviderConfigEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val baseUrl: String,
    val modelName: String,
    val apiKey: String = "",
    val useBridgeMode: Boolean = false,
    val bridgeToken: String = "",
    val workspacePath: String = "/storage/emulated/0",
    val thinkingMode: String = "LOW",
    val customHeadersJson: String = "{}",
    val isEnabled: Boolean = true,
    val lastStatus: String = "Ready",
    val lastLatencyMs: Long = 0L,
    val lastCheckedAt: Long = 0L
)

@Entity(tableName = "mcp_servers")
data class McpServerEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val endpointUrl: String,
    val transport: String, // "BUILTIN", "HTTP_JSONRPC", "SSE_BRIDGE"
    val description: String = "",
    val authToken: String = "",
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val status: String = "Disconnected",
    val toolCount: Int = 0,
    val discoveredToolsJson: String = "[]",
    val lastError: String = "",
    val lastLatencyMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val level: String, // INFO, WARN, ERROR, TOOL, SECURITY
    val source: String,
    val message: String,
    val detail: String = "",
    val timestamp: Long = System.currentTimeMillis()
)
