package com.urunkarpm.drawer.feature.home.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HardwareAnalyticsTelemetryTest {

    @Test
    fun parseProcStatLine_parsesValidCpuLine() {
        val sample = parseProcStatLine("cpu  1000 50 300 4000 200 10 20 0 0 0")
        requireNotNull(sample)
        assertEquals(4200L, sample.idle) // idle(4000) + iowait(200)
        assertEquals(5580L, sample.total)
    }

    @Test
    fun parseProcStatLine_rejectsNonAggregateLine() {
        assertNull(parseProcStatLine("cpu0 100 0 50 400 10 0 0 0 0 0"))
        assertNull(parseProcStatLine("intr 12345"))
    }

    @Test
    fun computeProcStatCpuPercent_calculatesDeltaCorrectly() {
        val prev = ProcStatSample(idle = 4000L, total = 5000L)
        val curr = ProcStatSample(idle = 4500L, total = 6000L)
        val percent = computeProcStatCpuPercent(prev, curr)
        requireNotNull(percent)
        // active delta = 1000 - 500 = 500; total delta = 1000 -> 50%
        assertEquals(50f, percent, 0.01f)
    }

    @Test
    fun normalizeThermalTemp_handlesMillidegreesDecidegreesAndCelsius() {
        assertEquals(42.5f, normalizeThermalTemp(42500f)!!, 0.01f)
        assertEquals(36.2f, normalizeThermalTemp(362f)!!, 0.01f)
        assertEquals(34.0f, normalizeThermalTemp(34.0f)!!, 0.01f)
        assertNull(normalizeThermalTemp(0f))
        assertNull(normalizeThermalTemp(200000f))
    }

    @Test
    fun formatHelpers_formatStorageDataAndThroughputCleanly() {
        val gb = 1024L * 1024L * 1024L
        assertEquals("64.0 / 128 GB", formatGbPair(64L * gb, 128L * gb))
        assertEquals("1.50 GB", formatBytesCompact((1.5 * gb).toLong()))
        assertEquals("512 KB/s", formatThroughput(512f * 1024f))
        assertEquals("2.5 MB/s", formatThroughput(2.5f * 1024f * 1024f))
    }

    @Test
    fun clockSpeedHelpers_formatAndComputeRpmFraction() {
        assertEquals("--", formatClockSpeed(0f))
        assertEquals("800 MHz", formatClockSpeed(800f))
        assertEquals("2.84 GHz", formatClockSpeed(2840f))
        assertEquals(0f, computeCpuRpmFraction(1200f, 0f), 0.001f)
        assertEquals(0.5f, computeCpuRpmFraction(1600f, 3200f), 0.001f)
        assertEquals(1f, computeCpuRpmFraction(3500f, 3200f), 0.001f)
    }

    @Test
    fun classifyTemperatureState_mapsThresholdsAccurately() {
        assertEquals(TemperatureState.UNAVAILABLE, classifyTemperatureState(null))
        assertEquals(TemperatureState.UNAVAILABLE, classifyTemperatureState(Float.NaN))
        assertEquals(TemperatureState.COOL, classifyTemperatureState(34f))
        assertEquals(TemperatureState.NORMAL, classifyTemperatureState(42f))
        assertEquals(TemperatureState.WARM, classifyTemperatureState(54f))
        assertEquals(TemperatureState.HOT, classifyTemperatureState(68f))
    }

    @Test
    fun computeAutoScaleMaxBps_appliesFloorAndHeadroom() {
        val floor = computeAutoScaleMaxBps(listOf(0f, 1024f), listOf(512f))
        assertEquals(32f * 1024f, floor, 0.1f)

        val scaled = computeAutoScaleMaxBps(listOf(100f * 1024f), listOf(200f * 1024f))
        assertEquals(240f * 1024f, scaled, 0.1f)
    }

    @Test
    fun formatStepCount_formatsWithGroupingAndClampsNegative() {
        assertEquals("0", formatStepCount(-5L))
        assertEquals("0", formatStepCount(0L))
        assertEquals("842", formatStepCount(842L))
        assertEquals("4,280", formatStepCount(4280L))
        assertEquals("12,345", formatStepCount(12345L))
    }

    @Test
    fun computeDailySteps_tracksIncrementsPreservesAcrossRebootAndResetsDaily() {
        // First reading of the day establishes baseline -> 0 steps today
        val (day1Init, state1) = computeDailySteps(null, 5000L, "2026-12-20")
        assertEquals(0L, day1Init)

        // Same day walking adds delta
        val (day1Walk, state2) = computeDailySteps(state1, 5450L, "2026-12-20")
        assertEquals(450L, day1Walk)

        // Device reboots mid-day (sensor resets below lastSensorSteps)
        val (day1AfterReboot, state3) = computeDailySteps(state2, 120L, "2026-12-20")
        assertEquals(570L, day1AfterReboot)

        // Midnight rollover resets today's steps to 0 with new baseline
        val (day2Reset, state4) = computeDailySteps(state3, 120L, "2026-12-21")
        assertEquals(0L, day2Reset)

        val (day2Walk, _) = computeDailySteps(state4, 320L, "2026-12-21")
        assertEquals(200L, day2Walk)
    }

    @Test
    fun currentDailySteps_returnsSavedCountForTodayAndNullForStaleDate() {
        assertNull(currentDailySteps(null, "2026-12-20"))
        val state = DailyStepState(
            date = "2026-12-20",
            baselineSensorSteps = 5000L,
            accumulatedTodaySteps = 120L,
            lastSensorSteps = 5450L
        )
        assertEquals(570L, currentDailySteps(state, "2026-12-20"))
        assertNull(currentDailySteps(state, "2026-12-21"))
    }
}
