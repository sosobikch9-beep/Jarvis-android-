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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.ui.theme.HudAzure
import com.example.ui.theme.HudBlue
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudSurface
import com.example.ui.theme.HudTeal
import com.example.ui.theme.HudTextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun JarvisOrb(
    state: OrbState,
    rmsLevel: Float,
    isWakeActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    maxDiameter: Dp = 210.dp
) {
    val infinite = rememberInfiniteTransition(label = "jarvis_orb_transition")

    // Idle slow breath (2.8s)
    val idleBreath by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_breath"
    )

    // Listening expanding ripple wave (1.4s)
    val listenExpand by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1350, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "listen_expand"
    )

    // Thinking continuous swirl rotation
    val swirlAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "swirl_angle"
    )

    // Speaking rhythmic pulse (fast harmonic beat)
    val speakPulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.16f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "speak_pulse"
    )

    val smoothedRms by animateFloatAsState(
        targetValue = if (state == OrbState.LISTENING) rmsLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 400f),
        label = "rms_smooth"
    )

    val targetScale = when (state) {
        OrbState.IDLE -> idleBreath
        OrbState.LISTENING -> 1.04f + smoothedRms * 0.14f
        OrbState.THINKING -> 1.0f + 0.03f * sin(swirlAngle * PI.toFloat() / 180f)
        OrbState.SPEAKING -> speakPulse
    }

    val activeScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 260f),
        label = "active_scale"
    )

    val coreColor by animateColorAsState(
        targetValue = when (state) {
            OrbState.IDLE -> HudCyan
            OrbState.LISTENING -> HudBlue
            OrbState.THINKING -> HudAzure
            OrbState.SPEAKING -> HudTeal
        },
        animationSpec = tween(350),
        label = "core_color"
    )

    val haloColor by animateColorAsState(
        targetValue = when (state) {
            OrbState.IDLE -> HudCyan.copy(alpha = 0.45f)
            OrbState.LISTENING -> Color(0xFF00B0FF).copy(alpha = 0.72f)
            OrbState.THINKING -> HudBlue.copy(alpha = 0.6f)
            OrbState.SPEAKING -> HudCyan.copy(alpha = 0.78f)
        },
        animationSpec = tween(350),
        label = "halo_color"
    )

    val orbCd = stringResource(R.string.orb_cd)
    val stateLabel = when (state) {
        OrbState.IDLE -> if (isWakeActive) "STANDBY • HEY JARVIS" else "STANDBY • TAP TO SPEAK"
        OrbState.LISTENING -> "LISTENING…"
        OrbState.THINKING -> "PROCESSING…"
        OrbState.SPEAKING -> "SPEAKING • TAP TO MUTE"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            val responsiveSize = minOf(maxWidth * 0.56f, maxDiameter).coerceAtLeast(136.dp)
            val interactionSource = remember { MutableInteractionSource() }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(responsiveSize)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = false, color = HudCyan),
                        role = Role.Button,
                        onClick = onClick
                    )
                    .testTag("jarvis_orb")
                    .semantics { contentDescription = "$orbCd: $stateLabel" }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val baseRadius = (size.minDimension / 2f) * 0.64f * activeScale

                    // 1. Deep outer glow halo
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                haloColor,
                                coreColor.copy(alpha = 0.22f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = baseRadius * 1.55f
                        ),
                        center = center,
                        radius = baseRadius * 1.55f
                    )

                    // 2. Listening expanding concentric ripple rings
                    if (state == OrbState.LISTENING) {
                        val ring1Radius = baseRadius * (0.95f + listenExpand * 0.58f)
                        val ring2Phase = (listenExpand + 0.5f) % 1f
                        val ring2Radius = baseRadius * (0.95f + ring2Phase * 0.58f)

                        drawCircle(
                            color = Color(0xFF40C4FF).copy(alpha = (1f - listenExpand) * 0.7f),
                            radius = ring1Radius,
                            center = center,
                            style = Stroke(width = 3.dp.toPx())
                        )
                        drawCircle(
                            color = HudCyan.copy(alpha = (1f - ring2Phase) * 0.55f),
                            radius = ring2Radius,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // 3. Speaking rhythmic harmonic waves
                    if (state == OrbState.SPEAKING) {
                        val outerWave = baseRadius * (1.06f + (speakPulse - 0.88f) * 1.1f)
                        val innerWave = baseRadius * (0.86f + (speakPulse - 0.88f) * 0.7f)
                        drawCircle(
                            color = HudTeal.copy(alpha = 0.55f),
                            radius = outerWave,
                            center = center,
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                        drawCircle(
                            color = HudCyan.copy(alpha = 0.7f),
                            radius = innerWave,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // 4. Outer HUD tick ring (rotates gently in idle, fast swirl in thinking)
                    val tickRotation = when (state) {
                        OrbState.THINKING -> swirlAngle
                        OrbState.LISTENING -> swirlAngle * 0.35f
                        OrbState.SPEAKING -> -swirlAngle * 0.25f
                        OrbState.IDLE -> swirlAngle * 0.12f
                    }
                    val tickRingRadius = baseRadius * 1.18f
                    val tickCount = 36
                    for (i in 0 until tickCount) {
                        val angleRad = ((i * (360f / tickCount)) + tickRotation) * PI / 180.0
                        val isMajor = i % 3 == 0
                        val innerR = tickRingRadius - if (isMajor) 7.dp.toPx() else 4.dp.toPx()
                        val outerR = tickRingRadius
                        val start = Offset(
                            center.x + (innerR * cos(angleRad)).toFloat(),
                            center.y + (innerR * sin(angleRad)).toFloat()
                        )
                        val end = Offset(
                            center.x + (outerR * cos(angleRad)).toFloat(),
                            center.y + (outerR * sin(angleRad)).toFloat()
                        )
                        drawLine(
                            color = coreColor.copy(alpha = if (isMajor) 0.75f else 0.32f),
                            start = start,
                            end = end,
                            strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // 5. Thinking swirling counter-rotating arcs & orbiting energy nodes
                    if (state == OrbState.THINKING) {
                        val arcRadius1 = baseRadius * 1.04f
                        val arcRadius2 = baseRadius * 0.86f
                        drawArc(
                            color = HudCyan,
                            startAngle = swirlAngle,
                            sweepAngle = 110f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcRadius1, center.y - arcRadius1),
                            size = Size(arcRadius1 * 2f, arcRadius1 * 2f),
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = HudAzure.copy(alpha = 0.85f),
                            startAngle = swirlAngle + 180f,
                            sweepAngle = 95f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcRadius1, center.y - arcRadius1),
                            size = Size(arcRadius1 * 2f, arcRadius1 * 2f),
                            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = HudTeal,
                            startAngle = -swirlAngle * 1.4f,
                            sweepAngle = 140f,
                            useCenter = false,
                            topLeft = Offset(center.x - arcRadius2, center.y - arcRadius2),
                            size = Size(arcRadius2 * 2f, arcRadius2 * 2f),
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )

                        // Orbiting node
                        val nodeAngle = swirlAngle * PI / 180.0
                        val nodePos = Offset(
                            center.x + (arcRadius1 * cos(nodeAngle)).toFloat(),
                            center.y + (arcRadius1 * sin(nodeAngle)).toFloat()
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 4.dp.toPx(),
                            center = nodePos
                        )
                    }

                    // 6. Main glowing energy sphere
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.92f),
                                coreColor.copy(alpha = 0.88f),
                                HudBlue.copy(alpha = 0.55f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = baseRadius * 0.84f
                        ),
                        center = center,
                        radius = baseRadius * 0.84f
                    )

                    // 7. Crisp arc-reactor inner rim
                    drawCircle(
                        color = Color.White.copy(alpha = 0.65f),
                        radius = baseRadius * 0.56f,
                        center = center,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(HudSurface.copy(alpha = 0.85f))
                .border(1.dp, coreColor.copy(alpha = 0.45f), RoundedCornerShape(50))
                .padding(horizontal = 14.dp, vertical = 5.dp)
        ) {
            Text(
                text = stateLabel,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (state == OrbState.IDLE) HudTextSecondary else coreColor
            )
        }
    }
}
