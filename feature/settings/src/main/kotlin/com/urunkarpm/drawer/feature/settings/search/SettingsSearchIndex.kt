package com.urunkarpm.drawer.feature.settings.search

import com.urunkarpm.drawer.feature.settings.subscreen.SettingsSection
import kotlin.math.abs
import kotlin.math.min

data class SettingsSearchItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val section: SettingsSection,
    val highlightKey: String? = null,
    val keywords: List<String> = emptyList(),
    val aliases: List<String> = emptyList()
)

data class SettingsSearchResult(
    val item: SettingsSearchItem,
    val score: Int
)

object SettingsSearchEngine {

    private val stopWords = setOf(
        "how", "to", "do", "i", "can", "the", "a", "an", "my", "in", "on", "of",
        "for", "is", "are", "it", "with", "from", "and", "or", "want", "need",
        "where", "find", "please", "make", "change", "set", "turn", "enable",
        "disable", "toggle", "open", "show", "get", "put", "add", "remove"
    )

    val allItems: List<SettingsSearchItem> = listOf(
        // ── Appearance & Style ────────────────────────────────────────────────
        SettingsSearchItem(
            id = "monochrome_vibe",
            title = "Monochrome Vibe",
            subtitle = "Mute all colors, app icons, and wallpaper to an editorial AMOLED monochrome aesthetic",
            section = SettingsSection.APPEARANCE,
            highlightKey = "MONOCHROME",
            keywords = listOf("monochrome", "grayscale", "grey", "gray", "black and white", "bw", "minimal", "mute colors", "desaturate", "editorial", "amoled"),
            aliases = listOf("no color", "colorless", "bw mode")
        ),
        SettingsSearchItem(
            id = "theme_mode",
            title = "Theme Mode",
            subtitle = "Switch between System, Light, Dark, and pure AMOLED black",
            section = SettingsSection.APPEARANCE,
            keywords = listOf("theme", "dark mode", "light mode", "amoled", "oled", "black", "night", "system theme", "appearance")
        ),
        SettingsSearchItem(
            id = "dynamic_color",
            title = "Dynamic Color (Material You)",
            subtitle = "Derive accent colors from your wallpaper",
            section = SettingsSection.APPEARANCE,
            keywords = listOf("material you", "dynamic color", "wallpaper color", "accent", "monet", "palette")
        ),
        SettingsSearchItem(
            id = "accent_palette",
            title = "Accent & Cinematic Palette",
            subtitle = "Choose custom accent colors or curated cinematic color palettes",
            section = SettingsSection.APPEARANCE,
            keywords = listOf("accent", "color", "palette", "cinematic", "tint", "primary color", "blue", "purple", "green", "orange", "gold", "rose")
        ),
        SettingsSearchItem(
            id = "icon_pack_shape",
            title = "Icon Pack & Adaptive Icon Shape",
            subtitle = "Apply third-party icon packs and pick Circle, Squircle, Rounded Square, or Teardrop",
            section = SettingsSection.APPEARANCE,
            keywords = listOf("icon pack", "icons", "custom icons", "shape", "circle", "squircle", "teardrop", "rounded square", "adaptive")
        ),
        SettingsSearchItem(
            id = "typography_fonts",
            title = "Header Font & App Label Scale",
            subtitle = "Customize clock/header font family and scale app label text size",
            section = SettingsSection.APPEARANCE,
            keywords = listOf("font", "typography", "typeface", "text size", "font size", "label scale", "bigger text", "smaller text", "readable", "google sans", "serif", "mono"),
            aliases = listOf("make text bigger", "larger labels")
        ),
        SettingsSearchItem(
            id = "surface_glass_style",
            title = "Surface Style, Opacity & Blur Depth",
            subtitle = "Configure Liquid Glass, Frosted, or Solid surfaces, translucency, and glass highlights",
            section = SettingsSection.APPEARANCE,
            keywords = listOf("liquid glass", "frosted", "surface", "opacity", "transparency", "translucent", "blur depth", "glass highlight", "specular", "blurry")
        ),
        SettingsSearchItem(
            id = "corner_curvature",
            title = "Corner Curvature & Screen Curve",
            subtitle = "Adjust border radius and align drawer curves with your device screen corners",
            section = SettingsSection.APPEARANCE,
            keywords = listOf("corner", "radius", "curvature", "rounded", "roundness", "screen curve", "bezel", "fine tuning")
        ),
        SettingsSearchItem(
            id = "wallpaper_blur",
            title = "Wallpaper Blur & Radius",
            subtitle = "Apply real-time hardware blur across the home wallpaper behind drawers",
            section = SettingsSection.APPEARANCE,
            keywords = listOf("wallpaper", "blur", "background blur", "wallpaper blur", "radius", "softness", "depth", "blurry background")
        ),
        SettingsSearchItem(
            id = "dynamic_pantone_gradient",
            title = "Dynamic Pantone Gradient",
            subtitle = "Cycle an ambient moving color mesh across the background",
            section = SettingsSection.APPEARANCE,
            keywords = listOf("gradient", "pantone", "live wallpaper", "animated background", "moving colors", "cycle speed", "gradient blur", "angle")
        ),
        SettingsSearchItem(
            id = "hide_drawer_icons",
            title = "Hide Drawer Icons & Title Animation",
            subtitle = "Show text-only folder headers and customize drawer title animations",
            section = SettingsSection.APPEARANCE,
            keywords = listOf("hide icons", "text only", "drawer icons", "title animation", "accent pop", "shimmer")
        ),

        // ── Drawers & Folders ─────────────────────────────────────────────────
        SettingsSearchItem(
            id = "app_drawer_columns",
            title = "App Drawer Columns",
            subtitle = "Choose 4, 5, or 6 icon columns in the All Apps drawer",
            section = SettingsSection.DRAWERS,
            keywords = listOf("columns", "grid", "icons per row", "app drawer", "dense", "compact", "4", "5", "6")
        ),
        SettingsSearchItem(
            id = "two_drawers_side_by_side",
            title = "Two Drawers Side-by-Side",
            subtitle = "Display category folders in a dual-column split layout",
            section = SettingsSection.DRAWERS,
            highlightKey = "HOME_DRAWERS",
            keywords = listOf("two drawers", "side by side", "dual column", "split", "folders", "tablet", "foldable", "categories")
        ),
        SettingsSearchItem(
            id = "auto_open_keyboard",
            title = "Auto-Open Keyboard in Drawer",
            subtitle = "Immediately focus the search bar and pop up the keyboard when opening All Apps",
            section = SettingsSection.DRAWERS,
            keywords = listOf("keyboard", "auto open", "search", "ime", "type immediately", "all apps")
        ),
        SettingsSearchItem(
            id = "blur_app_list_privacy",
            title = "Blur App List on Open",
            subtitle = "Cover the All Apps list with a frosted privacy scrim until tapped or searched",
            section = SettingsSection.DRAWERS,
            keywords = listOf("blur app list", "privacy blur", "hide apps", "shoulder surfing", "tap to reveal", "scrim")
        ),
        SettingsSearchItem(
            id = "category_alignment_collapse",
            title = "Category Alignment & Auto-Collapse",
            subtitle = "Align category folders to top or bottom and set folder auto-collapse timer",
            section = SettingsSection.DRAWERS,
            keywords = listOf("category", "alignment", "top", "bottom", "one handed", "thumb reach", "auto collapse", "timer", "fold")
        ),
        SettingsSearchItem(
            id = "drawer_organization",
            title = "Auto-Arrange, Categorize & Lock Layout",
            subtitle = "Sort apps automatically, categorize new installs, show suggestions, or lock home layout",
            section = SettingsSection.DRAWERS,
            keywords = listOf("auto arrange", "categorize", "new apps", "lock layout", "freeze", "suggestions", "frequent apps", "sort", "organize")
        ),

        // ── Home Screen & Dock ────────────────────────────────────────────────
        SettingsSearchItem(
            id = "dock_settings",
            title = "Dock Icon Size, Labels & Glow",
            subtitle = "Resize dock icons, toggle dock app labels, and enable mesmerizing dock glow",
            section = SettingsSection.WORKSPACE,
            keywords = listOf("dock", "bottom bar", "pinned apps", "icon size", "dock labels", "glow", "mesmerizing")
        ),
        SettingsSearchItem(
            id = "open_drawer_from_dock_only",
            title = "Open Drawer from Dock Only",
            subtitle = "Restrict upward swipe-to-open All Apps gesture to the bottom dock area",
            section = SettingsSection.WORKSPACE,
            keywords = listOf("gesture", "swipe up", "dock only", "open drawer", "accidental swipe")
        ),
        SettingsSearchItem(
            id = "glance_clock_weather",
            title = "Glance Clock, Weather & City",
            subtitle = "Toggle 24-hour/12-hour clock, weather widget, Celsius/Fahrenheit, manual city, and frosted pill",
            section = SettingsSection.WORKSPACE,
            keywords = listOf("glance", "clock", "time", "24 hour", "12 hour", "am", "pm", "weather", "temperature", "celsius", "fahrenheit", "city", "location", "frosted pill", "backdrop")
        ),
        SettingsSearchItem(
            id = "duo_status_widget",
            title = "Duo Status Widget",
            subtitle = "Show live battery percentage, charging status, and Wi-Fi / 5G signal on Home",
            section = SettingsSection.WORKSPACE,
            highlightKey = "DUO_STATUS",
            keywords = listOf("duo", "battery", "charging", "wifi", "5g", "4g", "network", "signal", "status", "percentage")
        ),
        SettingsSearchItem(
            id = "camera_mirror",
            title = "Camera Mirror",
            subtitle = "Quick front-camera mirror preview from the Home header",
            section = SettingsSection.WORKSPACE,
            highlightKey = "CAMERA_MIRROR",
            keywords = listOf("camera", "mirror", "selfie", "front camera", "reflection")
        ),
        SettingsSearchItem(
            id = "widgets_page",
            title = "Left-Hand Widget Page",
            subtitle = "Enable the dedicated full-page widget feed by swiping right from Home",
            section = SettingsSection.WORKSPACE,
            highlightKey = "WIDGETS",
            keywords = listOf("widgets", "widget page", "feed", "swipe right", "home screen widgets")
        ),
        SettingsSearchItem(
            id = "hide_status_bar",
            title = "Hide Status Bar",
            subtitle = "Maximize screen real estate by hiding the system status bar on Home",
            section = SettingsSection.WORKSPACE,
            keywords = listOf("status bar", "fullscreen", "immersive", "top bar", "notch", "hide clock bar")
        ),

        // ── Security & System ─────────────────────────────────────────────────
        SettingsSearchItem(
            id = "private_app_vault",
            title = "Private App Vault",
            subtitle = "Hide sensitive apps behind biometric authentication, accessed from the right dock edge",
            section = SettingsSection.SYSTEM,
            highlightKey = "APP_VAULT",
            keywords = listOf("vault", "private", "hidden apps", "hide apps", "secret", "biometric", "fingerprint", "face unlock", "lock apps", "security"),
            aliases = listOf("hide my private apps", "secret folder")
        ),
        SettingsSearchItem(
            id = "notifications_privacy",
            title = "Notifications, Mute Rules & Privacy Mode",
            subtitle = "Configure notification access, hide notification body text, and manage muted apps",
            section = SettingsSection.SYSTEM,
            highlightKey = "NOTIFICATIONS",
            keywords = listOf("notifications", "notification drawer", "mute", "silence", "privacy mode", "hide content", "otp", "lockscreen", "buzz", "alerts")
        ),
        SettingsSearchItem(
            id = "stealth_theme",
            title = "Stealth Theme & Limit Brightness",
            subtitle = "Lower contrast and dim the screen while the notification drawer is open",
            section = SettingsSection.SYSTEM,
            keywords = listOf("stealth", "privacy screen", "dim", "brightness", "dark", "shoulder", "contrast", "night")
        ),
        SettingsSearchItem(
            id = "mindful_pause",
            title = "Mindful Pause Apps",
            subtitle = "Add a brief breathing pause before opening distracting apps",
            section = SettingsSection.SYSTEM,
            keywords = listOf("mindful", "pause", "digital wellbeing", "focus", "screen time", "delay", "habit", "distracting")
        ),
        SettingsSearchItem(
            id = "haptic_feedback",
            title = "Haptic Feedback",
            subtitle = "Toggle tactile vibration on gestures, sliders, and long-press actions",
            section = SettingsSection.SYSTEM,
            keywords = listOf("haptics", "vibration", "vibrate", "tactile", "buzz", "feedback")
        ),
        SettingsSearchItem(
            id = "double_tap_lock",
            title = "Double-Tap to Lock Screen",
            subtitle = "Configure Accessibility Service for double-tap screen lock",
            section = SettingsSection.SYSTEM,
            keywords = listOf("double tap", "lock screen", "sleep", "turn off screen", "accessibility")
        ),
        SettingsSearchItem(
            id = "backup_restore",
            title = "Backup & Restore",
            subtitle = "Export or import your layout, groups, dock, widgets, todos, and settings as JSON",
            section = SettingsSection.SYSTEM,
            keywords = listOf("backup", "restore", "export", "import", "json", "save", "transfer", "migrate", "file")
        ),
        SettingsSearchItem(
            id = "updates_about",
            title = "App Updates & Version Info",
            subtitle = "Check for new Drawer releases on GitHub and toggle auto-update checks",
            section = SettingsSection.SYSTEM,
            keywords = listOf("update", "version", "release", "apk", "github", "about", "changelog", "auto check")
        ),
        SettingsSearchItem(
            id = "walkthrough_tour",
            title = "Walkthrough Tour",
            subtitle = "Replay the interactive Drawer launcher onboarding guide",
            section = SettingsSection.SYSTEM,
            keywords = listOf("walkthrough", "tour", "tutorial", "guide", "help", "onboarding", "how to use")
        ),

        // ── Features & Guides ─────────────────────────────────────────────────
        SettingsSearchItem(
            id = "features_guides",
            title = "Features & Guides Hub",
            subtitle = "Explore To-Do reminders, location alerts, power metrics, and launcher shortcuts",
            section = SettingsSection.FEATURES,
            keywords = listOf("features", "guides", "todo", "tasks", "location", "reminders", "shortcuts", "tips")
        )
    )

    fun search(query: String): List<SettingsSearchResult> {
        val normalizedQuery = query.trim().lowercase()
        if (normalizedQuery.isBlank()) return emptyList()

        val rawTokens = normalizedQuery
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotBlank() }
        if (rawTokens.isEmpty()) return emptyList()

        val meaningfulTokens = rawTokens.filter { it !in stopWords }.ifEmpty { rawTokens }

        val results = allItems.mapNotNull { item ->
            val score = scoreItem(item, normalizedQuery, meaningfulTokens)
            if (score > 0) SettingsSearchResult(item = item, score = score) else null
        }

        return results.sortedWith(
            compareByDescending<SettingsSearchResult> { it.score }
                .thenBy { it.item.title }
        )
    }

    private fun scoreItem(
        item: SettingsSearchItem,
        fullQuery: String,
        tokens: List<String>
    ): Int {
        val titleLower = item.title.lowercase()
        val subtitleLower = item.subtitle.lowercase()
        val sectionLower = item.section.title.lowercase()
        val keywordsLower = item.keywords.map { it.lowercase() }
        val aliasesLower = item.aliases.map { it.lowercase() }

        var totalScore = 0
        var matchedTokenCount = 0

        // Full phrase boosts
        if (titleLower == fullQuery) totalScore += 200
        else if (titleLower.startsWith(fullQuery)) totalScore += 120
        else if (titleLower.contains(fullQuery)) totalScore += 90

        if (aliasesLower.any { it.contains(fullQuery) || fullQuery.contains(it) }) {
            totalScore += 100
        }
        if (keywordsLower.any { it == fullQuery }) {
            totalScore += 85
        } else if (keywordsLower.any { it.contains(fullQuery) }) {
            totalScore += 55
        }
        if (subtitleLower.contains(fullQuery)) {
            totalScore += 40
        }

        val titleWords = titleLower.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        val subtitleWords = subtitleLower.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        val keywordWords = keywordsLower.flatMap { it.split(Regex("[^a-z0-9]+")) }.filter { it.isNotBlank() }

        for (token in tokens) {
            var bestTokenScore = 0

            // Title word matching
            for (w in titleWords) {
                bestTokenScore = maxOf(bestTokenScore, matchWord(token, w, exact = 45, prefix = 34, contains = 22, fuzzy = 18))
            }

            // Keyword / alias matching
            for (kw in keywordsLower) {
                if (kw == token) bestTokenScore = maxOf(bestTokenScore, 40)
                else if (kw.startsWith(token)) bestTokenScore = maxOf(bestTokenScore, 28)
                else if (kw.contains(token)) bestTokenScore = maxOf(bestTokenScore, 20)
            }
            for (w in keywordWords) {
                bestTokenScore = maxOf(bestTokenScore, matchWord(token, w, exact = 36, prefix = 26, contains = 18, fuzzy = 15))
            }

            // Subtitle & section matching
            for (w in subtitleWords) {
                bestTokenScore = maxOf(bestTokenScore, matchWord(token, w, exact = 24, prefix = 16, contains = 12, fuzzy = 10))
            }
            if (sectionLower.contains(token)) {
                bestTokenScore = maxOf(bestTokenScore, 14)
            }

            if (bestTokenScore > 0) {
                matchedTokenCount++
                totalScore += bestTokenScore
            }
        }

        if (matchedTokenCount == 0) return 0

        // Bonus when all meaningful tokens in a multi-word query match
        if (tokens.size > 1) {
            if (matchedTokenCount == tokens.size) {
                totalScore += 50
            } else if (totalScore < 55) {
                // Weak single-token overlap on a specific multi-word intent is filtered out
                return 0
            }
        }

        return totalScore
    }

    private fun matchWord(
        queryToken: String,
        targetWord: String,
        exact: Int,
        prefix: Int,
        contains: Int,
        fuzzy: Int
    ): Int {
        if (queryToken == targetWord) return exact
        if (targetWord.startsWith(queryToken)) return prefix
        if (queryToken.length >= 3 && targetWord.contains(queryToken)) return contains
        val maxDist = when {
            queryToken.length >= 7 -> 2
            queryToken.length >= 4 -> 1
            else -> 0
        }
        if (maxDist > 0 && abs(queryToken.length - targetWord.length) <= maxDist) {
            if (levenshtein(queryToken, targetWord) <= maxDist) {
                return fuzzy
            }
        }
        return 0
    }

    private fun levenshtein(a: String, b: String): Int {
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}
