package dev.orbit.launcher.ui

import android.app.ActivityOptions
import android.content.Context
import android.content.pm.ApplicationInfo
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
import dev.orbit.launcher.data.Folder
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
    private fun options(bounds: Rect?) = bounds?.takeIf { prefs.settings.value.openAppAnimation }?.let {
        ActivityOptions.makeScaleUpAnimation(view, it.left, it.top, it.width(), it.height()).toBundle()
    }

    /** Called with every app opened from Orbit (search uses it to learn what you pick). */
    var onAppOpened: ((AppEntry) -> Unit)? = null

    fun launchApp(app: AppEntry, bounds: Rect?) {
        onAppOpened?.invoke(app)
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
        val l = layout()
        val to = if (app.key in l.dock) {
            DropTarget.Remove
        } else {
            val slot = l.firstFreeDockSlot(maxDock()) ?: return apply(HomeLayout.Outcome.Refused("The fixed row is full"))
            DropTarget.DockSlot(slot)
        }
        apply(l.dropHere(app.key, DragSource.Drawer, to))
    }

    // ---------------------------------------------------------------- home grid & folders

    private fun columns() = prefs.settings.value.homeColumns
    private fun rows() = prefs.settings.value.homeRows
    private fun maxDock() = prefs.settings.value.dockSize

    private fun HomeLayout.dropHere(key: String, from: DragSource, to: DropTarget) =
        drop(key, from, to, columns(), rows = rows(), maxDock = maxDock())

    /** Your own name for an app; empty = back to the original. */
    fun renameApp(app: AppEntry, name: String) = prefs.update {
        it.copy(customLabels = if (name.isBlank() || name == repo.originalLabel(app)) it.customLabels - app.key else it.customLabels + (app.key to name))
    }

    fun setHidden(app: AppEntry, hidden: Boolean) = prefs.update {
        it.copy(hiddenApps = if (hidden) it.hiddenApps + app.key else it.hiddenApps - app.key)
    }

    fun layout() = layoutOf(prefs.home.value, prefs.dock.value, prefs.folders.value, repo.apps.value)

    /** The saved layout minus uninstalled apps. Until the app list has loaded, shown as saved. */
    fun layoutOf(home: Map<Int, String>, dock: List<String>?, folders: Map<String, Folder>, apps: List<AppEntry>): HomeLayout {
        val raw = HomeLayout(home, dock ?: repo.defaultDock(), folders).withDockSize(maxDock())
        return if (apps.isEmpty()) raw else raw.pruned(apps.mapTo(HashSet()) { it.key })
    }

    private fun apply(outcome: HomeLayout.Outcome) {
        when (outcome) {
            is HomeLayout.Outcome.Changed -> {
                var layout = outcome.layout
                outcome.newFolder?.let { id ->
                    val apps = layout.folders[id]?.apps.orEmpty()
                    layout = layout.rename(id, if (prefs.settings.value.autoNameFolders) suggestFolderName(apps) else "Folder")
                }
                prefs.setLayout(layout)
            }
            is HomeLayout.Outcome.Refused -> Toast.makeText(context, outcome.reason, Toast.LENGTH_SHORT).show()
            HomeLayout.Outcome.Unchanged -> Unit
        }
    }

    /** [key] is an app key or a folder id. */
    fun drop(key: String, from: DragSource, to: DropTarget) = apply(layout().dropHere(key, from, to))

    fun isOnHome(app: AppEntry) = layout().containsApp(app.key) && app.key !in currentDock()

    fun addToHome(app: AppEntry) {
        val l = layout()
        val cell = l.firstFree(columns(), rows())
            ?: return apply(HomeLayout.Outcome.Refused("No room on the home screen"))
        apply(l.dropHere(app.key, DragSource.Drawer, DropTarget.HomeCell(cell)))
    }

    fun removeFromHome(app: AppEntry) = apply(layout().dropHere(app.key, DragSource.Drawer, DropTarget.Remove))

    fun removeFromFolder(app: AppEntry, folderId: String) {
        // Out of the folder, onto the home screen next to it (Pixel does the same).
        val l = layout()
        val near = l.home.entries.firstOrNull { it.value == folderId }?.key ?: 0
        val free = HomeLayout.nearestFree(l.home, near, columns(), rows())
        val to = if (free != null) DropTarget.HomeCell(free) else DropTarget.Remove
        apply(l.dropHere(app.key, DragSource.Folder(folderId), to))
    }

    fun renameFolder(folderId: String, name: String) {
        val l = layout()
        if (l.folders[folderId]?.name == name.trim()) return
        prefs.setFolders(l.rename(folderId, name).folders)
    }

    fun ungroupFolder(folderId: String) = apply(layout().ungroup(folderId, columns(), rows()))

    fun removeFolder(folderId: String) = apply(layout().dropHere(folderId, DragSource.Drawer, DropTarget.Remove))

    /**
     * Like Pixel: if the apps share a Play Store category ("Games", "Social"…) use that,
     * otherwise just "Folder". Rename it any time by tapping the name in the open folder.
     */
    private fun suggestFolderName(appKeys: List<String>): String {
        val pm = context.packageManager
        val categories = appKeys.mapNotNull { key ->
            val pkg = repo.find(key)?.packageName ?: return@mapNotNull null
            runCatching { pm.getApplicationInfo(pkg, 0).category }.getOrNull()
        }
        val shared = categories.distinct().singleOrNull()
        if (shared != null && shared != ApplicationInfo.CATEGORY_UNDEFINED && categories.size == appKeys.size) {
            ApplicationInfo.getCategoryTitle(context, shared)?.toString()?.let { return it }
        }
        return "Folder"
    }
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
class DrawerState(private val scope: CoroutineScope, private val speed: () -> Float = { 1f }) {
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
        val k = speed()
        if (k == 0f) {
            progress = target
            return
        }
        anim = scope.launch {
            animate(
                initialValue = progress,
                targetValue = target,
                initialVelocity = velocity,
                // Slower setting = softer spring (a spring's duration grows with 1/√stiffness).
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow / (k * k)),
            ) { value, _ -> progress = value.coerceIn(0f, 1f) }
            progress = target
        }
    }

    fun snapTo(value: Float) {
        anim?.cancel()
        progress = value
    }
}
