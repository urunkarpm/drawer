package com.urunkarpm.drawer.feature.settings.search

import com.urunkarpm.drawer.feature.settings.subscreen.SettingsSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchEngineTest {

    @Test
    fun search_blankQuery_returnsEmpty() {
        assertTrue(SettingsSearchEngine.search("").isEmpty())
        assertTrue(SettingsSearchEngine.search("   ").isEmpty())
    }

    @Test
    fun search_naturalLanguageHidePrivateApps_findsPrivateAppVault() {
        val results = SettingsSearchEngine.search("how do i hide my private apps")
        assertTrue(results.isNotEmpty())
        assertEquals("private_app_vault", results.first().item.id)
        assertEquals(SettingsSection.SYSTEM, results.first().item.section)
        assertEquals("APP_VAULT", results.first().item.highlightKey)
    }

    @Test
    fun search_naturalLanguageMakeTextBigger_findsTypographyFonts() {
        val results = SettingsSearchEngine.search("make text bigger")
        assertTrue(results.isNotEmpty())
        assertEquals("typography_fonts", results.first().item.id)
        assertEquals(SettingsSection.APPEARANCE, results.first().item.section)
    }

    @Test
    fun search_typoTolerance_findsIntendedSetting() {
        val wallpaperResults = SettingsSearchEngine.search("walpaper")
        assertTrue(wallpaperResults.any { it.item.id == "wallpaper_blur" })

        val monochromeResults = SettingsSearchEngine.search("monocrome")
        assertTrue(monochromeResults.any { it.item.id == "monochrome_vibe" })

        val keyboardResults = SettingsSearchEngine.search("keybord")
        assertTrue(keyboardResults.any { it.item.id == "auto_open_keyboard" })
    }

    @Test
    fun search_intentSynonyms_clockAmPmAndBattery() {
        val clockResults = SettingsSearchEngine.search("change clock to am pm")
        assertTrue(clockResults.any { it.item.id == "glance_clock_weather" })

        val batteryResults = SettingsSearchEngine.search("battery percentage")
        assertTrue(batteryResults.any { it.item.id == "duo_status_widget" })
    }

    @Test
    fun allItems_haveUniqueIds() {
        val ids = SettingsSearchEngine.allItems.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }
}
