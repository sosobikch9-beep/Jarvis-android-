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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
    maxDiameter: Dp = 200.dp
) {
    val palette = LocalJarvisPalette.current
    val infinite = rememberInfiniteTransition(label = "jarvis_orb_transition")

    val idleBreath by infinite.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_breath"
    )

    val listenExpand by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "listen_expand"
    )

    val swirlAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "swirl_angle"
    )

    val speakPulse by infinite.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "speak_pulse"
    )

    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = LinearEasing),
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
        OrbState.LISTENING -> 1.03f + smoothedRms * 0.14f
        OrbState.THINKING -> 1.0f + 0.025f * sin(swirlAngle * PI.toFloat() / 180f)
        OrbState.SPEAKING -> speakPulse
    }

    val activeScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f),
        label = "active_scale"
    )

    val coreColor by animateColorAsState(
        targetValue = when (state) {
            OrbState.IDLE -> palette.accentPrimary
            OrbState.LISTENING -> palette.accentSecondary
            OrbState.THINKING -> palette.accentPrimary
            OrbState.SPEAKING -> palette.accentTertiary
        },
        animationSpec = tween(350),
        label = "core_color"
    )

    val haloColor by animateColorAsState(
        targetValue = when (state) {
            OrbState.IDLE -> palette.accentPrimary.copy(alpha = 0.42f)
            OrbState.LISTENING -> palette.accentSecondary.copy(alpha = 0.72f)
            OrbState.THINKING -> palette.accentSecondary.copy(alpha = 0.64f)
            OrbState.SPEAKING -> palette.accentTertiary.copy(alpha = 0.76f)
        },
        animationSpec = tween(350),
        label = "halo_color"
    )

    val orbCd = stringResource(R.string.orb_cd)
    val stateLabel = when (state) {
        OrbState.IDLE -> if (isWakeActive) "STANDBY • HEY JARVIS" else "STANDBY • TAP TO SPEAK"
        OrbState.LISTENING -> "LISTENING"
        OrbState.THINKING -> "PROCESSING"
        OrbState.SPEAKING -> "SPEAKING • TAP TO INTERRUPT"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            val responsiveSize = minOf(maxWidth * 0.52f, maxDiameter).coerceAtLeast(134.dp)
            val interactionSource = remember { MutableInteractionSource() }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(responsiveSize)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = false, color = palette.accentPrimary),
                        role = Role.Button,
                        onClick = onClick
                    )
                    .testTag("jarvis_orb")
                    .semantics { contentDescription = "$orbCd: $stateLabel" }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseRadius = (size.minDimension / 2f) * 0.60f * activeScale

                    // 1. Ambient Reactor Bloom
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                haloColor,
                                coreColor.copy(alpha = 0.24f),
                                palette.accentSecondary.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = baseRadius * 1.65f
                        ),
                        center = center,
                        radius = baseRadius * 1.65f
                    )

                    // 2. Listening Pulse Ripples
                    if (state == OrbState.LISTENING) {
                        val ring1Radius = baseRadius * (0.96f + listenExpand * 0.60f)
                        val ring2Phase = (listenExpand + 0.5f) % 1f
                        val ring2Radius = baseRadius * (0.96f + ring2Phase * 0.60f)

                        drawCircle(
                            color = palette.accentSecondary.copy(alpha = (1f - listenExpand) * 0.78f),
                            radius = ring1Radius,
                            center = center,
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawCircle(
                            color = palette.accentPrimary.copy(alpha = (1f - ring2Phase) * 0.62f),
                            radius = ring2Radius,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // 3. Speaking Harmonic Rings
                    if (state == OrbState.SPEAKING) {
                        val outerWave = baseRadius * (1.08f + (speakPulse - 0.90f) * 1.15f)
                        val innerWave = baseRadius * (0.92f + (speakPulse - 0.90f) * 0.75f)
                        drawCircle(
                            color = palette.accentTertiary.copy(alpha = 0.62f),
                            radius = outerWave,
                            center = center,
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                        drawCircle(
                            color = palette.accentPrimary.copy(alpha = 0.72f),
                            radius = innerWave,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // 4. Outer Beveled Titanium Housing Ring + Counter-Rotating Arcs
                    val housingRadius = baseRadius * 1.28f
                    drawCircle(
                        color = palette.surfaceHighlight.copy(alpha = 0.85f),
                        radius = housingRadius,
                        center = center,
                        style = Stroke(width = 4.dp.toPx())
                    )
                    drawCircle(
                        color = palette.border,
                        radius = housingRadius + 2.5.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                    val segAngle = if (state == OrbState.THINKING) swirlAngle * 1.25f else swirlAngle * 0.22f
                    for (seg in 0 until 4) {
                        drawArc(
                            color = coreColor.copy(alpha = 0.65f),
                            startAngle = segAngle + seg * 90f,
                            sweepAngle = 42f,
                            useCenter = false,
                            topLeft = Offset(center.x - housingRadius, center.y - housingRadius),
                            size = Size(housingRadius * 2f, housingRadius * 2f),
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // 5. 48-Tick Precision Telemetry Dial
                    val tickRotation = when (state) {
                        OrbState.THINKING -> -swirlAngle
                        OrbState.LISTENING -> swirlAngle * 0.38f
                        OrbState.SPEAKING -> -swirlAngle * 0.28f
                        OrbState.IDLE -> swirlAngle * 0.14f
                    }
                    val tickRingRadius = baseRadius * 1.14f
                    val tickCount = 48
                    for (i in 0 until tickCount) {
                        val angleRad = ((i * (360f / tickCount)) + tickRotation) * PI / 180.0
                        val isCardinal = i % 12 == 0
                        val isMajor = i % 4 == 0
                        val tickLen = when {
                            isCardinal -> 8.dp.toPx()
                            isMajor -> 5.5.dp.toPx()
                            else -> 3.dp.toPx()
                        }
                        val innerR = tickRingRadius - tickLen
                        val start = Offset(
                            center.x + (innerR * cos(angleRad)).toFloat(),
                            center.y + (innerR * sin(angleRad)).toFloat()
                        )
                        val end = Offset(
                            center.x + (tickRingRadius * cos(angleRad)).toFloat(),
                            center.y + (tickRingRadius * sin(angleRad)).toFloat()
                        )
                        drawLine(
                            color = coreColor.copy(
                                alpha = when {
                                    isCardinal -> 0.92f
                                    isMajor -> 0.65f
                                    else -> 0.28f
                                }
                            ),
                            start = start,
                            end = end,
                            strokeWidth = if (isCardinal) 2.2.dp.toPx() else if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // 6. Thinking Orbital Data Nodes
                    if (state == OrbState.THINKING) {
                        val arcRadius1 = baseRadius * 0.98f
                        val arcRadius2 = baseRadius * 0.80f
                        drawArc(
                            color = palette.accentPrimary,
                            startAngle = swirlAngle,
                            sweepAngle = 115f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcRadius1, center.y - arcRadius1),
                            size = Size(arcRadius1 * 2f, arcRadius1 * 2f),
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = palette.accentSecondary.copy(alpha = 0.85f),
                            startAngle = swirlAngle + 180f,
                            sweepAngle = 95f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcRadius1, center.y - arcRadius1),
                            size = Size(arcRadius1 * 2f, arcRadius1 * 2f),
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = palette.accentTertiary,
                            startAngle = -swirlAngle * 1.4f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcRadius2, center.y - arcRadius2),
                            size = Size(arcRadius2 * 2f, arcRadius2 * 2f),
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        val nodeAngle = swirlAngle * PI / 180.0
                        val nodePos = Offset(
                            center.x + (arcRadius1 * cos(nodeAngle)).toFloat(),
                            center.y + (arcRadius1 * sin(nodeAngle)).toFloat()
                        )
                        drawCircle(color = Color.White, radius = 4.dp.toPx(), center = nodePos)
                    }

                    // 7. Arc-Reactor Dark Glass Core Reservoir
                    drawCircle(
                        color = palette.voidBg.copy(alpha = 0.88f),
                        radius = baseRadius * 0.84f,
                        center = center
                    )

                    // 8. Luminous Plasma Core
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.96f),
                                coreColor.copy(alpha = 0.90f),
                                palette.accentSecondary.copy(alpha = 0.58f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = baseRadius * 0.78f
                        ),
                        center = center,
                        radius = baseRadius * 0.78f
                    )

                    // 9. Inner Rotating Reactor Triangle Reticle
                    val triRadius = baseRadius * 0.42f
                    val triAngleOffset = swirlAngle * 0.35f
                    val triPath = Path()
                    for (v in 0 until 3) {
                        val a = ((v * 120f) + triAngleOffset - 90f) * PI / 180.0
                        val vx = center.x + (triRadius * cos(a)).toFloat()
                        val vy = center.y + (triRadius * sin(a)).toFloat()
                        if (v == 0) triPath.moveTo(vx, vy) else triPath.lineTo(vx, vy)
                    }
                    triPath.close()
                    drawPath(
                        path = triPath,
                        color = Color.White.copy(alpha = 0.45f),
                        style = Stroke(width = 1.4.dp.toPx())
                    )

                    // 10. Crisp Specular Rim
                    drawCircle(
                        color = Color.White.copy(alpha = 0.75f),
                        radius = baseRadius * 0.58f,
                        center = center,
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                    drawCircle(
                        color = coreColor.copy(alpha = 0.65f),
                        radius = baseRadius * 0.84f,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
        }

        // Mirrored Equalizer Waveform Strip
        if (state == OrbState.LISTENING || state == OrbState.SPEAKING) {
            Spacer(modifier = Modifier.height(4.dp))
            Canvas(
                modifier = Modifier.size(width = 176.dp, height = 24.dp)
            ) {
                val bars = 23
                val mid = bars / 2
                val barW = 3.5.dp.toPx()
                val gap = (size.width - bars * barW) / (bars - 1)
                val amplitudeBoost = if (state == OrbState.LISTENING) 0.40f + smoothedRms * 0.60f else 0.82f
                for (i in 0 until bars) {
                    val distFromCenter = abs(i - mid).toFloat() / mid.toFloat()
                    val envelope = 1f - distFromCenter * 0.58f
                    val wave = abs(sin(wavePhase + i * 0.52f))
                    val h = (size.height * (0.20f + wave * envelope * 0.80f * amplitudeBoost))
                        .coerceIn(3.dp.toPx(), size.height)
                    val x = i * (barW + gap)
                    val y = (size.height - h) / 2f
                    drawRoundRect(
                        color = coreColor.copy(alpha = 0.35f + envelope * 0.60f),
                        topLeft = Offset(x, y),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Precision Status Badge
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(palette.surfaceElevated.copy(alpha = 0.90f))
                    .border(1.dp, coreColor.copy(alpha = 0.50f), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(coreColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (state == OrbState.IDLE) palette.textPrimary else coreColor
                )
            }
        }
    }
}
