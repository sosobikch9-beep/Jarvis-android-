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
import androidx.compose.ui.unit.dp
import com.example.ui.theme.HudAbyss
import com.example.ui.theme.HudBlue
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudVoid

@Composable
fun HudBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(HudVoid, HudAbyss, HudVoid)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gridStep = 36.dp.toPx()
            val gridColor = HudCyan.copy(alpha = 0.045f)

            // Subtle vertical & horizontal sci-fi HUD grid
            var x = 0f
            while (x <= size.width) {
                drawLine(
                    color = gridColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f
                )
                x += gridStep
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

            // Ambient upper-center cyan/blue HUD glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        HudCyan.copy(alpha = 0.12f),
                        HudBlue.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.25f),
                    radius = size.maxDimension * 0.52f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.25f),
                radius = size.maxDimension * 0.52f
            )
        }
        content()
    }
}
