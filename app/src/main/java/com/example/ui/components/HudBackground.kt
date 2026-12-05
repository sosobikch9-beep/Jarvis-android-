package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun HudBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalJarvisPalette.current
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
            val gridStep = 40.dp.toPx()
            val gridColor = palette.accentPrimary.copy(alpha = 0.038f)
            val nodeColor = palette.accentPrimary.copy(alpha = 0.11f)

            var x = 0f
            var col = 0
            while (x <= size.width) {
                drawLine(
                    color = gridColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f
                )
                x += gridStep
                col++
            }

            var y = 0f
            while (y <= size.height) {
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f
                )
                y += gridStep
            }

            // Subtle crosshairs at major intersections (every 2x2 grid cells)
            val crossHalf = 3.dp.toPx()
            var gx = gridStep * 2f
            while (gx < size.width) {
                var gy = gridStep * 2f
                while (gy < size.height) {
                    drawLine(
                        color = nodeColor,
                        start = Offset(gx - crossHalf, gy),
                        end = Offset(gx + crossHalf, gy),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = nodeColor,
                        start = Offset(gx, gy - crossHalf),
                        end = Offset(gx, gy + crossHalf),
                        strokeWidth = 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    gy += gridStep * 2f
                }
                gx += gridStep * 2f
            }

            // Top primary radial reactor atmosphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accentPrimary.copy(alpha = 0.16f),
                        palette.accentSecondary.copy(alpha = 0.07f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.25f),
                    radius = size.maxDimension * 0.55f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.25f),
                radius = size.maxDimension * 0.55f
            )

            // Subtle lower-right secondary horizon depth glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accentTertiary.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.88f),
                    radius = size.maxDimension * 0.42f
                ),
                center = Offset(size.width * 0.85f, size.height * 0.88f),
                radius = size.maxDimension * 0.42f
            )

            // Precision corner framing reticles
            val margin = 12.dp.toPx()
            val arm = 16.dp.toPx()
            val reticleColor = palette.accentPrimary.copy(alpha = 0.24f)
            val stroke = 1.25.dp.toPx()

            // Top-left
            drawLine(reticleColor, Offset(margin, margin), Offset(margin + arm, margin), stroke, StrokeCap.Round)
            drawLine(reticleColor, Offset(margin, margin), Offset(margin, margin + arm), stroke, StrokeCap.Round)
            // Top-right
            drawLine(reticleColor, Offset(size.width - margin, margin), Offset(size.width - margin - arm, margin), stroke, StrokeCap.Round)
            drawLine(reticleColor, Offset(size.width - margin, margin), Offset(size.width - margin, margin + arm), stroke, StrokeCap.Round)
            // Bottom-left
            drawLine(reticleColor, Offset(margin, size.height - margin), Offset(margin + arm, size.height - margin), stroke, StrokeCap.Round)
            drawLine(reticleColor, Offset(margin, size.height - margin), Offset(margin, size.height - margin - arm), stroke, StrokeCap.Round)
            // Bottom-right
            drawLine(reticleColor, Offset(size.width - margin, size.height - margin), Offset(size.width - margin - arm, size.height - margin), stroke, StrokeCap.Round)
            drawLine(reticleColor, Offset(size.width - margin, size.height - margin), Offset(size.width - margin, size.height - margin - arm), stroke, StrokeCap.Round)
        }
        content()
    }
}
