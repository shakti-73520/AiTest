package com.example.core.jarvis

import android.graphics.Bitmap
import com.example.core.ai.AiProviderEngine
import com.example.core.mcp.McpClientManager
import com.example.data.local.AetherRepository
import com.example.data.local.AetherSettings
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ProviderConfigEntity
import com.example.data.local.TaskRunEntity
import com.example.data.local.TaskStepEntity
import com.example.data.model.LogLevel
import com.example.data.model.PendingConfirmation
import com.example.data.model.PlannedTaskStep
import com.example.data.model.RiskPolicy
import com.example.data.model.ToolExecutionResult
import com.example.service.AetherAccessibilityService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.UUID

/**
 * Complete Jarvis Autonomous Execution Engine:
 * - Combines conversation memory + Accessibility UI tree + Live Screen frames + MCP tools
 * - Multi-step planning via structured JSON
 * - Post-action verification via Accessibility UI snapshot diffing
 * - Risk-policy confirmation gate for sensitive actions
 * - Full TaskRun & TaskStep persistence in Room
 */
class JarvisOrchestrator(
    private val repository: AetherRepository,
    private val aiEngine: AiProviderEngine,
    private val mcpManager: McpClientManager
) {
    @Volatile
    private var cancelRequested = false

    fun requestCancel() {
        cancelRequested = true
    }

    suspend fun handleUserTurn(
        conversationId: String,
        userText: String,
        provider: ProviderConfigEntity,
        settings: AetherSettings,
        screenBitmap: Bitmap?,
        historyPairs: List<Pair<String, String>>,
        onStreamText: (String) -> Unit,
        onStatusChanged: (String) -> Unit,
        onConfirmationNeeded: (PendingConfirmation?) -> Unit,
        onAssistantMessageFinalized: (String) -> Unit
    ): Result<String> {
        cancelRequested = false
        val enabledServers = repository.getEnabledMcpServers()
        val tools = mcpManager.getAllDiscoveredTools(enabledServers)
        val memories = repository.getEnabledMemories()
        val memoryContext = memories.take(15).joinToString("\n") { "- [${it.category}] ${it.title}: ${it.content}" }

        val screenSnapshot = if (settings.includeUiHierarchy) AetherAccessibilityService.latestSnapshot.value else null
        val screenContext = buildString {
            if (screenSnapshot != null && screenSnapshot.packageName.isNotBlank()) {
                appendLine("Foreground app: ${screenSnapshot.packageName}")
                appendLine("Accessible UI nodes: ${screenSnapshot.nodes.size}")
                if (screenSnapshot.visibleTextSummary.isNotBlank()) {
                    appendLine("Visible text: ${screenSnapshot.visibleTextSummary.take(1200)}")
                }
            }
            if (screenBitmap != null) {
                appendLine("Live screen frame attached (${screenBitmap.width}x${screenBitmap.height}, sampled mode).")
            }
        }

        val toolCatalog = tools.joinToString("\n") { "- ${it.name}: ${it.description}" }

        // Step 1: Detect if action planning is warranted and plan cleanly
        val actionKeywords = listOf("open", "launch", "tap", "click", "scroll", "swipe", "type", "check", "battery", "wifi", "network", "settings", "clipboard", "copy", "browser", "search", "find", "screen", "call", "dial", "calendar", "shell", "tasker", "home", "back", "apps", "list", "navigate", "go to", "what's on", "read my")
        val looksActionable = actionKeywords.any { userText.contains(it, ignoreCase = true) }

        if (looksActionable && provider.id == "gemini_cloud") {
            onStatusChanged("Planning steps…")
            val planResult = aiEngine.planAutonomousTask(
                provider = provider,
                userGoal = userText,
                toolCatalogText = toolCatalog,
                screenContext = screenContext,
                memoryContext = memoryContext,
                screenBitmap = if (settings.allowScreenSendToCloud) screenBitmap else null
            )
            val plan = planResult.getOrNull()
            if (plan != null && plan.steps.isNotEmpty()) {
                if (plan.directReply.isNotBlank()) onStreamText(plan.directReply)
                val execSummary = executeAutonomousPlan(
                    conversationId = conversationId,
                    goal = userText,
                    summary = plan.summary,
                    steps = plan.steps,
                    provider = provider,
                    settings = settings,
                    onStatusChanged = onStatusChanged,
                    onConfirmationNeeded = onConfirmationNeeded
                )
                val combined = buildString {
                    if (plan.directReply.isNotBlank()) appendLine(plan.directReply)
                    appendLine()
                    append(execSummary)
                }.trim()
                onAssistantMessageFinalized(combined)
                return Result.success(combined)
            } else if (plan != null && plan.directReply.isNotBlank()) {
                onStreamText(plan.directReply)
                onAssistantMessageFinalized(plan.directReply)
                return Result.success(plan.directReply)
            }
        }

        // Step 2: Direct conversational / multimodal streaming response
        onStatusChanged("Thinking…")
        val systemPrompt = buildString {
            appendLine(settings.systemPrompt)
            if (memoryContext.isNotBlank()) {
                appendLine("\nPersistent user memory:")
                appendLine(memoryContext)
            }
            if (screenContext.isNotBlank()) {
                appendLine("\nCurrent device / screen context:")
                appendLine(screenContext)
            }
        }

        val replyResult = aiEngine.streamReply(
            provider = provider,
            systemPrompt = systemPrompt,
            userPrompt = userText,
            historyPairs = historyPairs,
            attachedBitmap = if (settings.allowScreenSendToCloud) screenBitmap else null,
            onDelta = onStreamText
        )
        replyResult.onSuccess { onAssistantMessageFinalized(it) }
        return replyResult
    }

    private suspend fun executeAutonomousPlan(
        conversationId: String,
        goal: String,
        summary: String,
        steps: List<PlannedTaskStep>,
        provider: ProviderConfigEntity,
        settings: AetherSettings,
        onStatusChanged: (String) -> Unit,
        onConfirmationNeeded: (PendingConfirmation?) -> Unit
    ): String {
        val runId = UUID.randomUUID().toString()
        val enabledServers = repository.getEnabledMcpServers()
        val stepEntities = steps.mapIndexed { idx, s ->
            TaskStepEntity(
                taskRunId = runId,
                orderIndex = idx,
                title = s.title,
                toolName = s.toolName,
                argumentsJson = JSONObject(s.arguments).toString(),
                expectedOutcome = s.expectedOutcome,
                status = "PENDING",
                isSensitive = s.sensitive || mcpManager.isToolSensitive(s.toolName)
            )
        }
        var run = TaskRunEntity(
            id = runId,
            goal = goal,
            status = "RUNNING",
            providerId = provider.id,
            summary = summary,
            currentStepIndex = 0,
            totalSteps = stepEntities.size
        )
        repository.upsertTaskRun(run)
        stepEntities.forEach { repository.upsertTaskStep(it) }
        repository.log(LogLevel.INFO, "Jarvis", "Started autonomous task (${stepEntities.size} steps)", goal)

        val reportLines = mutableListOf<String>()
        var allOk = true

        for (i in stepEntities.indices) {
            if (cancelRequested) {
                run = run.copy(status = "CANCELLED", updatedAt = System.currentTimeMillis())
                repository.upsertTaskRun(run)
                reportLines.add("⏹ Task cancelled by user at step ${i + 1}.")
                allOk = false
                break
            }

            var entity = stepEntities[i]
            val argsMap = steps[i].arguments
            val needsConfirm = when (settings.riskPolicy) {
                RiskPolicy.ALWAYS_ASK -> true
                RiskPolicy.ASK_SENSITIVE -> entity.isSensitive
                RiskPolicy.TRUSTED_LOW_RISK -> entity.toolName in setOf("root_shell_exec", "shell_exec", "dial_intent")
            }

            if (needsConfirm) {
                entity = entity.copy(status = "AWAITING_CONFIRM")
                repository.upsertTaskStep(entity)
                run = run.copy(status = "WAITING_CONFIRM", currentStepIndex = i, updatedAt = System.currentTimeMillis())
                repository.upsertTaskRun(run)
                onStatusChanged("Awaiting approval: ${entity.title}")

                val decision = CompletableDeferred<Boolean>()
                onConfirmationNeeded(
                    PendingConfirmation(
                        id = entity.id,
                        title = entity.title,
                        toolName = entity.toolName,
                        argumentsSummary = argsMap.entries.joinToString(", ") { "${it.key}=${it.value}" }.ifEmpty { "No arguments" },
                        riskReason = if (entity.isSensitive) "High-impact device or shell operation." else "Risk policy requires approval before acting.",
                        onConfirm = { decision.complete(true) },
                        onDeny = { decision.complete(false) }
                    )
                )
                val approved = decision.await()
                onConfirmationNeeded(null)
                if (!approved) {
                    entity = entity.copy(status = "SKIPPED", output = "Denied by user.")
                    repository.upsertTaskStep(entity)
                    repository.log(LogLevel.SECURITY, "Jarvis", "User denied step: ${entity.title}", entity.toolName)
                    reportLines.add("• ⊘ ${entity.title}: skipped (denied by user)")
                    allOk = false
                    continue
                }
            }

            entity = entity.copy(status = "RUNNING")
            repository.upsertTaskStep(entity)
            run = run.copy(status = "RUNNING", currentStepIndex = i, updatedAt = System.currentTimeMillis())
            repository.upsertTaskRun(run)
            onStatusChanged("Step ${i + 1}/${stepEntities.size}: ${entity.title}")

            val preSnap = AetherAccessibilityService.latestSnapshot.value
            var result: ToolExecutionResult? = null
            var attempts = 0
            while (attempts <= settings.maxTaskRetries && (result == null || !result.success)) {
                attempts += 1
                result = mcpManager.executeTool(entity.toolName, argsMap, enabledServers, settings.rootEnabled)
                if (!result.success && attempts <= settings.maxTaskRetries) {
                    delay(450L)
                }
            }
            val finalRes = result ?: ToolExecutionResult(entity.toolName, false, "Execution aborted.")

            // Post-action verification check
            val verifyNote = if (settings.autoVerifyActions && entity.toolName.startsWith("ui_") && finalRes.success) {
                delay(380L)
                val postSnap = AetherAccessibilityService.current()?.captureSnapshot("VerifyStep") ?: preSnap
                if (postSnap.packageName != preSnap.packageName || postSnap.nodes.size != preSnap.nodes.size) {
                    "Verified: screen updated (${postSnap.packageName}, ${postSnap.nodes.size} nodes)."
                } else {
                    "Action dispatched; UI structure unchanged."
                }
            } else finalRes.verificationNote

            entity = entity.copy(
                status = if (finalRes.success) "VERIFIED" else "FAILED",
                output = finalRes.output,
                verificationNote = verifyNote,
                retryCount = (attempts - 1).coerceAtLeast(0)
            )
            repository.upsertTaskStep(entity)
            repository.addMessage(
                ChatMessageEntity(
                    conversationId = conversationId,
                    role = "tool",
                    content = "${entity.title}: ${finalRes.output.take(400)}",
                    toolName = entity.toolName,
                    toolSuccess = finalRes.success
                )
            )
            repository.log(
                if (finalRes.success) LogLevel.TOOL else LogLevel.ERROR,
                entity.toolName,
                entity.title,
                "${finalRes.output.take(300)} $verifyNote".trim()
            )
            if (finalRes.success) {
                reportLines.add("• ✓ ${entity.title}: ${finalRes.output.take(240)}" + if (verifyNote.isNotBlank()) " ($verifyNote)" else "")
            } else {
                allOk = false
                reportLines.add("• ✕ ${entity.title}: ${finalRes.output.take(240)}")
            }
        }

        val finalStatus = when {
            cancelRequested -> "CANCELLED"
            allOk -> "COMPLETED"
            else -> "FAILED"
        }
        repository.upsertTaskRun(run.copy(status = finalStatus, currentStepIndex = stepEntities.size, updatedAt = System.currentTimeMillis()))
        return reportLines.joinToString("\n")
    }
}
