package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.StopScreenShare
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AssistantMode
import com.example.data.model.LiveScreenFrame
import com.example.data.model.ScreenShareState
import com.example.data.model.ScreenSnapshot
import com.example.ui.components.AetherOrb
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AetherAmber
import com.example.ui.theme.AetherCyan
import com.example.ui.theme.AetherEmerald
import com.example.ui.theme.AetherIndigo
import com.example.ui.theme.AetherRed
import com.example.ui.theme.AetherViolet

/**
 * Full-screen Gemini-Live-inspired Voice + Live Screen Understanding experience.
 * Displays honest screen-understanding mode badge, adaptive sampling telemetry,
 * live Accessibility UI node count, reactive waveform, and immediate Pause/Stop controls.
 */
@Composable
fun LiveVoiceScreen(
    assistantMode: AssistantMode,
    statusLine: String,
    isListening: Boolean,
    isSpeaking: Boolean,
    partialTranscript: String,
    streamingReply: String,
    voiceError: String?,
    rmsLevel: Float,
    screenShareState: ScreenShareState,
    latestFrame: LiveScreenFrame?,
    skippedFrames: Int,
    uiSnapshot: ScreenSnapshot,
    accessibilityConnected: Boolean,
    providerName: String,
    onToggleListen: () -> Unit,
    onInterrupt: () -> Unit,
    onRequestScreenShare: () -> Unit,
    onTogglePauseShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onAskAboutScreen: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF060A14),
                        Color(0xFF0B1328),
                        Color(0xFF070A12)
                    )
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Honest mode badge header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Aether Live", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Text(
                    providerName,
                    style = MaterialTheme.typography.labelSmall,
                    color = AetherCyan
                )
            }
            StatusPill(
                label = when (screenShareState) {
                    ScreenShareState.SHARING -> "Live Screen On"
                    ScreenShareState.PAUSED -> "Paused"
                    ScreenShareState.STOPPED_BY_SYSTEM -> "Stopped by OS"
                    ScreenShareState.ERROR -> "Share Error"
                    else -> "Voice Ready"
                },
                color = when (screenShareState) {
                    ScreenShareState.SHARING -> AetherEmerald
                    ScreenShareState.PAUSED -> AetherAmber
                    ScreenShareState.STOPPED_BY_SYSTEM, ScreenShareState.ERROR -> AetherRed
                    else -> AetherCyan
                }
            )
        }

        Spacer(Modifier.height(10.dp))

        // Explicit transparency pill distinguishing sampled frames vs proprietary video stream
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = AetherIndigo.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, AetherIndigo.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Mode: Sampled Live Frames (adaptive change detection) + " +
                    (if (accessibilityConnected) "Accessibility UI Tree (${uiSnapshot.nodes.size} nodes)" else "Accessibility UI Tree OFF"),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFCBD5E1),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                textAlign = TextAlign.Center
            )
        }

        Spacer(Modifier.height(18.dp))

        // Living Voice Orb
        AetherOrb(
            mode = when {
                isListening -> AssistantMode.LISTENING
                isSpeaking -> AssistantMode.SPEAKING
                else -> assistantMode
            },
            rmsLevel = rmsLevel,
            isScreenSharing = screenShareState == ScreenShareState.SHARING,
            size = 220.dp
        )

        // Reactive audio waveform bars
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(32.dp)
        ) {
            val weights = listOf(0.35f, 0.65f, 1.0f, 0.8f, 0.55f, 0.9f, 1.0f, 0.6f, 0.4f)
            weights.forEachIndexed { idx, w ->
                val activeBoost = if (isListening) (0.25f + rmsLevel * w) else if (isSpeaking) (0.35f + ((idx % 3) * 0.22f)) else 0.16f
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height((activeBoost * 28f).coerceIn(5f, 30f).dp)
                        .clip(CircleShape)
                        .background(
                            if (isListening) AetherCyan
                            else if (isSpeaking) AetherViolet
                            else Color(0xFF334155)
                        )
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(statusLine, style = MaterialTheme.typography.titleMedium, color = AetherCyan)

        Spacer(Modifier.height(12.dp))

        // Live transcript / streaming assistant output
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    if (isListening) "Live transcript" else "Assistant",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = when {
                        streamingReply.isNotBlank() -> streamingReply
                        partialTranscript.isNotBlank() -> partialTranscript
                        !voiceError.isNullOrBlank() -> voiceError
                        else -> "Tap Speak to talk naturally with Aether, or start Live Screen to discuss and operate what is on your display."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (!voiceError.isNullOrBlank() && streamingReply.isBlank()) AetherAmber else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Live Screen Frame Preview Card
        AnimatedVisibility(visible = latestFrame != null || screenShareState == ScreenShareState.SHARING || screenShareState == ScreenShareState.PAUSED) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (screenShareState == ScreenShareState.SHARING) AetherEmerald.copy(alpha = 0.5f) else AetherAmber.copy(alpha = 0.5f)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Shared Screen Feed", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (latestFrame != null) "Frame #${latestFrame.frameNumber} • Δ${"%.1f".format(latestFrame.changePercent)}% • $skippedFrames redundant skipped"
                                else "Waiting for screen change…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (uiSnapshot.packageName.isNotBlank()) {
                            StatusPill(uiSnapshot.packageName.substringAfterLast('.'), AetherCyan)
                        }
                    }

                    latestFrame?.let { frame ->
                        Image(
                            bitmap = frame.bitmap.asImageBitmap(),
                            contentDescription = "Latest captured screen frame",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onTogglePauseShare,
                            modifier = Modifier.weight(1f).testTag("live_pause_share_button")
                        ) {
                            Icon(
                                if (screenShareState == ScreenShareState.PAUSED) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (screenShareState == ScreenShareState.PAUSED) "Resume" else "Pause")
                        }
                        OutlinedButton(
                            onClick = onAskAboutScreen,
                            modifier = Modifier.weight(1f).testTag("live_explain_screen_button")
                        ) {
                            Text("Explain Screen")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // Primary live action dock
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Share Screen / Stop Share
            Surface(
                onClick = {
                    if (screenShareState == ScreenShareState.SHARING || screenShareState == ScreenShareState.PAUSED) onStopScreenShare()
                    else onRequestScreenShare()
                },
                shape = CircleShape,
                color = if (screenShareState == ScreenShareState.SHARING) AetherEmerald.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, if (screenShareState == ScreenShareState.SHARING) AetherEmerald else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(60.dp).testTag("live_screen_share_toggle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (screenShareState == ScreenShareState.SHARING) Icons.Rounded.StopScreenShare else Icons.Rounded.ScreenShare,
                        contentDescription = "Toggle live screen share",
                        tint = if (screenShareState == ScreenShareState.SHARING) AetherEmerald else Color.White
                    )
                }
            }

            // Main Speak Button
            Surface(
                onClick = onToggleListen,
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier
                    .size(82.dp)
                    .clip(CircleShape)
                    .background(
                        if (isListening) Brush.linearGradient(listOf(AetherRed, AetherViolet))
                        else Brush.linearGradient(listOf(AetherCyan, AetherIndigo, AetherViolet))
                    )
                    .testTag("live_mic_toggle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Start listening",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            // Interrupt / Mute Speech
            Surface(
                onClick = onInterrupt,
                shape = CircleShape,
                color = if (isSpeaking || assistantMode == AssistantMode.EXECUTING) AetherRed.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(60.dp).testTag("live_interrupt_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (isSpeaking) Icons.Rounded.VolumeOff else Icons.Rounded.Stop,
                        contentDescription = "Interrupt assistant",
                        tint = if (isSpeaking) AetherRed else Color.White
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        if (screenShareState == ScreenShareState.OFF || screenShareState == ScreenShareState.STOPPED_BY_SYSTEM) {
            Button(
                onClick = onRequestScreenShare,
                colors = ButtonDefaults.buttonColors(containerColor = AetherEmerald, contentColor = Color(0xFF070A12)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("start_live_screen_cta")
            ) {
                Icon(Icons.Rounded.ScreenShare, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Start Live Screen Understanding", fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
