package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.ProviderConfigEntity
import com.example.data.model.AssistantMode
import com.example.data.model.ScreenShareState
import com.example.ui.components.ActiveScreenShareBanner
import com.example.ui.components.AetherOrb
import com.example.ui.components.StatusPill
import com.example.ui.components.providerAccent
import com.example.ui.theme.AetherCyan
import com.example.ui.theme.AetherEmerald
import com.example.ui.theme.AetherIndigo
import com.example.ui.theme.AetherRed
import com.example.ui.theme.AetherViolet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeChatScreen(
    messages: List<ChatMessageEntity>,
    conversations: List<ConversationEntity>,
    activeProvider: ProviderConfigEntity?,
    assistantMode: AssistantMode,
    statusLine: String,
    streamingReply: String,
    errorBanner: String?,
    attachedBitmap: Bitmap?,
    screenShareState: ScreenShareState,
    rmsLevel: Float,
    onSendMessage: (String) -> Unit,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onAttachImageUri: (android.net.Uri) -> Unit,
    onClearAttachment: () -> Unit,
    onStartVoiceOrLive: () -> Unit,
    onRequestScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onOpenProviders: () -> Unit,
    onInterrupt: () -> Unit,
    onDismissError: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    var showHistorySheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) onAttachImageUri(uri) }
    )

    LaunchedEffect(messages.size, streamingReply.length) {
        val total = messages.size + if (streamingReply.isNotBlank()) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    val quickPrompts = listOf(
        "Check my battery & network",
        "Inspect what's on my screen",
        "List my installed apps",
        "Open Wi-Fi settings"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .imePadding()
    ) {
        // Minimal luminous top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { showHistorySheet = true },
                modifier = Modifier.testTag("chat_history_button")
            ) {
                Icon(Icons.Rounded.History, contentDescription = "Conversation history")
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenProviders)
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = AetherCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        "Aether",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                val pColor = providerAccent(activeProvider?.id.orEmpty())
                Text(
                    text = "${activeProvider?.displayName ?: "Aether Cloud"} • ${activeProvider?.modelName ?: "gemini-4-hydrogen"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = pColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onNewChat,
                modifier = Modifier.testTag("new_chat_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "New conversation")
            }
        }

        // Active screen share banner
        AnimatedVisibility(
            visible = screenShareState == ScreenShareState.SHARING || screenShareState == ScreenShareState.PAUSED,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            ActiveScreenShareBanner(
                state = screenShareState,
                onOpenLive = onStartVoiceOrLive,
                onStop = onStopScreenShare
            )
        }

        // Error banner
        AnimatedVisibility(
            visible = !errorBanner.isNullOrBlank(),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AetherRed.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, AetherRed.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AetherRed, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        errorBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissError) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Conversational canvas
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty() && streamingReply.isBlank()) {
                // Premium Gemini-inspired ambient greeting
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier.clickable(onClick = onStartVoiceOrLive),
                        contentAlignment = Alignment.Center
                    ) {
                        AetherOrb(
                            mode = assistantMode,
                            rmsLevel = rmsLevel,
                            isScreenSharing = screenShareState == ScreenShareState.SHARING,
                            size = 196.dp
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "How can I run your phone?",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Voice-first autonomous agent • Live screen intelligence • MCP & Android control",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(22.dp))
                    StatusPill(
                        label = if (assistantMode == AssistantMode.IDLE) "Tap orb for Live Voice" else statusLine,
                        color = if (screenShareState == ScreenShareState.SHARING) AetherEmerald else AetherCyan
                    )
                    Spacer(Modifier.height(28.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        items(quickPrompts) { prompt ->
                            Surface(
                                onClick = { onSendMessage(prompt) },
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Text(
                                    prompt,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatMessageBubble(msg)
                    }
                    if (streamingReply.isNotBlank() || assistantMode == AssistantMode.THINKING || assistantMode == AssistantMode.EXECUTING) {
                        item(key = "streaming_bubble") {
                            StreamingAssistantBubble(
                                text = streamingReply.ifBlank { statusLine },
                                statusLine = statusLine,
                                isActing = assistantMode == AssistantMode.EXECUTING,
                                onStop = onInterrupt
                            )
                        }
                    }
                }
            }
        }

        // Attachment preview chip
        AnimatedVisibility(visible = attachedBitmap != null) {
            attachedBitmap?.let { bmp ->
                Row(
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, AetherCyan.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Attached image preview",
                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Image ready", style = MaterialTheme.typography.labelMedium)
                            IconButton(onClick = onClearAttachment) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove image", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Bottom composer dock
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(
                1.dp,
                if (assistantMode == AssistantMode.EXECUTING) AetherEmerald.copy(alpha = 0.6f)
                else MaterialTheme.colorScheme.outlineVariant
            ),
            tonalElevation = 3.dp
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("attach_image_button")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = "Attach image", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                "Ask Aether or give a task…",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_prompt_input"),
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (inputText.isNotBlank()) {
                                    onSendMessage(inputText)
                                    inputText = ""
                                }
                            }
                        )
                    )

                    if (inputText.isNotBlank()) {
                        Surface(
                            onClick = {
                                onSendMessage(inputText)
                                inputText = ""
                            },
                            shape = CircleShape,
                            color = AetherCyan,
                            modifier = Modifier.size(48.dp).testTag("send_message_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send message", tint = Color(0xFF070A12))
                            }
                        }
                    } else {
                        IconButton(
                            onClick = onRequestScreenShare,
                            modifier = Modifier.testTag("screen_share_quick_button")
                        ) {
                            Icon(
                                Icons.Rounded.ScreenShare,
                                contentDescription = "Share screen live",
                                tint = if (screenShareState == ScreenShareState.SHARING) AetherEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            onClick = onStartVoiceOrLive,
                            shape = CircleShape,
                            color = Color.Transparent,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(AetherCyan, AetherIndigo, AetherViolet)))
                                .testTag("live_voice_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (screenShareState == ScreenShareState.SHARING) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                                    contentDescription = "Open live voice assistant",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Conversations", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = {
                        onNewChat()
                        showHistorySheet = false
                    }) { Text("New Chat") }
                }
                Spacer(Modifier.height(8.dp))
                if (conversations.isEmpty()) {
                    Text(
                        "No saved conversations yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().height(340.dp)
                    ) {
                        items(conversations, key = { it.id }) { conv ->
                            Surface(
                                onClick = {
                                    onSelectConversation(conv.id)
                                    showHistorySheet = false
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(conv.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${conv.modelName} • ${conv.messageCount} msgs",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeleteConversation(conv.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete conversation")
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(msg: ChatMessageEntity) {
    when (msg.role) {
        "user" -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(
                    shape = RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp),
                    color = AetherIndigo.copy(alpha = 0.24f),
                    border = BorderStroke(1.dp, AetherCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.widthIn(max = 310.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(msg.content, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        if (msg.hasScreenContext || msg.hasImageAttachment) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                buildString {
                                    if (msg.hasScreenContext) append("Live screen context ")
                                    if (msg.hasImageAttachment) append("Image attached")
                                }.trim(),
                                style = MaterialTheme.typography.labelSmall,
                                color = AetherCyan
                            )
                        }
                    }
                }
            }
        }
        "tool" -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, if (msg.toolSuccess == true) AetherEmerald.copy(alpha = 0.4f) else AetherRed.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        if (msg.toolSuccess == true) Icons.Rounded.CheckCircle else Icons.Rounded.Build,
                        contentDescription = null,
                        tint = if (msg.toolSuccess == true) AetherEmerald else AetherRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(msg.toolName ?: "tool", style = MaterialTheme.typography.labelSmall, color = AetherCyan)
                        Text(msg.content, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        else -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                Surface(
                    shape = RoundedCornerShape(6.dp, 22.dp, 22.dp, 22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.widthIn(max = 336.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AetherCyan, modifier = Modifier.size(14.dp))
                            Text(
                                msg.modelUsed.ifBlank { "Aether" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(msg.content, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingAssistantBubble(
    text: String,
    statusLine: String,
    isActing: Boolean,
    onStop: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp, 22.dp, 22.dp, 22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (isActing) AetherEmerald.copy(alpha = 0.5f) else AetherCyan.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(statusLine, if (isActing) AetherEmerald else AetherCyan)
                IconButton(onClick = onStop) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Cancel execution", tint = AetherRed)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Normal)
        }
    }
}
