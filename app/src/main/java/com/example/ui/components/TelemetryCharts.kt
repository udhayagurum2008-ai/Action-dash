package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.format.TimeFormatters
import com.example.ui.theme.CategoryPalette
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.PrecisionCyan
import com.example.ui.theme.TabularCompactStyle
import com.example.ui.theme.TabularMetricStyle
import com.example.ui.viewmodel.CategoryBreakdownRow
import com.example.ui.viewmodel.TrendDayPoint

/**
 * Interactive 24-hour screen-time bar chart.
 * Tapping any hour bar selects/deselects that exact hour and filters the app list below.
 */
@Composable
fun HourlyActivityBarChart(
    hourlyMs: LongArray,
    selectedHour: Int?,
    onHourSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val maxVal = hourlyMs.maxOrNull()?.coerceAtLeast(5L * 60_000L) ?: (60L * 60_000L)
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(152.dp)
                .testTag("hourly_activity_chart")
                .semantics {
                    contentDescription = "Interactive 24-hour screen time bar chart. Tap any hour bar to filter apps."
                }
                .pointerInput(hourlyMs) {
                    detectTapGestures { offset ->
                        if (size.width > 0) {
                            val hour = ((offset.x / size.width) * 24f).toInt().coerceIn(0, 23)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onHourSelected(hour)
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val barSlot = size.width / 24f
                val barWidth = (barSlot * 0.56f).coerceAtLeast(4f)
                val chartHeight = size.height - 16f

                // Subtle horizontal baseline & midpoint gridlines
                drawLine(
                    color = outline.copy(alpha = 0.45f),
                    start = Offset(0f, chartHeight),
                    end = Offset(size.width, chartHeight),
                    strokeWidth = 1.5f
                )
                drawLine(
                    color = outline.copy(alpha = 0.25f),
                    start = Offset(0f, chartHeight * 0.5f),
                    end = Offset(size.width, chartHeight * 0.5f),
                    strokeWidth = 1f
                )

                for (hour in 0 until 24) {
                    val value = hourlyMs.getOrElse(hour) { 0L }
                    val ratio = (value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                    val barHeight = if (value > 0L) (ratio * (chartHeight - 10f)).coerceAtLeast(8f) else 4f
                    val left = hour * barSlot + (barSlot - barWidth) / 2f
                    val top = chartHeight - barHeight

                    val isSelected = selectedHour == hour
                    val isDimmed = selectedHour != null && !isSelected

                    val brush = when {
                        isSelected -> Brush.verticalGradient(listOf(primary, secondary))
                        value <= 0L -> Brush.verticalGradient(listOf(surfaceVariant, surfaceVariant))
                        isDimmed -> Brush.verticalGradient(
                            listOf(primary.copy(alpha = 0.22f), secondary.copy(alpha = 0.16f))
                        )
                        else -> Brush.verticalGradient(
                            listOf(primary.copy(alpha = 0.92f), secondary.copy(alpha = 0.65f))
                        )
                    }

                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )

                    if (isSelected) {
                        drawCircle(
                            color = primary,
                            radius = 3.5f,
                            center = Offset(left + barWidth / 2f, size.height - 5f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("00", "04", "08", "12", "16", "20", "23").forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Color-coded Category Donut Ring with tabular center readout and interactive legend.
 */
@Composable
fun CategoryDonutChart(
    categories: List<CategoryBreakdownRow>,
    totalMs: Long,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val animatedSweep by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 220f),
        label = "donutSweep"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(132.dp)
                .semantics { contentDescription = "Category usage donut chart" },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 18.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )

                var startAngle = -90f
                val gapDegrees = if (categories.size > 1) 3.5f else 0f
                for (row in categories) {
                    val rawSweep = (row.share * 360f * animatedSweep)
                    val sweep = (rawSweep - gapDegrees).coerceAtLeast(2f)
                    drawArc(
                        color = CategoryPalette.colorFor(row.category),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                    )
                    startAngle += rawSweep
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = TimeFormatters.formatDurationCompact(totalMs),
                    style = TabularMetricStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Apps",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(20.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (categories.isEmpty()) {
                Text(
                    text = "No foreground app activity recorded in this window.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                categories.take(5).forEach { cat ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                modifier = Modifier.size(9.dp),
                                shape = MaterialTheme.shapes.extraSmall,
                                color = CategoryPalette.colorFor(cat.category)
                            ) {}
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = cat.category,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${TimeFormatters.formatDurationCompact(cat.durationMs)} · ${(cat.share * 100).toInt()}%",
                            style = TabularCompactStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * 30-day usage trend area + line chart for Insights and Per-App Detail screens.
 */
@Composable
fun TrendSparklineChart(
    points: List<TrendDayPoint>,
    accentColor: Color = ElectricMint,
    modifier: Modifier = Modifier
) {
    val maxMs = points.maxOfOrNull { it.screenOnMs }?.coerceAtLeast(10L * 60_000L) ?: (60L * 60_000L)
    val outline = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(128.dp)
                .semantics { contentDescription = "30-day screen time trend chart" }
        ) {
            if (points.isEmpty()) return@Canvas
            val n = points.size
            val stepX = if (n > 1) size.width / (n - 1).toFloat() else size.width
            val chartHeight = size.height - 12f

            // Reference lines
            drawLine(
                color = outline.copy(alpha = 0.4f),
                start = Offset(0f, chartHeight),
                end = Offset(size.width, chartHeight),
                strokeWidth = 1f
            )
            drawLine(
                color = outline.copy(alpha = 0.25f),
                start = Offset(0f, chartHeight * 0.5f),
                end = Offset(size.width, chartHeight * 0.5f),
                strokeWidth = 1f
            )

            val linePath = Path()
            val fillPath = Path()

            points.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val ratio = (pt.screenOnMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f)
                val y = chartHeight - (ratio * (chartHeight - 10f))
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, chartHeight)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
                if (idx == n - 1) {
                    fillPath.lineTo(x, chartHeight)
                    fillPath.close()
                }
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.02f))
                )
            )
            drawPath(
                path = linePath,
                color = accentColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Highlight latest day dot
            val lastIdx = n - 1
            val lastX = lastIdx * stepX
            val lastRatio = (points.last().screenOnMs.toFloat() / maxMs.toFloat()).coerceIn(0f, 1f)
            val lastY = chartHeight - (lastRatio * (chartHeight - 10f))
            drawCircle(color = accentColor, radius = 4.5.dp.toPx(), center = Offset(lastX, lastY))
            drawCircle(color = PrecisionCyan.copy(alpha = 0.35f), radius = 9.dp.toPx(), center = Offset(lastX, lastY))
        }

        if (points.size >= 3) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = points.first().label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = points[points.size / 2].label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Today",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor
                )
            }
        }
    }
}
