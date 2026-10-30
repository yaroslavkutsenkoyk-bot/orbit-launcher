package dev.orbit.launcher.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.DragSource
import dev.orbit.launcher.data.DropTarget
import dev.orbit.launcher.data.Prefs

/**
 * The app currently being dragged, where your finger is (window coordinates),
 * and where the drop zones are on screen.
 */
@Stable
class AppDragState(
    private val onStart: (DragSource) -> Unit,
    private val onDrop: (AppEntry, DragSource, DropTarget) -> Unit,
) {
    var item by mutableStateOf<AppEntry?>(null)
        private set
    var source by mutableStateOf<DragSource?>(null)
        private set
    var position by mutableStateOf(Offset.Zero)
    private var owner: Any? = null

    val active: Boolean get() = item != null

    // Drop zones, updated by the composables that draw them.
    var homeBounds: Rect? = null
    var homeColumns: Int = 5
    var dockBounds: Rect? = null
    var dockCount: Int = 0
    var removeBounds: Rect? = null

    fun isOwnedBy(token: Any) = owner === token

    fun start(token: Any, app: AppEntry, from: DragSource, at: Offset) {
        owner = token
        item = app
        source = from
        position = at
        onStart(from)
    }

    fun finish(token: Any) {
        if (owner !== token) return
        val app = item
        val from = source
        val target = targetAt(position)
        reset()
        if (app != null && from != null) onDrop(app, from, target)
    }

    fun cancel(token: Any) {
        if (owner === token) reset()
    }

    private fun reset() {
        owner = null
        item = null
        source = null
    }

    fun targetAt(p: Offset): DropTarget {
        removeBounds?.let { if (it.inflate(24f).contains(p)) return DropTarget.Remove }
        dockBounds?.let { b ->
            if (b.contains(p)) {
                val n = dockCount
                if (n == 0) return DropTarget.DockSlot(0)
                val slot = (p.x - b.left) / (b.width / n)
                // Dragging in from outside picks the gap between icons; within the dock, the icon itself.
                val index = if (source is DragSource.Dock) slot.toInt() else (slot + 0.5f).toInt()
                return DropTarget.DockSlot(index.coerceIn(0, n))
            }
        }
        homeBounds?.let { b ->
            if (b.contains(p)) {
                val cols = homeColumns.coerceAtLeast(1)
                val c = ((p.x - b.left) / (b.width / cols)).toInt().coerceIn(0, cols - 1)
                val r = ((p.y - b.top) / (b.height / Prefs.HOME_ROWS)).toInt().coerceIn(0, Prefs.HOME_ROWS - 1)
                return DropTarget.HomeCell(r * Prefs.HOME_STRIDE + c)
            }
        }
        return DropTarget.None
    }
}

val LocalDrag = staticCompositionLocalOf<AppDragState> { error("No AppDragState") }
