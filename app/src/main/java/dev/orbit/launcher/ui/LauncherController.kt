package dev.orbit.launcher.ui

import android.app.ActivityOptions
import android.content.Context
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.view.View
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.AppRepository
import dev.orbit.launcher.data.DragSource
import dev.orbit.launcher.data.DropTarget
import dev.orbit.launcher.data.HomeLayout
import dev.orbit.launcher.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Launching things from anywhere in the UI, with the app-opening zoom animation. */
class LauncherController(
    private val context: Context,
    private val view: View,
    val repo: AppRepository,
    val prefs: Prefs,
    private val onLaunched: () -> Unit,
) {
    private fun options(bounds: Rect?) = bounds?.let {
        ActivityOptions.makeScaleUpAnimation(view, it.left, it.top, it.width(), it.height()).toBundle()
    }

    fun launchApp(app: AppEntry, bounds: Rect?) {
        repo.launch(app, bounds, options(bounds))
        onLaunched()
    }

    fun launchShortcut(info: ShortcutInfo, bounds: Rect?) {
        repo.startShortcut(info, bounds, options(bounds))
        onLaunched()
    }

    /** For anything else that leaves the launcher (contacts, files, web search...). */
    fun perform(block: (Context) -> Unit) {
        block(context)
        onLaunched()
    }

    fun currentDock(): List<String> = prefs.dock.value ?: repo.defaultDock()

    fun isInDock(app: AppEntry) = app.key in currentDock()

    fun toggleDock(app: AppEntry) {
        val dock = currentDock().toMutableList()
        when {
            app.key in dock -> dock.remove(app.key)
            dock.size >= Prefs.MAX_DOCK -> {
                Toast.makeText(context, "The dock holds ${Prefs.MAX_DOCK} apps", Toast.LENGTH_SHORT).show()
                return
            }
            else -> dock.add(app.key)
        }
        prefs.setDock(dock)
    }

    // ---------------------------------------------------------------- home grid

    private fun layout() = HomeLayout(prefs.home.value, currentDock())

    private fun apply(outcome: HomeLayout.Outcome) {
        when (outcome) {
            is HomeLayout.Outcome.Changed -> {
                prefs.setHome(outcome.layout.home)
                prefs.setDock(outcome.layout.dock)
            }
            is HomeLayout.Outcome.Refused -> Toast.makeText(context, outcome.reason, Toast.LENGTH_SHORT).show()
            HomeLayout.Outcome.Unchanged -> Unit
        }
    }

    fun drop(app: AppEntry, from: DragSource, to: DropTarget) =
        apply(layout().drop(app.key, from, to, prefs.settings.value.columns))

    fun isOnHome(app: AppEntry) = app.key in prefs.home.value.values

    fun addToHome(app: AppEntry) {
        val l = layout()
        val cell = l.firstFree(prefs.settings.value.columns)
            ?: return apply(HomeLayout.Outcome.Refused("No room on the home screen"))
        apply(l.drop(app.key, DragSource.Drawer, DropTarget.HomeCell(cell), prefs.settings.value.columns))
    }

    fun removeFromHome(app: AppEntry) =
        apply(layout().drop(app.key, DragSource.Drawer, DropTarget.Remove, prefs.settings.value.columns))
}

val LocalController = staticCompositionLocalOf<LauncherController> { error("No LauncherController") }

/** Remembers where an icon is on screen, without causing recompositions. */
class BoundsRef {
    var rect: Rect? = null
        private set

    fun update(coords: LayoutCoordinates) {
        val b = coords.boundsInWindow()
        rect = Rect(b.left.roundToInt(), b.top.roundToInt(), b.right.roundToInt(), b.bottom.roundToInt())
    }
}

/**
 * How far the app drawer is open: 0 = home screen, 1 = drawer fully open.
 * Follows your finger while dragging and springs to the nearest end on release.
 */
@Stable
class DrawerState(private val scope: CoroutineScope) {
    var progress by mutableFloatStateOf(0f)
        private set
    private var anim: Job? = null

    fun dragBy(delta: Float) {
        anim?.cancel()
        progress = (progress + delta).coerceIn(0f, 1f)
    }

    /** [velocity] in drawer-heights per second, positive = opening. */
    fun settle(velocity: Float, openThreshold: Float) {
        val target = when {
            velocity > 0.5f -> 1f
            velocity < -0.5f -> 0f
            progress >= openThreshold -> 1f
            else -> 0f
        }
        animateTo(target, velocity)
    }

    fun animateTo(target: Float, velocity: Float = 0f) {
        anim?.cancel()
        if (progress == target) return
        anim = scope.launch {
            animate(
                initialValue = progress,
                targetValue = target,
                initialVelocity = velocity,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            ) { value, _ -> progress = value.coerceIn(0f, 1f) }
            progress = target
        }
    }

    fun snapTo(value: Float) {
        anim?.cancel()
        progress = value
    }
}
