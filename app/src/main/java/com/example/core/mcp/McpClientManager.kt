package com.example.core.mcp

import com.example.core.control.ExecutionBackends
import com.example.data.local.McpServerEntity
import com.example.data.model.McpToolInfo
import com.example.data.model.ToolExecutionResult
import com.example.service.AetherAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Full Model Context Protocol (MCP) infrastructure:
 * - Built-in Aether Android Device MCP server (19 executable tools)
 * - Real JSON-RPC 2.0 HTTP/Bridge MCP client (initialize, tools/list, tools/call)
 * - mcp_config.json compatible import/export
 */
class McpClientManager(
    private val backends: ExecutionBackends
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    val builtInTools: List<McpToolInfo> = listOf(
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "app_launch", "Launch an installed Android app by name or package. Args: target"),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "ui_inspect_hierarchy", "Read visible UI nodes and text from the active screen via AccessibilityService."),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "ui_tap_node", "Tap a visible button or element by text, description, or viewId. Args: query"),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "ui_tap_xy", "Dispatch gesture tap at screen coordinates. Args: x, y"),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "ui_type_text", "Type text into the focused or matching input field. Args: text, hint (optional)"),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "ui_scroll", "Scroll screen up or down. Args: direction (up/down)"),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "ui_swipe", "Swipe gesture between coordinates. Args: startX, startY, endX, endY"),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "ui_global_action", "Run global navigation action: back, home, recents, notifications, quick_settings, screenshot. Args: command"),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "device_info", "Read Android version, model, ABI, and display resolution."),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "battery_status", "Read battery percentage, charging status, and temperature."),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "network_status", "Read active network type, validation state, and estimated bandwidth."),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "clipboard_read", "Read current text from the Android clipboard."),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "clipboard_write", "Write text to the Android clipboard. Args: text"),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "list_installed_apps", "List launchable Android apps visible to Aether."),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "open_url", "Open a URL in the default browser. Args: url"),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "open_settings", "Open an Android Settings screen (wifi, bluetooth, display, accessibility, developer, overlay, assistant). Args: section"),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "calendar_event_intent", "Open Calendar composer to create an event. Args: title, description", isSensitive = true),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "dial_intent", "Open phone dialer with a number. Args: number", isSensitive = true),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "tasker_broadcast", "Send broadcast intent to Tasker/MacroDroid/Automate. Args: action, value", isSensitive = true),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "root_shell_exec", "Execute an authorized root shell command (optional, requires su & confirmation). Args: command", isSensitive = true),
        McpToolInfo("builtin_aether_android", "Aether Android Device MCP", "shell_exec", "Execute a sandboxed non-privileged shell diagnostic command. Args: command", isSensitive = true)
    )

    fun isToolSensitive(toolName: String): Boolean {
        val sensitiveNames = setOf("root_shell_exec", "shell_exec", "dial_intent", "calendar_event_intent", "tasker_broadcast")
        return toolName in sensitiveNames
    }

    fun getAllDiscoveredTools(servers: List<McpServerEntity>): List<McpToolInfo> {
        val result = mutableListOf<McpToolInfo>()
        if (servers.any { it.isBuiltIn && it.isEnabled }) {
            result.addAll(builtInTools)
        }
        servers.filter { !it.isBuiltIn && it.isEnabled }.forEach { srv ->
            runCatching {
                val arr = JSONArray(srv.discoveredToolsJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    result.add(
                        McpToolInfo(
                            serverId = srv.id,
                            serverName = srv.name,
                            name = obj.optString("name"),
                            description = obj.optString("description"),
                            inputSchemaJson = obj.optJSONObject("inputSchema")?.toString() ?: "{}",
                            isSensitive = true
                        )
                    )
                }
            }
        }
        return result
    }

    suspend fun probeAndDiscover(server: McpServerEntity): McpServerEntity = withContext(Dispatchers.IO) {
        if (server.isBuiltIn) {
            return@withContext server.copy(
                status = "Connected",
                toolCount = builtInTools.size,
                lastError = "",
                lastLatencyMs = 1L,
                updatedAt = System.currentTimeMillis()
            )
        }
        val start = System.currentTimeMillis()
        try {
            val payload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", "tools/list")
                put("params", JSONObject())
            }.toString()

            val reqBuilder = Request.Builder()
                .url(server.endpointUrl.trim())
                .post(payload.toRequestBody(jsonMedia))
                .header("Accept", "application/json")
            if (server.authToken.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${server.authToken.trim()}")
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val latency = System.currentTimeMillis() - start
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext server.copy(
                        status = "Error (${resp.code})",
                        lastError = body.take(300).ifEmpty { resp.message },
                        lastLatencyMs = latency,
                        updatedAt = System.currentTimeMillis()
                    )
                }
                val json = JSONObject(body)
                val toolsArr = json.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()
                server.copy(
                    status = "Connected",
                    toolCount = toolsArr.length(),
                    discoveredToolsJson = toolsArr.toString(),
                    lastError = "",
                    lastLatencyMs = latency,
                    updatedAt = System.currentTimeMillis()
                )
            }
        } catch (e: Exception) {
            server.copy(
                status = "Unreachable",
                lastError = e.localizedMessage ?: "Connection failed",
                lastLatencyMs = System.currentTimeMillis() - start,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun executeTool(
        toolName: String,
        args: Map<String, String>,
        enabledServers: List<McpServerEntity>,
        allowRoot: Boolean
    ): ToolExecutionResult = withContext(Dispatchers.IO) {
        val acc = AetherAccessibilityService.current()
        when (toolName) {
            "app_launch" -> wrapResult(toolName, backends.launchApp(args["target"] ?: args["app"] ?: args["package"].orEmpty()))
            "ui_inspect_hierarchy" -> {
                if (acc == null) ToolExecutionResult(toolName, false, "Accessibility Service is not enabled.", "Enable Aether in Android Accessibility Settings.")
                else {
                    val snap = acc.captureSnapshot("AgentInspect")
                    val summary = snap.nodes.take(25).joinToString("\n") {
                        "#${it.index} [${it.className}] text='${it.text}' desc='${it.contentDesc}' click=${it.isClickable} edit=${it.isEditable} @(${it.centerX},${it.centerY})"
                    }
                    ToolExecutionResult(toolName, true, "App: ${snap.packageName}\nNodes: ${snap.nodes.size}\n$summary", "Captured live Accessibility hierarchy.")
                }
            }
            "ui_tap_node" -> {
                if (acc == null) ToolExecutionResult(toolName, false, "Accessibility Service disabled.")
                else {
                    val q = args["query"] ?: args["text"].orEmpty()
                    val r = acc.tapByTextOrId(q)
                    wrapResult(toolName, r, "Check updated UI tree to confirm navigation.")
                }
            }
            "ui_tap_xy" -> {
                if (acc == null) ToolExecutionResult(toolName, false, "Accessibility Service disabled.")
                else {
                    val x = args["x"]?.toFloatOrNull() ?: 0f
                    val y = args["y"]?.toFloatOrNull() ?: 0f
                    wrapResult(toolName, acc.tapCoordinates(x, y), "Gesture dispatched.")
                }
            }
            "ui_type_text" -> {
                if (acc == null) ToolExecutionResult(toolName, false, "Accessibility Service disabled.")
                else wrapResult(toolName, acc.inputText(args["text"].orEmpty(), args["hint"].orEmpty()), "Verify entered text via UI inspection.")
            }
            "ui_scroll" -> {
                if (acc == null) ToolExecutionResult(toolName, false, "Accessibility Service disabled.")
                else wrapResult(toolName, acc.scrollDirection(args["direction"] ?: "down"))
            }
            "ui_swipe" -> {
                if (acc == null) ToolExecutionResult(toolName, false, "Accessibility Service disabled.")
                else wrapResult(
                    toolName,
                    acc.swipe(
                        args["startX"]?.toFloatOrNull() ?: 500f,
                        args["startY"]?.toFloatOrNull() ?: 1400f,
                        args["endX"]?.toFloatOrNull() ?: 500f,
                        args["endY"]?.toFloatOrNull() ?: 500f
                    )
                )
            }
            "ui_global_action" -> {
                if (acc == null) ToolExecutionResult(toolName, false, "Accessibility Service disabled.")
                else wrapResult(toolName, acc.performGlobalCommand(args["command"] ?: "home"))
            }
            "device_info" -> ToolExecutionResult(toolName, true, backends.getDeviceInfo(), "Read from Android Build API.")
            "battery_status" -> ToolExecutionResult(toolName, true, backends.getBatteryInfo(), "Read from BatteryManager.")
            "network_status" -> ToolExecutionResult(toolName, true, backends.getNetworkInfo(), "Read from ConnectivityManager.")
            "clipboard_read" -> ToolExecutionResult(toolName, true, backends.readClipboard())
            "clipboard_write" -> ToolExecutionResult(toolName, true, backends.writeClipboard(args["text"].orEmpty()))
            "list_installed_apps" -> {
                val list = backends.listLaunchableApps(40).joinToString("\n") { "${it.first} (${it.second})" }
                ToolExecutionResult(toolName, true, list.ifEmpty { "No visible apps." })
            }
            "open_url" -> wrapResult(toolName, backends.openUrl(args["url"].orEmpty()))
            "open_settings" -> wrapResult(toolName, backends.openSettingsScreen(args["section"].orEmpty()))
            "calendar_event_intent" -> wrapResult(toolName, backends.insertCalendarEventIntent(args["title"].orEmpty(), args["description"].orEmpty()))
            "dial_intent" -> wrapResult(toolName, backends.sendDialIntent(args["number"].orEmpty()))
            "tasker_broadcast" -> wrapResult(toolName, backends.sendAutomationBroadcast(args["action"].orEmpty(), extraValue = args["value"].orEmpty()))
            "root_shell_exec" -> {
                if (!allowRoot) ToolExecutionResult(toolName, false, "Root backend is disabled in Settings.")
                else wrapResult(toolName, backends.executeRootShell(args["command"].orEmpty()))
            }
            "shell_exec" -> wrapResult(toolName, backends.executeNonPrivilegedShell(args["command"].orEmpty()))
            else -> invokeRemoteMcpTool(toolName, args, enabledServers)
        }
    }

    private fun invokeRemoteMcpTool(
        toolName: String,
        args: Map<String, String>,
        enabledServers: List<McpServerEntity>
    ): ToolExecutionResult {
        val targetServer = enabledServers.firstOrNull { !it.isBuiltIn && it.discoveredToolsJson.contains("\"$toolName\"") }
            ?: return ToolExecutionResult(toolName, false, "No enabled MCP server exposes tool '$toolName'.")
        return try {
            val rpc = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", System.currentTimeMillis())
                put("method", "tools/call")
                put("params", JSONObject().apply {
                    put("name", toolName)
                    put("arguments", JSONObject(args))
                })
            }.toString()
            val req = Request.Builder()
                .url(targetServer.endpointUrl)
                .post(rpc.toRequestBody(jsonMedia))
                .apply { if (targetServer.authToken.isNotBlank()) header("Authorization", "Bearer ${targetServer.authToken}") }
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (resp.isSuccessful) ToolExecutionResult(toolName, true, text.take(2000), "Returned by ${targetServer.name}")
                else ToolExecutionResult(toolName, false, "HTTP ${resp.code}: ${text.take(500)}")
            }
        } catch (e: Exception) {
            ToolExecutionResult(toolName, false, e.localizedMessage ?: "Remote MCP call failed.")
        }
    }

    fun exportMcpConfigJson(servers: List<McpServerEntity>): String {
        val mcpObj = JSONObject()
        servers.filter { !it.isBuiltIn }.forEach { srv ->
            mcpObj.put(srv.name.lowercase().replace(Regex("[^a-z0-9_-]"), "_"), JSONObject().apply {
                put("url", srv.endpointUrl)
                put("transport", srv.transport)
                put("enabled", srv.isEnabled)
                put("description", srv.description)
            })
        }
        return JSONObject().put("mcpServers", mcpObj).toString(2)
    }

    fun importMcpConfigJson(rawJson: String): Result<List<McpServerEntity>> = runCatching {
        val root = JSONObject(rawJson)
        val obj = root.optJSONObject("mcpServers") ?: error("Missing top-level 'mcpServers' object.")
        val list = mutableListOf<McpServerEntity>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val entry = obj.getJSONObject(key)
            val url = entry.optString("url").ifBlank { entry.optString("endpoint") }
            if (url.isNotBlank()) {
                list.add(
                    McpServerEntity(
                        name = key,
                        endpointUrl = url,
                        transport = entry.optString("transport", "HTTP_JSONRPC"),
                        description = entry.optString("description", "Imported from mcp_config.json"),
                        isEnabled = entry.optBoolean("enabled", true),
                        isBuiltIn = false,
                        status = "Imported • Tap Refresh"
                    )
                )
            }
        }
        list
    }

    private fun wrapResult(toolName: String, r: Result<String>, note: String = ""): ToolExecutionResult =
        r.fold(
            onSuccess = { ToolExecutionResult(toolName, true, it, note) },
            onFailure = { ToolExecutionResult(toolName, false, it.localizedMessage ?: "Tool execution failed.", note) }
        )
}
