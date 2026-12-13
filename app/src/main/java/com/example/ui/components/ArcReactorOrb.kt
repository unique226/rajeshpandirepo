package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.domain.model.AssistantStage
import com.example.ui.theme.JarvisCobalt
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisIceBlue
import com.example.ui.theme.JarvisObsidian
import com.example.ui.theme.JarvisSurfaceVariant
import com.example.ui.theme.JarvisWarning

@Composable
fun ArcReactorOrb(
    stage: AssistantStage,
    audioLevel: Float,
    onMicClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "jarvis_orb_anim")

    val slowRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "slow_rotation"
    )

    val fastRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fast_rotation"
    )

    val breathingPulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathing_pulse"
    )

    val smoothedAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 300f),
        label = "audio_level"
    )

    val accentColor by animateColorAsState(
        targetValue = when (stage) {
            AssistantStage.LISTENING -> JarvisCyan
            AssistantStage.PROCESSING -> JarvisIceBlue
            AssistantStage.SPEAKING -> JarvisCobalt
            AssistantStage.AWAITING_CALL_CONFIRMATION,
            AssistantStage.AWAITING_SMS_CONFIRMATION,
            AssistantStage.AWAITING_SMS_BODY -> JarvisWarning
            AssistantStage.WAKE_STANDBY -> JarvisCyan.copy(alpha = 0.85f)
            AssistantStage.IDLE -> JarvisCobalt
        },
        animationSpec = tween(300),
        label = "orb_accent"
    )

    val orbDescription = when (stage) {
        AssistantStage.LISTENING -> "Stop listening"
        AssistantStage.PROCESSING -> "Processing voice command"
        AssistantStage.SPEAKING -> "Speaking response, tap to speak"
        AssistantStage.WAKE_STANDBY -> "Wake-word standby active, tap to speak now"
        AssistantStage.AWAITING_CALL_CONFIRMATION,
        AssistantStage.AWAITING_SMS_CONFIRMATION,
        AssistantStage.AWAITING_SMS_BODY -> "Tap microphone to reply by voice"
        AssistantStage.IDLE -> "Tap to speak to JARVIS"
    }

    Box(
        modifier = modifier.size(240.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(240.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension / 2f

            // Outer ambient glow halo
            val haloScale = when (stage) {
                AssistantStage.LISTENING -> 0.82f + (smoothedAudio * 0.18f)
                AssistantStage.SPEAKING -> 0.82f + ((breathingPulse - 0.88f) * 0.6f)
                else -> 0.78f * breathingPulse.coerceAtMost(1.0f)
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (stage == AssistantStage.LISTENING) 0.34f else 0.18f),
                        accentColor.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * haloScale
                ),
                radius = baseRadius * haloScale,
                center = center
            )

            // Audio-reactive ripple ring when listening
            if (stage == AssistantStage.LISTENING || stage == AssistantStage.SPEAKING) {
                val dynamicRadius = baseRadius * (0.58f + smoothedAudio * 0.24f)
                drawCircle(
                    color = accentColor.copy(alpha = 0.35f + smoothedAudio * 0.4f),
                    radius = dynamicRadius,
                    center = center,
                    style = Stroke(width = 3.dp.toPx())
                )
            }

            // Outer segmented HUD ring (rotating clockwise)
            val outerRingRadius = baseRadius * 0.78f
            val outerTopLeft = Offset(center.x - outerRingRadius, center.y - outerRingRadius)
            val outerArcSize = Size(outerRingRadius * 2f, outerRingRadius * 2f)

            rotate(degrees = slowRotation, pivot = center) {
                for (i in 0 until 6) {
                    drawArc(
                        color = accentColor.copy(alpha = if (i % 2 == 0) 0.72f else 0.28f),
                        startAngle = i * 60f + 8f,
                        sweepAngle = 42f,
                        useCenter = false,
                        topLeft = outerTopLeft,
                        size = outerArcSize,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Inner segmented telemetry ring (counter-rotating)
            val innerRingRadius = baseRadius * 0.61f
            val innerTopLeft = Offset(center.x - innerRingRadius, center.y - innerRingRadius)
            val innerArcSize = Size(innerRingRadius * 2f, innerRingRadius * 2f)

            val innerRotationSpeed = if (stage == AssistantStage.PROCESSING) fastRotation * 2f else fastRotation
            rotate(degrees = innerRotationSpeed, pivot = center) {
                for (i in 0 until 4) {
                    drawArc(
                        color = JarvisIceBlue.copy(alpha = 0.65f),
                        startAngle = i * 90f + 12f,
                        sweepAngle = 64f,
                        useCenter = false,
                        topLeft = innerTopLeft,
                        size = innerArcSize,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Subtle static precision ring around core button
            drawCircle(
                color = accentColor.copy(alpha = 0.4f),
                radius = baseRadius * 0.47f,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }

        // Large central accessible microphone orb button
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.34f),
                            JarvisSurfaceVariant,
                            JarvisObsidian
                        )
                    )
                )
                .border(width = 2.dp, color = accentColor, shape = CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = JarvisIceBlue),
                    onClick = onMicClick
                )
                .testTag("mic_orb_button")
                .semantics { contentDescription = orbDescription },
            contentAlignment = Alignment.Center
        ) {
            val icon = when (stage) {
                AssistantStage.LISTENING -> Icons.Rounded.Stop
                AssistantStage.PROCESSING -> Icons.Rounded.GraphicEq
                AssistantStage.SPEAKING -> Icons.Rounded.VolumeUp
                AssistantStage.WAKE_STANDBY -> Icons.Rounded.Hearing
                else -> Icons.Rounded.Mic
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = JarvisIceBlue,
                modifier = Modifier.size(40.dp)
            )
        }
    }
}
