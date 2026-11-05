package dev.orbit.launcher.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.orbit.launcher.data.Folder
import dev.orbit.launcher.launcherApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Not a pass/fail test: renders frames of the folder opening and closing to
 * build/folder-frames/ so the animation can be looked at without a phone.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FolderAnimationFrames {
    @get:Rule val rule = createComposeRule()

    @Test fun renderFrames() {
        val out = File(System.getProperty("user.dir"), "build/folder-frames").apply { mkdirs() }
        lateinit var state: FolderState
        lateinit var root: android.view.View
        rule.mainClock.autoAdvance = false
        rule.setContent {
            val context = LocalContext.current
            val view = LocalView.current
            root = view
            val app = context.launcherApp
            remember { app.prefs.setFolders(mapOf("folder:t" to Folder("Social", listOf("a", "b")))) }
            val controller = remember { LauncherController(context, view, app.apps, app.prefs) {} }
            val drag = remember { AppDragState({}, { _, _, _ -> }) }
            state = remember { FolderState() }
            CompositionLocalProvider(LocalController provides controller, LocalDrag provides drag, LocalFolders provides state) {
                OrbitTheme {
                    // A stand-in wallpaper with a "folder icon" circle at the bottom left.
                    Box(Modifier.fillMaxSize().background(Color(0xFF3A5A7A))) {
                        FolderOverlay(themed = false)
                    }
                }
            }
        }
        // Pretend the folder icon sits at the bottom-left of the home grid (window px; xxhdpi = 3x).
        state.iconBounds["folder:t"] = Rect(60f, 1650f, 216f, 1806f)
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
        rootView = root
        rule.runOnUiThread { state.open("folder:t") }
        val times = listOf(0L, 32, 64, 96, 140, 200, 280, 400, 600)
        var last = 0L
        for (t in times) {
            rule.mainClock.advanceTimeBy(t - last); last = t
            save(out, "open_%03d.png".format(t))
        }
        rule.runOnUiThread { state.close() }
        last = 0L
        for (t in listOf(0L, 48, 96, 160, 240, 400)) {
            rule.mainClock.advanceTimeBy(t - last); last = t
            save(out, "close_%03d.png".format(t))
        }
    }

    private lateinit var rootView: android.view.View

    private fun save(dir: File, name: String) {
        rule.runOnUiThread {
            val v = rootView.rootView
            val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(bmp))
            File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
