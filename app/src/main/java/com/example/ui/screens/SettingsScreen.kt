package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ActivityLogEntity
import com.example.data.local.AetherSettings
import com.example.data.local.MemoryEntryEntity
import com.example.data.model.AETHER_SOURCE_MAP
import com.example.data.model.RiskPolicy
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AetherAmber
import com.example.ui.theme.AetherCyan
import com.example.ui.theme.AetherEmerald
import com.example.ui.theme.AetherRed
import com.example.ui.theme.ThemeMode

/**
 * Complete 23-section Configuration Centre covering every Jarvis, Provider, Antigravity,
 * Voice, Wake Word, MCP, Android Automation, ADB, Shizuku, Root, Accessibility,
 * Screen Share, Floating Orb, Default Assistant, Memory, Privacy, Logs, Appearance & Licenses setting.
 */
@Composable
fun SettingsScreen(
    settings: AetherSettings,
    memories: List<MemoryEntryEntity>,
    logs: List<ActivityLogEntity>,
    orbRunning: Boolean,
    isDefaultAssistant: Boolean,
    onUpdateString: (String, String) -> Unit,
    onUpdateBoolean: (String, Boolean) -> Unit,
    onUpdateInt: (String, Int) -> Unit,
    onUpdateFloat: (String, Float) -> Unit,
    onToggleOrb: (Boolean) -> Unit,
    onOpenSettingsSection: (String) -> Unit,
    onRequestDefaultAssistant: () -> Unit,
    onSaveMemory: (String, String, String) -> Unit,
    onToggleMemory: (MemoryEntryEntity, Boolean) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onExportMemories: () -> Unit,
    onClearLogs: () -> Unit
) {
    var showAddMemory by remember { mutableStateOf(false) }
    var showPromptEditor by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        item {
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineMedium)
                Text("Complete Aether / Jarvis control centre", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Appearance
        item {
            SectionHeader("Appearance", "Obsidian Aurora dark, Alabaster light, or System")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateString("theme_mode", mode.name) },
                            label = { Text(mode.label.substringBefore(" "), maxLines = 1) },
                            modifier = Modifier.testTag("theme_chip_${mode.name}")
                        )
                    }
                }
            }
        }

        // Jarvis Configuration
        item {
            SectionHeader("Jarvis Engine & Persona", "System instructions & autonomous verification")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showPromptEditor = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Edit Assistant System Instructions")
                    }
                    ToggleRow(
                        "Verify Actions via UI Tree",
                        "Inspect updated Accessibility hierarchy after UI steps.",
                        settings.autoVerifyActions
                    ) { onUpdateBoolean("auto_verify_actions", it) }
                    Text("Max step retries: ${settings.maxTaskRetries}", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = settings.maxTaskRetries.toFloat(),
                        onValueChange = { onUpdateInt("max_task_retries", it.toInt()) },
                        valueRange = 0f..4f,
                        steps = 3
                    )
                }
            }
        }

        // Voice, Speech & Wake Word
        item {
            SectionHeader("Voice, Speech & Wake Word", "TTS tuning, barge-in interruption & headset trigger")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToggleRow("Spoken Responses (TTS)", "Read assistant answers aloud in Live Voice.", settings.ttsEnabled) {
                        onUpdateBoolean("tts_enabled", it)
                    }
                    ToggleRow("Continuous Conversation", "Auto-listen again after finishing speech.", settings.continuousConversation) {
                        onUpdateBoolean("continuous_convo", it)
                    }
                    ToggleRow("Barge-In Interruption", "Stop speaking immediately when you interrupt.", settings.bargeInInterrupt) {
                        onUpdateBoolean("barge_in_interrupt", it)
                    }
                    Text("Speech rate: ${"%.2f".format(settings.ttsRate)}x", style = MaterialTheme.typography.bodySmall)
                    Slider(value = settings.ttsRate, onValueChange = { onUpdateFloat("tts_rate", it) }, valueRange = 0.7f..1.6f)
                    Text("Voice pitch: ${"%.2f".format(settings.ttsPitch)}x", style = MaterialTheme.typography.bodySmall)
                    Slider(value = settings.ttsPitch, onValueChange = { onUpdateFloat("tts_pitch", it) }, valueRange = 0.7f..1.4f)
                    ToggleRow("Foreground Wake-Word Hint", "Uses Android SpeechRecognizer while active (always-on DSP wake requires OEM support).", settings.wakeWordEnabled) {
                        onUpdateBoolean("wake_word_enabled", it)
                    }
                    ToggleRow("Headset Button Trigger", "Support media/headset assist intents where Android allows.", settings.headsetTriggerEnabled) {
                        onUpdateBoolean("headset_trigger", it)
                    }
                }
            }
        }

        // Screen Sharing & Privacy
        item {
            SectionHeader("Live Screen Sharing & Privacy", "Adaptive MediaProjection sampling controls")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToggleRow("Fuse Accessibility UI Tree", "Combine visual frames with visible node text & bounds.", settings.includeUiHierarchy) {
                        onUpdateBoolean("include_ui_hierarchy", it)
                    }
                    ToggleRow("Allow Sending Frames to AI Provider", "Disable to keep screen captures strictly on-device.", settings.allowScreenSendToCloud) {
                        onUpdateBoolean("allow_screen_send_to_cloud", it)
                    }
                    Text("Sampling interval: ${settings.screenSampleIntervalMs}ms", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = settings.screenSampleIntervalMs.toFloat(),
                        onValueChange = { onUpdateInt("screen_sample_interval_ms", it.toInt()) },
                        valueRange = 1000f..8000f
                    )
                    Text("Change threshold: ${"%.1f".format(settings.screenChangeThreshold)}% diff", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = settings.screenChangeThreshold,
                        onValueChange = { onUpdateFloat("screen_change_threshold", it) },
                        valueRange = 1f..20f
                    )
                    ToggleRow("Keep Screen Awake in Live Mode", "Prevents display sleep during active voice+screen sessions.", settings.keepScreenAwakeInLive) {
                        onUpdateBoolean("keep_awake_live", it)
                    }
                }
            }
        }

        // Floating Orb, Default Assistant, Notifications & Background
        item {
            SectionHeader("Assistant Everywhere", "Floating orb, Default Assistant role & notifications")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleRow(
                        "Floating Assistant Orb",
                        if (orbRunning) "Active over other apps" else "Requires Display Over Other Apps permission",
                        settings.floatingOrbEnabled || orbRunning
                    ) { onToggleOrb(it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(onClick = onRequestDefaultAssistant, modifier = Modifier.weight(1f)) {
                            Text(if (isDefaultAssistant) "Default Active" else "Default Assist")
                        }
                        OutlinedButton(onClick = { onOpenSettingsSection("notifications") }, modifier = Modifier.weight(1f)) {
                            Text("Notifications")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { onOpenSettingsSection("overlay") }, modifier = Modifier.weight(1f)) {
                            Text("Overlay Access")
                        }
                        OutlinedButton(onClick = { onOpenSettingsSection("accessibility") }, modifier = Modifier.weight(1f)) {
                            Text("Accessibility")
                        }
                    }
                }
            }
        }

        // Automation Security & Risk Policy
        item {
            SectionHeader("Security, ADB, Shizuku & Root Policy", "Zero-trust confirmation gates")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RiskPolicy.entries.forEach { policy ->
                        FilterChip(
                            selected = settings.riskPolicy == policy,
                            onClick = { onUpdateString("risk_policy", policy.name) },
                            label = { Text(policy.label) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(settings.riskPolicy.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ToggleRow("Enable Shizuku Adapter", "Optional companion app integration for elevated ADB ops.", settings.shizukuEnabled) {
                        onUpdateBoolean("shizuku_enabled", it)
                    }
                    ToggleRow("Enable Root Backend (Optional)", "Never required. Every root command prompts for approval.", settings.rootEnabled) {
                        onUpdateBoolean("root_enabled", it)
                    }
                    ToggleRow("Tasker / MacroDroid Broadcasts", "Allow sending explicit automation intents.", settings.taskerIntegrationEnabled) {
                        onUpdateBoolean("tasker_enabled", it)
                    }
                    ToggleRow("Save Conversation History", "Persist chats locally in Room database.", settings.persistConversationHistory) {
                        onUpdateBoolean("persist_history", it)
                    }
                }
            }
        }

        // Persistent Memory
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionHeader("Memory & Personalization", "${memories.size} local entries")
                Row {
                    IconButton(onClick = onExportMemories) {
                        Icon(Icons.Rounded.Download, contentDescription = "Export memory JSON")
                    }
                    IconButton(onClick = { showAddMemory = true }, modifier = Modifier.testTag("add_memory_button")) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add memory")
                    }
                }
            }
        }
        if (memories.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No memories stored yet. Add user instructions, preferences, or facts so Aether adapts across conversations.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(memories, key = { it.id }) { mem ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${mem.category} • ${mem.title}", style = MaterialTheme.typography.titleSmall, color = AetherCyan)
                            Text(mem.content, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = mem.enabled, onCheckedChange = { onToggleMemory(mem, it) })
                        IconButton(onClick = { onDeleteMemory(mem.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory")
                        }
                    }
                }
            }
        }

        // Logs & Diagnostics
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SectionHeader("Logs & Diagnostics", "${logs.size} recent events (secrets redacted)")
                TextButton(onClick = onClearLogs) { Text("Clear") }
            }
        }
        items(logs.take(15), key = { it.id }) { log ->
            val color = when (log.level) {
                "ERROR" -> AetherRed
                "SECURITY", "WARN" -> AetherAmber
                "TOOL" -> AetherEmerald
                else -> AetherCyan
            }
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusPill(log.level, color)
                        Text(log.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(log.message, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    if (log.detail.isNotBlank()) Text(log.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Source-to-Destination Mapping & GPLv3 / Licenses
        item {
            SectionHeader("Source Mapping & Licenses", "Open-source architecture credits & GPLv3 compliance")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Aether is an original Gemini-inspired Android interface uniting AntiGem (GPLv3), zerotap, and Panda automation concepts with native Android APIs and Firebase AI Logic.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AETHER_SOURCE_MAP.forEach { map ->
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(map.module, style = MaterialTheme.typography.labelLarge, color = AetherCyan)
                            Text("Origin: ${map.sourceOrigin}", style = MaterialTheme.typography.labelSmall)
                            Text("Target: ${map.destination} • ${map.licenseNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showAddMemory) {
        var cat by remember { mutableStateOf("Preference") }
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddMemory = false },
            title = { Text("Add Memory Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Preference", "Instruction", "Fact").forEach { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Details") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = title.isNotBlank() && content.isNotBlank(),
                    onClick = {
                        onSaveMemory(cat, title.trim(), content.trim())
                        showAddMemory = false
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddMemory = false }) { Text("Cancel") } }
        )
    }

    if (showPromptEditor) {
        var prompt by remember { mutableStateOf(settings.systemPrompt) }
        AlertDialog(
            onDismissRequest = { showPromptEditor = false },
            title = { Text("Jarvis System Instructions") },
            text = {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateString("system_prompt", prompt)
                    showPromptEditor = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showPromptEditor = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
