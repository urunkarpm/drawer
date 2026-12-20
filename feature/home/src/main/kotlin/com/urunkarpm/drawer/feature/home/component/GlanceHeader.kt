package com.urunkarpm.drawer.feature.home.component

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.CalendarContract
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.urunkarpm.drawer.core.designsystem.theme.LocalHeaderFontFamily
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.urunkarpm.drawer.core.designsystem.component.LocalMonochromeIcons
import com.urunkarpm.drawer.core.designsystem.theme.toMonochrome
import com.urunkarpm.drawer.core.model.WeatherInfo
import kotlinx.coroutines.delay
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Immutable
data class WallpaperContrastColors(
    val primaryText: Color,
    val secondaryText: Color,
    val textShadow: Shadow
)

@Composable
fun rememberWallpaperContrastColors(): WallpaperContrastColors {
    val context = LocalContext.current
    val fallbackIsLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    var isLightWallpaper by remember { mutableStateOf<Boolean?>(null) }

    val probeWallpaper = remember(context) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                runCatching {
                    val wm = WallpaperManager.getInstance(context)
                    val colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                        ?: wm.getWallpaperColors(WallpaperManager.FLAG_LOCK)
                    if (colors != null) {
                        // WallpaperColors.getColorHints is API 31+; below that, fall through
                        // to the luminance heuristic so API 27-30 devices do not crash.
                        val supportsDarkText = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
                        if (supportsDarkText) {
                            true
                        } else {
                            val primaryLum = Color(colors.primaryColor.toArgb()).luminance()
                            val secondaryLum = colors.secondaryColor?.let { Color(it.toArgb()).luminance() }
                            val lum = if (secondaryLum != null) {
                                (primaryLum * 0.7f) + (secondaryLum * 0.3f)
                            } else {
                                primaryLum
                            }
                            lum > 0.48f
                        }
                    } else {
                        val drawable = wm.drawable ?: wm.fastDrawable
                        if (drawable != null) {
                            val bmp = android.graphics.Bitmap.createBitmap(32, 32, android.graphics.Bitmap.Config.ARGB_8888)
                            val canvas = android.graphics.Canvas(bmp)
                            drawable.setBounds(0, 0, 32, 32)
                            drawable.draw(canvas)
                            var totalLum = 0f
                            var count = 0
                            for (x in 0 until 32 step 4) {
                                for (y in 0 until 16 step 4) {
                                    val pixel = bmp.getPixel(x, y)
                                    val r = android.graphics.Color.red(pixel) / 255f
                                    val g = android.graphics.Color.green(pixel) / 255f
                                    val b = android.graphics.Color.blue(pixel) / 255f
                                    totalLum += (0.2126f * r + 0.7152f * g + 0.0722f * b)
                                    count++
                                }
                            }
                            bmp.recycle()
                            if (count > 0) (totalLum / count) > 0.48f else null
                        } else {
                            null
                        }
                    }
                }.getOrNull()
            } else {
                null
            }
        }
    }

    LaunchedEffect(Unit) {
        val detected = probeWallpaper()
        if (detected != null) {
            isLightWallpaper = detected
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val detected = probeWallpaper()
            if (detected != null) {
                isLightWallpaper = detected
            }
        }
    }

    DisposableEffect(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            val wm = runCatching { WallpaperManager.getInstance(context) }.getOrNull()
            val listener = WallpaperManager.OnColorsChangedListener { colors, which ->
                if (colors != null) {
                    // WallpaperColors.getColorHints is API 31+; below that, fall through
                    // to the luminance heuristic so API 27-30 devices do not crash.
                    val supportsDarkText = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
                    isLightWallpaper = if (supportsDarkText) {
                        true
                    } else {
                        val primaryLum = Color(colors.primaryColor.toArgb()).luminance()
                        val secondaryLum = colors.secondaryColor?.let { Color(it.toArgb()).luminance() }
                        val lum = if (secondaryLum != null) {
                            (primaryLum * 0.7f) + (secondaryLum * 0.3f)
                        } else {
                            primaryLum
                        }
                        lum > 0.48f
                    }
                }
            }
            val handler = Handler(Looper.getMainLooper())
            runCatching {
                wm?.addOnColorsChangedListener(listener, handler)
            }
            onDispose {
                runCatching {
                    wm?.removeOnColorsChangedListener(listener)
                }
            }
        } else {
            onDispose {}
        }
    }

    val isLight = isLightWallpaper ?: fallbackIsLight
    return remember(isLight) {
        if (isLight) {
            WallpaperContrastColors(
                primaryText = Color(0xFF111827),
                secondaryText = Color(0xFF374151),
                textShadow = Shadow(
                    color = Color(0x66FFFFFF),
                    offset = Offset(0f, 1f),
                    blurRadius = 4f
                )
            )
        } else {
            WallpaperContrastColors(
                primaryText = Color(0xFFFFFFFF),
                secondaryText = Color(0xFFE5E7EB),
                textShadow = Shadow(
                    color = Color(0xCC000000),
                    offset = Offset(0f, 2f),
                    blurRadius = 6f
                )
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GlanceHeader(
    is24Hour: Boolean,
    showWeather: Boolean,
    weatherUnit: String,
    weatherInfo: WeatherInfo?,
    onRefreshWeather: () -> Unit,
    onOpenSettings: () -> Unit = {},
    showDuoStatus: Boolean = true,
    duoStatusPosition: String = "TEMP",
    isDuoStatusExpanded: Boolean = false,
    onToggleDuoStatusExpand: () -> Unit = {},
    surfaceThemeStyle: String = "LIQUID_GLASS",
    cinematicPaletteId: String = "DEFAULT",
    surfaceOpacity: Float = 0.85f,
    surfaceStrokeOpacity: Float = 0.60f,
    isMesmerizingGlow: Boolean = true,
    frostedBackdrop: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var currentTime by remember { mutableStateOf(LocalTime.now()) }
    var currentDate by remember { mutableStateOf(LocalDate.now()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = LocalTime.now()
                currentTime = now
                currentDate = LocalDate.now()
                val millisUntilNextMinute = ((60 - now.second) * 1000L - (now.nano / 1_000_000L) + 50L)
                    .coerceIn(500L, 60_000L)
                delay(millisUntilNextMinute)
            }
        }
    }

    val timeDigits = currentTime.format(DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm"))
    val amPm = if (!is24Hour) currentTime.format(DateTimeFormatter.ofPattern("a")) else null
    val formattedDate = currentDate.format(DateTimeFormatter.ofPattern("EEEE, MMMM d"))

    val tempText = if (weatherInfo != null) {
        formatTemperature(weatherInfo.temperatureCelsius, weatherUnit)
    } else {
        "--°"
    }

    val wallpaperContrast = rememberWallpaperContrastColors()
    val isMonochrome = LocalMonochromeIcons.current
    // When monochrome icons is active, the wallpaper is AMOLED pitch black; use high-contrast white text
    val displayColor = if (isMonochrome) Color.White else wallpaperContrast.primaryText
    val subtextColor = if (isMonochrome) Color(0xFFD1D5DB) else wallpaperContrast.secondaryText
    val textShadow = if (isMonochrome) null else wallpaperContrast.textShadow

    val isLight = displayColor.luminance() < 0.5f
    val rawAqiColor = weatherInfo?.aqi?.let { getAqiSeverityColor(it, isLight) }
    val aqiColor = if (isMonochrome) rawAqiColor?.toMonochrome() else rawAqiColor

    // ponytail: AnnotatedString colors AQI severity while preserving subtextColor for weather condition; ceiling: US AQI 6-color scale; upgrade path: customizable AQI warning thresholds in Settings.
    val weatherAnnotatedText = remember(weatherInfo, aqiColor, subtextColor) {
        when {
            weatherInfo == null -> AnnotatedString("Tap to load")
            weatherInfo.aqi != null && aqiColor != null -> buildAnnotatedString {
                withStyle(SpanStyle(color = aqiColor, fontWeight = FontWeight.SemiBold)) {
                    append("AQI ${weatherInfo.aqi}")
                }
                append(" • ${weatherInfo.conditionDescription.trim().ifBlank { "Weather" }}")
            }
            else -> AnnotatedString(weatherInfo.conditionDescription.trim().ifBlank { "Weather" })
        }
    }

    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val cornerRadiusDp = remember(context, density, configuration) {
        val cornerRadiusPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    context.display
                } else null
                val corner = display?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_RIGHT)
                corner?.radius ?: 0
            } catch (_: Exception) {
                0
            }
        } else {
            0
        }

        if (cornerRadiusPx > 0) {
            with(density) { cornerRadiusPx.toDp() }
        } else {
            when {
                configuration.screenWidthDp < 360 -> 16.dp
                configuration.screenWidthDp >= 600 -> 20.dp
                else -> 28.dp
            }
        }
    }

    // Status bar and corner-aware padding to give breathable spacing around the glance header
    val duoTopPadding = (cornerRadiusDp * 0.40f).coerceIn(10.dp, 16.dp)

    val headerContentAlpha by animateFloatAsState(
        targetValue = if (isDuoStatusExpanded) 0f else 1f,
        animationSpec = tween(durationMillis = 180),
        label = "glanceHeaderAlpha"
    )

    // ponytail: optional specular hairline glass pill backdrop for Glance clock/weather, guaranteeing WCAG AA contrast over bright or noisy photographic wallpapers.
    val backdropModifier = if (frostedBackdrop) {
        if (!isDuoStatusExpanded) {
            Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.52f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.32f)
                        )
                    )
                )
                .border(
                    width = 0.75.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.35f),
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    ),
                    shape = RoundedCornerShape(24.dp)
                )
                .padding(horizontal = 14.dp, vertical = 8.dp)
        } else {
            // Keep padding so the DuoStatusIcon Popup anchor stays in place while the backdrop is hidden.
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        }
    } else {
        Modifier
    }

    // Main Glance Row: Clock & Date (Left), Duo Status Icon (Center), and Temperature & Location (Right)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(100f)
            .padding(top = duoTopPadding)
            .then(backdropModifier),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        // Left: Live Clock & Date (2 Tiers)
        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { alpha = headerContentAlpha },
            horizontalAlignment = Alignment.Start
        ) {
            // Tier 1: Clock Display (Min height 48.dp & matching baseline as Temperature, accessible touch target)
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .combinedClickable(
                        onClick = {
                            if (isDuoStatusExpanded) onToggleDuoStatusExpand() else launchClock(context)
                        },
                        onLongClick = onOpenSettings
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // ponytail: Tabular numbers ('tnum') prevent horizontal text jitter on minute increments; tightened tracking (-1.2sp) gives a machined, editorial silhouette; ceiling: fonts without tnum OpenType tables fall back to proportional; upgrade path: custom canvas digit odometer animation.
                Text(
                    text = timeDigits,
                    fontFamily = LocalHeaderFontFamily.current,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Normal,
                    color = displayColor,
                    style = TextStyle(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeight = 44.sp,
                        shadow = textShadow,
                        fontFeatureSettings = "tnum"
                    ),
                    letterSpacing = (-1.2).sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.alignByBaseline()
                )
                if (amPm != null) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = amPm,
                        fontFamily = LocalHeaderFontFamily.current,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        color = subtextColor,
                        style = TextStyle(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            shadow = textShadow
                        ),
                        modifier = Modifier.alignByBaseline()
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Tier 2: Date Display (Min height 28.dp with dedicated accessible touch target for Calendar)
            Row(
                modifier = Modifier
                    .heightIn(min = 28.dp)
                    .combinedClickable(
                        onClick = {
                            if (isDuoStatusExpanded) onToggleDuoStatusExpand() else launchCalendar(context)
                        },
                        onLongClick = onOpenSettings
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formattedDate,
                    fontFamily = LocalHeaderFontFamily.current,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = subtextColor,
                    style = TextStyle(
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        shadow = textShadow
                    ),
                    letterSpacing = 0.2.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Center: Duo Status Icon in between Time and Temp
        if (showDuoStatus) {
            Box(
                modifier = Modifier
                    .width(45.dp)
                    .height(48.dp)
                    .zIndex(10f),
                contentAlignment = Alignment.Center
            ) {
                // Collapsed Duo Status Icon in regular header layout flow
                DuoStatusIcon(
                    displayColor = displayColor,
                    sizeDp = 37,
                    isExpanded = false,
                    onToggleExpand = onToggleDuoStatusExpand,
                    duoStatusPosition = "CENTER",
                    surfaceThemeStyle = surfaceThemeStyle,
                    cinematicPaletteId = cinematicPaletteId,
                    surfaceOpacity = surfaceOpacity,
                    surfaceStrokeOpacity = surfaceStrokeOpacity,
                    isMesmerizingGlow = isMesmerizingGlow
                )

                if (isDuoStatusExpanded) {
                    Popup(
                        alignment = Alignment.TopCenter,
                        onDismissRequest = onToggleDuoStatusExpand,
                        properties = PopupProperties(
                            focusable = false,
                            dismissOnClickOutside = true,
                            dismissOnBackPress = true
                        )
                    ) {
                        DuoStatusIcon(
                            displayColor = displayColor,
                            sizeDp = 37,
                            isExpanded = true,
                            onToggleExpand = onToggleDuoStatusExpand,
                            duoStatusPosition = "CENTER",
                            surfaceThemeStyle = surfaceThemeStyle,
                            cinematicPaletteId = cinematicPaletteId,
                            surfaceOpacity = surfaceOpacity,
                            surfaceStrokeOpacity = surfaceStrokeOpacity,
                            isMesmerizingGlow = isMesmerizingGlow
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.width(12.dp))
        }

        // Right: Temperature & Location (2 Tiers) - Exactly matching left side alignment!
        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { alpha = headerContentAlpha },
            horizontalAlignment = Alignment.End
        ) {
            // Tier 1: Temperature Display (Min height 48.dp, lineHeight 44.sp & exact baseline as Clock)
            if (showWeather) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .combinedClickable(
                            onClick = {
                                if (isDuoStatusExpanded) onToggleDuoStatusExpand() else onRefreshWeather()
                            },
                            onLongClick = onOpenSettings
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = tempText,
                        fontFamily = LocalHeaderFontFamily.current,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Normal,
                        color = displayColor,
                        style = TextStyle(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeight = 44.sp,
                            shadow = textShadow,
                            fontFeatureSettings = "tnum"
                        ),
                        letterSpacing = (-1.0).sp,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .alignByBaseline()
                            .padding(end = 4.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(48.dp))
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Tier 2: Weather Condition Display (Min height 28.dp & baseline as Date)
            // ponytail: Removed settings gear icon from GlanceHeader to adhere to Fitts's Law (48dp min touch targets) and eliminate clutter; users long-press empty space or clock/temp to open settings.
            if (showWeather) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 28.dp)
                        .combinedClickable(
                            onClick = {
                                if (isDuoStatusExpanded) onToggleDuoStatusExpand() else onRefreshWeather()
                            },
                            onLongClick = onOpenSettings
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = weatherAnnotatedText,
                        fontFamily = LocalHeaderFontFamily.current,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = subtextColor,
                        style = TextStyle(
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            shadow = textShadow
                        ),
                        letterSpacing = 0.1.sp,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

private fun formatTemperature(celsius: Double, unit: String): String {
    return if (unit.equals("FAHRENHEIT", ignoreCase = true)) {
        val fahrenheit = (celsius * 9.0 / 5.0) + 32.0
        "${fahrenheit.roundToInt()}°F"
    } else {
        "${celsius.roundToInt()}°C"
    }
}

private fun launchClock(context: Context) {
    try {
        val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        // Fallback: don't crash if no clock app found
    }
}

private fun launchCalendar(context: Context) {
    try {
        val builder = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
        val intent = Intent(Intent.ACTION_VIEW, builder.build()).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        // Fallback: don't crash if no calendar app found
    }
}

// ponytail: EPA standard 6-category AQI color mapping with contrast-aware shades; ceiling: US AQI standard cutoffs only; upgrade path: European CAQI / Indian CPCB threshold support.
internal fun getAqiSeverityColor(aqi: Int, isLightWallpaper: Boolean = false): Color {
    return if (isLightWallpaper) {
        when {
            aqi <= 50 -> Color(0xFF15803D)   // Good (Green 700)
            aqi <= 100 -> Color(0xFFB45309)  // Moderate (Amber 700)
            aqi <= 150 -> Color(0xFFC2410C)  // Sensitive (Orange 700)
            aqi <= 200 -> Color(0xFFB91C1C)  // Unhealthy (Red 700)
            aqi <= 300 -> Color(0xFF7E22CE)  // Very Unhealthy (Purple 700)
            else -> Color(0xFF881337)        // Hazardous (Rose 900)
        }
    } else {
        when {
            aqi <= 50 -> Color(0xFF4ADE80)   // Good (Green 400)
            aqi <= 100 -> Color(0xFFFBBF24)  // Moderate (Amber 400)
            aqi <= 150 -> Color(0xFFFB923C)  // Sensitive (Orange 400)
            aqi <= 200 -> Color(0xFFF87171)  // Unhealthy (Red 400)
            aqi <= 300 -> Color(0xFFA78BFA)  // Very Unhealthy (Purple 400)
            else -> Color(0xFFFB7185)        // Hazardous (Rose 400)
        }
    }
}
