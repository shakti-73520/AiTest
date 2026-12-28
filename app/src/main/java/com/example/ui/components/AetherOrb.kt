package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.AssistantMode
import com.example.ui.theme.AetherCyan
import com.example.ui.theme.AetherEmerald
import com.example.ui.theme.AetherIndigo
import com.example.ui.theme.AetherRed
import com.example.ui.theme.AetherRose
import com.example.ui.theme.AetherViolet
import kotlin.math.cos
import kotlin.math.sin

/**
 * Gemini-inspired living luminous aurora orb drawn smoothly via Jetpack Compose Canvas.
 * Reacts fluidly to AssistantMode, live voice RMS amplitude, and active screen-share state.
 */
@Composable
fun AetherOrb(
    mode: AssistantMode,
    rmsLevel: Float = 0f,
    isScreenSharing: Boolean = false,
    size: Dp = 180.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "aether_orb")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            tween(
                durationMillis = when (mode) {
                    AssistantMode.THINKING, AssistantMode.EXECUTING -> 3400
                    AssistantMode.LISTENING -> 5200
                    AssistantMode.SPEAKING -> 4200
                    else -> 11000
                },
                easing = LinearEasing
            )
        ),
        label = "orb_spin"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = if (mode == AssistantMode.IDLE) 2800 else 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "orb_wave"
    )

    val (c1, c2, c3) = when (mode) {
        AssistantMode.LISTENING -> Triple(AetherCyan, Color(0xFF22D3EE), AetherIndigo)
        AssistantMode.THINKING -> Triple(AetherIndigo, AetherViolet, AetherRose)
        AssistantMode.EXECUTING -> Triple(AetherEmerald, AetherCyan, AetherIndigo)
        AssistantMode.SPEAKING -> Triple(AetherCyan, AetherViolet, AetherRose)
        AssistantMode.ERROR -> Triple(AetherRed, AetherRose, AetherIndigo)
        AssistantMode.WAITING_CONFIRM -> Triple(Color(0xFFFBBF24), AetherRose, AetherIndigo)
        AssistantMode.IDLE -> if (isScreenSharing) Triple(AetherEmerald, AetherCyan, AetherIndigo)
        else Triple(AetherCyan, AetherIndigo, AetherViolet)
    }

    val audioBoost = (rmsLevel.coerceIn(0f, 1f) * 0.18f)

    Canvas(modifier = modifier.size(size)) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val baseRadius = this.size.minDimension * 0.27f * (pulse + audioBoost)

        // Outer ambient halo bloom
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(c1.copy(alpha = 0.34f), c2.copy(alpha = 0.12f), Color.Transparent),
                center = center,
                radius = this.size.minDimension * 0.50f
            ),
            radius = this.size.minDimension * 0.50f,
            center = center
        )

        // Secondary rotating orbital aurora rings
        rotate(degrees = spin, pivot = center) {
            drawCircle(
                brush = Brush.sweepGradient(listOf(c1.copy(alpha = 0.05f), c1.copy(alpha = 0.72f), c3.copy(alpha = 0.35f), Color.Transparent)),
                radius = baseRadius * 1.48f,
                center = center,
                style = Stroke(width = this.size.minDimension * 0.018f, cap = StrokeCap.Round)
            )
        }
        rotate(degrees = -spin * 0.7f, pivot = center) {
            drawCircle(
                brush = Brush.sweepGradient(listOf(Color.Transparent, c2.copy(alpha = 0.65f), c3.copy(alpha = 0.85f), Color.Transparent)),
                radius = baseRadius * 1.24f,
                center = center,
                style = Stroke(width = this.size.minDimension * 0.012f, cap = StrokeCap.Round)
            )
        }

        // Core liquid morphing sphere
        val corePath = Path().apply {
            val points = 48
            for (i in 0..points) {
                val angle = (i.toFloat() / points) * (Math.PI * 2).toFloat()
                val ripple = sin(angle * 3f + wavePhase) * (if (mode == AssistantMode.IDLE) 0.025f else 0.055f + audioBoost * 0.35f) +
                    cos(angle * 5f - wavePhase * 1.4f) * (if (mode == AssistantMode.SPEAKING || mode == AssistantMode.LISTENING) 0.04f else 0.015f)
                val r = baseRadius * (1f + ripple)
                val px = center.x + cos(angle) * r
                val py = center.y + sin(angle) * r
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        drawPath(
            path = corePath,
            brush = Brush.linearGradient(
                colors = listOf(c1, c2, c3),
                start = Offset(center.x - baseRadius, center.y - baseRadius),
                end = Offset(center.x + baseRadius, center.y + baseRadius)
            )
        )

        // Inner specular glass highlight
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.70f), c1.copy(alpha = 0.25f), Color.Transparent),
                center = Offset(center.x - baseRadius * 0.28f, center.y - baseRadius * 0.28f),
                radius = baseRadius * 0.85f
            ),
            radius = baseRadius * 0.85f,
            center = Offset(center.x - baseRadius * 0.22f, center.y - baseRadius * 0.22f)
        )

        // Subtle four-point celestial spark center
        drawStarCore(center, baseRadius * 0.34f, spin * 0.15f)
    }
}

private fun DrawScope.drawStarCore(center: Offset, radius: Float, angleDeg: Float) {
    rotate(degrees = angleDeg, pivot = center) {
        val inner = radius * 0.26f
        val star = Path().apply {
            moveTo(center.x, center.y - radius)
            lineTo(center.x + inner, center.y - inner)
            lineTo(center.x + radius, center.y)
            lineTo(center.x + inner, center.y + inner)
            lineTo(center.x, center.y + radius)
            lineTo(center.x - inner, center.y + inner)
            lineTo(center.x - radius, center.y)
            lineTo(center.x - inner, center.y - inner)
            close()
        }
        drawPath(path = star, color = Color.White.copy(alpha = 0.90f))
    }
}
