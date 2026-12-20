package com.urunkarpm.drawer.feature.home.component

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.urunkarpm.drawer.core.designsystem.theme.LocalHeaderFontFamily
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val CardCornerRadius = 16.dp
private const val GRAPH_MIN_SCALE_BPS = 32f * 1024f // 32 KB/s floor so idle noise stays flat

internal fun computeAutoScaleMaxBps(seriesA: List<Float>, seriesB: List<Float>): Float {
    val peakA = seriesA.maxOrNull() ?: 0f
    val peakB = seriesB.maxOrNull() ?: 0f
    val peak = maxOf(peakA, peakB)
    return (peak * 1.2f).coerceAtLeast(GRAPH_MIN_SCALE_BPS)
}

/**
 * Expanded Hardware Analytics dashboard shown when the user taps the Duo Status Icon.
 * Displays real-time system telemetry across three structured sections:
 * 1. Capacity: Storage, RAM, Data transferred, and Battery SOC rings.
 * 2. Processor & Thermal: Semicircular CPU Clock Speed and Temperature gauges.
 * 3. Real-Time Performance: Step counter and dual-series scrolling graph for Network Activity.
 */
@Composable
fun HardwareAnalyticsContent(
    status: DuoSystemStatus,
    analytics: HardwareAnalyticsSnapshot,
    expandProgress: Float,
    isDarkSurface: Boolean,
    isMonochrome: Boolean,
    reduceMotion: Boolean,
    cardTitleColor: Color,
    cardSubtextColor: Color,
    cardTertiaryColor: Color,
    cardTileBackground: Color,
    cardTileBorder: Color,
    cardAccentColor: Color,
    cardChargingGreen: Color,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val headerFont = LocalHeaderFontFamily.current

    // Theme-harmonized semantic palette
    val scheme = MaterialTheme.colorScheme
    val storageStart = if (isMonochrome) Color(0xFF9CA3AF) else cardAccentColor
    val storageEnd = if (isMonochrome) Color(0xFFD1D5DB) else cardAccentColor.copy(alpha = 0.72f)
    val ramStart = if (isMonochrome) Color(0xFF9CA3AF) else scheme.secondary
    val ramEnd = if (isMonochrome) Color(0xFFD1D5DB) else scheme.secondary.copy(alpha = 0.72f)
    val dataStart = if (isMonochrome) Color(0xFF9CA3AF) else scheme.tertiary
    val dataEnd = if (isMonochrome) Color(0xFFD1D5DB) else scheme.tertiary.copy(alpha = 0.72f)

    val coolColor = if (isMonochrome) Color(0xFFB0B0B0) else Color(0xFF38BDF8)
    val normalColor = if (isMonochrome) Color(0xFFA0A0A0) else cardChargingGreen
    val warmColor = if (isMonochrome) Color(0xFF8C8C8C) else Color(0xFFFBBF24)
    val hotColor = if (isMonochrome) Color(0xFF707070) else Color(0xFFEF4444)

    val stepColor = if (isMonochrome) Color(0xFF9CA3AF) else cardAccentColor
    val netDownColor = if (isMonochrome) Color(0xFFD1D5DB) else cardAccentColor
    val netUpColor = if (isMonochrome) Color(0xFF9CA3AF) else scheme.tertiary

    val stepPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Permission state is re-checked on the next 1s telemetry sample.
    }

    val ringTrackColor = if (isDarkSurface) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.08f)
    val subtleSurfacePill = if (isDarkSurface) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    val gridLineColor = if (isDarkSurface) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.06f)

    val isReady = analytics.hasSampled

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = ((expandProgress - 0.16f) / 0.84f).coerceIn(0f, 1f)
            }
    ) {
        val useScrollFallback = maxHeight < 410.dp
        val columnModifier = Modifier
            .fillMaxSize()
            .then(if (useScrollFallback) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp)

        Column(
            modifier = columnModifier,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ── Top Header: Title + Accessible Close Button ──
            DashboardHeader(
                titleColor = cardTitleColor,
                pillBackground = subtleSurfacePill,
                expandProgress = expandProgress,
                reduceMotion = reduceMotion,
                onClose = onClose
            )

            // ── Section 1: Capacity Rings (Storage, RAM, Data, Battery) ──
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CardCornerRadius))
                    .background(cardTileBackground)
                    .border(0.75.dp, cardTileBorder, RoundedCornerShape(CardCornerRadius))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Capacity",
                    fontFamily = headerFont,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cardTitleColor
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val storageAvailable = isReady && analytics.storageTotalBytes > 0L
                    CapacityRingItem(
                        label = "Storage",
                        percentText = if (storageAvailable) "${(analytics.storageFraction * 100f).roundToInt()}%" else "--",
                        detailText = if (storageAvailable) formatGbPair(analytics.storageUsedBytes, analytics.storageTotalBytes) else "--",
                        fraction = if (storageAvailable) analytics.storageFraction else 0f,
                        trackColor = ringTrackColor,
                        startColor = storageStart,
                        endColor = storageEnd,
                        titleColor = cardTitleColor,
                        subtextColor = cardSubtextColor,
                        reduceMotion = reduceMotion,
                        modifier = Modifier.weight(1f)
                    )

                    val ramAvailable = isReady && analytics.ramTotalBytes > 0L
                    CapacityRingItem(
                        label = "RAM",
                        percentText = if (ramAvailable) "${(analytics.ramFraction * 100f).roundToInt()}%" else "--",
                        detailText = if (ramAvailable) formatGbPair(analytics.ramUsedBytes, analytics.ramTotalBytes) else "--",
                        fraction = if (ramAvailable) analytics.ramFraction else 0f,
                        trackColor = ringTrackColor,
                        startColor = ramStart,
                        endColor = ramEnd,
                        titleColor = cardTitleColor,
                        subtextColor = cardSubtextColor,
                        reduceMotion = reduceMotion,
                        modifier = Modifier.weight(1f)
                    )

                    // TrafficStats reports total bytes since boot with no maximum cap; avoid fabricating a fake percentage.
                    val dataAvailable = isReady && analytics.dataUsageSupported
                    CapacityRingItem(
                        label = "Data",
                        percentText = if (dataAvailable) "Used" else if (!isReady) "--" else "N/A",
                        detailText = if (dataAvailable) formatBytesCompact(analytics.dataUsageBytes) else if (!isReady) "--" else "N/A",
                        fraction = 0f,
                        trackColor = ringTrackColor,
                        startColor = dataStart,
                        endColor = dataEnd,
                        titleColor = cardTitleColor,
                        subtextColor = cardSubtextColor,
                        reduceMotion = reduceMotion,
                        modifier = Modifier.weight(1f)
                    )

                    val batteryPercent = status.batteryPercent.coerceIn(0, 100)
                    val batteryColorStart = when {
                        status.isCharging -> cardChargingGreen
                        batteryPercent <= 15 -> hotColor
                        batteryPercent <= 25 -> warmColor
                        else -> normalColor
                    }
                    val batteryColorEnd = batteryColorStart.copy(alpha = 0.72f)
                    val batteryDetail = when {
                        status.isCharging && status.chargingWatts != null ->
                            String.format(Locale.US, "%.1f W", status.chargingWatts)
                        status.isCharging -> "Charging"
                        else -> "On battery"
                    }
                    CapacityRingItem(
                        label = "Battery",
                        percentText = "$batteryPercent%",
                        detailText = batteryDetail,
                        fraction = batteryPercent / 100f,
                        trackColor = ringTrackColor,
                        startColor = batteryColorStart,
                        endColor = batteryColorEnd,
                        titleColor = if (status.isCharging) cardChargingGreen else cardTitleColor,
                        subtextColor = cardSubtextColor,
                        reduceMotion = reduceMotion,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // ── Section 2: Clock Speed & Temperature ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CpuClockGaugeCard(
                    currentClockMhz = analytics.cpuClockMhz,
                    maxClockMhz = analytics.cpuMaxClockMhz,
                    isReady = isReady,
                    cardBackground = cardTileBackground,
                    cardBorder = cardTileBorder,
                    titleColor = cardTitleColor,
                    subtextColor = cardSubtextColor,
                    trackColor = ringTrackColor,
                    coolColor = coolColor,
                    warmColor = warmColor,
                    hotColor = hotColor,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.weight(1f)
                )

                CpuTempGaugeCard(
                    tempCelsius = analytics.cpuTempCelsius,
                    isAvailable = isReady && analytics.cpuTempAvailable,
                    cardBackground = cardTileBackground,
                    cardBorder = cardTileBorder,
                    titleColor = cardTitleColor,
                    subtextColor = cardSubtextColor,
                    trackColor = ringTrackColor,
                    coolColor = coolColor,
                    normalColor = normalColor,
                    warmColor = warmColor,
                    hotColor = hotColor,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.weight(1f)
                )
            }

            // ── Section 3: Real-Time Performance (Steps & Network Activity) ──
            val perfSectionModifier = if (useScrollFallback) {
                Modifier
                    .fillMaxWidth()
                    .height(142.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            }

            Row(
                modifier = perfSectionModifier,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StepsCard(
                    stepCount = analytics.stepCount,
                    isSupported = !isReady || analytics.stepSensorSupported,
                    hasPermission = analytics.stepPermissionGranted,
                    isReady = isReady,
                    cardBackground = cardTileBackground,
                    cardBorder = cardTileBorder,
                    accentColor = stepColor,
                    titleColor = cardTitleColor,
                    subtextColor = cardSubtextColor,
                    tertiaryColor = cardTertiaryColor,
                    onRequestPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            stepPermissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                )

                ScrollingPerformanceCard(
                    title = "Network Activity",
                    isSupported = !isReady || analytics.dataUsageSupported,
                    isReady = isReady,
                    primaryLabel = "↓",
                    primarySpeedBps = analytics.netDownloadBytesPerSec,
                    primaryHistory = analytics.netDownloadHistoryBps,
                    primaryColor = netDownColor,
                    secondaryLabel = "↑",
                    secondarySpeedBps = analytics.netUploadBytesPerSec,
                    secondaryHistory = analytics.netUploadHistoryBps,
                    secondaryColor = netUpColor,
                    cardBackground = cardTileBackground,
                    cardBorder = cardTileBorder,
                    gridColor = gridLineColor,
                    titleColor = cardTitleColor,
                    subtextColor = cardSubtextColor,
                    tertiaryColor = cardTertiaryColor,
                    reduceMotion = reduceMotion,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun DashboardHeader(
    titleColor: Color,
    pillBackground: Color,
    expandProgress: Float,
    reduceMotion: Boolean,
    onClose: () -> Unit
) {
    val headerFont = LocalHeaderFontFamily.current
    val closeInteraction = remember { MutableInteractionSource() }
    val isClosePressed by closeInteraction.collectIsPressedAsState()
    val closeScale by animateFloatAsState(
        targetValue = if (isClosePressed && !reduceMotion) 0.90f else 1f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
        label = "closeButtonScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = ((expandProgress - 0.16f) / 0.65f).coerceIn(0f, 1f)
                if (!reduceMotion) {
                    translationY = (1f - ((expandProgress - 0.16f) / 0.84f).coerceIn(0f, 1f)) * -6f
                }
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Analytics",
            fontFamily = headerFont,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = titleColor,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Box(
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    scaleX = closeScale
                    scaleY = closeScale
                }
                .clip(CircleShape)
                .background(pillBackground)
                .clickable(
                    interactionSource = closeInteraction,
                    indication = androidx.compose.material3.ripple(bounded = true, radius = 18.dp),
                    role = Role.Button,
                    onClickLabel = "Close analytics",
                    onClick = onClose
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close",
                tint = titleColor.copy(alpha = 0.88f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun CapacityRingItem(
    label: String,
    percentText: String,
    detailText: String,
    fraction: Float,
    trackColor: Color,
    startColor: Color,
    endColor: Color,
    titleColor: Color,
    subtextColor: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val animatedFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 420),
        label = "capacityRing"
    )

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier.size(54.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeW = 5.dp.toPx()
                val diameter = size.minDimension - strokeW
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                val sweep = (animatedFraction * 360f).coerceIn(0f, 360f)
                if (sweep > 1f) {
                    drawArc(
                        brush = Brush.linearGradient(listOf(startColor, endColor)),
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
            }

            Text(
                text = percentText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = subtextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = detailText,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = titleColor.copy(alpha = 0.90f),
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CpuClockGaugeCard(
    currentClockMhz: Float,
    maxClockMhz: Float,
    isReady: Boolean,
    cardBackground: Color,
    cardBorder: Color,
    titleColor: Color,
    subtextColor: Color,
    trackColor: Color,
    coolColor: Color,
    warmColor: Color,
    hotColor: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val safeMax = maxClockMhz.coerceAtLeast(0f)
    val available = isReady && (currentClockMhz > 0f || safeMax > 0f)
    val targetClock = if (safeMax > 0f) currentClockMhz.coerceIn(0f, safeMax) else currentClockMhz.coerceAtLeast(0f)
    val animatedClockMhz by animateFloatAsState(
        targetValue = if (available) targetClock else 0f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 420),
        label = "cpuClockSweep"
    )
    val fraction = if (available) computeCpuRpmFraction(animatedClockMhz, safeMax) else 0f

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(CardCornerRadius))
            .background(cardBackground)
            .border(0.75.dp, cardBorder, RoundedCornerShape(CardCornerRadius))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Clock Speed",
                fontFamily = LocalHeaderFontFamily.current,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            SemicircularGaugeCanvas(
                fraction = fraction,
                trackColor = trackColor,
                gradientColors = listOf(coolColor, warmColor, hotColor),
                indicatorColor = if (fraction >= 0.85f) hotColor else titleColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 2.dp)
            ) {
                Text(
                    text = if (available) formatClockSpeed(animatedClockMhz) else "--",
                    fontFamily = LocalHeaderFontFamily.current,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
                Text(
                    text = if (available && safeMax > 0f) "Max ${formatClockSpeed(safeMax)}" else "Unavailable",
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = subtextColor,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CpuTempGaugeCard(
    tempCelsius: Float,
    isAvailable: Boolean,
    cardBackground: Color,
    cardBorder: Color,
    titleColor: Color,
    subtextColor: Color,
    trackColor: Color,
    coolColor: Color,
    normalColor: Color,
    warmColor: Color,
    hotColor: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val animatedTemp by animateFloatAsState(
        targetValue = if (isAvailable) tempCelsius.coerceIn(10f, 105f) else 20f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 420),
        label = "cpuTempSweep"
    )

    val tempState = classifyTemperatureState(if (isAvailable) tempCelsius else null)
    val targetStateColor = when (tempState) {
        TemperatureState.COOL -> coolColor
        TemperatureState.NORMAL -> normalColor
        TemperatureState.WARM -> warmColor
        TemperatureState.HOT -> hotColor
        TemperatureState.UNAVAILABLE -> subtextColor
    }
    val stateColor by animateColorAsState(
        targetValue = targetStateColor,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 320),
        label = "cpuTempStateColor"
    )

    // Map 20°C..85°C to 0..1
    val fraction = if (isAvailable) ((animatedTemp - 20f) / 65f).coerceIn(0.03f, 1f) else 0f

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(CardCornerRadius))
            .background(cardBackground)
            .border(0.75.dp, cardBorder, RoundedCornerShape(CardCornerRadius))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Temperature",
                fontFamily = LocalHeaderFontFamily.current,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            SemicircularGaugeCanvas(
                fraction = fraction,
                trackColor = trackColor,
                gradientColors = listOf(coolColor, normalColor, warmColor, hotColor),
                indicatorColor = stateColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(bottom = 2.dp)
            ) {
                Text(
                    text = if (isAvailable) "${animatedTemp.roundToInt()}°C" else "--°C",
                    fontFamily = LocalHeaderFontFamily.current,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
                Text(
                    text = tempState.label,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = stateColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SemicircularGaugeCanvas(
    fraction: Float,
    trackColor: Color,
    gradientColors: List<Color>,
    indicatorColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeW = 7.dp.toPx()
        val maxRadiusW = (size.width - strokeW * 2f) / 2f
        val maxRadiusH = size.height - strokeW
        val arcRadius = minOf(maxRadiusW, maxRadiusH).coerceAtLeast(16.dp.toPx())
        val cx = size.width / 2f
        val cy = size.height - strokeW * 0.65f
        val topLeft = Offset(cx - arcRadius, cy - arcRadius)
        val arcSize = Size(arcRadius * 2f, arcRadius * 2f)

        // Base semicircular track (180° -> 360°)
        drawArc(
            color = trackColor,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )

        val clamped = fraction.coerceIn(0f, 1f)
        if (clamped > 0.01f) {
            drawArc(
                brush = Brush.horizontalGradient(
                    colors = gradientColors,
                    startX = cx - arcRadius,
                    endX = cx + arcRadius
                ),
                startAngle = 180f,
                sweepAngle = 180f * clamped,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )

            val angleRad = Math.toRadians((180f + 180f * clamped).toDouble())
            val dotX = cx + arcRadius * cos(angleRad).toFloat()
            val dotY = cy + arcRadius * sin(angleRad).toFloat()
            drawCircle(
                color = indicatorColor,
                radius = strokeW * 0.42f,
                center = Offset(dotX, dotY)
            )
        }
    }
}

@Composable
private fun StepsCard(
    stepCount: Long?,
    isSupported: Boolean,
    hasPermission: Boolean,
    isReady: Boolean,
    cardBackground: Color,
    cardBorder: Color,
    accentColor: Color,
    titleColor: Color,
    subtextColor: Color,
    tertiaryColor: Color,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(CardCornerRadius))
            .background(cardBackground)
            .border(0.75.dp, cardBorder, RoundedCornerShape(CardCornerRadius))
            .then(
                if (!hasPermission) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = "Grant activity recognition permission",
                        onClick = onRequestPermission
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Steps",
                fontFamily = LocalHeaderFontFamily.current,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = when {
                    !hasPermission -> "Permission"
                    !isSupported -> "N/A"
                    else -> "Today"
                },
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                color = tertiaryColor,
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            when {
                !hasPermission -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Tap to allow",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor
                        )
                        Text(
                            text = "Activity access",
                            fontSize = 9.5.sp,
                            color = subtextColor
                        )
                    }
                }
                !isSupported -> {
                    Text(
                        text = "Sensor unavailable",
                        fontSize = 10.sp,
                        color = subtextColor
                    )
                }
                else -> {
                    Text(
                        text = if (isReady && stepCount != null) formatStepCount(stepCount) else "--",
                        fontFamily = LocalHeaderFontFamily.current,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = titleColor,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ScrollingPerformanceCard(
    title: String,
    isSupported: Boolean,
    isReady: Boolean,
    primaryLabel: String,
    primarySpeedBps: Float,
    primaryHistory: List<Float>,
    primaryColor: Color,
    secondaryLabel: String,
    secondarySpeedBps: Float,
    secondaryHistory: List<Float>,
    secondaryColor: Color,
    cardBackground: Color,
    cardBorder: Color,
    gridColor: Color,
    titleColor: Color,
    subtextColor: Color,
    tertiaryColor: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val targetScaleMax = remember(primaryHistory, secondaryHistory) {
        computeAutoScaleMaxBps(primaryHistory, secondaryHistory)
    }
    val animatedScaleMax by animateFloatAsState(
        targetValue = targetScaleMax,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 380),
        label = "perfScaleMax"
    )

    val primaryPath = remember { Path() }
    val primaryFillPath = remember { Path() }
    val secondaryPath = remember { Path() }
    val secondaryFillPath = remember { Path() }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(CardCornerRadius))
            .background(cardBackground)
            .border(0.75.dp, cardBorder, RoundedCornerShape(CardCornerRadius))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontFamily = LocalHeaderFontFamily.current,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (!isSupported) "N/A" else formatThroughput(animatedScaleMax),
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                color = tertiaryColor,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            if (!isSupported) {
                Text(
                    text = "Sensor unavailable",
                    fontSize = 10.sp,
                    color = subtextColor
                )
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val h = size.height
                    val w = size.width
                    // Subtle reference gridlines
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, h * 0.5f),
                        end = Offset(w, h * 0.5f),
                        strokeWidth = 0.8.dp.toPx()
                    )
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, h - 1.dp.toPx()),
                        end = Offset(w, h - 1.dp.toPx()),
                        strokeWidth = 0.8.dp.toPx()
                    )

                    val safeScale = animatedScaleMax.coerceAtLeast(1f)
                    val topPad = 3.dp.toPx()
                    val usableH = (h - topPad - 2.dp.toPx()).coerceAtLeast(4f)

                    fun drawSeries(
                        samples: List<Float>,
                        linePath: Path,
                        fillPath: Path,
                        color: Color
                    ) {
                        if (samples.size < 2) return
                        linePath.reset()
                        fillPath.reset()

                        val windowCount = samples.size.coerceAtLeast(2)
                        val stepX = w / (windowCount - 1)
                        var lastX = 0f
                        var lastY = h

                        samples.forEachIndexed { idx, value ->
                            val x = idx * stepX
                            val norm = (value / safeScale).coerceIn(0f, 1f)
                            val y = h - 2.dp.toPx() - (norm * usableH)
                            if (idx == 0) {
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, h)
                                fillPath.lineTo(x, y)
                            } else {
                                val prevX = (idx - 1) * stepX
                                val prevNorm = (samples[idx - 1] / safeScale).coerceIn(0f, 1f)
                                val prevY = h - 2.dp.toPx() - (prevNorm * usableH)
                                val midX = (prevX + x) * 0.5f
                                linePath.cubicTo(midX, prevY, midX, y, x, y)
                                fillPath.cubicTo(midX, prevY, midX, y, x, y)
                            }
                            lastX = x
                            lastY = y
                        }
                        fillPath.lineTo(lastX, h)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(color.copy(alpha = 0.22f), Color.Transparent)
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = color,
                            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawCircle(
                            color = color,
                            radius = 2.2.dp.toPx(),
                            center = Offset(lastX, lastY)
                        )
                    }

                    drawSeries(secondaryHistory, secondaryPath, secondaryFillPath, secondaryColor)
                    drawSeries(primaryHistory, primaryPath, primaryFillPath, primaryColor)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpeedReadout(
                badge = primaryLabel,
                badgeColor = primaryColor,
                speedText = if (!isReady || !isSupported) "--" else formatThroughput(primarySpeedBps),
                titleColor = titleColor
            )
            SpeedReadout(
                badge = secondaryLabel,
                badgeColor = secondaryColor,
                speedText = if (!isReady || !isSupported) "--" else formatThroughput(secondarySpeedBps),
                titleColor = titleColor
            )
        }
    }
}

@Composable
private fun SpeedReadout(
    badge: String,
    badgeColor: Color,
    speedText: String,
    titleColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(badgeColor)
        )
        Text(
            text = badge,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            color = badgeColor
        )
        Spacer(modifier = Modifier.width(1.dp))
        Text(
            text = speedText,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor,
            style = TextStyle(fontFeatureSettings = "tnum"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
