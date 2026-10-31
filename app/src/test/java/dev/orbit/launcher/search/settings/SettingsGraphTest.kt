package dev.orbit.launcher.search.settings

import dev.orbit.launcher.search.Matcher
import dev.orbit.launcher.search.settings.SettingsGraph.Item
import dev.orbit.launcher.search.settings.SettingsGraph.Opener
import dev.orbit.launcher.search.settings.SettingsGraph.Screen
import dev.orbit.launcher.search.settings.SettingsGraph.Xml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A miniature Settings app shaped like AOSP's. */
class SettingsGraphTest {
    private val S = "com.android.settings"
    private val xmls = listOf(
        Xml("top_level_settings", null, listOf(
            Item("top_level_display", "Display", fragment = "$S.DisplaySettings"),
            Item("top_level_network", "Network & internet", fragment = "$S.network.NetworkDashboardFragment"),
        )),
        Xml("display_settings", "Display", listOf(
            Item("dark_ui_mode", "Dark theme", fragment = "$S.display.darkmode.DarkModeSettingsFragment"),
            Item("auto_brightness", "Adaptive brightness", keywords = listOf("dim screen")),
            Item("advanced_display", "Advanced", fragment = "$S.display.AdvancedDisplayFragment"),
        )),
        // No exported activity: reached via Display's "Advanced" row.
        Xml("advanced_display", "Advanced", listOf(Item("peak_refresh", "Smooth display"))),
        Xml("dark_mode_settings", "Dark theme", listOf(
            Item("dark_ui_auto_mode", "Schedule", keywords = listOf("dark", "night")),
        )),
        Xml("network_and_internet", "Network & internet", listOf(Item("private_dns_settings", "Private DNS"))),
        // Per-app screen: must not appear.
        Xml("app_notification_settings", null, listOf(Item("block", "All notifications"))),
    )
    private val screens = listOf(
        Screen("$S/.Settings\$DisplaySettingsActivity", "Display", "$S.DisplaySettings"),
        Screen("$S/.Settings\$DarkThemeSettingsActivity", "Dark theme", "$S.display.darkmode.DarkModeSettingsFragment"),
        Screen("$S/.Settings\$NetworkDashboardActivity", "Network & internet", "$S.network.NetworkDashboardFragment"),
        Screen("$S/.Settings\$AppNotificationSettingsActivity", "App notifications", "$S.notification.app.AppNotificationSettings"),
    )
    private val known = mapOf(
        "$S.DisplaySettings" to "display_settings",
        "$S.network.NetworkDashboardFragment" to "network_and_internet",
        "$S.notification.app.AppNotificationSettings" to "app_notification_settings",
    )
    private val entries = SettingsGraph.build(xmls, screens, known, "Settings")
    private fun find(title: String) = entries.filter { it.title == title }

    @Test fun rowOnScreenWithActivityIsHighlighted() {
        val e = find("Adaptive brightness").single()
        assertEquals(Opener.Activity("$S/.Settings\$DisplaySettingsActivity", "auto_brightness"), e.opener)
        assertEquals(listOf("Display"), e.path)
    }

    @Test fun screenWithoutActivityOpensParentAtTheRow() {
        val e = find("Smooth display").single()
        // AdvancedDisplayFragment → advanced_display found by name; opened via Display, highlighting "Advanced".
        assertEquals(Opener.Activity("$S/.Settings\$DisplaySettingsActivity", "advanced_display"), e.opener)
        assertEquals(listOf("Display", "Advanced"), e.path)
    }

    @Test fun fragmentFoundByNameWhenNotInTable() {
        val e = find("Schedule").single()
        assertEquals(Opener.Activity("$S/.Settings\$DarkThemeSettingsActivity", "dark_ui_auto_mode"), e.opener)
    }

    @Test fun perAppScreensAreLeftOut() {
        assertTrue(find("All notifications").isEmpty())
        assertTrue(find("App notifications").isEmpty())
    }

    @Test fun titleMatchBeatsKeywordMatch() {
        val ranked = entries.sortedByDescending { SettingsGraph.score("dark", it, Matcher::score) }
        assertEquals("Dark theme", ranked.first().title)
        assertTrue(SettingsGraph.score("dim screen", find("Adaptive brightness").single(), Matcher::score) > 0)
    }

    @Test fun decorationRowsAreSkipped() {
        assertTrue(SettingsGraph.isDecoration("com.android.settingslib.widget.TopIntroPreference", "x"))
        assertTrue(SettingsGraph.isDecoration("PreferenceCategory", "x"))
        assertTrue(SettingsGraph.isDecoration("Preference", "night_display_footer"))
        assertFalse(SettingsGraph.isDecoration("SwitchPreferenceCompat", "auto_brightness"))
    }

    @Test fun placeholdersAreRemovedFromTitles() {
        assertEquals("Battery saver", SettingsGraph.cleanTitle("Battery saver %1\$s"))
    }
}
