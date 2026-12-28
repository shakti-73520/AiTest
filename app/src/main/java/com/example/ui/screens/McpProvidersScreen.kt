package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.McpServerEntity
import com.example.data.local.ProviderConfigEntity
import com.example.data.model.McpToolInfo
import com.example.data.model.ProviderType
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.providerAccent
import com.example.ui.theme.AetherAmber
import com.example.ui.theme.AetherCyan
import com.example.ui.theme.AetherEmerald
import com.example.ui.theme.AetherRed

@Composable
fun McpProvidersScreen(
    providers: List<ProviderConfigEntity>,
    activeProviderId: String,
    mcpServers: List<McpServerEntity>,
    discoveredTools: List<McpToolInfo>,
    openCodeModels: List<String>,
    onSelectProvider: (String) -> Unit,
    onSaveProvider: (ProviderConfigEntity) -> Unit,
    onTestProvider: (ProviderConfigEntity) -> Unit,
    onFetchOpenCodeModels: (ProviderConfigEntity) -> Unit,
    onSaveMcpServer: (McpServerEntity) -> Unit,
    onTestMcpServer: (McpServerEntity) -> Unit,
    onToggleMcpServer: (McpServerEntity, Boolean) -> Unit,
    onDeleteMcpServer: (String) -> Unit,
    onImportMcpConfig: (String) -> Unit,
    onExportMcpConfig: ((String) -> Unit) -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var editingProvider by remember { mutableStateOf<ProviderConfigEntity?>(null) }
    var showAddMcp by remember { mutableStateOf(false) }
    var editingMcp by remember { mutableStateOf<McpServerEntity?>(null) }
    var showImportJson by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("AI & MCP", style = MaterialTheme.typography.headlineMedium)
                Text("Multi-provider agents & Model Context Protocol", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (activeTab == 1) {
                IconButton(onClick = { showAddMcp = true }, modifier = Modifier.testTag("add_mcp_server_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add MCP server")
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Providers", "MCP Servers", "Tools (${discoveredTools.size})").forEachIndexed { idx, label ->
                FilterChip(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    label = { Text(label) },
                    modifier = Modifier.testTag("mcp_tab_$idx")
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        when (activeTab) {
            0 -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        SectionHeader(
                            "Switch AI Engine",
                            "Every provider works independently without replacing Aether's execution engine."
                        )
                    }
                    items(providers, key = { it.id }) { p ->
                        val type = ProviderType.fromId(p.id)
                        val isActive = p.id == activeProviderId
                        val accent = providerAccent(p.id)
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = if (isActive) accent else MaterialTheme.colorScheme.outlineVariant,
                            onClick = { onSelectProvider(p.id) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(p.displayName, style = MaterialTheme.typography.titleMedium)
                                            if (isActive) Icon(Icons.Rounded.CheckCircle, contentDescription = "Active", tint = accent, modifier = Modifier.size(16.dp))
                                        }
                                        Text(type.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StatusPill(if (isActive) "Active" else type.sourceOrigin.substringBefore(" "), accent)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Model: ${p.modelName}", style = MaterialTheme.typography.labelSmall, color = AetherCyan)
                                        Text(
                                            "${p.lastStatus}${if (p.useBridgeMode) " • Bridge mode" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (p.lastStatus.startsWith("Connected") || p.lastStatus.startsWith("Ready")) AetherEmerald else AetherAmber,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row {
                                        TextButton(onClick = { editingProvider = p }) { Text("Configure") }
                                        TextButton(onClick = { onTestProvider(p) }) { Text("Test") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showImportJson = true },
                                modifier = Modifier.weight(1f).testTag("import_mcp_json_button")
                            ) {
                                Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import JSON")
                            }
                            OutlinedButton(
                                onClick = { onExportMcpConfig {} },
                                modifier = Modifier.weight(1f).testTag("export_mcp_json_button")
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export JSON")
                            }
                        }
                    }

                    items(mcpServers, key = { it.id }) { srv ->
                        val ok = srv.status.startsWith("Connected")
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                        Icon(if (srv.isBuiltIn) Icons.Rounded.CloudDone else Icons.Rounded.Hub, contentDescription = null, tint = if (ok) AetherEmerald else AetherCyan)
                                        Column {
                                            Text(srv.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(srv.endpointUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    Switch(
                                        checked = srv.isEnabled,
                                        onCheckedChange = { onToggleMcpServer(srv, it) }
                                    )
                                }
                                if (srv.description.isNotBlank()) {
                                    Text(srv.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill("${srv.status} • ${srv.toolCount} tools", if (ok) AetherEmerald else AetherAmber)
                                    Row {
                                        IconButton(onClick = { onTestMcpServer(srv) }) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Reconnect & discover tools")
                                        }
                                        if (!srv.isBuiltIn) {
                                            IconButton(onClick = { editingMcp = srv }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Edit MCP server")
                                            }
                                            IconButton(onClick = { onDeleteMcpServer(srv.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove MCP server", tint = AetherRed)
                                            }
                                        }
                                    }
                                }
                                if (srv.lastError.isNotBlank()) {
                                    Text("Error: ${srv.lastError}", style = MaterialTheme.typography.labelSmall, color = AetherRed)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item { SectionHeader("Discovered MCP Tools", "Available to Aether's autonomous planner") }
                    items(discoveredTools, key = { "${it.serverId}_${it.name}" }) { tool ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(tool.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = AetherCyan)
                                    StatusPill(if (tool.isSensitive) "Confirm" else "Safe", if (tool.isSensitive) AetherAmber else AetherEmerald)
                                }
                                Text(tool.description, style = MaterialTheme.typography.bodySmall)
                                Text(tool.serverName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    editingProvider?.let { p ->
        ProviderConfigDialog(
            provider = p,
            openCodeModels = openCodeModels,
            onDismiss = { editingProvider = null },
            onSave = { updated ->
                onSaveProvider(updated)
                editingProvider = null
            },
            onDiscoverModels = { onFetchOpenCodeModels(it) }
        )
    }

    if (showAddMcp || editingMcp != null) {
        McpServerDialog(
            initial = editingMcp,
            onDismiss = {
                showAddMcp = false
                editingMcp = null
            },
            onSave = { server ->
                onSaveMcpServer(server)
                showAddMcp = false
                editingMcp = null
            }
        )
    }

    if (showImportJson) {
        AlertDialog(
            onDismissRequest = { showImportJson = false },
            title = { Text("Import mcp_config.json") },
            text = {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    label = { Text("Paste JSON") },
                    placeholder = { Text("{\"mcpServers\":{\"my_srv\":{\"url\":\"http://127.0.0.1:8080/mcp\"}}}") },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onImportMcpConfig(importText)
                    showImportJson = false
                    importText = ""
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportJson = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProviderConfigDialog(
    provider: ProviderConfigEntity,
    openCodeModels: List<String>,
    onDismiss: () -> Unit,
    onSave: (ProviderConfigEntity) -> Unit,
    onDiscoverModels: (ProviderConfigEntity) -> Unit
) {
    val type = ProviderType.fromId(provider.id)
    var baseUrl by remember { mutableStateOf(provider.baseUrl) }
    var modelName by remember { mutableStateOf(provider.modelName) }
    var apiKey by remember { mutableStateOf(provider.apiKey) }
    var useBridge by remember { mutableStateOf(provider.useBridgeMode) }
    var bridgeToken by remember { mutableStateOf(provider.bridgeToken) }
    var workspace by remember { mutableStateOf(provider.workspacePath) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure ${provider.displayName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(type.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (type == ProviderType.GEMINI_CLOUD) {
                    Text("Uses Firebase AI Logic with App Check — no API key needed.", style = MaterialTheme.typography.labelSmall, color = AetherEmerald)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite").forEach { m ->
                            FilterChip(
                                selected = modelName == m,
                                onClick = { modelName = m },
                                label = { Text(m.removePrefix("gemini-"), maxLines = 1) }
                            )
                        }
                    }
                } else {
                    if (type.supportsBridge) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("CLI / Local Bridge Mode", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = useBridge, onCheckedChange = { useBridge = it })
                        }
                    }
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text(if (useBridge) "Bridge URL" else "API Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it },
                        label = { Text("Model / Agent ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (type == ProviderType.OPENCODE && !useBridge) {
                        OutlinedButton(onClick = { onDiscoverModels(provider.copy(baseUrl = baseUrl, apiKey = apiKey)) }) {
                            Text("Discover /models")
                        }
                        if (openCodeModels.isNotEmpty()) {
                            Text("Found: ${openCodeModels.take(6).joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = AetherCyan)
                        }
                    }
                    if (useBridge) {
                        OutlinedTextField(
                            value = bridgeToken,
                            onValueChange = { bridgeToken = it },
                            label = { Text("Bridge Token (optional)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = workspace,
                            onValueChange = { workspace = it },
                            label = { Text("Workspace Path") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("API Key (stored locally)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    provider.copy(
                        baseUrl = baseUrl.trim(),
                        modelName = modelName.trim(),
                        apiKey = apiKey.trim(),
                        useBridgeMode = useBridge,
                        bridgeToken = bridgeToken.trim(),
                        workspacePath = workspace.trim()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun McpServerDialog(
    initial: McpServerEntity?,
    onDismiss: () -> Unit,
    onSave: (McpServerEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var url by remember { mutableStateOf(initial?.endpointUrl ?: "http://127.0.0.1:8080/mcp") }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var token by remember { mutableStateOf(initial?.authToken.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add MCP Server" else "Edit MCP Server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Server Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("HTTP JSON-RPC Endpoint URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("Bearer Token (optional)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && url.isNotBlank(),
                onClick = {
                    val base = initial ?: McpServerEntity(
                        name = name.trim(),
                        endpointUrl = url.trim(),
                        transport = "HTTP_JSONRPC",
                        description = description.trim(),
                        authToken = token.trim()
                    )
                    onSave(base.copy(name = name.trim(), endpointUrl = url.trim(), description = description.trim(), authToken = token.trim()))
                }
            ) { Text("Save & Probe") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
