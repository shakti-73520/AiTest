package com.example.data.local

import com.example.data.model.LogLevel
import com.example.data.model.ProviderType
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

class AetherRepository(
    private val dao: AetherDao,
    val preferences: AetherPreferences
) {
    val conversations: Flow<List<ConversationEntity>> = dao.observeConversations()
    val memories: Flow<List<MemoryEntryEntity>> = dao.observeMemories()
    val taskRuns: Flow<List<TaskRunEntity>> = dao.observeTaskRuns()
    val providers: Flow<List<ProviderConfigEntity>> = dao.observeProviders()
    val mcpServers: Flow<List<McpServerEntity>> = dao.observeMcpServers()
    val logs: Flow<List<ActivityLogEntity>> = dao.observeLogs()
    val settings: Flow<AetherSettings> = preferences.settingsFlow

    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>> =
        dao.observeMessages(conversationId)

    fun observeTaskSteps(taskRunId: String): Flow<List<TaskStepEntity>> =
        dao.observeTaskSteps(taskRunId)

    suspend fun seedDefaults() {
        val defaultProviders = ProviderType.entries.map { type ->
            ProviderConfigEntity(
                id = type.id,
                displayName = type.displayName,
                baseUrl = type.defaultBaseUrl,
                modelName = type.defaultModel,
                useBridgeMode = type == ProviderType.ANTIGRAVITY,
                thinkingMode = if (type == ProviderType.GEMINI_CLOUD) "LOW" else "STANDARD",
                lastStatus = if (type == ProviderType.GEMINI_CLOUD) "Ready (Zero-Key)" else "Configure endpoint / key"
            )
        }
        dao.insertProvidersIgnore(defaultProviders)

        val builtinServer = McpServerEntity(
            id = "builtin_aether_android",
            name = "Aether Android Device MCP",
            endpointUrl = "aether://android-tools",
            transport = "BUILTIN",
            description = "Native Android device control tools: Accessibility UI tree, taps/swipes/text, app launcher, battery, network, clipboard, ADB, Shizuku, Tasker broadcasts & intents.",
            isEnabled = true,
            isBuiltIn = true,
            status = "Connected",
            toolCount = 19
        )
        dao.insertMcpServersIgnore(listOf(builtinServer))
    }

    suspend fun upsertConversation(c: ConversationEntity) = dao.upsertConversation(c)
    suspend fun deleteConversation(id: String) {
        dao.deleteMessagesForConversation(id)
        dao.deleteConversation(id)
    }

    suspend fun addMessage(m: ChatMessageEntity) = dao.upsertMessage(m)
    suspend fun getMessagesOnce(conversationId: String): List<ChatMessageEntity> =
        dao.getMessagesOnce(conversationId)

    suspend fun upsertMemory(m: MemoryEntryEntity) = dao.upsertMemory(m)
    suspend fun deleteMemory(id: String) = dao.deleteMemory(id)
    suspend fun getEnabledMemories(): List<MemoryEntryEntity> = dao.getEnabledMemories()

    suspend fun upsertTaskRun(t: TaskRunEntity) = dao.upsertTaskRun(t)
    suspend fun upsertTaskStep(s: TaskStepEntity) = dao.upsertTaskStep(s)
    suspend fun getTaskStepsOnce(taskRunId: String): List<TaskStepEntity> =
        dao.getTaskStepsOnce(taskRunId)

    suspend fun deleteTaskRun(id: String) {
        dao.deleteStepsForTask(id)
        dao.deleteTaskRun(id)
    }

    suspend fun getProvider(id: String): ProviderConfigEntity? = dao.getProviderById(id)
    suspend fun upsertProvider(p: ProviderConfigEntity) = dao.upsertProvider(p)

    suspend fun getEnabledMcpServers(): List<McpServerEntity> = dao.getEnabledMcpServers()
    suspend fun upsertMcpServer(s: McpServerEntity) = dao.upsertMcpServer(s)
    suspend fun deleteMcpServer(id: String) = dao.deleteMcpServer(id)

    suspend fun log(level: LogLevel, source: String, message: String, detail: String = "") {
        // Mask secrets if accidentally passed into logs
        val safeDetail = detail.replace(Regex("(sk-[a-zA-Z0-9_-]{8,}|AIza[a-zA-Z0-9_-]{12,}|Bearer\\s+[a-zA-Z0-9._-]{8,})"), "[REDACTED]")
        dao.insertLog(
            ActivityLogEntity(
                level = level.name,
                source = source,
                message = message,
                detail = safeDetail.take(1500)
            )
        )
    }

    suspend fun clearLogs() = dao.clearLogs()

    suspend fun exportMemoriesJson(): String {
        val list = dao.getEnabledMemories()
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(JSONObject().apply {
                put("category", m.category)
                put("title", m.title)
                put("content", m.content)
                put("updatedAt", m.updatedAt)
            })
        }
        return JSONObject().put("aetherMemoryExport", arr).toString(2)
    }
}
