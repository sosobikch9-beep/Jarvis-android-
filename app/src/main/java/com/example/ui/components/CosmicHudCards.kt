package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ScheduledCallEntity
import com.example.data.local.SmartDeviceEntity
import com.example.data.local.TaskEntity
import com.example.tools.DeviceTelemetry
import com.example.tools.WeatherResult
import com.example.ui.theme.HudAmber
import com.example.ui.theme.HudGreen
import com.example.ui.theme.HudRed
import com.example.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun CosmicGlassCard(
    modifier: Modifier = Modifier,
    contentPadding: Int = 14,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalJarvisPalette.current
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        palette.surface.copy(alpha = 0.88f),
                        palette.abyssBg.copy(alpha = 0.92f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        palette.accentPrimary.copy(alpha = 0.28f),
                        palette.border.copy(alpha = 0.72f)
                    )
                ),
                shape = shape
            )
            .padding(contentPadding.dp),
        content = content
    )
}

@Composable
fun CosmicWeatherCard(
    weather: WeatherResult?,
    telemetry: DeviceTelemetry,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    CosmicGlassCard(
        modifier = modifier.clickable(onClick = onClick),
        contentPadding = if (compact) 12 else 14
    ) {
        Text(
            text = "WEATHER",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.LocationOn,
                contentDescription = null,
                tint = palette.accentPrimary,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = weather?.locationName?.substringBefore(",") ?: "Local HUD",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = weather?.let { "${it.temperatureCelsius.toInt()}°" } ?: "--°",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = if (compact) 30.sp else 36.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = palette.textPrimary
                )
                Text(
                    text = weather?.condition ?: "Standby",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            CosmicMoonCloudArt(
                accent = palette.accentPrimary,
                secondary = palette.accentSecondary,
                modifier = Modifier.size(if (compact) 52.dp else 64.dp)
            )
        }

        if (!compact && weather != null && weather.forecastDays.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                weather.forecastDays.take(4).forEach { day ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = day.date.takeLast(5),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = palette.accentPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${day.maxCelsius.toInt()}°",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Wifi,
                    contentDescription = null,
                    tint = palette.accentPrimary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = telemetry.networkType,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CosmicMoonCloudArt(
    accent: Color,
    secondary: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        // Soft glow behind moon
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.34f), Color.Transparent),
                center = Offset(w * 0.62f, h * 0.38f),
                radius = w * 0.45f
            ),
            center = Offset(w * 0.62f, h * 0.38f),
            radius = w * 0.45f
        )
        // Glowing moon sphere
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFDBEAFE), secondary.copy(alpha = 0.85f)),
                start = Offset(w * 0.4f, h * 0.1f),
                end = Offset(w * 0.85f, h * 0.65f)
            ),
            center = Offset(w * 0.62f, h * 0.38f),
            radius = w * 0.25f
        )
        // Frosted cloud silhouette
        drawCircle(
            color = Color(0xFF1E325C).copy(alpha = 0.94f),
            center = Offset(w * 0.36f, h * 0.66f),
            radius = w * 0.17f
        )
        drawCircle(
            color = Color(0xFF284173).copy(alpha = 0.95f),
            center = Offset(w * 0.54f, h * 0.61f),
            radius = w * 0.20f
        )
        drawCircle(
            color = Color(0xFF1E325C).copy(alpha = 0.94f),
            center = Offset(w * 0.72f, h * 0.67f),
            radius = w * 0.14f
        )
        drawRoundRect(
            color = Color(0xFF233968).copy(alpha = 0.96f),
            topLeft = Offset(w * 0.20f, h * 0.63f),
            size = Size(w * 0.66f, h * 0.20f),
            cornerRadius = CornerRadius(h * 0.10f, h * 0.10f)
        )
    }
}

@Composable
fun CosmicInsightsCard(
    telemetry: DeviceTelemetry,
    openTasksCount: Int,
    activeCallsCount: Int,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    CosmicGlassCard(
        modifier = modifier.clickable(onClick = onClick),
        contentPadding = if (compact) 12 else 14
    ) {
        Text(
            text = "AI INSIGHTS",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(6.dp))

        // Glowing Telemetry Sparkline
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 34.dp else 48.dp)
        ) {
            val points = listOf(0.45f, 0.32f, 0.50f, 0.42f, 0.78f, 0.58f, 0.85f, 0.66f)
            val stepX = size.width / (points.size - 1)
            val linePath = Path()
            val fillPath = Path()
            points.forEachIndexed { idx, v ->
                val x = idx * stepX
                val y = size.height * (1f - v)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, size.height)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(size.width, size.height)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        palette.accentPrimary.copy(alpha = 0.26f),
                        Color.Transparent
                    )
                )
            )
            drawPath(
                path = linePath,
                brush = Brush.horizontalGradient(
                    colors = listOf(palette.accentSecondary, palette.accentPrimary, palette.accentTertiary)
                ),
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Core Power",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 1
                )
                Text(
                    text = if (telemetry.isCharging) "Charging" else "${openTasksCount}T · ${activeCallsCount}C",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = HudGreen,
                    maxLines = 1
                )
                Text(
                    text = telemetry.formattedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textMuted,
                    maxLines = 1
                )
            }

            // Dual-tone glowing ring gauge (mirrors 76 Score ring)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(if (compact) 48.dp else 56.dp)
            ) {
                val pct = (telemetry.batteryPercent / 100f).coerceIn(0.05f, 1f)
                Canvas(modifier = Modifier.matchParentSize()) {
                    val stroke = 5.dp.toPx()
                    drawCircle(
                        color = palette.surfaceHighlight,
                        style = Stroke(width = stroke)
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                palette.accentTertiary,
                                palette.accentPrimary,
                                palette.accentSecondary,
                                palette.accentTertiary
                            )
                        ),
                        startAngle = -90f,
                        sweepAngle = 360f * pct,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "${telemetry.batteryPercent}%",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = palette.textPrimary
                )
            }
        }
    }
}

data class AiToolItem(
    val label: String,
    val icon: ImageVector,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
fun AiToolsGridCard(
    tools: List<AiToolItem>,
    onExploreAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    CosmicGlassCard(modifier = modifier, contentPadding = 12) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "AI Tools",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = palette.textPrimary
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onExploreAll)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text("Explore all", style = MaterialTheme.typography.labelSmall, color = palette.accentPrimary)
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = palette.accentPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))

        val rows = tools.chunked(3)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { item ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.surfaceElevated.copy(alpha = 0.85f))
                                .border(
                                    1.dp,
                                    palette.border.copy(alpha = 0.85f),
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable(onClick = item.onClick)
                                .padding(vertical = 10.dp, horizontal = 4.dp)
                                .testTag(item.tag)
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.label,
                                tint = palette.accentPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = palette.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    repeat(3 - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun SmartShortcutsCard(
    onQuickPrompt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val shortcuts = listOf(
        Triple("Daily Briefing", "Weather, agenda & headlines", "Give me my morning briefing now.") to Icons.Rounded.AutoAwesome,
        Triple("Call Me in 5 Min", "Schedule a voice check-in", "Call me in 5 minutes for a check-in.") to Icons.Rounded.Call,
        Triple("Play Focus Music", "Launch Spotify focus mix", "Play focus playlist on Spotify") to Icons.Rounded.MusicNote,
        Triple("Plan My Day", "Review open tasks & schedule", "Review my open tasks and help me plan today.") to Icons.Rounded.Schedule
    )

    CosmicGlassCard(modifier = modifier, contentPadding = 12) {
        Text(
            text = "SMART SHORTCUTS",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            shortcuts.forEach { (meta, icon) ->
                val (title, subtitle, prompt) = meta
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surfaceElevated.copy(alpha = 0.72f))
                        .border(1.dp, palette.border.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                        .clickable { onQuickPrompt(prompt) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accentSecondary.copy(alpha = 0.22f))
                            .border(1.dp, palette.accentPrimary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    ) {
                        Icon(icon, contentDescription = null, tint = palette.accentPrimary, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun GreetingWaveformCard(
    greeting: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    CosmicGlassCard(modifier = modifier, contentPadding = 14) {
        Text(
            text = greeting,
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "What would you like to accomplish today?",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val count = 34
            val barW = 2.4.dp.toPx()
            val step = (size.width - barW) / (count - 1)
            for (i in 0 until count) {
                val frac = i.toFloat() / count
                val env = sin(frac * Math.PI).toFloat()
                val amp = 0.25f + 0.75f * abs(sin(i * 0.65f))
                val h = (size.height * env * amp).coerceIn(3.dp.toPx(), size.height)
                drawRoundRect(
                    color = if (i % 4 == 0) palette.accentTertiary.copy(alpha = 0.75f)
                    else palette.accentPrimary.copy(alpha = 0.65f),
                    topLeft = Offset(i * step, (size.height - h) / 2f),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                )
            }
        }
    }
}

@Composable
fun TodayScheduleCard(
    calls: List<ScheduledCallEntity>,
    tasks: List<TaskEntity>,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    CosmicGlassCard(modifier = modifier, contentPadding = 14) {
        Text(
            text = "TODAY'S SCHEDULE",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        val openTasks = tasks.filter { !it.isCompleted }.take(3)
        val activeCalls = calls.filter { it.isEnabled }.take(2)
        if (openTasks.isEmpty() && activeCalls.isEmpty()) {
            Text(
                text = "Clear horizon, Sir. No pending calls or tasks.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                activeCalls.forEach { call ->
                    val timeLabel = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(call.triggerAtMillis))
                    ScheduleRow(timeOrTag = timeLabel, title = call.title, badge = "CALL", accent = palette.accentPrimary)
                }
                openTasks.forEach { task ->
                    ScheduleRow(timeOrTag = task.priority.uppercase(), title = task.title, badge = "TASK", accent = palette.accentTertiary)
                }
            }
        }
    }
}

@Composable
private fun ScheduleRow(
    timeOrTag: String,
    title: String,
    badge: String,
    accent: Color
) {
    val palette = LocalJarvisPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated.copy(alpha = 0.76f))
            .border(1.dp, palette.border.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = timeOrTag,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = accent
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
    }
}

@Composable
fun ConnectedDevicesCard(
    telemetry: DeviceTelemetry,
    devices: List<SmartDeviceEntity>,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    CosmicGlassCard(modifier = modifier, contentPadding = 14) {
        Text(
            text = "CONNECTED DEVICES",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            DeviceStatusRow(
                icon = Icons.Rounded.PhoneAndroid,
                name = "This Device",
                status = "${telemetry.batteryPercent}%",
                isActive = true
            )
            devices.take(3).forEach { dev ->
                DeviceStatusRow(
                    icon = Icons.Rounded.Devices,
                    name = dev.name,
                    status = if (dev.isOn) "Active" else "Standby",
                    isActive = dev.isOn
                )
            }
        }
    }
}

@Composable
private fun DeviceStatusRow(
    icon: ImageVector,
    name: String,
    status: String,
    isActive: Boolean
) {
    val palette = LocalJarvisPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated.copy(alpha = 0.72f))
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Icon(icon, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (isActive) HudGreen else HudAmber)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(text = status, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
    }
}

@Composable
fun CompactStatusDeck(
    telemetry: DeviceTelemetry,
    weather: WeatherResult?,
    modeLabel: String,
    onBriefing: () -> Unit,
    onCall: () -> Unit,
    onVision: () -> Unit,
    onMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface.copy(alpha = 0.88f))
            .border(1.dp, palette.border, RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = telemetry.formattedTime,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = palette.accentPrimary
            )
            weather?.let { w ->
                Text(
                    text = "${w.temperatureCelsius.toInt()}°C",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (telemetry.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    contentDescription = null,
                    tint = if (telemetry.batteryPercent <= 15) HudRed else HudGreen,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text("${telemetry.batteryPercent}%", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            MiniActionIcon(Icons.Rounded.AutoAwesome, "Briefing", "hud_briefing_chip", onBriefing)
            MiniActionIcon(Icons.Rounded.Call, "Call Jarvis", "hud_call_jarvis_chip", onCall)
            MiniActionIcon(Icons.Rounded.Videocam, "Live Vision", "hud_live_cam_chip", onVision)
            MiniActionIcon(Icons.Rounded.Tune, modeLabel, "hud_mode_chip", onMode)
        }
    }
}

@Composable
private fun MiniActionIcon(
    icon: ImageVector,
    cd: String,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(36.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.accentPrimary.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Icon(icon, contentDescription = cd, tint = palette.accentPrimary, modifier = Modifier.size(16.dp))
    }
}
