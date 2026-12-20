package com.urunkarpm.drawer.core.data.prediction

import com.urunkarpm.drawer.core.model.AppInfo
import com.urunkarpm.drawer.core.model.AppUsageProfile
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt

@Singleton
class AppPredictor @Inject constructor() {

    @Suppress("UNUSED_PARAMETER")
    fun predictTopApps(
        installedApps: List<AppInfo>,
        usageProfiles: Map<String, AppUsageProfile>,
        dockedPackages: Set<String>,
        blacklistedPackages: Set<String>,
        activeNotificationPackages: Set<String>,
        lastExitedPackage: String? = null,
        currentTimeMs: Long = System.currentTimeMillis(),
        maxSuggestions: Int = 6
    ): List<AppInfo> {
        if (installedApps.isEmpty() || maxSuggestions <= 0) return emptyList()

        val calendar = Calendar.getInstance().apply { timeInMillis = currentTimeMs }
        val isWeekend = calendar.get(Calendar.DAY_OF_WEEK) in
            setOf(Calendar.SATURDAY, Calendar.SUNDAY)
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val slot = when (hour) {
            in 6..11 -> 0
            in 12..16 -> 1
            in 17..21 -> 2
            else -> 3
        }

        return installedApps.asSequence()
            .filter { app ->
                app.label.isNotBlank() &&
                    app.packageName !in dockedPackages &&
                    app.packageName !in blacklistedPackages &&
                    !isIgnoredSystemPackage(app.packageName)
            }
            .distinctBy { it.packageName }
            .mapNotNull { app ->
                val profile = usageProfiles[app.componentKey]
                    ?: usageProfiles[app.packageName]
                    ?: return@mapNotNull null

                // A profile without a real launch signal is not a recommendation.
                if (profile.totalScore <= 0f || profile.lastLaunchTime <= 0L) {
                    return@mapNotNull null
                }

                val ageMs = (currentTimeMs - profile.lastLaunchTime).coerceAtLeast(0L)
                val ageDays = ageMs / MILLIS_PER_DAY
                val freshness = when {
                    ageDays <= 1.0 -> 1.25f
                    ageDays <= 3.0 -> 1.15f
                    ageDays <= 7.0 -> 1.0f
                    ageDays <= 14.0 -> 0.75f
                    ageDays <= 30.0 -> 0.45f
                    else -> 0.20f
                }

                val slots = if (isWeekend) profile.weekendSlots else profile.weekdaySlots
                val slotTotal = slots.sum().coerceAtLeast(0)
                val slotAffinity = if (slotTotal > 0) {
                    val share = slots.getOrElse(slot) { 0 }.coerceAtLeast(0).toFloat() / slotTotal
                    1f + (share * 1.4f).coerceAtMost(0.35f)
                } else {
                    1f
                }

                // Log-like frequency prevents one very heavily used app from dominating.
                val frequency = sqrt(profile.totalScore.coerceAtLeast(0.01f))
                val score = frequency * freshness * slotAffinity
                app to score
            }
            .sortedWith(
                compareByDescending<Pair<AppInfo, Float>> { it.second }
                    .thenBy { it.first.label.lowercase() }
                    .thenBy { it.first.packageName }
            )
            .take(maxSuggestions)
            .map { it.first }
            .toList()
    }

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000.0

        private val IGNORED_SYSTEM_PREFIXES = listOf(
            "com.google.android.gms",
            "com.google.android.webview",
            "com.android.webview",
            "com.google.android.tts",
            "com.android.carrierconfig",
            "com.google.android.overlay",
            "com.google.android.ext",
            "com.android.stk",
            "com.google.android.marvin.talkback",
            "com.google.android.as",
            "com.google.android.feedback"
        )

        private fun isIgnoredSystemPackage(pkgName: String): Boolean {
            val pkg = pkgName.lowercase()
            return IGNORED_SYSTEM_PREFIXES.any { pkg.startsWith(it) }
        }
    }
}
