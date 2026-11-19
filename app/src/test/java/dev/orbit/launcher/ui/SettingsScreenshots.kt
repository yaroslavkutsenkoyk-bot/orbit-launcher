package dev.orbit.launcher.ui

import android.graphics.Bitmap
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.orbit.launcher.data.ColorSource
import dev.orbit.launcher.data.Designs
import dev.orbit.launcher.data.LauncherSettings
import dev.orbit.launcher.ui.settings.Page
import dev.orbit.launcher.ui.settings.SettingsEnv
import dev.orbit.launcher.ui.settings.SettingsPage
import dev.orbit.launcher.ui.settings.settingsPage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Not a pass/fail test: renders settings pages to build/screens/ so the layout can be checked
 * without a phone.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h860dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenshots {
    @get:Rule val rule = createComposeRule()

    private fun env(s: LauncherSettings) = SettingsEnv(
        settings = s, update = {}, open = {}, isDefaultHome = false, requestDefaultHome = {},
        hasContacts = false, requestContacts = {}, hasMedia = false, hasAllFiles = false, requestMedia = {},
        requestAllFiles = {}, hasUsageAccess = false, requestUsageAccess = {}, iconPacks = emptyList(),
        apps = emptyList(), originalLabel = { it.label }, exportBackup = {}, importBackup = {}, resetSettings = {},
        clearSearchHistory = {}, versionName = "2.0", openUrl = {},
    )

    @Test fun render() {
        val out = File(System.getProperty("user.dir"), "build/screens").apply { mkdirs() }
        val shots = listOf(
            Triple("main", Page.MAIN, LauncherSettings(colorSource = ColorSource.PRESET, preset = "ocean")),
            Triple("colors", Page.COLORS, LauncherSettings(colorSource = ColorSource.PRESET, preset = "forest")),
            Triple("icons", Page.ICONS, Designs.byId("bold")!!.transform(LauncherSettings(colorSource = ColorSource.PRESET, preset = "sunset"))),
            Triple("home", Page.HOME, Designs.byId("amoled")!!.transform(LauncherSettings(colorSource = ColorSource.PRESET, preset = "grape"))),
            Triple("search", Page.SEARCH, Designs.byId("terminal")!!.transform(LauncherSettings())),
            Triple("gestures", Page.GESTURES, LauncherSettings(colorSource = ColorSource.PRESET, preset = "rose")),
        )
        val current = mutableStateOf(shots.first())
        lateinit var view: View
        rule.setContent {
            view = LocalView.current
            val (_, page, s) = current.value
            OrbitTheme(settingsOverride = s) {
                SettingsPage(page.title, onBack = if (page == Page.MAIN) null else ({})) { settingsPage(page, env(s)) }
            }
        }
        for (shot in shots) {
            rule.runOnUiThread { current.value = shot }
            rule.waitForIdle()
            rule.runOnUiThread {
                val v = view.rootView
                val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
                v.draw(android.graphics.Canvas(bmp))
                File(out, "${shot.first}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    /** The store icon (512×512 PNG) from the real adaptive launcher icon. */
    @Test fun renderStoreIcon() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val d = ctx.getDrawable(dev.orbit.launcher.R.mipmap.ic_launcher) as android.graphics.drawable.AdaptiveIconDrawable
        val size = 512
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val path = android.graphics.Path().apply { addCircle(size / 2f, size / 2f, size / 2f, android.graphics.Path.Direction.CW) }
        c.clipPath(path)
        val inset = size / 4
        d.background.setBounds(-inset, -inset, size + inset, size + inset); d.background.draw(c)
        d.foreground.setBounds(-inset, -inset, size + inset, size + inset); d.foreground.draw(c)
        val out = File(System.getProperty("user.dir"), "build/screens").apply { mkdirs() }
        File(out, "icon.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
