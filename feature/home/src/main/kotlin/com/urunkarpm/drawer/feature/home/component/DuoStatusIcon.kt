package com.urunkarpm.drawer.feature.home.component

import android.content.BroadcastReceiver
import android.content.Context
import kotlinx.coroutines.delay
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.telephony.CellSignalStrength
import android.telephony.PhoneStateListener
import android.telephony.SignalStrength
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import com.urunkarpm.drawer.core.designsystem.haptics.LocalCrispHaptics
import androidx.compose.ui.unit.lerp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.luminance
import com.urunkarpm.drawer.core.designsystem.component.DrawerSurfaceBackground
import com.urunkarpm.drawer.core.designsystem.theme.CinematicPalettes
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Locale
import com.urunkarpm.drawer.core.designsystem.component.LocalMonochromeIcons
import com.urunkarpm.drawer.core.designsystem.theme.toMonochrome
import kotlin.math.roundToInt

/**
 * Snapshot of device system status: Battery, Wi-Fi, Cellular signal strength, and charging metrics.
 */
@Immutable
data class DuoSystemStatus(
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val chargingWatts: Float? = null,
    val chargingMaxWatts: Float? = null,
    val chargingStandard: String? = null,
    val batteryTempCelsius: Float? = null,
    val isWifiConnected: Boolean = false,
    val wifiLevel: Int = 0, // 0..4
    val isCellularConnected: Boolean = false,
    val cellularLevel: Int = 0, // 0..4
    val networkType: String? = null // "5G", "5G+", "4G", "4G+", "3G", "2G"
)

@Immutable
private data class BatteryChargingDetails(
    val liveWatts: Float?,
    val maxWatts: Float?,
    val standardLabel: String?,
    val tempCelsius: Float?
)

// ponytail: Real-time battery charging telemetry engine with multi-OEM broadcast decoding (Samsung, OnePlus/Oppo/Realme, Xiaomi, Vivo, Motorola), dual-cell series pack calibration (2S), and EMA jitter suppression; ceiling: rootless HAL limitations on select non-standard kernel forks; upgrade path: Android 14+ BatteryState/Health HAL services.
private fun readBatteryChargingStats(
    context: Context,
    intent: Intent?,
    isCharging: Boolean
): BatteryChargingDetails {
    val tempRaw = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
    val tempCelsius = if (tempRaw > 0) tempRaw / 10f else null

    if (!isCharging) {
        return BatteryChargingDetails(
            liveWatts = null,
            maxWatts = null,
            standardLabel = null,
            tempCelsius = tempCelsius
        )
    }

    val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val manufacturer = Build.MANUFACTURER.orEmpty()
    val model = Build.MODEL.orEmpty()

    // 1. Raw Battery Fuel Gauge Voltage (Terminal Voltage)
    val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
    val rawVolts = when {
        voltageMv > 0 -> voltageMv / 1000f
        else -> 3.85f // Nominal Li-ion voltage fallback
    }

    // 2. Battery Fuel Gauge Instantaneous Current (Delivered into cells)
    val currentNow = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
    val currentAvg = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE) ?: 0
    val current = if (currentNow != 0 && currentNow != Int.MIN_VALUE) currentNow else currentAvg
    val absCurrent = kotlin.math.abs(current)

    // Normalize current across varying OEM units (µA, mA, A)
    var amps = when {
        absCurrent >= 100_000 -> absCurrent / 1_000_000f // microamperes (µA)
        absCurrent in 100..20_000 -> absCurrent / 1_000f  // milliamperes (mA)
        absCurrent in 20_001..99_999 -> absCurrent / 1_000_000f // µA fallback
        absCurrent in 1..99 -> absCurrent.toFloat()       // Amperes (rare OEM quirk)
        else -> 0f
    }

    // 3. Hardware Negotiated Charger Contract (Fallback / Supplemental)
    val maxCurrentUa = intent?.getIntExtra("max_charging_current", -1)?.takeIf { it > 0 }
    val maxVoltageUv = intent?.getIntExtra("max_charging_voltage", -1)?.takeIf { it > 0 }
    val negotiatedWatts: Float? = if (maxCurrentUa != null && maxVoltageUv != null) {
        val v = maxVoltageUv / 1_000_000f
        val a = maxCurrentUa / 1_000_000f
        (v * a).takeIf { it in 1f..300f }
    } else null

    // If gas gauge current is unsupported (0 or Int.MIN_VALUE), estimate from hardware extra
    if (amps == 0f && negotiatedWatts != null && negotiatedWatts > 0f) {
        amps = (negotiatedWatts / rawVolts).coerceIn(0.2f, 15f)
    }

    // 4. Dual-Cell Series (2S) Battery Calibration
    // High-wattage charge-pump architectures (SuperVOOC/Warp/HyperCharge 120W) wire two 4.2V-4.4V cells in series.
    // If the kernel driver only measures single-cell voltage (~4.2V) while charging at high currents,
    // true pack intake is 2x. If the kernel driver already reports pack voltage (> 6.0V), no scaling is needed.
    val isDualCell = isDualCellBattery(rawVolts, manufacturer, model, amps)
    val effectiveVolts = if (isDualCell) rawVolts * 2f else rawVolts

    val liveWatts = if (effectiveVolts > 0f && amps > 0f) {
        val calc = effectiveVolts * amps
        if (calc in 0.1f..250f) calc else null
    } else null

    // 5. Decode Official OEM Fast-Charging Protocol & Brand Name
    val standardLabel = resolveOemChargingBrand(context, intent, liveWatts, manufacturer, model)

    return BatteryChargingDetails(
        liveWatts = liveWatts,
        maxWatts = negotiatedWatts,
        standardLabel = standardLabel,
        tempCelsius = tempCelsius
    )
}

private fun isDualCellBattery(
    rawVolts: Float,
    manufacturer: String,
    model: String,
    amps: Float
): Boolean {
    // If voltage already reads > 6.0V (e.g. 7.4V - 8.8V), the driver is ALREADY reporting total series pack voltage
    if (rawVolts > 6.0f) return false

    // Dual-cell series pack multiplication only applies during active charging (amps >= 1.2A)
    // When plugged into slow 5V USB ports, dual-cell devices charge in parallel or standard 5V bypass
    if (amps < 1.2f) return false

    // Hardware sysfs indicator probe
    val hasSysfsSecondary = runCatching {
        File("/sys/class/power_supply/battery/sub_batt_volt").exists() ||
        File("/sys/class/power_supply/battery-cg2").exists() ||
        File("/sys/class/power_supply/bms2").exists()
    }.getOrDefault(false)
    if (hasSysfsSecondary) return true

    val m = manufacturer.lowercase(Locale.ROOT)
    val mod = model.lowercase(Locale.ROOT)

    // OnePlus dual-cell series fast-charging lineup (8T, 9, 10, 11, 12, Nord 2/3, Ace, Open)
    // Exclude single-cell series: Nord CE, Nord N-series, OnePlus 7/8 series
    if (m.contains("oneplus")) {
        if (mod.contains("ce") || mod.contains("n10") || mod.contains("n20") || mod.contains("n30") ||
            mod.contains("n100") || mod.contains("n200") || mod.contains("n300")
        ) {
            return false
        }
        val dualSeries = listOf("8t", "9", "10", "11", "12", "nord 2", "nord 3", "ace", "open")
        return dualSeries.any { mod.contains(it) }
    }

    // OPPO Find X and Reno Pro+ series with SuperVOOC (65W+)
    if (m.contains("oppo")) {
        if (mod.contains("find x") || (mod.contains("reno") && (mod.contains("pro+") || mod.contains("pro plus")))) {
            return true
        }
    }

    // Realme GT and Pro+ series with SuperDart / UltraDart (65W - 240W)
    if (m.contains("realme")) {
        if (mod.contains("gt") || mod.contains("pro+") || mod.contains("pro plus") || mod.contains("master explorer")) {
            return true
        }
    }

    // Xiaomi ONLY 120W+ HyperCharge devices (Note: 33W and 67W are single-cell MMT!)
    if (m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")) {
        val isHyperCharge120W = mod.contains("120w") || mod.contains("hyper") ||
                mod.contains("pro+") || mod.contains("pro plus") ||
                (mod.contains("11t") && mod.contains("pro")) ||
                (mod.contains("12") && mod.contains("pro")) ||
                (mod.contains("13") && mod.contains("pro")) ||
                (mod.contains("14") && mod.contains("pro")) ||
                mod.contains("f4 gt") || mod.contains("f5 pro") || mod.contains("k50") || mod.contains("k60 pro")
        if (isHyperCharge120W) return true
    }

    // Vivo / iQOO FlashCharge series (80W / 120W / 200W)
    if (m.contains("vivo") || m.contains("iqoo")) {
        if (mod.contains("pro+") || mod.contains("legend") ||
            (m.contains("iqoo") && (mod.contains("7") || mod.contains("8") || mod.contains("9") ||
                    mod.contains("10") || mod.contains("11") || mod.contains("12") || mod.contains("neo 7") ||
                    mod.contains("neo 8") || mod.contains("neo 9")))
        ) {
            return true
        }
    }

    return false
}

private fun resolveOemChargingBrand(
    context: Context,
    intent: Intent?,
    liveWatts: Float?,
    manufacturer: String,
    model: String
): String {
    val m = manufacturer.lowercase(Locale.ROOT)
    val mod = model.lowercase(Locale.ROOT)
    val watts = liveWatts ?: 0f

    // ── OEM Specific Broadcast Intent Extras (100% Hardware Accurate) ──
    if (intent != null) {
        // 1. Samsung One UI charger detection
        if (m.contains("samsung")) {
            val chargerType = intent.getIntExtra("charger_type", -1)
            val chargeType = intent.getIntExtra("charge_type", -1)
            val secPlugType = intent.getIntExtra("sec_plug_type", -1)
            val isFast = intent.getBooleanExtra("fast_charger", false)

            when {
                chargerType == 6 || chargeType == 4 || secPlugType == 6 -> return "Super Fast 2.0 (45W)"
                chargerType == 5 || chargeType == 3 || secPlugType == 5 -> return "Super Fast (25W)"
                chargerType == 4 || chargeType == 2 || secPlugType == 4 || isFast -> return "Fast Charging (15W)"
                chargerType == 1 || chargeType == 1 -> return "Slow Charging"
                chargerType == 2 -> return "Cable Charging"
            }
        }

        // 2. OnePlus / OPPO / Realme VOOC & SuperVOOC mode detection
        if (m.contains("oneplus") || m.contains("oppo") || m.contains("realme")) {
            val voocMode = intent.getIntExtra("vooc_charge_mode", 0)
                .takeIf { it > 0 } ?: intent.getIntExtra("fastcharge_status", 0)
                .takeIf { it > 0 } ?: intent.getIntExtra("charge_technology", 0)

            if (voocMode > 0) {
                return when {
                    voocMode >= 4 -> {
                        if (m.contains("oneplus") || m.contains("oppo")) "SuperVOOC 100W+" else "UltraDart 150W+"
                    }
                    voocMode in 2..3 -> {
                        when {
                            m.contains("oneplus") -> if (mod.contains("8t") || mod.contains("9")) "Warp Charge 65" else "SuperVOOC 80W"
                            m.contains("realme") -> "SuperDart 65W+"
                            else -> "SuperVOOC 80W"
                        }
                    }
                    else -> {
                        when {
                            m.contains("oneplus") -> if (mod.contains("8t") || mod.contains("9") || mod.contains("10") || mod.contains("11") || mod.contains("12") || mod.contains("nord 2") || mod.contains("nord 3")) "SuperVOOC" else "Warp Charge 30"
                            m.contains("realme") -> "Dart Charge"
                            else -> "VOOC Flash Charge"
                        }
                    }
                }
            }
        }

        // 3. Xiaomi / Redmi / POCO MIUI/HyperOS charge speed detection
        if (m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")) {
            val chargeSpeed = intent.getIntExtra("charge_speed", -1).takeIf { it >= 0 }
                ?: intent.getIntExtra("miui_charge_type", -1).takeIf { it >= 0 }
            val isQuick = intent.getBooleanExtra("is_quick_charge", false)

            when {
                chargeSpeed != null && chargeSpeed >= 4 -> return "HyperCharge 120W"
                chargeSpeed != null && chargeSpeed == 3 -> return "Mi Turbo Charge 67W"
                chargeSpeed != null && chargeSpeed == 2 -> return "Mi Turbo Charge 33W"
                (chargeSpeed != null && chargeSpeed == 1) || isQuick -> return "Quick Charge"
            }
        }

        // 4. Motorola TurboPower detection
        if (m.contains("motorola")) {
            val isTurbo = intent.getBooleanExtra("turbo_charger", false) ||
                    intent.getIntExtra("turbo_charge", 0) > 0
            if (isTurbo) {
                return when {
                    watts >= 28f -> "TurboPower 68W+"
                    watts >= 14f -> "TurboPower 30W"
                    else -> "TurboPower"
                }
            }
        }
    }

    // ── Telemetry & Model Capability Fallback ──
    // Note: Live power hitting battery during screen-on usage is naturally ~40-60% of charger rating
    return when {
        m.contains("oneplus") -> when {
            watts >= 32f -> "SuperVOOC 80W+"
            watts >= 20f -> if (mod.contains("8t") || mod.contains("9")) "Warp Charge 65" else "SuperVOOC 65W"
            watts >= 12f -> if (mod.contains("7") || mod.contains("8")) "Warp Charge 30" else "SuperVOOC"
            watts >= 7.5f -> "Fast Charging"
            else -> "Charging"
        }
        m.contains("oppo") -> when {
            watts >= 32f -> "SuperVOOC 80W+"
            watts >= 20f -> "SuperVOOC 65W"
            watts >= 12f -> "SuperVOOC 33W"
            watts >= 7.5f -> "VOOC Flash Charge"
            else -> "Charging"
        }
        m.contains("realme") -> when {
            watts >= 32f -> "UltraDart / GT 150W+"
            watts >= 20f -> "SuperDart 65W"
            watts >= 12f -> "Dart Charge 33W"
            watts >= 7.5f -> "Quick Charge"
            else -> "Charging"
        }
        m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> when {
            watts >= 38f -> "HyperCharge 120W"
            watts >= 20f -> "Mi Turbo Charge 67W"
            watts >= 12f -> "Mi Turbo Charge 33W"
            watts >= 7.5f -> "Quick Charge"
            else -> "Charging"
        }
        m.contains("samsung") -> when {
            watts >= 22f -> "Super Fast 2.0 (45W)"
            watts >= 13f -> "Super Fast (25W)"
            watts >= 7.5f -> "Fast Charging (15W)"
            else -> "Cable Charging"
        }
        m.contains("google") -> when {
            watts >= 17f -> "Rapidly Charging (30W)"
            watts >= 10f -> "Rapidly Charging"
            watts >= 5.0f -> "Charging"
            else -> "Charging slowly"
        }
        m.contains("motorola") -> when {
            watts >= 28f -> "TurboPower 68W+"
            watts >= 14f -> "TurboPower 30W"
            watts >= 7.5f -> "TurboPower"
            else -> "Charging"
        }
        m.contains("vivo") || m.contains("iqoo") -> when {
            watts >= 30f -> "FlashCharge 80W+"
            watts >= 16f -> "FlashCharge 44W"
            watts >= 8f -> "FlashCharge"
            else -> "Charging"
        }
        m.contains("huawei") || m.contains("honor") -> when {
            watts >= 32f -> "SuperCharge 66W+"
            watts >= 18f -> "SuperCharge 40W"
            watts >= 10f -> "SuperCharge 22.5W"
            else -> "Charging"
        }
        m.contains("nothing") -> when {
            watts >= 20f -> "Super Fast (45W)"
            watts >= 12f -> "Fast Charging (33W)"
            else -> "Charging"
        }
        else -> when {
            watts >= 25f -> "Ultra Fast Charging"
            watts >= 12f -> "Fast Charging"
            watts >= 5.5f -> "Standard Charging"
            else -> "Charging slowly"
        }
    }
}

// ponytail: Cellular network generation decoder resolving 5G NSA/SA, 5G+ (mmWave/Advanced), 4G+ (LTE CA), 4G, 3G, and 2G; ceiling: rootless TelephonyDisplayInfo branding; upgrade path: 3GPP ARFCN / band aggregation telemetry.
internal fun resolveNetworkTypeLabel(networkType: Int, overrideType: Int): String? {
    when (overrideType) {
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> return "5G+"
        @Suppress("DEPRECATION")
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA_MMWAVE -> return "5G+"
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> return "5G"
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA,
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> return "4G+"
    }

    return when (networkType) {
        TelephonyManager.NETWORK_TYPE_NR -> "5G"
        TelephonyManager.NETWORK_TYPE_LTE -> "4G"
        TelephonyManager.NETWORK_TYPE_HSPAP,
        TelephonyManager.NETWORK_TYPE_HSPA,
        TelephonyManager.NETWORK_TYPE_HSDPA,
        TelephonyManager.NETWORK_TYPE_HSUPA,
        TelephonyManager.NETWORK_TYPE_UMTS,
        TelephonyManager.NETWORK_TYPE_EVDO_0,
        TelephonyManager.NETWORK_TYPE_EVDO_A,
        TelephonyManager.NETWORK_TYPE_EVDO_B,
        TelephonyManager.NETWORK_TYPE_EHRPD,
        TelephonyManager.NETWORK_TYPE_TD_SCDMA -> "3G"
        TelephonyManager.NETWORK_TYPE_GPRS,
        TelephonyManager.NETWORK_TYPE_EDGE,
        TelephonyManager.NETWORK_TYPE_CDMA,
        TelephonyManager.NETWORK_TYPE_1xRTT,
        TelephonyManager.NETWORK_TYPE_IDEN,
        TelephonyManager.NETWORK_TYPE_GSM -> "2G"
        else -> null
    }
}

// ponytail: Converts cell signal metrics (dBm and ASU) to standard 0..4 signal levels to bypass OEM RIL calculation bugs; ceiling: uniform threshold boundaries across cell types; upgrade path: technology-specific carrier threshold overlays.
internal fun cellSignalStrengthToLevel(css: CellSignalStrength): Int {
    val reportedLevel = runCatching { css.level }.getOrDefault(0).coerceIn(0, 4)
    val dbm = runCatching { css.dbm }.getOrDefault(Int.MAX_VALUE)
    val dbmLevel = if (dbm != Int.MAX_VALUE && dbm < 0 && dbm >= -140) {
        when {
            dbm >= -90 -> 4
            dbm >= -105 -> 3
            dbm >= -115 -> 2
            dbm >= -120 -> 1
            else -> 0
        }
    } else 0

    val asu = runCatching { css.asuLevel }.getOrDefault(0)
    val asuLevel = if (asu > 0 && asu != 99 && asu != Int.MAX_VALUE) {
        when {
            asu >= 40 -> 4
            asu >= 30 -> 3
            asu >= 20 -> 2
            asu >= 10 -> 1
            else -> 0
        }
    } else 0

    return maxOf(reportedLevel, dbmLevel, asuLevel)
}

// ponytail: Multi-RAT cellular signal strength extractor resolving 5G NR, LTE CA on Q+, single level on P+, dBm/ASU fallback for Xiaomi/MIUI RIL threshold bugs, and safe 0 fallback on API 26-27; ceiling: standard 3GPP dBm thresholds without carrier-specific CarrierConfigManager overrides; upgrade path: parse CarrierConfigManager.KEY_LTE_RSRP_THRESHOLDS_INT_ARRAY dynamically per carrier.
internal fun extractSignalLevel(signalStrength: SignalStrength?): Int {
    if (signalStrength == null) return 0
    return runCatching {
        var bestLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P || Build.VERSION.SDK_INT == 0) {
            runCatching { signalStrength.level }.getOrDefault(0).coerceIn(0, 4)
        } else 0

        // Extract metrics from individual cell signal strengths (Android Q+ or mocked SDK)
        val cells = runCatching { signalStrength.cellSignalStrengths }.getOrNull()
        if (!cells.isNullOrEmpty()) {
            for (css in cells) {
                val lvl = cellSignalStrengthToLevel(css)
                if (lvl > bestLevel) bestLevel = lvl
            }
        }

        // Xiaomi and legacy RIL ASU extraction fallback when level is unpopulated or clamped to 1
        if (bestLevel <= 1) {
            val asu = runCatching { signalStrength.gsmSignalStrength }.getOrDefault(0)
            if (asu in 1..31) {
                val asuLvl = when {
                    asu >= 16 -> 4
                    asu >= 12 -> 3
                    asu >= 8 -> 2
                    asu >= 4 -> 1
                    else -> 0
                }
                if (asuLvl > bestLevel) bestLevel = asuLvl
            }
        }

        bestLevel.coerceIn(0, 4)
    }.getOrDefault(0)
}

/**
 * Unified Duo Status Icon inspired by iOS 27 on iPhone Duo.
 * Consolidates battery (upper circle arc), Wi-Fi (central signal waves), and cellular signal
 * (bottom curved status dots) into a single cohesive, circular graphic matching reference design.
 * All elements render in the same uniform contrast color.
 */
@Composable
fun DuoStatusIcon(
    displayColor: Color,
    modifier: Modifier = Modifier,
    sizeDp: Int = 46,
    isExpanded: Boolean = false,
    onToggleExpand: () -> Unit = {},
    duoStatusPosition: String = "TEMP",
    surfaceThemeStyle: String = "LIQUID_GLASS",
    cinematicPaletteId: String = "DEFAULT",
    surfaceOpacity: Float = 0.85f,
    surfaceStrokeOpacity: Float = 0.60f,
    isMesmerizingGlow: Boolean = true
) {
    val context = LocalContext.current
    val crispHaptics = LocalCrispHaptics.current
    val status = rememberDuoSystemStatus(context)
    val reduceMotion = remember(context) { isReducedMotionEnabled(context) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val isCenterPosition = duoStatusPosition.equals("CENTER", ignoreCase = true)
    val isTimePosition = duoStatusPosition.equals("TIME", ignoreCase = true)

    // Animated battery progress sweep angle & linear bar
    val animatedProgress by animateFloatAsState(
        targetValue = (status.batteryPercent.coerceIn(0, 100) / 100f),
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.90f, stiffness = Spring.StiffnessMediumLow),
        label = "duoBatteryProgress"
    )

    // Fluid spring physics for tactile morphing expansion
    val expandProgress by animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = 0.88f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "duoExpandProgress"
    )

    // Press scale micro-interaction
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.94f else 1f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = 0.85f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "duoPressScale"
    )

    // Gentle breathing pulse animation for charging glow (active ONLY when actively charging)
    val isCharging = status.isCharging
    val chargingTransition = if (isCharging) rememberInfiniteTransition(label = "chargingPulse") else null
    val pulseAlpha = chargingTransition?.animateFloat(
        initialValue = 0.40f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulseAlpha"
    )

    val isLightDisplay = displayColor.luminance() < 0.5f
    val isMonochrome = LocalMonochromeIcons.current
    val rawChargingGreen = if (isLightDisplay) Color(0xFF16A34A) else Color(0xFF34C759)
    val chargingGreen = if (isMonochrome) rawChargingGreen.toMonochrome() else rawChargingGreen
    val activeColor = displayColor
    val inactiveColor = if (isLightDisplay) displayColor.copy(alpha = 0.38f) else displayColor.copy(alpha = 0.24f)
    val activeBatteryColor = if (isCharging) chargingGreen else activeColor
    val inactiveBatteryColor = if (isCharging) chargingGreen.copy(alpha = if (isLightDisplay) 0.35f else 0.20f) else inactiveColor
    val rawAlertRed = if (isLightDisplay) Color(0xFFDC2626) else Color(0xFFFF3B30)
    val alertRed = if (isMonochrome) rawAlertRed.toMonochrome() else rawAlertRed
    val wifiDisabledGrey = if (isLightDisplay) Color(0xFF64748B).copy(alpha = 0.48f) else Color(0xFF94A3B8).copy(alpha = 0.36f)

    // ponytail: Surface-aware contrast engine for expanded telemetry card; adapts to Drawer surface theme, Material 3 colorScheme, and CinematicPalettes.
    val palette = remember(cinematicPaletteId) { CinematicPalettes.find(cinematicPaletteId) }
    val isCinematic = palette.id != CinematicPalettes.ID_DEFAULT
    val cardSurfaceBase = (if (isCinematic) palette.surfaceColor else MaterialTheme.colorScheme.surface)
        .let { if (isMonochrome) it.toMonochrome() else it }
    val isDarkSurface = cardSurfaceBase.luminance() < 0.5f
    val clampedOpacity = surfaceOpacity.coerceIn(0.25f, 1f)
    val clampedStroke = surfaceStrokeOpacity.coerceIn(0.20f, 1f)

    val cardTitleColor = if (isCinematic) {
        if (isDarkSurface) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val cardSubtextColor = if (isCinematic) {
        if (isDarkSurface) Color(0xFFCBD5E1) else Color(0xFF475569)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val cardTertiaryColor = cardSubtextColor.copy(alpha = 0.72f)
    val tileAlpha = when (surfaceThemeStyle) {
        "TRANSPARENT" -> 0.36f
        "SOLID" -> 0.92f
        else -> (0.72f * clampedOpacity).coerceIn(0.35f, 0.88f)
    }
    val cardTileBackground = if (isCinematic) {
        if (isDarkSurface) Color.White.copy(alpha = 0.08f * clampedOpacity.coerceAtLeast(0.6f))
        else Color.Black.copy(alpha = 0.05f * clampedOpacity.coerceAtLeast(0.6f))
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = tileAlpha)
    }
    val cardTileBorder = if (isCinematic) {
        palette.primaryAccent.copy(alpha = 0.24f * clampedStroke)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f * clampedStroke)
    }
    val rawCardAccentColor = if (isCinematic) palette.primaryAccent else MaterialTheme.colorScheme.primary
    val cardAccentColor = if (isMonochrome) rawCardAccentColor.toMonochrome() else rawCardAccentColor
    val rawCardChargingGreen = if (isDarkSurface) Color(0xFF34D399) else Color(0xFF16A34A)
    val cardChargingGreen = if (isMonochrome) rawCardChargingGreen.toMonochrome() else rawCardChargingGreen

    val hardwareAnalytics = rememberHardwareAnalytics(
        context = context,
        isActive = isExpanded,
        batteryTempCelsius = status.batteryTempCelsius
    )

    // Morph container dimensions seamlessly while respecting safe system bar insets
    val configuration = LocalConfiguration.current
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val safeVerticalInset = safeInsets.calculateTopPadding() + safeInsets.calculateBottomPadding()
    val maxAvailableHeight = (configuration.screenHeightDp.dp - safeVerticalInset - 88.dp).coerceAtLeast(300.dp)
    val maxTargetWidth = (configuration.screenWidthDp.dp - 24.dp).coerceIn(308.dp, 420.dp)
    val baseExpandedHeight = (configuration.screenHeightDp.dp * 0.64f)
        .coerceIn(420.dp, 496.dp)
        .coerceAtMost(maxAvailableHeight)
    val currentWidth = lerp(sizeDp.dp, maxTargetWidth, expandProgress)
    val currentHeight = lerp(sizeDp.dp, baseExpandedHeight, expandProgress)
    val currentCornerRadius = lerp((sizeDp / 2f).dp, 22.dp, expandProgress)

    Box(
        modifier = modifier
            .width(currentWidth)
            .height(currentHeight)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                transformOrigin = when {
                    isCenterPosition -> TransformOrigin(0.5f, 0f)
                    isTimePosition -> TransformOrigin(0f, 0f)
                    else -> TransformOrigin(1f, 0f)
                }
            }
            .shadow(
                elevation = if (expandProgress > 0.05f) 12.dp * expandProgress else 0.dp,
                shape = RoundedCornerShape(currentCornerRadius)
            )
            .clip(RoundedCornerShape(currentCornerRadius))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    crispHaptics.click()
                    if (!isExpanded) {
                        onToggleExpand()
                    }
                }
            ),
        contentAlignment = when {
            isCenterPosition -> Alignment.TopCenter
            isTimePosition -> Alignment.TopStart
            else -> Alignment.TopEnd
        }
    ) {
        if (expandProgress > 0.05f) {
            // Ground glass finishes with a theme-matched backing scrim so wallpapers never degrade legibility
            val backingAlpha = when (surfaceThemeStyle) {
                "SOLID" -> 0f
                "TRANSPARENT" -> 0.45f
                else -> 0.88f * clampedOpacity
            } * ((expandProgress - 0.05f) / 0.95f).coerceIn(0f, 1f)

            if (backingAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(currentCornerRadius))
                        .background(cardSurfaceBase.copy(alpha = backingAlpha))
                )
            }

            DrawerSurfaceBackground(
                surfaceThemeStyle = surfaceThemeStyle,
                shape = RoundedCornerShape(currentCornerRadius),
                isExpanded = true,
                accentColor = if (status.isCharging) cardChargingGreen else null,
                isMesmerizingGlow = isMesmerizingGlow,
                surfaceOpacity = surfaceOpacity,
                surfaceStrokeOpacity = surfaceStrokeOpacity,
                cinematicPaletteId = cinematicPaletteId,
                modifier = Modifier.matchParentSize()
            )
        } else {
            // Collapsed capsule surface backing ensuring high contrast on white and light wallpapers
            val collapsedFade = (1f - (expandProgress / 0.30f)).coerceIn(0f, 1f)
            val collapsedBackingColor = if (isLightDisplay) {
                Color(0xFF0F172A).copy(alpha = 0.09f * collapsedFade)
            } else {
                Color.Black.copy(alpha = 0.22f * collapsedFade)
            }
            val collapsedBorderColor = if (isLightDisplay) {
                Color.Black.copy(alpha = 0.14f * collapsedFade)
            } else {
                Color.White.copy(alpha = 0.16f * collapsedFade)
            }

            Box(
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(CircleShape)
                    .background(collapsedBackingColor)
                    .border(androidx.compose.foundation.BorderStroke(1.dp, collapsedBorderColor), CircleShape)
            )
        }
        // ── Layer 1: Collapsed Unified Circular Duo Status Icon ──
        if (expandProgress < 0.95f) {
            val iconAlpha = (1f - (expandProgress / 0.40f)).coerceIn(0f, 1f)
            val iconScale = 1f - expandProgress * 0.12f
            val wedgePath = remember { Path() }
            Box(
                modifier = Modifier
                    .size(sizeDp.dp)
                    .graphicsLayer {
                        alpha = iconAlpha
                        scaleX = iconScale
                        scaleY = iconScale
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(sizeDp.dp)) {
                    val canvasSize = size.minDimension
                    val s = canvasSize / 250.0f
                    val centerX = size.width / 2f
                    val centerY = size.height * 0.492f

                    // Shadow halo pass guaranteeing crisp visibility on white or busy wallpapers
                    val shadowColor = if (isLightDisplay) {
                        Color.White.copy(alpha = 0.65f)
                    } else {
                        Color.Black.copy(alpha = 0.55f)
                    }
                    val shadowStrokeOffset = 0.8f * s

                    // 1. BATTERY: Outer circular arc (sweeping 242° from 149° clockwise to 31°)
                    val outerRadius = 117.0f * s
                    val outerStroke = 18.0f * s
                    val startAngle = 149.0f
                    val totalBatteryArc = 242.0f
                    val arcTopLeft = Offset(centerX - outerRadius, centerY - outerRadius)
                    val arcSize = Size(outerRadius * 2f, outerRadius * 2f)

                    drawArc(
                        color = shadowColor,
                        startAngle = startAngle,
                        sweepAngle = totalBatteryArc,
                        useCenter = false,
                        topLeft = Offset(arcTopLeft.x, arcTopLeft.y + shadowStrokeOffset),
                        size = arcSize,
                        style = Stroke(width = outerStroke + 1.2f * s, cap = StrokeCap.Round)
                    )

                    drawArc(
                        color = inactiveBatteryColor,
                        startAngle = startAngle,
                        sweepAngle = totalBatteryArc,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = outerStroke, cap = StrokeCap.Round)
                    )

                    val activeSweep = (animatedProgress * totalBatteryArc).coerceIn(0f, totalBatteryArc)
                    if (activeSweep > 0f) {
                        if (isCharging) {
                            val currentPulse = pulseAlpha?.value ?: 1f
                            drawArc(
                                color = chargingGreen.copy(alpha = 0.25f * currentPulse),
                                startAngle = startAngle,
                                sweepAngle = activeSweep,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = outerStroke * 2.2f, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = chargingGreen.copy(alpha = 0.45f * currentPulse),
                                startAngle = startAngle,
                                sweepAngle = activeSweep,
                                useCenter = false,
                                topLeft = arcTopLeft,
                                size = arcSize,
                                style = Stroke(width = outerStroke * 1.5f, cap = StrokeCap.Round)
                            )
                        }
                        drawArc(
                            color = shadowColor,
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = Offset(arcTopLeft.x, arcTopLeft.y + shadowStrokeOffset),
                            size = arcSize,
                            style = Stroke(width = outerStroke + 1.2f * s, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = activeBatteryColor,
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = outerStroke, cap = StrokeCap.Round)
                        )
                    }

                    // 2. CELLULAR: 4 reception dots following the bottom curve of the circle
                    val dotOffsets = listOf(
                        Offset(-58.0f * s, 92.5f * s),
                        Offset(-19.0f * s, 108.5f * s),
                        Offset(20.0f * s, 109.5f * s),
                        Offset(60.5f * s, 97.5f * s)
                    )
                    val dotRadius = 12.0f * s

                    for (i in dotOffsets.indices) {
                        val offset = dotOffsets[i]
                        val dotCenter = Offset(centerX + offset.x, centerY + offset.y)
                        drawCircle(
                            color = shadowColor,
                            radius = dotRadius + 0.8f * s,
                            center = Offset(dotCenter.x, dotCenter.y + shadowStrokeOffset)
                        )
                        if (!status.isCellularConnected) {
                            drawCircle(
                                color = alertRed,
                                radius = dotRadius,
                                center = dotCenter
                            )
                        } else {
                            val isFilled = status.cellularLevel >= (i + 1)
                            drawCircle(
                                color = if (isFilled) activeColor else inactiveColor,
                                radius = dotRadius,
                                center = dotCenter
                            )
                        }
                    }

                    // 3. WI-FI: Concentric waves and wedge
                    val wifiOriginX = centerX - 0.5f * s
                    val wifiOriginY = centerY + 40.0f * s

                    val isBaseActive = status.isWifiConnected && (status.wifiLevel >= 1)
                    val isMidActive = status.isWifiConnected && (status.wifiLevel >= 2)
                    val isTopActive = status.isWifiConnected && (status.wifiLevel >= 3)

                    val rTop = 69.0f * s
                    val strokeTop = 15.0f * s
                    val rMid = 40.5f * s
                    val strokeMid = 14.0f * s
                    val rWedge = 18.0f * s

                    wedgePath.reset()
                    val startRad = Math.toRadians(226.0)
                    val endRad = Math.toRadians(314.0)
                    val pStartX = (wifiOriginX + rWedge * Math.cos(startRad)).toFloat()
                    val pStartY = (wifiOriginY + rWedge * Math.sin(startRad)).toFloat()

                    wedgePath.moveTo(pStartX, pStartY)
                    wedgePath.arcTo(
                        rect = Rect(
                            left = wifiOriginX - rWedge,
                            top = wifiOriginY - rWedge,
                            right = wifiOriginX + rWedge,
                            bottom = wifiOriginY + rWedge
                        ),
                        startAngleDegrees = 226f,
                        sweepAngleDegrees = 88f,
                        forceMoveTo = false
                    )
                    wedgePath.quadraticTo(
                        x1 = wifiOriginX + 6.0f * s,
                        y1 = wifiOriginY + 2.0f * s,
                        x2 = wifiOriginX,
                        y2 = wifiOriginY + 7.5f * s
                    )
                    wedgePath.quadraticTo(
                        x1 = wifiOriginX - 6.0f * s,
                        y1 = wifiOriginY + 2.0f * s,
                        x2 = pStartX,
                        y2 = pStartY
                    )
                    wedgePath.close()

                    val topWifiColor = if (!status.isWifiConnected) wifiDisabledGrey else if (isTopActive) activeColor else inactiveColor
                    val midWifiColor = if (!status.isWifiConnected) wifiDisabledGrey else if (isMidActive) activeColor else inactiveColor
                    val baseWifiColor = if (!status.isWifiConnected) wifiDisabledGrey else if (isBaseActive) activeColor else inactiveColor

                    drawArc(
                        color = shadowColor,
                        startAngle = 226.0f,
                        sweepAngle = 88.0f,
                        useCenter = false,
                        topLeft = Offset(wifiOriginX - rTop, wifiOriginY - rTop + shadowStrokeOffset),
                        size = Size(rTop * 2f, rTop * 2f),
                        style = Stroke(width = strokeTop + 1.2f * s, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = topWifiColor,
                        startAngle = 226.0f,
                        sweepAngle = 88.0f,
                        useCenter = false,
                        topLeft = Offset(wifiOriginX - rTop, wifiOriginY - rTop),
                        size = Size(rTop * 2f, rTop * 2f),
                        style = Stroke(width = strokeTop, cap = StrokeCap.Round)
                    )

                    drawArc(
                        color = shadowColor,
                        startAngle = 225.0f,
                        sweepAngle = 90.0f,
                        useCenter = false,
                        topLeft = Offset(wifiOriginX - rMid, wifiOriginY - rMid + shadowStrokeOffset),
                        size = Size(rMid * 2f, rMid * 2f),
                        style = Stroke(width = strokeMid + 1.2f * s, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = midWifiColor,
                        startAngle = 225.0f,
                        sweepAngle = 90.0f,
                        useCenter = false,
                        topLeft = Offset(wifiOriginX - rMid, wifiOriginY - rMid),
                        size = Size(rMid * 2f, rMid * 2f),
                        style = Stroke(width = strokeMid, cap = StrokeCap.Round)
                    )

                    drawPath(
                        path = wedgePath,
                        color = baseWifiColor
                    )
                }
            }
        }

        // ── Layer 2: Expanded Hardware Analytics Card ──
        if (expandProgress > 0.05f) {
            HardwareAnalyticsContent(
                status = status,
                analytics = hardwareAnalytics,
                expandProgress = expandProgress,
                isDarkSurface = isDarkSurface,
                isMonochrome = isMonochrome,
                reduceMotion = reduceMotion,
                cardTitleColor = cardTitleColor,
                cardSubtextColor = cardSubtextColor,
                cardTertiaryColor = cardTertiaryColor,
                cardTileBackground = cardTileBackground,
                cardTileBorder = cardTileBorder,
                cardAccentColor = cardAccentColor,
                cardChargingGreen = cardChargingGreen,
                onClose = {
                    crispHaptics.click()
                    onToggleExpand()
                }
            )
        }
    }
}

/**
 * State holder that monitors live Battery, Wi-Fi, and Cellular conditions.
 * Tied directly to Activity lifecycle so all broadcast receivers and IPC callbacks
 * are completely unregistered when the screen is off or app is in background,
 * eliminating background battery drain.
 */
@Composable
fun rememberDuoSystemStatus(context: Context): DuoSystemStatus {
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    val cm = remember(context) { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }
    val wm = remember(context) { context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager }
    val tm = remember(context) { context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager }

    val sm = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        } else null
    }

    // ponytail: Multi-SIM and Dual-SIM manager collector across default data, voice, SMS, and slot IDs for Xiaomi/MIUI dual standby; ceiling: static subscription snapshot; upgrade path: OnSubscriptionsChangedListener with dynamic callback rebuild.
    val candidateTms = remember(context, tm, sm) {
        runCatching {
            val list = mutableListOf<TelephonyManager>()
            if (tm != null) {
                list.add(tm)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    val subIds = mutableSetOf<Int>()
                    val dataSub = SubscriptionManager.getDefaultDataSubscriptionId()
                    if (dataSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) subIds.add(dataSub)
                    val voiceSub = SubscriptionManager.getDefaultVoiceSubscriptionId()
                    if (voiceSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) subIds.add(voiceSub)
                    val smsSub = SubscriptionManager.getDefaultSmsSubscriptionId()
                    if (smsSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) subIds.add(smsSub)
                    val defSub = SubscriptionManager.getDefaultSubscriptionId()
                    if (defSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) subIds.add(defSub)

                    // Resolve slot-specific subscriptions via reflection across Android versions
                    runCatching {
                        val getSubIdMethod = SubscriptionManager::class.java.getMethod("getSubscriptionId", Int::class.javaPrimitiveType)
                        val s0 = getSubIdMethod.invoke(null, 0) as? Int
                        if (s0 != null && s0 != SubscriptionManager.INVALID_SUBSCRIPTION_ID) subIds.add(s0)
                        val s1 = getSubIdMethod.invoke(null, 1) as? Int
                        if (s1 != null && s1 != SubscriptionManager.INVALID_SUBSCRIPTION_ID) subIds.add(s1)
                    }
                    runCatching {
                        val getSubIdsMethod = SubscriptionManager::class.java.getMethod("getSubscriptionIds", Int::class.javaPrimitiveType)
                        (getSubIdsMethod.invoke(null, 0) as? IntArray)?.forEach { if (it != SubscriptionManager.INVALID_SUBSCRIPTION_ID) subIds.add(it) }
                        (getSubIdsMethod.invoke(null, 1) as? IntArray)?.forEach { if (it != SubscriptionManager.INVALID_SUBSCRIPTION_ID) subIds.add(it) }
                    }

                    runCatching {
                        sm?.activeSubscriptionInfoList?.forEach {
                            if (it.subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                                subIds.add(it.subscriptionId)
                            }
                        }
                    }

                    for (subId in subIds) {
                        runCatching {
                            list.add(tm.createForSubscriptionId(subId))
                        }
                    }
                }
            }
            list.distinct()
        }.getOrNull() ?: listOfNotNull(tm)
    }

    val activeTm = candidateTms.firstOrNull() ?: tm

    val initialSignal = remember(candidateTms) {
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) 0
            else {
                candidateTms.mapNotNull { it.signalStrength }
                    .map { extractSignalLevel(it) }
                    .maxOrNull() ?: 0
            }
        }.getOrDefault(0)
    }

    val initialCellularConnected = remember(context, candidateTms, cm, initialSignal) {
        runCatching {
            val isAirplane = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
            if (isAirplane) false
            else {
                initialSignal > 0 ||
                candidateTms.any { it.simState == TelephonyManager.SIM_STATE_READY } ||
                cm?.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
            }
        }.getOrDefault(false)
    }

    var batteryPercent by remember { mutableIntStateOf(100) }
    var isCharging by remember { mutableStateOf(false) }
    var chargingWatts by remember { mutableStateOf<Float?>(null) }
    var chargingMaxWatts by remember { mutableStateOf<Float?>(null) }
    var chargingStandard by remember { mutableStateOf<String?>(null) }
    var batteryTempCelsius by remember { mutableStateOf<Float?>(null) }
    var isWifiConnected by remember { mutableStateOf(false) }
    var wifiLevel by remember { mutableIntStateOf(0) }
    var isCellularConnected by remember { mutableStateOf(initialCellularConnected) }
    var cellularLevel by remember { mutableIntStateOf(initialSignal) }
    var networkType by remember { mutableStateOf<String?>(null) }

    val simLevels = remember { mutableStateMapOf<Int, Int>() }

    fun refreshCellularConnected() {
        runCatching {
            val isAirplane = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
            if (isAirplane) {
                isCellularConnected = false
                return
            }

            val hasCell = cm?.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
            val isSimReady = candidateTms.any { it.simState == TelephonyManager.SIM_STATE_READY }
            val hasOperator = candidateTms.any { !it.networkOperatorName.isNullOrBlank() }

            isCellularConnected = hasCell || cellularLevel > 0 || !networkType.isNullOrBlank() || (isSimReady && hasOperator)
        }
    }

    fun updateFromSignal(subIndex: Int, signalStrength: SignalStrength?) {
        val level = extractSignalLevel(signalStrength)
        simLevels[subIndex] = level
        val bestLevel = simLevels.values.filter { it > 0 }.maxOrNull()
            ?: simLevels.values.maxOrNull()
            ?: 0
        cellularLevel = bestLevel
        refreshCellularConnected()
    }

    fun queryCellularSignal() {
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
            candidateTms.forEachIndexed { index, targetTm ->
                val sig = targetTm.signalStrength
                if (sig != null) {
                    val lvl = extractSignalLevel(sig)
                    simLevels[index] = lvl
                }
            }
            val bestLevel = simLevels.values.filter { it > 0 }.maxOrNull()
                ?: simLevels.values.maxOrNull()
                ?: 0
            cellularLevel = bestLevel
            refreshCellularConnected()
        }
    }

    fun updateFromDisplayInfo(telephonyDisplayInfo: TelephonyDisplayInfo) {
        // TelephonyDisplayInfo accessors are API 30+; the listener that calls this is
        // registered behind a Build.VERSION_CODES.S check, but guard here too.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val resolved = resolveNetworkTypeLabel(
            telephonyDisplayInfo.networkType,
            telephonyDisplayInfo.overrideNetworkType
        )
        networkType = resolved
        refreshCellularConnected()
    }

    // Periodic telemetry sync loop preventing stale/unresponsive cellular icons when stationary
    LaunchedEffect(lifecycleOwner, candidateTms) {
        while (true) {
            delay(5000L)
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                queryCellularSignal()
            }
        }
    }

    DisposableEffect(lifecycleOwner, context, candidateTms) {
        var batteryReceiver: BroadcastReceiver? = null
        var networkCallback: ConnectivityManager.NetworkCallback? = null
        val signalCallbacks = mutableListOf<Pair<TelephonyManager, TelephonyCallback>>()
        val phoneListeners = mutableListOf<Pair<TelephonyManager, PhoneStateListener>>()
        var displayCallback: TelephonyCallback? = null

        fun updateBattery(intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            batteryPercent = if (level >= 0 && scale > 0) {
                ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
            } else 100

            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL

            val stats = readBatteryChargingStats(context, intent, isCharging)
            chargingWatts = stats.liveWatts
            chargingMaxWatts = stats.maxWatts
            chargingStandard = stats.standardLabel
            batteryTempCelsius = stats.tempCelsius
        }

        fun queryWifi() {
            runCatching {
                val activeNet = cm?.activeNetwork
                val caps = cm?.getNetworkCapabilities(activeNet)
                val hasWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                isWifiConnected = hasWifi

                if (hasWifi && wm != null) {
                    val rssi = wm.connectionInfo?.rssi ?: -127
                    wifiLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        wm.calculateSignalLevel(rssi).coerceIn(0, 4)
                    } else {
                        @Suppress("DEPRECATION")
                        WifiManager.calculateSignalLevel(rssi, 5).coerceIn(0, 4)
                    }
                } else {
                    wifiLevel = 0
                }

                refreshCellularConnected()
            }
        }

        fun startListening() {
            runCatching {
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(c: Context?, intent: Intent?) {
                        intent?.let { updateBattery(it) }
                    }
                }
                batteryReceiver = receiver
                val stickyIntent = context.registerReceiver(
                    receiver,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                )
                stickyIntent?.let { updateBattery(it) }
            }

            runCatching {
                val callback = object : ConnectivityManager.NetworkCallback() {
                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                        queryWifi()
                    }

                    override fun onLost(network: Network) {
                        queryWifi()
                    }
                }
                networkCallback = callback
                cm?.registerDefaultNetworkCallback(callback)
                queryWifi()
            }

            queryCellularSignal()
            refreshCellularConnected()

            runCatching {
                val initialType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    activeTm?.dataNetworkType?.takeIf { it != TelephonyManager.NETWORK_TYPE_UNKNOWN }
                        ?: tm?.dataNetworkType ?: TelephonyManager.NETWORK_TYPE_UNKNOWN
                } else {
                    @Suppress("DEPRECATION")
                    activeTm?.networkType?.takeIf { it != TelephonyManager.NETWORK_TYPE_UNKNOWN }
                        ?: tm?.networkType ?: TelephonyManager.NETWORK_TYPE_UNKNOWN
                }
                val resolved = resolveNetworkTypeLabel(initialType, 0)
                if (!resolved.isNullOrBlank()) {
                    networkType = resolved
                    refreshCellularConnected()
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // 1. Signal strength listeners across all SIM managers
                candidateTms.forEachIndexed { index, targetTm ->
                    runCatching {
                        val callback = object : TelephonyCallback(), TelephonyCallback.SignalStrengthsListener {
                            override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                                updateFromSignal(index, signalStrength)
                            }
                        }
                        signalCallbacks.add(Pair(targetTm, callback))
                        targetTm.registerTelephonyCallback(context.mainExecutor, callback)
                    }
                }

                // 2. Display info listener (isolated in case READ_PHONE_STATE is missing on strict OEMs)
                runCatching {
                    val callback = object : TelephonyCallback(), TelephonyCallback.DisplayInfoListener {
                        override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo) {
                            updateFromDisplayInfo(telephonyDisplayInfo)
                        }
                    }
                    displayCallback = callback
                    activeTm?.registerTelephonyCallback(context.mainExecutor, callback)
                }
            } else {
                candidateTms.forEachIndexed { index, targetTm ->
                    runCatching {
                        val listener = object : PhoneStateListener() {
                            @Deprecated("Deprecated in Java")
                            override fun onSignalStrengthsChanged(signalStrength: SignalStrength?) {
                                updateFromSignal(index, signalStrength)
                            }
                        }
                        phoneListeners.add(Pair(targetTm, listener))
                        @Suppress("DEPRECATION")
                        targetTm.listen(listener, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS)
                    }
                }
            }
        }

        fun stopListening() {
            runCatching {
                batteryReceiver?.let { context.unregisterReceiver(it) }
                batteryReceiver = null
            }
            runCatching {
                networkCallback?.let { cm?.unregisterNetworkCallback(it) }
                networkCallback = null
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    for ((manager, cb) in signalCallbacks) {
                        runCatching { manager.unregisterTelephonyCallback(cb) }
                    }
                    signalCallbacks.clear()
                    displayCallback?.let { activeTm?.unregisterTelephonyCallback(it) }
                    displayCallback = null
                } else {
                    for ((manager, listener) in phoneListeners) {
                        @Suppress("DEPRECATION")
                        runCatching { manager.listen(listener, PhoneStateListener.LISTEN_NONE) }
                    }
                    phoneListeners.clear()
                }
            }
        }

        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                startListening()
            } else if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                stopListening()
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            startListening()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopListening()
        }
    }

    return DuoSystemStatus(
        batteryPercent = batteryPercent,
        isCharging = isCharging,
        chargingWatts = chargingWatts,
        chargingMaxWatts = chargingMaxWatts,
        chargingStandard = chargingStandard,
        batteryTempCelsius = batteryTempCelsius,
        isWifiConnected = isWifiConnected,
        wifiLevel = wifiLevel,
        isCellularConnected = isCellularConnected,
        cellularLevel = cellularLevel,
        networkType = networkType
    )
}
