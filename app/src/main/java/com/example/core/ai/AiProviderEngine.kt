package com.example.core.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.local.ProviderConfigEntity
import com.example.data.model.AutonomousPlan
import com.example.data.model.PlannedTaskStep
import com.example.data.model.ProviderType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

private const val TAG = "AiProviderEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

/**
 * Multi-provider AI engine uniting:
 * - Native Firebase AI Logic (Gemini 4 Hydrogen + automatic 3.5 Flash-Lite failover, zero-key)
 * - Antigravity (agy CLI / Bridge HTTP endpoint)
 * - Claude Code (Anthropic Messages API or CLI bridge)
 * - Codex (OpenAI Chat Completions API or CLI bridge)
 * - OpenCode (OpenAI-compatible OpenRouter / Ollama / LM Studio / custom endpoint)
 * - DeepSeek Harness (DeepSeek API or dsh bridge)
 */
class AiProviderEngine {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private val planSchema = Schema.obj(
        properties = mapOf(
            "shouldPlan" to Schema.boolean(description = "True if the user asks to perform one or more Android device actions, check device telemetry, open apps, tap/type/scroll, or execute MCP tools."),
            "directReply" to Schema.string(description = "Natural conversational reply answering the user directly or introducing what Aether is about to do."),
            "summary" to Schema.string(description = "Short 1-sentence summary of the autonomous plan."),
            "steps" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Human-readable action step title"),
                        "toolName" to Schema.string(description = "Exact MCP tool name to run"),
                        "argsJson" to Schema.string(description = "JSON object string of arguments for the tool, e.g. {\"target\":\"Chrome\"}"),
                        "expectedOutcome" to Schema.string(description = "How to verify success after execution"),
                        "sensitive" to Schema.boolean(description = "True if high-impact (dial, calendar, shell, broadcast, delete, message)")
                    )
                ),
                description = "Ordered tool steps to accomplish the goal; empty if pure conversation."
            )
        )
    )

    private fun geminiModel(modelName: String, level: ThinkingLevel, systemPrompt: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemPrompt) },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun geminiPlannerModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithGeminiFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary Gemini model transient failure; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        provider: ProviderConfigEntity,
        systemPrompt: String,
        userPrompt: String,
        historyPairs: List<Pair<String, String>>,
        attachedBitmap: Bitmap? = null,
        onDelta: (String) -> Unit
    ): Result<String> {
        val type = ProviderType.fromId(provider.id)
        return try {
            val reply = when (type) {
                ProviderType.GEMINI_CLOUD -> streamGemini(provider, systemPrompt, userPrompt, historyPairs, attachedBitmap, onDelta)
                ProviderType.CLAUDE_CODE -> callAnthropic(provider, systemPrompt, userPrompt, historyPairs, attachedBitmap, onDelta)
                ProviderType.ANTIGRAVITY -> callBridgeEndpoint(provider, systemPrompt, userPrompt, onDelta)
                ProviderType.CODEX, ProviderType.OPENCODE, ProviderType.DEEPSEEK_HARNESS -> {
                    if (provider.useBridgeMode) callBridgeEndpoint(provider, systemPrompt, userPrompt, onDelta)
                    else callOpenAiCompatible(provider, systemPrompt, userPrompt, historyPairs, attachedBitmap, onDelta)
                }
            }
            Result.success(reply)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI call timed out", e)
            Result.failure(Exception("Response timed out. Please retry or switch models."))
        } catch (e: Exception) {
            Log.e(TAG, "Provider ${provider.id} failed", e)
            Result.failure(e)
        }
    }

    private suspend fun streamGemini(
        provider: ProviderConfigEntity,
        systemPrompt: String,
        userPrompt: String,
        historyPairs: List<Pair<String, String>>,
        attachedBitmap: Bitmap?,
        onDelta: (String) -> Unit
    ): String {
        val primaryName = provider.modelName.takeIf { it in listOf("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite") }
            ?: "gemini-4-hydrogen"
        val primaryLevel = if (primaryName == "gemini-3.5-flash-lite") ThinkingLevel.MINIMAL else ThinkingLevel.LOW
        val primary by lazy { geminiModel(primaryName, primaryLevel, systemPrompt) }
        val fallback by lazy { geminiModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemPrompt) }

        val historyContents = historyPairs.takeLast(12).map { (role, text) ->
            content(if (role == "user") "user" else "model") { text(text) }
        }

        val inputContent = content("user") {
            if (attachedBitmap != null) image(scaleBitmapIfNeeded(attachedBitmap))
            text(userPrompt)
        }

        return runWithGeminiFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            val flow = if (attachedBitmap == null && historyContents.isNotEmpty()) {
                model.startChat(history = historyContents).sendMessageStream(userPrompt)
            } else {
                model.generateContentStream(inputContent)
            }
            flow.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    onDelta(sb.toString())
                }
            }
            sb.toString().ifBlank { throw IllegalStateException("Model returned an empty response.") }
        }
    }

    suspend fun planAutonomousTask(
        provider: ProviderConfigEntity,
        userGoal: String,
        toolCatalogText: String,
        screenContext: String,
        memoryContext: String,
        screenBitmap: Bitmap? = null
    ): Result<AutonomousPlan> {
        val plannerPrompt = buildString {
            appendLine("You are Aether's autonomous Android planner.")
            appendLine("Analyze the user request and decide whether it requires calling Android/MCP tools or is purely conversational.")
            appendLine("USER REQUEST: $userGoal")
            if (memoryContext.isNotBlank()) appendLine("\nUSER MEMORY:\n$memoryContext")
            if (screenContext.isNotBlank()) appendLine("\nLIVE SCREEN / ACCESSIBILITY CONTEXT:\n$screenContext")
            appendLine("\nAVAILABLE TOOLS:\n$toolCatalogText")
            appendLine("\nRules: Only use exact tool names from AVAILABLE TOOLS. Never invent outcomes. Mark dial, calendar, broadcasts, and shell calls as sensitive=true.")
        }

        return try {
            val type = ProviderType.fromId(provider.id)
            if (type == ProviderType.GEMINI_CLOUD) {
                val primary by lazy { geminiPlannerModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
                val fallback by lazy { geminiPlannerModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }
                val payload = content("user") {
                    if (screenBitmap != null) image(scaleBitmapIfNeeded(screenBitmap))
                    text(plannerPrompt)
                }
                val jsonString = runWithGeminiFallback(primary, fallback) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(payload).collect { chunk ->
                        sb.append(chunk.text.orEmpty())
                    }
                    sb.toString()
                }
                Result.success(parsePlanJson(userGoal, jsonString))
            } else {
                // Non-Gemini providers: run single conversational turn (honest fallback without schema enforcement)
                val reply = streamReply(provider, "Respond helpfully and concisely.", userGoal, emptyList(), screenBitmap) {}
                reply.map { AutonomousPlan(userGoal, "", emptyList(), it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Task planning failed", e)
            Result.failure(e)
        }
    }

    private fun parsePlanJson(goal: String, rawJson: String): AutonomousPlan {
        val obj = JSONObject(rawJson)
        val shouldPlan = obj.optBoolean("shouldPlan", false)
        val directReply = obj.optString("directReply")
        val summary = obj.optString("summary")
        val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
        val steps = mutableListOf<PlannedTaskStep>()
        if (shouldPlan) {
            for (i in 0 until stepsArr.length()) {
                val s = stepsArr.getJSONObject(i)
                val argsMap = mutableMapOf<String, String>()
                val argsRaw = s.optString("argsJson", "{}")
                runCatching {
                    val argsObj = JSONObject(argsRaw)
                    val keys = argsObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        argsMap[k] = argsObj.optString(k)
                    }
                }
                steps.add(
                    PlannedTaskStep(
                        title = s.optString("title", "Step ${i + 1}"),
                        toolName = s.optString("toolName"),
                        arguments = argsMap,
                        expectedOutcome = s.optString("expectedOutcome", "Action succeeds"),
                        sensitive = s.optBoolean("sensitive", false)
                    )
                )
            }
        }
        return AutonomousPlan(goal, summary, steps.filter { it.toolName.isNotBlank() }, directReply)
    }

    private suspend fun callOpenAiCompatible(
        provider: ProviderConfigEntity,
        systemPrompt: String,
        userPrompt: String,
        historyPairs: List<Pair<String, String>>,
        bitmap: Bitmap?,
        onDelta: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val base = provider.baseUrl.trimEnd('/')
        val isLocal = base.contains("127.0.0.1") || base.contains("localhost") || base.contains("10.0.") || base.contains("192.168.")
        if (!isLocal && provider.apiKey.isBlank()) {
            throw IllegalStateException("API key required for ${provider.displayName}. Configure it in Settings > AI Providers.")
        }
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            historyPairs.takeLast(10).forEach { (r, t) ->
                put(JSONObject().put("role", if (r == "user") "user" else "assistant").put("content", t))
            }
            if (bitmap != null) {
                val b64 = bitmapToBase64(bitmap)
                val parts = JSONArray()
                    .put(JSONObject().put("type", "text").put("text", userPrompt))
                    .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64")))
                put(JSONObject().put("role", "user").put("content", parts))
            } else {
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
        }
        val payload = JSONObject().apply {
            put("model", provider.modelName)
            put("messages", messages)
        }.toString()
        val req = Request.Builder()
            .url("$base/chat/completions")
            .post(payload.toRequestBody(jsonMedia))
            .apply { if (provider.apiKey.isNotBlank()) header("Authorization", "Bearer ${provider.apiKey.trim()}") }
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}: ${raw.take(260)}")
            val text = JSONObject(raw).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
            onDelta(text)
            text
        }
    }

    private suspend fun callAnthropic(
        provider: ProviderConfigEntity,
        systemPrompt: String,
        userPrompt: String,
        historyPairs: List<Pair<String, String>>,
        bitmap: Bitmap?,
        onDelta: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        if (provider.useBridgeMode) return@withContext callBridgeEndpoint(provider, systemPrompt, userPrompt, onDelta)
        if (provider.apiKey.isBlank()) {
            throw IllegalStateException("Anthropic API key required (or enable CLI Bridge Mode) in Settings > AI Providers.")
        }
        val messages = JSONArray().apply {
            historyPairs.takeLast(8).forEach { (r, t) ->
                put(JSONObject().put("role", if (r == "user") "user" else "assistant").put("content", t))
            }
            if (bitmap != null) {
                val b64 = bitmapToBase64(bitmap)
                val parts = JSONArray()
                    .put(JSONObject().put("type", "image").put("source", JSONObject().put("type", "base64").put("media_type", "image/jpeg").put("data", b64)))
                    .put(JSONObject().put("type", "text").put("text", userPrompt))
                put(JSONObject().put("role", "user").put("content", parts))
            } else {
                put(JSONObject().put("role", "user").put("content", userPrompt))
            }
        }
        val payload = JSONObject().apply {
            put("model", provider.modelName)
            put("max_tokens", 1024)
            put("system", systemPrompt)
            put("messages", messages)
        }.toString()
        val req = Request.Builder()
            .url("${provider.baseUrl.trimEnd('/')}/messages")
            .post(payload.toRequestBody(jsonMedia))
            .header("x-api-key", provider.apiKey.trim())
            .header("anthropic-version", "2023-06-01")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}: ${raw.take(260)}")
            val text = JSONObject(raw).getJSONArray("content").getJSONObject(0).getString("text")
            onDelta(text)
            text
        }
    }

    private suspend fun callBridgeEndpoint(
        provider: ProviderConfigEntity,
        systemPrompt: String,
        userPrompt: String,
        onDelta: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val url = "${provider.baseUrl.trimEnd('/')}/v1/agent/message"
        val body = JSONObject().apply {
            put("provider", provider.id)
            put("model", provider.modelName)
            put("system", systemPrompt)
            put("message", userPrompt)
            put("workspace", provider.workspacePath)
        }.toString()
        val req = Request.Builder()
            .url(url)
            .post(body.toRequestBody(jsonMedia))
            .apply { if (provider.bridgeToken.isNotBlank()) header("Authorization", "Bearer ${provider.bridgeToken.trim()}") }
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Bridge HTTP ${resp.code}: ${raw.take(240)}. Ensure local ${provider.displayName} bridge is running at ${provider.baseUrl}.")
            val json = JSONObject(raw)
            val text = json.optString("reply").ifBlank { json.optString("text").ifBlank { raw } }
            onDelta(text)
            text
        }
    }

    suspend fun testProviderConnection(provider: ProviderConfigEntity): Pair<String, Long> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        val type = ProviderType.fromId(provider.id)
        try {
            if (type == ProviderType.GEMINI_CLOUD) {
                val model = geminiModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, "Reply with OK.")
                val res = withTimeout(12_000L) { model.generateContent("Ping") }
                val ms = System.currentTimeMillis() - start
                return@withContext ("Connected (${ms}ms) • ${res.text?.take(24).orEmpty()}" to ms)
            }
            val url = if (provider.useBridgeMode) "${provider.baseUrl.trimEnd('/')}/health"
            else "${provider.baseUrl.trimEnd('/')}/models"
            val req = Request.Builder()
                .url(url)
                .get()
                .apply {
                    val token = if (provider.useBridgeMode) provider.bridgeToken else provider.apiKey
                    if (token.isNotBlank()) header("Authorization", "Bearer $token")
                    if (type == ProviderType.CLAUDE_CODE && !provider.useBridgeMode) {
                        header("x-api-key", provider.apiKey)
                        header("anthropic-version", "2023-06-01")
                    }
                }
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val ms = System.currentTimeMillis() - start
                if (resp.isSuccessful) "Connected (${ms}ms)" to ms
                else "HTTP ${resp.code} (${resp.message})" to ms
            }
        } catch (e: Exception) {
            "Unreachable: ${e.localizedMessage?.take(80)}" to (System.currentTimeMillis() - start)
        }
    }

    suspend fun discoverOpenCodeModels(provider: ProviderConfigEntity): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${provider.baseUrl.trimEnd('/')}/models")
                .get()
                .apply { if (provider.apiKey.isNotBlank()) header("Authorization", "Bearer ${provider.apiKey.trim()}") }
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${resp.message}")
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: JSONArray()
                (0 until minOf(arr.length(), 40)).mapNotNull { arr.optJSONObject(it)?.optString("id") }.filter { it.isNotBlank() }
            }
        }
    }

    private fun scaleBitmapIfNeeded(bmp: Bitmap): Bitmap {
        val maxDim = 960
        if (bmp.width <= maxDim && bmp.height <= maxDim) return bmp
        val ratio = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height)
        return Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt().coerceAtLeast(1), (bmp.height * ratio).toInt().coerceAtLeast(1), true)
    }

    private fun bitmapToBase64(bmp: Bitmap): String {
        val scaled = scaleBitmapIfNeeded(bmp)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 76, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
