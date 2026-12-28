package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AetherDao {
    // Conversations
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    suspend fun getMessagesOnce(conversationId: String): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesForConversation(conversationId: String)

    // Memory
    @Query("SELECT * FROM memory_entries ORDER BY updatedAt DESC")
    fun observeMemories(): Flow<List<MemoryEntryEntity>>

    @Query("SELECT * FROM memory_entries WHERE enabled = 1 ORDER BY updatedAt DESC")
    suspend fun getEnabledMemories(): List<MemoryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(memory: MemoryEntryEntity)

    @Query("DELETE FROM memory_entries WHERE id = :id")
    suspend fun deleteMemory(id: String)

    // Tasks
    @Query("SELECT * FROM task_runs ORDER BY updatedAt DESC LIMIT 50")
    fun observeTaskRuns(): Flow<List<TaskRunEntity>>

    @Query("SELECT * FROM task_steps WHERE taskRunId = :taskRunId ORDER BY orderIndex ASC")
    fun observeTaskSteps(taskRunId: String): Flow<List<TaskStepEntity>>

    @Query("SELECT * FROM task_steps WHERE taskRunId = :taskRunId ORDER BY orderIndex ASC")
    suspend fun getTaskStepsOnce(taskRunId: String): List<TaskStepEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTaskRun(taskRun: TaskRunEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTaskStep(taskStep: TaskStepEntity)

    @Query("DELETE FROM task_runs WHERE id = :id")
    suspend fun deleteTaskRun(id: String)

    @Query("DELETE FROM task_steps WHERE taskRunId = :taskRunId")
    suspend fun deleteStepsForTask(taskRunId: String)

    // Providers
    @Query("SELECT * FROM provider_configs ORDER BY CASE id WHEN 'gemini_cloud' THEN 0 WHEN 'antigravity' THEN 1 WHEN 'claude_code' THEN 2 WHEN 'codex' THEN 3 WHEN 'opencode' THEN 4 ELSE 5 END")
    fun observeProviders(): Flow<List<ProviderConfigEntity>>

    @Query("SELECT * FROM provider_configs WHERE id = :id LIMIT 1")
    suspend fun getProviderById(id: String): ProviderConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProvider(provider: ProviderConfigEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProvidersIgnore(providers: List<ProviderConfigEntity>)

    // MCP Servers
    @Query("SELECT * FROM mcp_servers ORDER BY isBuiltIn DESC, name ASC")
    fun observeMcpServers(): Flow<List<McpServerEntity>>

    @Query("SELECT * FROM mcp_servers WHERE isEnabled = 1")
    suspend fun getEnabledMcpServers(): List<McpServerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMcpServer(server: McpServerEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMcpServersIgnore(servers: List<McpServerEntity>)

    @Query("DELETE FROM mcp_servers WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteMcpServer(id: String)

    // Activity Logs
    @Query("SELECT * FROM activity_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeLogs(): Flow<List<ActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ActivityLogEntity)

    @Query("DELETE FROM activity_logs")
    suspend fun clearLogs()

    @Update
    suspend fun updateConversation(conversation: ConversationEntity)
}
