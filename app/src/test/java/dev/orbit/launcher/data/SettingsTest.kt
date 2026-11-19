package dev.orbit.launcher.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.orbit.launcher.ui.schemeFromSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SettingsTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun oldSettingsCarryOverTo2() {
        context.getSharedPreferences("orbit_settings", 0).edit()
            .remove("settings_v2") // as on a phone that has only ever run 1.x
            .putInt("columns", 4)
            .putBoolean("swipe_down_notifications", false)
            .putBoolean("themed_icons", true)
            .putBoolean("fixed_row", false)
            .commit()
        val s = Prefs(context).settings.value
        assertEquals(4, s.homeColumns)
        assertEquals(4, s.drawerColumns)
        assertEquals(GestureAction.NOTHING, s.swipeDown)
        assertTrue(s.themedIcons)
        assertEquals(false, s.fixedRow)
    }

    @Test fun settingsSurviveRestart() {
        Prefs(context).update { it.copy(iconShape = IconShape.SQUIRCLE, customLabels = mapOf("a" to "Mail"), hiddenApps = setOf("b")) }
        val s = Prefs(context).settings.value
        assertEquals(IconShape.SQUIRCLE, s.iconShape)
        assertEquals("Mail", s.customLabels["a"])
        assertEquals(setOf("b"), s.hiddenApps)
    }

    @Test fun backupRoundTrip() {
        val a = Prefs(context)
        a.update { it.copy(colorSource = ColorSource.CUSTOM, customColor = 0xFF00897B.toInt(), homeRows = 6) }
        a.setFolders(mapOf("folder:1" to Folder("Games", listOf("x", "y"))))
        a.setHome(mapOf(0 to "folder:1", 9 to "z"))
        a.setDock(listOf("p", "q"))
        val file = a.exportBackup()

        a.resetSettings()
        a.setFolders(emptyMap()); a.setHome(emptyMap()); a.setDock(emptyList())
        a.importBackup(file)

        assertEquals(ColorSource.CUSTOM, a.settings.value.colorSource)
        assertEquals(6, a.settings.value.homeRows)
        assertEquals("Games", a.folders.value["folder:1"]?.name)
        assertEquals(mapOf(0 to "folder:1", 9 to "z"), a.home.value)
        assertEquals(listOf("p", "q"), a.dock.value)
    }

    @Test(expected = Exception::class)
    fun rejectsOtherFiles() {
        Prefs(context).importBackup("""{"hello":"world"}""")
    }

    @Test fun oddValuesAreClamped() {
        val p = Prefs(context)
        p.update { it.copy(homeColumns = 40, iconScale = 9f, drawerOpacity = 0f) }
        assertEquals(7, p.settings.value.homeColumns)
        assertEquals(1.35f, p.settings.value.iconScale)
        assertEquals(0.3f, p.settings.value.drawerOpacity)
    }

    @Test fun backupFromNewerVersionWithUnknownOptionsStillLoads() {
        val text = """{"format":"orbit-launcher-backup","settings":{"homeRows":4,"someFutureOption":true},"home":{}}"""
        val p = Prefs(context)
        p.importBackup(text)
        assertEquals(4, p.settings.value.homeRows)
    }

    @Test fun everyStyleMakesADistinctReadableScheme() {
        val seed = 0xFF1E6FD9.toInt()
        val primaries = PaletteStyle.entries.map { style ->
            val light = schemeFromSeed(seed, style, dark = false, contrast = Contrast.STANDARD)
            val dark = schemeFromSeed(seed, style, dark = true, contrast = Contrast.STANDARD)
            // Light schemes have light backgrounds, dark ones dark backgrounds.
            assertTrue(style.name, light.background.luminance() > 0.7f)
            assertTrue(style.name, dark.background.luminance() < 0.15f)
            light.primary
        }
        assertTrue("styles should differ", primaries.toSet().size >= 5)
        val high = schemeFromSeed(seed, PaletteStyle.TONAL_SPOT, false, Contrast.HIGH)
        val std = schemeFromSeed(seed, PaletteStyle.TONAL_SPOT, false, Contrast.STANDARD)
        assertNotEquals(std.onSurfaceVariant, high.onSurfaceVariant)
    }

    @Test fun designsChangeLooksNotLayout() {
        val mine = LauncherSettings(hiddenApps = setOf("x"), customLabels = mapOf("y" to "Y"), swipeUp = GestureAction.OPEN_SEARCH, searchEngine = SearchEngine.DUCKDUCKGO)
        for (d in Designs.all) {
            val after = d.transform(mine)
            assertEquals(d.id, mine.hiddenApps, after.hiddenApps)
            assertEquals(d.id, mine.customLabels, after.customLabels)
            assertEquals(d.id, mine.swipeUp, after.swipeUp)
            assertEquals(d.id, mine.searchEngine, after.searchEngine)
        }
        assertEquals(Designs.all.size, Designs.all.map { it.id }.toSet().size)
    }

    private fun androidx.compose.ui.graphics.Color.luminance() = 0.2126f * red + 0.7152f * green + 0.0722f * blue

    @Test fun defaultDesignUndoesOtherDesigns() {
        val mine = LauncherSettings(hiddenApps = setOf("x"), swipeUp = GestureAction.OPEN_SEARCH, homeRows = 6)
        val defaults = Designs.byId("default")!!
        for (d in Designs.all) {
            val back = defaults.transform(d.transform(mine))
            assertEquals(d.id, mine, back)
        }
        assertEquals("default", Designs.all.first().id)
    }
}
