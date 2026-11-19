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
import kotlin.math.abs

/** What's being dragged: an app, or a whole folder. */
sealed interface DragItem {
    val key: String
    data class App(val app: AppEntry) : DragItem { override val key get() = app.key }
    data class Folder(val id: String) : DragItem { override val key get() = id }
}

/**
 * The app or folder currently being dragged, where your finger is (window coordinates),
 * and where the drop zones are on screen.
 */
@Stable
class AppDragState(
    private val onStart: (DragSource) -> Unit,
    private val onDrop: (String, DragSource, DropTarget) -> Unit,
) {
    var item by mutableStateOf<DragItem?>(null)
        private set
    var source by mutableStateOf<DragSource?>(null)
        private set
    var position by mutableStateOf(Offset.Zero)
    private var owner: Any? = null

    val active: Boolean get() = item != null

    // Drop zones, updated by the composables that draw them.
    var homeBounds: Rect? = null
    var homeColumns: Int = 5
    var homeRows: Int = Prefs.HOME_ROWS
    var dockBounds: Rect? = null
    var dockCount: Int = 0
    var removeBounds: Rect? = null

    fun isOwnedBy(token: Any) = owner === token

    fun start(token: Any, what: DragItem, from: DragSource, at: Offset) {
        owner = token
        item = what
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
        if (app != null && from != null) onDrop(app.key, from, target)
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
        val draggingApp = item is DragItem.App
        dockBounds?.let { b ->
            if (b.contains(p)) {
                val n = dockCount
                if (n == 0) return DropTarget.DockSlot(0)
                val slot = (p.x - b.left) / (b.width / n)
                val inSlot = slot - slot.toInt()
                // Right over an icon (middle half of its slot): make or fill a folder.
                val onIcon = draggingApp && slot.toInt() < n && inSlot in 0.25f..0.75f
                if (onIcon && (source as? DragSource.Dock)?.index != slot.toInt()) {
                    return DropTarget.DockSlot(slot.toInt(), merge = true)
                }
                // Dragging in from outside picks the gap between icons; within the dock, the icon itself.
                val index = if (source is DragSource.Dock) slot.toInt() else (slot + 0.5f).toInt()
                return DropTarget.DockSlot(index.coerceIn(0, n))
            }
        }
        homeBounds?.let { b ->
            if (b.contains(p)) {
                val cols = homeColumns.coerceAtLeast(1)
                val cw = b.width / cols
                val ch = b.height / homeRows
                val c = ((p.x - b.left) / cw).toInt().coerceIn(0, cols - 1)
                val r = ((p.y - b.top) / ch).toInt().coerceIn(0, homeRows - 1)
                // Near the middle of a cell = on top of its icon.
                val dx = abs(p.x - (b.left + (c + 0.5f) * cw)) / cw
                val dy = abs(p.y - (b.top + (r + 0.42f) * ch)) / ch
                return DropTarget.HomeCell(r * Prefs.HOME_STRIDE + c, merge = draggingApp && dx < 0.3f && dy < 0.3f)
            }
        }
        return DropTarget.None
    }
}

val LocalDrag = staticCompositionLocalOf<AppDragState> { error("No AppDragState") }
