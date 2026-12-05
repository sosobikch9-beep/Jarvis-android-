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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.OrbState
import com.example.ui.theme.LocalJarvisPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JarvisOrb(
    state: OrbState,
    rmsLevel: Float,
    isWakeActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    maxDiameter: Dp = 152.dp
) {
    val palette = LocalJarvisPalette.current
    val infinite = rememberInfiniteTransition(label = "jarvis_orb_transition")

    val idleBreath by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(2500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_breath"
    )

    val listenExpand by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "listen_expand"
    )

    val swirlAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "swirl_angle"
    )

    val speakPulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "speak_pulse"
    )

    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(920, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val smoothedRms by animateFloatAsState(
        targetValue = if (state == OrbState.LISTENING) rmsLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 400f),
        label = "rms_smooth"
    )

    val targetScale = when (state) {
        OrbState.IDLE -> idleBreath
        OrbState.LISTENING -> 1.03f + smoothedRms * 0.12f
        OrbState.THINKING -> 1.0f + 0.025f * sin(swirlAngle * PI.toFloat() / 180f)
        OrbState.SPEAKING -> speakPulse
    }

    val activeScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
        label = "active_scale"
    )

    val primaryGlow by animateColorAsState(
        targetValue = when (state) {
            OrbState.IDLE -> palette.accentPrimary
            OrbState.LISTENING -> palette.accentPrimary
            OrbState.THINKING -> palette.accentSecondary
            OrbState.SPEAKING -> palette.accentTertiary
        },
        animationSpec = tween(320),
        label = "primary_glow"
    )

    val secondaryGlow by animateColorAsState(
        targetValue = when (state) {
            OrbState.IDLE -> palette.accentTertiary
            OrbState.LISTENING -> palette.accentTertiary
            OrbState.THINKING -> palette.accentPrimary
            OrbState.SPEAKING -> palette.accentPrimary
        },
        animationSpec = tween(320),
        label = "secondary_glow"
    )

    val orbCd = stringResource(R.string.orb_cd)
    val primaryTitle = when (state) {
        OrbState.IDLE -> if (isWakeActive) "Standby · Hey Jarvis" else "Standby"
        OrbState.LISTENING -> "Listening…"
        OrbState.THINKING -> "PROCESSING…"
        OrbState.SPEAKING -> "Speaking…"
    }
    val subHint = when (state) {
        OrbState.IDLE -> "Tap to speak"
        OrbState.LISTENING -> "Tap to finish"
        OrbState.THINKING -> "Synthesizing response"
        OrbState.SPEAKING -> "Tap to interrupt"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            val orbSize = minOf(maxWidth * 0.34f, maxDiameter).coerceIn(106.dp, 152.dp)
            val interactionSource = remember { MutableInteractionSource() }

            // Symmetric flanking equalizer waves behind the orb (inspired by cosmic mic halo)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(orbSize * 0.85f)
            ) {
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val orbRadius = (orbSize.toPx() / 2f) * 0.78f
                val waveStartGap = orbRadius + 10.dp.toPx()
                val availableWing = (centerX - waveStartGap - 16.dp.toPx()).coerceAtLeast(24.dp.toPx())
                val barsPerSide = 14
                val barWidth = 2.6.dp.toPx()
                val step = availableWing / barsPerSide

                val amplitudeMultiplier = when (state) {
                    OrbState.LISTENING -> 0.45f + smoothedRms * 0.55f
                    OrbState.SPEAKING -> 0.85f
                    OrbState.THINKING -> 0.55f
                    OrbState.IDLE -> if (isWakeActive) 0.36f else 0.24f
                }

                for (i in 0 until barsPerSide) {
                    val progress = i.toFloat() / barsPerSide.toFloat()
                    val envelope = (1f - progress * 0.78f).coerceAtLeast(0.15f)
                    val wave = 0.22f + 0.78f * abs(sin(wavePhase + i * 0.55f))
                    val barHeight = (size.height * 0.62f * envelope * wave * amplitudeMultiplier)
                        .coerceIn(4.dp.toPx(), size.height * 0.74f)
                    val alpha = (0.72f * envelope).coerceIn(0.14f, 0.75f)
                    val barColor = if (i % 3 == 0) secondaryGlow.copy(alpha = alpha) else primaryGlow.copy(alpha = alpha)

                    val rightX = centerX + waveStartGap + i * step
                    val leftX = centerX - waveStartGap - i * step - barWidth
                    val topY = centerY - barHeight / 2f

                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(rightX, topY),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(leftX, topY),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            // Interactive Dual-Tone Glowing Neon Orb
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(orbSize)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = false, color = primaryGlow),
                        role = Role.Button,
                        onClick = onClick
                    )
                    .testTag("jarvis_orb")
                    .semantics { contentDescription = "$orbCd: $primaryTitle" }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseR = (size.minDimension / 2f) * 0.68f * activeScale

                    // Outer cosmic violet-cyan ambient aura
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryGlow.copy(alpha = 0.34f),
                                secondaryGlow.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = baseR * 1.48f
                        ),
                        center = center,
                        radius = baseR * 1.48f
                    )

                    // Listening / Speaking animated ripples
                    if (state == OrbState.LISTENING || state == OrbState.SPEAKING) {
                        val rippleR = baseR * (0.94f + listenExpand * 0.45f)
                        drawCircle(
                            color = primaryGlow.copy(alpha = (1f - listenExpand) * 0.65f),
                            radius = rippleR,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // Dark translucent glass interior
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                palette.surfaceElevated.copy(alpha = 0.96f),
                                palette.surface.copy(alpha = 0.95f),
                                palette.voidBg
                            ),
                            center = center,
                            radius = baseR * 0.88f
                        ),
                        center = center,
                        radius = baseR * 0.88f
                    )

                    // Rotating Dual-Tone Gradient Neon Halo Ring (cyan <-> violet)
                    rotate(degrees = if (state == OrbState.THINKING) swirlAngle * 1.5f else swirlAngle * 0.25f, pivot = center) {
                        val ringBrush = Brush.sweepGradient(
                            colors = listOf(
                                primaryGlow,
                                secondaryGlow,
                                palette.accentSecondary,
                                primaryGlow
                            ),
                            center = center
                        )
                        drawCircle(
                            brush = ringBrush,
                            radius = baseR * 0.90f,
                            center = center,
                            style = Stroke(width = 4.dp.toPx())
                        )
                        drawCircle(
                            brush = ringBrush,
                            radius = baseR * 0.98f,
                            center = center,
                            alpha = 0.38f,
                            style = Stroke(width = 6.dp.toPx())
                        )
                    }

                    // Crisp inner specular rim
                    drawCircle(
                        color = Color.White.copy(alpha = 0.32f),
                        radius = baseR * 0.72f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )

                    // Orbiting spark dot when thinking
                    if (state == OrbState.THINKING) {
                        val rad = swirlAngle * PI / 180.0
                        val dotPos = Offset(
                            center.x + (baseR * 0.90f * cos(rad)).toFloat(),
                            center.y + (baseR * 0.90f * sin(rad)).toFloat()
                        )
                        drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = dotPos)
                    }
                }

                // Crisp Centered Icon
                Icon(
                    imageVector = when (state) {
                        OrbState.IDLE -> Icons.Rounded.Mic
                        OrbState.LISTENING -> Icons.Rounded.GraphicEq
                        OrbState.THINKING -> Icons.Rounded.AutoAwesome
                        OrbState.SPEAKING -> Icons.Rounded.Stop
                    },
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(orbSize * 0.30f)
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = primaryTitle,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (state == OrbState.IDLE) palette.textPrimary else primaryGlow
        )
        Text(
            text = subHint,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
    }
}
