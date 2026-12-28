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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.TaskRunEntity
import com.example.data.local.TaskStepEntity
import com.example.data.model.BackendDiagnostics
import com.example.data.model.PermissionItem
import com.example.data.model.PermissionState
import com.example.data.model.ScreenSnapshot
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AetherAmber
import com.example.ui.theme.AetherCyan
import com.example.ui.theme.AetherEmerald
import com.example.ui.theme.AetherRed

@Composable
fun AutomationHubScreen(
    taskRuns: List<TaskRunEntity>,
    selectedTaskId: String?,
    selectedTaskSteps: List<TaskStepEntity>,
    diagnostics: BackendDiagnostics,
    snapshot: ScreenSnapshot,
    permissions: List<PermissionItem>,
    onSelectTask: (String?) -> Unit,
    onDeleteTask: (String) -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onInspectUiNow: () -> Unit,
    onOpenSettingsSection: (String) -> Unit,
    onRequestDefaultAssistant: () -> Unit,
    onRequestPermissionAction: (String) -> Unit,
    onTestAdb: (String, Int) -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var adbHost by remember(diagnostics.adbHost) { mutableStateOf(diagnostics.adbHost) }
    var adbPort by remember(diagnostics.adbPort) { mutableStateOf(diagnostics.adbPort.toString()) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Control Hub", style = MaterialTheme.typography.headlineMedium)
                Text("Tasks, UI agent, ADB/Shizuku & permissions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onRefreshDiagnostics, modifier = Modifier.testTag("refresh_diagnostics_button")) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh status")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("Tasks", "Backends", "UI Tree", "Permissions").forEachIndexed { idx, label ->
                FilterChip(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("automation_tab_$idx")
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
                    if (taskRuns.isEmpty()) {
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AetherCyan, modifier = Modifier.size(36.dp))
                                    Text("No autonomous tasks yet", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Ask Aether to perform multi-step actions like checking battery, opening settings, or navigating apps. Every step & verification result is logged here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(taskRuns, key = { it.id }) { run ->
                            val isSelected = run.id == selectedTaskId
                            val statusColor = when (run.status) {
                                "COMPLETED" -> AetherEmerald
                                "RUNNING", "PLANNING" -> AetherCyan
                                "WAITING_CONFIRM" -> AetherAmber
                                else -> AetherRed
                            }
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                borderColor = if (isSelected) AetherCyan.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant,
                                onClick = { onSelectTask(if (isSelected) null else run.id) }
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        StatusPill("${run.status} • ${run.currentStepIndex}/${run.totalSteps}", statusColor)
                                        IconButton(onClick = { onDeleteTask(run.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete task run")
                                        }
                                    }
                                    Text(run.goal, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (run.summary.isNotBlank()) {
                                        Text(run.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (isSelected && selectedTaskSteps.isNotEmpty()) {
                                        Spacer(Modifier.height(4.dp))
                                        selectedTaskSteps.forEach { step ->
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text("${step.orderIndex + 1}. ${step.title}", style = MaterialTheme.typography.labelLarge)
                                                        Text(step.status, style = MaterialTheme.typography.labelSmall, color = if (step.status == "VERIFIED") AetherEmerald else AetherAmber)
                                                    }
                                                    Text("Tool: ${step.toolName}", style = MaterialTheme.typography.labelSmall, color = AetherCyan)
                                                    if (step.output.isNotBlank()) Text(step.output.take(180), style = MaterialTheme.typography.bodySmall)
                                                    if (step.verificationNote.isNotBlank()) Text("Check: ${step.verificationNote}", style = MaterialTheme.typography.labelSmall, color = AetherEmerald)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = AetherCyan)
                                        Text("Accessibility Service", style = MaterialTheme.typography.titleMedium)
                                    }
                                    StatusPill(if (diagnostics.accessibilityEnabled) "Connected" else "Off", if (diagnostics.accessibilityEnabled) AetherEmerald else AetherAmber)
                                }
                                Text(
                                    "Enables live UI hierarchy inspection, taps, swipes, scrolling, text input, and post-action verification across apps. Aether never activates this silently.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { onOpenSettingsSection("accessibility") },
                                    modifier = Modifier.testTag("open_accessibility_settings")
                                ) { Text("Open Accessibility Settings") }
                            }
                        }
                    }

                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = AetherCyan)
                                        Text("Wireless / TCP ADB", style = MaterialTheme.typography.titleMedium)
                                    }
                                    StatusPill(if (diagnostics.adbReachable) "Reachable" else "Offline", if (diagnostics.adbReachable) AetherEmerald else AetherRed)
                                }
                                Text(diagnostics.adbStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedTextField(
                                        value = adbHost,
                                        onValueChange = { adbHost = it },
                                        label = { Text("Host") },
                                        modifier = Modifier.weight(2f),
                                        singleLine = true
                                    )
                                    OutlinedTextField(
                                        value = adbPort,
                                        onValueChange = { adbPort = it.filter(Char::isDigit) },
                                        label = { Text("Port") },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onTestAdb(adbHost, adbPort.toIntOrNull() ?: 5555) }) {
                                        Text("Probe ADB")
                                    }
                                    OutlinedButton(onClick = { onOpenSettingsSection("developer") }) {
                                        Text("Developer Options")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Shizuku Companion", style = MaterialTheme.typography.titleMedium)
                                    StatusPill(if (diagnostics.shizukuInstalled) "Installed" else "Not Installed", if (diagnostics.shizukuInstalled) AetherEmerald else AetherAmber)
                                }
                                Text(diagnostics.shizukuStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Root (Optional): ${diagnostics.rootStatus}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Automation Apps: Tasker (${if (diagnostics.taskerInstalled) "Yes" else "No"}) • MacroDroid (${if (diagnostics.macroDroidInstalled) "Yes" else "No"}) • Automate (${if (diagnostics.automateInstalled) "Yes" else "No"})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AetherCyan
                                )
                            }
                        }
                    }

                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Default Assistant Role", style = MaterialTheme.typography.titleMedium)
                                    StatusPill(if (diagnostics.isDefaultAssistant) "Active" else "Not Default", if (diagnostics.isDefaultAssistant) AetherEmerald else AetherAmber)
                                }
                                Text(
                                    "Assign Aether via Android RoleManager to invoke from system assist gestures where supported by your device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(onClick = onRequestDefaultAssistant) {
                                    Text("Set as Default Assistant")
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(snapshot.packageName.ifBlank { "No active capture" }, style = MaterialTheme.typography.titleMedium)
                                Text("${snapshot.nodes.size} nodes • ${snapshot.lastEventType}", style = MaterialTheme.typography.labelSmall, color = AetherCyan)
                            }
                            Button(onClick = onInspectUiNow, modifier = Modifier.testTag("inspect_ui_now_button")) {
                                Text("Inspect")
                            }
                        }
                    }
                    if (snapshot.nodes.isEmpty()) {
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "Enable Accessibility Service and switch to any app (or tap Inspect) to view live UI elements, bounds, viewIds, and interactive flags.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(16.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(snapshot.nodes.take(60), key = { it.index }) { node ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("#${node.index} ${node.className}", style = MaterialTheme.typography.labelSmall, color = AetherCyan)
                                        if (node.isClickable) StatusPill("Click", AetherEmerald)
                                        if (node.isEditable) StatusPill("Edit", AetherAmber)
                                    }
                                    val label = node.text.ifBlank { node.contentDesc }.ifBlank { node.viewId }
                                    if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text("${node.bounds} @(${node.centerX},${node.centerY})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item { SectionHeader("Central Permission Manager", "Transparent least-privilege status across Android subsystems") }
                    items(permissions, key = { it.id }) { item ->
                        val color = when (item.state) {
                            PermissionState.GRANTED -> AetherEmerald
                            PermissionState.DENIED -> AetherRed
                            PermissionState.SYSTEM_ROLE -> AetherAmber
                            PermissionState.OPTIONAL -> AetherCyan
                            PermissionState.UNAVAILABLE -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onRequestPermissionAction(item.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Rounded.Security, contentDescription = null, tint = color)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                                    Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(2.dp))
                                    Text(item.actionHint, style = MaterialTheme.typography.labelSmall, color = AetherCyan)
                                }
                                StatusPill(item.state.label, color)
                            }
                        }
                    }
                }
            }
        }
    }
}
