package com.urunkarpm.drawer.feature.todo.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.urunkarpm.drawer.core.designsystem.animation.rememberMotionEnabled
import kotlin.math.roundToInt

// ponytail: clean Compose Canvas donut chart for task breakdown; eliminates 260 lines of complex glass reflection math.
@Composable
fun LiquidGlassPieChart(
    completedCount: Int,
    pendingOnTrackCount: Int,
    overdueOrStaleCount: Int,
    modifier: Modifier = Modifier,
    size: Dp = 200.dp,
    strokeWidth: Dp = 24.dp
) {
    val total = (completedCount + pendingOnTrackCount + overdueOrStaleCount).coerceAtLeast(0)
    val completedColor = Color(0xFF10B981) // Green
    val pendingColor = Color(0xFF3B82F6)   // Blue
    val overdueColor = Color(0xFFEF4444)   // Red
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)

    val percent = if (total > 0) ((completedCount.toFloat() / total) * 100).roundToInt() else 0
    val motionEnabled = rememberMotionEnabled()
    val sweepProgress = remember { Animatable(if (motionEnabled) 0f else 1f) }

    LaunchedEffect(motionEnabled) {
        if (!motionEnabled) {
            sweepProgress.snapTo(1f)
        } else if (sweepProgress.value < 1f) {
            sweepProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
            )
        }
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(strokePx / 2f, strokePx / 2f)
            val progress = sweepProgress.value.coerceIn(0f, 1f)

            if (total == 0) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            } else {
                drawArc(
                    color = trackColor.copy(alpha = 0.25f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                val activeSegmentCount = listOf(completedCount, pendingOnTrackCount, overdueOrStaleCount).count { it > 0 }
                val strokeCap = if (activeSegmentCount > 1) StrokeCap.Butt else StrokeCap.Round
                var startAngle = -90f
                val sweepCompleted = (completedCount.toFloat() / total) * 360f * progress
                val sweepPending = (pendingOnTrackCount.toFloat() / total) * 360f * progress
                val sweepOverdue = (overdueOrStaleCount.toFloat() / total) * 360f * progress

                if (sweepCompleted > 0f) {
                    drawArc(
                        color = completedColor,
                        startAngle = startAngle,
                        sweepAngle = sweepCompleted,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = strokeCap)
                    )
                    startAngle += sweepCompleted
                }

                if (sweepPending > 0f) {
                    drawArc(
                        color = pendingColor,
                        startAngle = startAngle,
                        sweepAngle = sweepPending,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = strokeCap)
                    )
                    startAngle += sweepPending
                }

                if (sweepOverdue > 0f) {
                    drawArc(
                        color = overdueColor,
                        startAngle = startAngle,
                        sweepAngle = sweepOverdue,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = strokeCap)
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedPercentageText(
                percent = percent,
                progressProvider = { sweepProgress.value }
            )
            Text(
                text = "completed",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AnimatedPercentageText(
    percent: Int,
    progressProvider: () -> Float
) {
    val displayedPercent by remember(percent) {
        derivedStateOf { (percent * progressProvider()).roundToInt().coerceIn(0, 100) }
    }
    Text(
        text = "$displayedPercent%",
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface
    )
}
