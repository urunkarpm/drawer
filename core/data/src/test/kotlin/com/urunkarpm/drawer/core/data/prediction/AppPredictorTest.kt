package com.urunkarpm.drawer.core.data.prediction

import com.urunkarpm.drawer.core.model.AppInfo
import com.urunkarpm.drawer.core.model.AppUsageProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar

class AppPredictorTest {
    private lateinit var predictor: AppPredictor

    private fun app(packageName: String, label: String) = AppInfo(
        packageName = packageName,
        activityName = "MainActivity",
        label = label
    )

    @Before
    fun setup() {
        predictor = AppPredictor()
    }

    @Test
    fun predictTopApps_returnsOnlyAppsWithUsageEvidence() {
        val now = System.currentTimeMillis()
        val used = app("com.example.used", "Used")
        val neverUsed = app("com.example.never", "Never Used")

        val result = predictor.predictTopApps(
            installedApps = listOf(neverUsed, used),
            usageProfiles = mapOf(
                used.componentKey to AppUsageProfile(totalScore = 4f, lastLaunchTime = now)
            ),
            dockedPackages = emptySet(),
            blacklistedPackages = emptySet(),
            activeNotificationPackages = emptySet(),
            currentTimeMs = now
        )

        assertEquals(listOf(used), result)
        assertFalse(result.contains(neverUsed))
    }

    @Test
    fun predictTopApps_excludesDockedAndBlacklistedApps() {
        val now = System.currentTimeMillis()
        val docked = app("com.example.docked", "Docked")
        val blocked = app("com.example.blocked", "Blocked")
        val allowed = app("com.example.allowed", "Allowed")
        val profiles = listOf(docked, blocked, allowed).associate {
            it.componentKey to AppUsageProfile(totalScore = 5f, lastLaunchTime = now)
        }

        val result = predictor.predictTopApps(
            installedApps = listOf(docked, blocked, allowed),
            usageProfiles = profiles,
            dockedPackages = setOf(docked.packageName),
            blacklistedPackages = setOf(blocked.packageName),
            activeNotificationPackages = emptySet(),
            currentTimeMs = now
        )

        assertEquals(listOf(allowed), result)
    }

    @Test
    fun predictTopApps_prefersRecentlyUsedAppWhenFrequencyIsSimilar() {
        val now = System.currentTimeMillis()
        val recent = app("com.example.recent", "Recent")
        val stale = app("com.example.stale", "Stale")
        val profiles = mapOf(
            recent.componentKey to AppUsageProfile(totalScore = 5f, lastLaunchTime = now),
            stale.componentKey to AppUsageProfile(
                totalScore = 5f,
                lastLaunchTime = now - 10L * 86_400_000L
            )
        )

        val result = predictor.predictTopApps(
            installedApps = listOf(stale, recent),
            usageProfiles = profiles,
            dockedPackages = emptySet(),
            blacklistedPackages = emptySet(),
            activeNotificationPackages = emptySet(),
            currentTimeMs = now
        )

        assertEquals(recent, result.first())
    }

    @Test
    fun predictTopApps_usesTimeOfDayHabitAsTieBreaker() {
        val calendar = Calendar.getInstance().apply {
            set(2026, Calendar.OCTOBER, 27, 9, 0, 0)
        }
        val now = calendar.timeInMillis
        val morning = app("com.example.morning", "Morning")
        val evening = app("com.example.evening", "Evening")
        val profiles = mapOf(
            morning.componentKey to AppUsageProfile(
                totalScore = 10f,
                lastLaunchTime = now,
                weekdaySlots = listOf(20, 0, 0, 0)
            ),
            evening.componentKey to AppUsageProfile(
                totalScore = 10f,
                lastLaunchTime = now,
                weekdaySlots = listOf(0, 0, 20, 0)
            )
        )

        val result = predictor.predictTopApps(
            installedApps = listOf(evening, morning),
            usageProfiles = profiles,
            dockedPackages = emptySet(),
            blacklistedPackages = emptySet(),
            activeNotificationPackages = emptySet(),
            currentTimeMs = now
        )

        assertEquals(morning, result.first())
    }

    @Test
    fun predictTopApps_capsSuggestionsAtSixAndKeepsDeterministicOrder() {
        val now = System.currentTimeMillis()
        val apps = (1..8).map { app("com.example.app$it", "App $it") }
        val profiles = apps.associate {
            it.componentKey to AppUsageProfile(totalScore = 8f, lastLaunchTime = now)
        }

        val result = predictor.predictTopApps(
            installedApps = apps.reversed(),
            usageProfiles = profiles,
            dockedPackages = emptySet(),
            blacklistedPackages = emptySet(),
            activeNotificationPackages = emptySet(),
            currentTimeMs = now
        )

        assertEquals(6, result.size)
        assertEquals(result.map { it.label }.sorted(), result.map { it.label })
        assertTrue(result.none { it.packageName == "com.example.app1" || it.packageName == "com.example.app2" })
    }

    @Test
    fun predictTopApps_returnsEmptyWhenThereIsNoUsageHistory() {
        val apps = listOf(
            app("com.example.phone", "Phone"),
            app("com.example.browser", "Browser"),
            app("com.example.notes", "Notes")
        )

        val result = predictor.predictTopApps(
            installedApps = apps,
            usageProfiles = emptyMap(),
            dockedPackages = emptySet(),
            blacklistedPackages = emptySet(),
            activeNotificationPackages = emptySet()
        )

        assertTrue(result.isEmpty())
    }
}
