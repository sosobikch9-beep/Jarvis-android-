package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalJarvisPalette
import kotlin.random.Random

private data class StarPoint(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val alpha: Float,
    val isTinted: Boolean
)

@Composable
fun HudBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalJarvisPalette.current
    val stars = remember {
        val rng = Random(42_193)
        List(44) {
            StarPoint(
                xFrac = rng.nextFloat(),
                yFrac = rng.nextFloat(),
                radiusDp = 0.6f + rng.nextFloat() * 1.4f,
                alpha = 0.12f + rng.nextFloat() * 0.34f,
                isTinted = rng.nextFloat() > 0.55f
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        palette.voidBg,
                        palette.abyssBg,
                        palette.voidBg
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Top-center sapphire & cyan aurora bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accentPrimary.copy(alpha = 0.15f),
                        palette.accentSecondary.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.18f),
                    radius = size.maxDimension * 0.52f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.18f),
                radius = size.maxDimension * 0.52f
            )

            // Lower-center subtle violet-cyan voice orb atmosphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accentTertiary.copy(alpha = 0.12f),
                        palette.accentSecondary.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.80f),
                    radius = size.maxDimension * 0.44f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.80f),
                radius = size.maxDimension * 0.44f
            )

            // Faint upper-right cosmic sheen
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accentSecondary.copy(alpha = 0.09f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.90f, size.height * 0.10f),
                    radius = size.maxDimension * 0.32f
                ),
                center = Offset(size.width * 0.90f, size.height * 0.10f),
                radius = size.maxDimension * 0.32f
            )

            // Whisper-quiet concentric holographic orbital rings
            val haloCenter = Offset(size.width * 0.5f, size.height * 0.24f)
            drawCircle(
                color = palette.accentPrimary.copy(alpha = 0.045f),
                radius = size.minDimension * 0.38f,
                center = haloCenter,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = palette.accentSecondary.copy(alpha = 0.035f),
                radius = size.minDimension * 0.54f,
                center = haloCenter,
                style = Stroke(width = 0.8.dp.toPx())
            )

            // Soft cosmic bokeh stars
            for (star in stars) {
                val color = if (star.isTinted) {
                    palette.accentPrimary.copy(alpha = star.alpha)
                } else {
                    Color.White.copy(alpha = star.alpha * 0.75f)
                }
                drawCircle(
                    color = color,
                    radius = star.radiusDp.dp.toPx(),
                    center = Offset(star.xFrac * size.width, star.yFrac * size.height)
                )
            }
        }
        content()
    }
}
