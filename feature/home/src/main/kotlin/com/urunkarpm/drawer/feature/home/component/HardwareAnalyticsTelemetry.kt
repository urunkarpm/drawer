package com.urunkarpm.drawer.feature.home.component

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.TrafficStats
import android.os.Build
import android.os.Environment
import android.os.HardwarePropertiesManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

private const val TELEMETRY_HISTORY_CAPACITY = 24

enum class TemperatureState(val label: String) {
    COOL("Cool"),
    NORMAL("Normal"),
    WARM("Warm"),
    HOT("Hot"),
    UNAVAILABLE("Unavailable")
}

internal fun classifyTemperatureState(tempCelsius: Float?): TemperatureState {
    if (tempCelsius == null || tempCelsius.isNaN()) return TemperatureState.UNAVAILABLE
    return when {
        tempCelsius < 38f -> TemperatureState.COOL
        tempCelsius < 48f -> TemperatureState.NORMAL
        tempCelsius < 60f -> TemperatureState.WARM
        else -> TemperatureState.HOT
    }
}

internal fun isReducedMotionEnabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}

/**
 * Real-time hardware analytics snapshot displayed when the Duo Status Icon is expanded.
 */
@Immutable
data class HardwareAnalyticsSnapshot(
    val hasSampled: Boolean = false,
    // Capacity
    val storageUsedBytes: Long = 0L,
    val storageTotalBytes: Long = 0L,
    val storageFraction: Float = 0f,
    val ramUsedBytes: Long = 0L,
    val ramTotalBytes: Long = 0L,
    val ramFraction: Float = 0f,
    val dataUsageBytes: Long = 0L,
    val dataUsageSupported: Boolean = true,
    // Clock Speed & Temperature
    val cpuClockMhz: Float = 0f,
    val cpuMaxClockMhz: Float = 0f,
    val cpuTempCelsius: Float = 0f,
    val cpuTempAvailable: Boolean = false,
    // Real-time Performance & Activity
    val stepCount: Long? = null,
    val stepSensorSupported: Boolean = true,
    val stepPermissionGranted: Boolean = true,
    val netDownloadBytesPerSec: Float = 0f,
    val netUploadBytesPerSec: Float = 0f,
    val netDownloadHistoryBps: List<Float> = emptyList(),
    val netUploadHistoryBps: List<Float> = emptyList()
)

internal data class ProcStatSample(
    val idle: Long,
    val total: Long
)

/**
 * Parses the aggregate `cpu ` line from `/proc/stat`.
 */
internal fun parseProcStatLine(line: String): ProcStatSample? {
    val trimmed = line.trim()
    if (!trimmed.startsWith("cpu ")) return null
    val parts = trimmed.split(Regex("\\s+")).drop(1)
    if (parts.size < 4) return null
    val values = parts.mapNotNull { it.toLongOrNull() }
    if (values.size < 4) return null
    val idle = values[3] + (values.getOrNull(4) ?: 0L)
    val total = values.sum()
    return ProcStatSample(idle = idle, total = total)
}

/**
 * Computes CPU utilization percentage [0..100] from two `/proc/stat` samples.
 */
internal fun computeProcStatCpuPercent(prev: ProcStatSample, curr: ProcStatSample): Float? {
    val totalDelta = curr.total - prev.total
    val idleDelta = curr.idle - prev.idle
    if (totalDelta <= 0L) return null
    val active = (totalDelta - idleDelta).coerceAtLeast(0L)
    return ((active.toFloat() / totalDelta.toFloat()) * 100f).coerceIn(0f, 100f)
}

/**
 * Normalizes raw sysfs thermal zone values (millidegrees, decidegrees, or degrees Celsius).
 */
internal fun normalizeThermalTemp(raw: Float): Float? {
    val celsius = when {
        raw > 1000f -> raw / 1000f
        raw > 200f -> raw / 10f
        else -> raw
    }
    return celsius.takeIf { it in 5f..120f }
}

internal fun formatGbPair(usedBytes: Long, totalBytes: Long): String {
    if (totalBytes <= 0L) return "--"
    val gb = 1024.0 * 1024.0 * 1024.0
    val usedGb = usedBytes / gb
    val totalGb = totalBytes / gb
    val usedStr = if (usedGb >= 100.0) String.format(Locale.US, "%.0f", usedGb) else String.format(Locale.US, "%.1f", usedGb)
    val totalStr = if (totalGb >= 10.0) String.format(Locale.US, "%.0f", totalGb) else String.format(Locale.US, "%.1f", totalGb)
    return "$usedStr / $totalStr GB"
}

internal fun formatBytesCompact(bytes: Long): String {
    if (bytes < 0L) return "N/A"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

internal fun formatClockSpeed(mhz: Float): String {
    if (mhz <= 0f) return "--"
    return if (mhz >= 1000f) {
        String.format(Locale.US, "%.2f GHz", mhz / 1000f)
    } else {
        String.format(Locale.US, "%.0f MHz", mhz)
    }
}

internal fun computeCpuRpmFraction(currentMhz: Float, maxMhz: Float): Float {
    if (maxMhz <= 0f || currentMhz <= 0f) return 0f
    return (currentMhz / maxMhz).coerceIn(0f, 1f)
}

internal fun formatThroughput(bytesPerSec: Float): String {
    val safe = bytesPerSec.coerceAtLeast(0f)
    val kb = 1024f
    val mb = kb * 1024f
    return when {
        safe >= mb -> String.format(Locale.US, "%.1f MB/s", safe / mb)
        safe >= kb -> String.format(Locale.US, "%.0f KB/s", safe / kb)
        else -> String.format(Locale.US, "%.0f B/s", safe)
    }
}

internal fun formatStepCount(steps: Long): String {
    return NumberFormat.getIntegerInstance(Locale.US).format(steps.coerceAtLeast(0L))
}

internal data class DailyStepState(
    val date: String,
    val baselineSensorSteps: Long,
    val accumulatedTodaySteps: Long,
    val lastSensorSteps: Long
)

/**
 * Computes today's step count from the cumulative since-boot hardware step counter,
 * resetting to 0 whenever [todayDate] changes and preserving earlier steps across reboots.
 */
internal fun computeDailySteps(
    prev: DailyStepState?,
    rawSensorSteps: Long,
    todayDate: String
): Pair<Long, DailyStepState> {
    val safeRaw = rawSensorSteps.coerceAtLeast(0L)
    if (prev == null || prev.date != todayDate) {
        val nextState = DailyStepState(
            date = todayDate,
            baselineSensorSteps = safeRaw,
            accumulatedTodaySteps = 0L,
            lastSensorSteps = safeRaw
        )
        return 0L to nextState
    }
    if (safeRaw < prev.lastSensorSteps) {
        val priorSegment = (prev.lastSensorSteps - prev.baselineSensorSteps).coerceAtLeast(0L)
        val newAccumulated = prev.accumulatedTodaySteps + priorSegment
        val nextState = DailyStepState(
            date = todayDate,
            baselineSensorSteps = 0L,
            accumulatedTodaySteps = newAccumulated,
            lastSensorSteps = safeRaw
        )
        return (newAccumulated + safeRaw) to nextState
    }
    val currentSegment = (safeRaw - prev.baselineSensorSteps).coerceAtLeast(0L)
    val totalToday = prev.accumulatedTodaySteps + currentSegment
    val nextState = prev.copy(lastSensorSteps = safeRaw)
    return totalToday to nextState
}

internal fun currentDailySteps(state: DailyStepState?, todayDate: String): Long? {
    if (state == null || state.date != todayDate) return null
    return state.accumulatedTodaySteps + (state.lastSensorSteps - state.baselineSensorSteps).coerceAtLeast(0L)
}

private const val STEP_PREFS_NAME = "drawer_daily_step_counter"
private const val KEY_STEP_DATE = "date"
private const val KEY_STEP_BASELINE = "baseline_sensor_steps"
private const val KEY_STEP_ACCUMULATED = "accumulated_today_steps"
private const val KEY_STEP_LAST_RAW = "last_sensor_steps"

private fun loadDailyStepState(context: Context): DailyStepState? {
    val prefs = context.getSharedPreferences(STEP_PREFS_NAME, Context.MODE_PRIVATE)
    val date = prefs.getString(KEY_STEP_DATE, null) ?: return null
    return DailyStepState(
        date = date,
        baselineSensorSteps = prefs.getLong(KEY_STEP_BASELINE, 0L),
        accumulatedTodaySteps = prefs.getLong(KEY_STEP_ACCUMULATED, 0L),
        lastSensorSteps = prefs.getLong(KEY_STEP_LAST_RAW, 0L)
    )
}

private fun saveDailyStepState(context: Context, state: DailyStepState) {
    context.getSharedPreferences(STEP_PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_STEP_DATE, state.date)
        .putLong(KEY_STEP_BASELINE, state.baselineSensorSteps)
        .putLong(KEY_STEP_ACCUMULATED, state.accumulatedTodaySteps)
        .putLong(KEY_STEP_LAST_RAW, state.lastSensorSteps)
        .apply()
}

internal fun hasActivityRecognitionPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACTIVITY_RECOGNITION
    ) == PackageManager.PERMISSION_GRANTED
}

/**
 * Stateful hardware telemetry sampler that reads storage, RAM, data usage, CPU clock/temp,
 * and network up/down rates on a background dispatcher.
 */
private class HardwareTelemetrySampler(private val context: Context) {
    private val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

    private var prevProcStat: ProcStatSample? = null
    private var prevAppCpuMs: Long = Process.getElapsedCpuTime()
    private var prevWallMs: Long = SystemClock.elapsedRealtime()

    private var prevNetRxBytes: Long? = null
    private var prevNetTxBytes: Long? = null
    private var prevNetTimeMs: Long = 0L

    private val netDownloadHistory = ArrayDeque<Float>(TELEMETRY_HISTORY_CAPACITY)
    private val netUploadHistory = ArrayDeque<Float>(TELEMETRY_HISTORY_CAPACITY)
    private var cachedDeviceMaxClockMhz: Float? = null

    fun resetSession() {
        prevProcStat = null
        prevAppCpuMs = Process.getElapsedCpuTime()
        prevWallMs = SystemClock.elapsedRealtime()
        prevNetRxBytes = null
        prevNetTxBytes = null
        prevNetTimeMs = 0L
        netDownloadHistory.clear()
        netUploadHistory.clear()
    }

    private fun pushSample(buffer: ArrayDeque<Float>, value: Float) {
        if (buffer.size >= TELEMETRY_HISTORY_CAPACITY) {
            buffer.removeFirst()
        }
        buffer.addLast(value.coerceAtLeast(0f))
    }

    fun sample(fallbackBatteryTempCelsius: Float?): HardwareAnalyticsSnapshot {
        // 1. Storage (Internal Data Partition)
        var storageTotal = 0L
        var storageUsed = 0L
        var storageFrac = 0f
        runCatching {
            val statFs = StatFs(Environment.getDataDirectory().absolutePath)
            storageTotal = statFs.totalBytes
            val avail = statFs.availableBytes
            storageUsed = (storageTotal - avail).coerceAtLeast(0L)
            storageFrac = if (storageTotal > 0L) (storageUsed.toFloat() / storageTotal.toFloat()).coerceIn(0f, 1f) else 0f
        }

        // 2. RAM
        var ramTotal = 0L
        var ramUsed = 0L
        var ramFrac = 0f
        runCatching {
            if (activityManager != null) {
                val memInfo = ActivityManager.MemoryInfo()
                activityManager.getMemoryInfo(memInfo)
                ramTotal = memInfo.totalMem
                ramUsed = (memInfo.totalMem - memInfo.availMem).coerceAtLeast(0L)
                ramFrac = if (ramTotal > 0L) (ramUsed.toFloat() / ramTotal.toFloat()).coerceIn(0f, 1f) else 0f
            }
        }

        // 3. Data Usage (Total since boot via TrafficStats)
        val rawRx = TrafficStats.getTotalRxBytes()
        val rawTx = TrafficStats.getTotalTxBytes()
        val dataSupported = rawRx >= 0L && rawTx >= 0L
        val totalDataBytes = if (dataSupported) rawRx + rawTx else 0L

        // 4. Network Real-time Upload & Download Speed
        val nowMs = SystemClock.elapsedRealtime()
        var downloadBps = 0f
        var uploadBps = 0f
        if (dataSupported) {
            val prevRx = prevNetRxBytes
            val prevTx = prevNetTxBytes
            if (prevRx != null && prevTx != null && prevRx >= 0L && prevTx >= 0L && nowMs > prevNetTimeMs) {
                val dtSec = ((nowMs - prevNetTimeMs).coerceAtLeast(100L)) / 1000f
                val dRx = (rawRx - prevRx).coerceAtLeast(0L)
                val dTx = (rawTx - prevTx).coerceAtLeast(0L)
                downloadBps = dRx / dtSec
                uploadBps = dTx / dtSec
            }
            prevNetRxBytes = rawRx
            prevNetTxBytes = rawTx
            prevNetTimeMs = nowMs
        }

        // 5. CPU Clock Speed & Device Max Clock Speed
        val (cpuClockMhz, cpuMaxClockMhz) = readCpuClockSpeedMhz(nowMs)

        // 6. CPU Temperature
        val cpuTemp = readCpuTempCelsius(fallbackBatteryTempCelsius)

        // 7. Network History
        pushSample(netDownloadHistory, downloadBps)
        pushSample(netUploadHistory, uploadBps)

        return HardwareAnalyticsSnapshot(
            hasSampled = true,
            storageUsedBytes = storageUsed,
            storageTotalBytes = storageTotal,
            storageFraction = storageFrac,
            ramUsedBytes = ramUsed,
            ramTotalBytes = ramTotal,
            ramFraction = ramFrac,
            dataUsageBytes = totalDataBytes,
            dataUsageSupported = dataSupported,
            cpuClockMhz = cpuClockMhz,
            cpuMaxClockMhz = cpuMaxClockMhz,
            cpuTempCelsius = cpuTemp ?: 0f,
            cpuTempAvailable = cpuTemp != null,
            stepPermissionGranted = hasActivityRecognitionPermission(context),
            netDownloadBytesPerSec = downloadBps,
            netUploadBytesPerSec = uploadBps,
            netDownloadHistoryBps = netDownloadHistory.toList(),
            netUploadHistoryBps = netUploadHistory.toList()
        )
    }

    private fun readDeviceMaxClockMhz(): Float {
        cachedDeviceMaxClockMhz?.takeIf { it > 0f }?.let { return it }

        var maxFreqKhz = 0f
        // Scan per-core cpufreq directories
        runCatching {
            for (i in 0 until 16) {
                val base = "/sys/devices/system/cpu/cpu$i/cpufreq"
                val maxFile = File("$base/cpuinfo_max_freq").takeIf { it.canRead() }
                    ?: File("$base/scaling_max_freq").takeIf { it.canRead() }
                    ?: continue
                val freqKhz = maxFile.readText().trim().toFloatOrNull() ?: continue
                if (freqKhz > maxFreqKhz) {
                    maxFreqKhz = freqKhz
                }
            }
        }

        // Fallback: scan cpufreq policy directories
        if (maxFreqKhz <= 0f) {
            runCatching {
                File("/sys/devices/system/cpu/cpufreq").listFiles()?.forEach { policyDir ->
                    if (policyDir.isDirectory && policyDir.name.startsWith("policy")) {
                        val maxFile = File(policyDir, "cpuinfo_max_freq").takeIf { it.canRead() }
                            ?: File(policyDir, "scaling_max_freq").takeIf { it.canRead() }
                            ?: return@forEach
                        val freqKhz = maxFile.readText().trim().toFloatOrNull() ?: return@forEach
                        if (freqKhz > maxFreqKhz) {
                            maxFreqKhz = freqKhz
                        }
                    }
                }
            }
        }

        val maxMhz = (maxFreqKhz / 1000f).coerceAtLeast(0f)
        if (maxMhz > 0f) {
            cachedDeviceMaxClockMhz = maxMhz
        }
        return maxMhz
    }

    private fun readCpuClockSpeedMhz(nowMs: Long): Pair<Float, Float> {
        var maxMhz = readDeviceMaxClockMhz()
        var peakCurKhz = 0f
        var foundCur = false

        runCatching {
            for (i in 0 until 16) {
                val base = "/sys/devices/system/cpu/cpu$i/cpufreq"
                val curFile = File("$base/scaling_cur_freq").takeIf { it.canRead() }
                    ?: File("$base/cpuinfo_cur_freq").takeIf { it.canRead() }
                    ?: continue
                val curKhz = curFile.readText().trim().toFloatOrNull() ?: continue
                if (curKhz > 0f) {
                    foundCur = true
                    if (curKhz > peakCurKhz) {
                        peakCurKhz = curKhz
                    }
                }
            }
        }

        if (!foundCur) {
            runCatching {
                File("/sys/devices/system/cpu/cpufreq").listFiles()?.forEach { policyDir ->
                    if (policyDir.isDirectory && policyDir.name.startsWith("policy")) {
                        val curFile = File(policyDir, "scaling_cur_freq").takeIf { it.canRead() }
                            ?: File(policyDir, "cpuinfo_cur_freq").takeIf { it.canRead() }
                            ?: return@forEach
                        val curKhz = curFile.readText().trim().toFloatOrNull() ?: return@forEach
                        if (curKhz > 0f) {
                            foundCur = true
                            if (curKhz > peakCurKhz) {
                                peakCurKhz = curKhz
                            }
                        }
                    }
                }
            }
        }

        val currentMhz = if (foundCur) {
            (peakCurKhz / 1000f).coerceAtLeast(0f)
        } else if (maxMhz > 0f) {
            // SELinux fallback: estimate active clock from CPU utilization percentage
            (readCpuUsagePercent(nowMs) / 100f) * maxMhz
        } else {
            0f
        }

        if (maxMhz <= 0f && currentMhz > 0f) {
            maxMhz = currentMhz
        }

        return currentMhz to maxMhz
    }

    private fun readCpuUsagePercent(nowMs: Long): Float {
        // Tier 1: /proc/stat
        runCatching {
            val firstLine = File("/proc/stat").bufferedReader().use { it.readLine() }
            if (firstLine != null) {
                val curr = parseProcStatLine(firstLine)
                if (curr != null) {
                    val prev = prevProcStat
                    prevProcStat = curr
                    if (prev != null) {
                        computeProcStatCpuPercent(prev, curr)?.let { return it }
                    }
                }
            }
        }

        // Tier 2: /sys/devices/system/cpu/cpu*/cpufreq/ (frequency utilization across cores)
        runCatching {
            var sumRatio = 0f
            var count = 0
            for (i in 0 until 16) {
                val base = "/sys/devices/system/cpu/cpu$i/cpufreq"
                val curFile = File("$base/scaling_cur_freq")
                if (!curFile.exists()) continue
                val curFreq = curFile.readText().trim().toFloatOrNull() ?: continue
                val maxFile = File("$base/cpuinfo_max_freq").takeIf { it.exists() }
                    ?: File("$base/scaling_max_freq")
                val maxFreq = if (maxFile.exists()) maxFile.readText().trim().toFloatOrNull() else null
                if (maxFreq != null && maxFreq > 0f) {
                    sumRatio += (curFreq / maxFreq).coerceIn(0f, 1f)
                    count++
                }
            }
            if (count > 0) {
                return ((sumRatio / count) * 100f).coerceIn(0f, 100f)
            }
        }

        // Tier 3: /proc/loadavg
        runCatching {
            val loadLine = File("/proc/loadavg").readText().trim()
            val load1m = loadLine.split(Regex("\\s+")).firstOrNull()?.toFloatOrNull()
            if (load1m != null) {
                val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
                return ((load1m / cores) * 100f).coerceIn(0f, 100f)
            }
        }

        // Tier 4: App process CPU time delta fallback
        val currCpuMs = Process.getElapsedCpuTime()
        val dtWall = (nowMs - prevWallMs).coerceAtLeast(100L)
        val dtCpu = (currCpuMs - prevAppCpuMs).coerceAtLeast(0L)
        prevAppCpuMs = currCpuMs
        prevWallMs = nowMs
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        return ((dtCpu.toFloat() / (dtWall * cores).toFloat()) * 100f).coerceIn(1f, 100f)
    }

    private fun readCpuTempCelsius(fallbackBatteryTemp: Float?): Float? {
        // Tier 1: /sys/class/thermal/thermal_zone*/
        runCatching {
            var bestCpuTemp: Float? = null
            var anyZoneTemp: Float? = null
            for (i in 0..64) {
                val zoneDir = File("/sys/class/thermal/thermal_zone$i")
                if (!zoneDir.exists()) break
                val tempRaw = File(zoneDir, "temp").takeIf { it.canRead() }
                    ?.readText()?.trim()?.toFloatOrNull() ?: continue
                val normalized = normalizeThermalTemp(tempRaw) ?: continue
                val type = File(zoneDir, "type").takeIf { it.canRead() }
                    ?.readText()?.trim()?.lowercase(Locale.US).orEmpty()

                if (type.contains("cpu") || type.contains("soc") || type.contains("tsens") ||
                    type.contains("ap") || type.contains("mtktscpu") || type.contains("exynos") ||
                    type.contains("big") || type.contains("little") || type.contains("prime")
                ) {
                    if (bestCpuTemp == null || normalized > bestCpuTemp) {
                        bestCpuTemp = normalized
                    }
                } else if (anyZoneTemp == null) {
                    anyZoneTemp = normalized
                }
            }
            if (bestCpuTemp != null) return bestCpuTemp
            if (anyZoneTemp != null) return anyZoneTemp
        }

        // Tier 2: HardwarePropertiesManager (Android 7+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching {
                val hpm = context.getSystemService(Context.HARDWARE_PROPERTIES_SERVICE) as? HardwarePropertiesManager
                val temps = hpm?.getDeviceTemperatures(
                    HardwarePropertiesManager.DEVICE_TEMPERATURE_CPU,
                    HardwarePropertiesManager.TEMPERATURE_CURRENT
                )
                val valid = temps?.filter { it in 5f..120f }
                if (!valid.isNullOrEmpty()) {
                    return valid.average().toFloat()
                }
            }
        }

        // Tier 3: Battery temperature fallback (only if actually available)
        return fallbackBatteryTemp?.takeIf { it in 5f..120f }
    }
}

/**
 * Samples hardware telemetry every 1 second while [isActive] is true.
 * Zero background work when collapsed.
 */
@Composable
fun rememberHardwareAnalytics(
    context: Context,
    isActive: Boolean,
    batteryTempCelsius: Float?
): HardwareAnalyticsSnapshot {
    val sampler = remember(context) { HardwareTelemetrySampler(context) }
    var snapshot by remember { mutableStateOf(HardwareAnalyticsSnapshot()) }
    val latestBatteryTemp by rememberUpdatedState(batteryTempCelsius)
    var stepCount by remember { mutableStateOf<Long?>(null) }
    var stepSensorSupported by remember { mutableStateOf(true) }
    var cachedStepState by remember { mutableStateOf<DailyStepState?>(null) }
    var hasLoadedStepState by remember { mutableStateOf(false) }

    val stepPermissionGranted = snapshot.stepPermissionGranted

    LaunchedEffect(isActive, stepPermissionGranted, context) {
        if (!isActive || !stepPermissionGranted) {
            hasLoadedStepState = false
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) { loadDailyStepState(context) }
        cachedStepState = loaded
        currentDailySteps(loaded, LocalDate.now().toString())?.let { initialSteps ->
            stepCount = initialSteps
        }
        hasLoadedStepState = true
    }

    DisposableEffect(isActive, stepPermissionGranted, hasLoadedStepState, context) {
        if (!isActive || !stepPermissionGranted || !hasLoadedStepState) {
            return@DisposableEffect onDispose { }
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val stepSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sensorManager == null || stepSensor == null) {
            stepSensorSupported = false
            return@DisposableEffect onDispose { }
        }
        stepSensorSupported = true
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawSteps = event.values.firstOrNull()?.toLong() ?: return
                val today = LocalDate.now().toString()
                val prev = cachedStepState
                val (dailySteps, nextState) = computeDailySteps(prev, rawSteps, today)
                if (nextState != prev) {
                    cachedStepState = nextState
                    saveDailyStepState(context, nextState)
                }
                stepCount = dailySteps
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val registered = sensorManager.registerListener(
            listener,
            stepSensor,
            SensorManager.SENSOR_DELAY_NORMAL
        )
        if (!registered) {
            stepSensorSupported = false
        }
        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    LaunchedEffect(isActive, sampler) {
        if (!isActive) return@LaunchedEffect
        sampler.resetSession()
        while (true) {
            val next = withContext(Dispatchers.IO) {
                sampler.sample(latestBatteryTemp)
            }
            snapshot = next
            delay(1000L)
        }
    }

    return snapshot.copy(
        stepCount = stepCount,
        stepSensorSupported = stepSensorSupported
    )
}
