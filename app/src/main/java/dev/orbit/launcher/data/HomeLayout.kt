package dev.orbit.launcher.data

import dev.orbit.launcher.data.Prefs.Companion.HOME_ROWS
import dev.orbit.launcher.data.Prefs.Companion.HOME_STRIDE
import dev.orbit.launcher.data.Prefs.Companion.MAX_DOCK
import kotlin.math.abs

/** Where a dragged app or folder came from. */
sealed interface DragSource {
    data object Drawer : DragSource
    data class Home(val cell: Int) : DragSource
    data class Dock(val index: Int) : DragSource
    data class Folder(val id: String) : DragSource
}

/** Where it's being dropped. [merge] = right on top of an icon, which makes or fills a folder. */
sealed interface DropTarget {
    data object None : DropTarget
    data object Remove : DropTarget
    data class HomeCell(val cell: Int, val merge: Boolean = false) : DropTarget
    data class DockSlot(val index: Int, val merge: Boolean = false) : DropTarget
}

/** A folder: a name and its apps, in order. */
@kotlinx.serialization.Serializable
data class Folder(val name: String, val apps: List<String>)

/**
 * Home grid + dock + folders. Home cells and dock slots hold either an app key or a folder id
 * ([isFolder]). Each app appears at most once across the home screen, dock and folders.
 *
 * The dock (fixed row) is a row of fixed slots, like the home grid: [EMPTY] marks an empty slot,
 * and icons never shift when another is added, moved or removed.
 */
data class HomeLayout(
    val home: Map<Int, String>,
    val dock: List<String>,
    val folders: Map<String, Folder> = emptyMap(),
) {

    sealed interface Outcome {
        data class Changed(val layout: HomeLayout, val newFolder: String? = null) : Outcome
        data object Unchanged : Outcome
        data class Refused(val reason: String) : Outcome
    }

    /**
     * Moves [key] (an app or a folder) from [from] to [to].
     * [newFolderId] makes an id when the drop creates a folder.
     */
    fun drop(
        key: String,
        from: DragSource,
        to: DropTarget,
        columns: Int,
        newFolderId: () -> String = ::defaultFolderId,
        rows: Int = HOME_ROWS,
        maxDock: Int = MAX_DOCK,
    ): Outcome {
        val home = home.toMutableMap()
        val dock = padded(dock, maxDock)
        val folders = folders.mapValues { it.value.copy(apps = it.value.apps.toMutableList()) }.toMutableMap()
        val dragged = isFolder(key)
        val dockIndex = (to as? DropTarget.DockSlot)?.index?.coerceIn(0, maxDock - 1)

        // Where it was, so a swap can put the other icon there.
        val homeOrigin = home.entries.firstOrNull { it.value == key }?.key
        val dockOrigin = dock.indexOf(key).takeIf { it >= 0 }
        val folderOrigin = (from as? DragSource.Folder)?.id
            ?: folders.entries.firstOrNull { key in it.value.apps }?.key

        if (to == DropTarget.None) return Outcome.Unchanged
        // Dropped back exactly where it was.
        if (to is DropTarget.HomeCell && homeOrigin == to.cell) return Outcome.Unchanged
        if (to is DropTarget.DockSlot && dockOrigin == dockIndex) return Outcome.Unchanged
        if (to == DropTarget.Remove && homeOrigin == null && dockOrigin == null && folderOrigin == null) return Outcome.Unchanged

        // Lift it out of wherever it is.
        fun detach() {
            home.values.removeAll { it == key }
            for (i in dock.indices) if (dock[i] == key) dock[i] = EMPTY
            folders.values.forEach { (it.apps as MutableList<String>).remove(key) }
        }

        var created: String? = null
        fun addToFolder(folderId: String) {
            val f = folders[folderId] ?: return
            if (key !in f.apps) (f.apps as MutableList<String>).add(key)
        }
        fun makeFolder(existing: String): String {
            val id = newFolderId()
            folders[id] = Folder("", mutableListOf(existing, key))
            created = id
            return id
        }

        when (to) {
            DropTarget.None -> return Outcome.Unchanged

            DropTarget.Remove -> {
                detach()
                if (dragged) folders.remove(key)
            }

            is DropTarget.HomeCell -> {
                val occupant = home[to.cell]
                when {
                    occupant == null -> {
                        detach()
                        home[to.cell] = key
                    }
                    // App dropped onto a folder → into the folder.
                    to.merge && !dragged && isFolder(occupant) -> {
                        if (folderOrigin == occupant) return Outcome.Unchanged
                        detach()
                        addToFolder(occupant)
                    }
                    // App dropped onto an app → new folder in that spot.
                    to.merge && !dragged -> {
                        detach()
                        home[to.cell] = makeFolder(occupant)
                    }
                    // Otherwise swap places with what's there.
                    homeOrigin != null -> {
                        detach()
                        home[homeOrigin] = occupant
                        home[to.cell] = key
                    }
                    dockOrigin != null -> {
                        detach()
                        dock[dockOrigin] = occupant
                        home[to.cell] = key
                    }
                    else -> {
                        // From the drawer or a folder onto an occupied cell: nearest free one.
                        detach()
                        val free = nearestFree(home, to.cell, columns, rows)
                            ?: return Outcome.Refused("No room on the home screen")
                        home[free] = key
                    }
                }
            }

            is DropTarget.DockSlot -> {
                val i = dockIndex!!
                val occupant = dock[i].takeIf { it != EMPTY }
                when {
                    occupant == null -> {
                        detach()
                        dock[i] = key
                    }
                    // App dropped onto a folder → into the folder.
                    to.merge && !dragged && isFolder(occupant) -> {
                        if (folderOrigin == occupant) return Outcome.Unchanged
                        detach()
                        addToFolder(occupant)
                    }
                    // App dropped onto an app → new folder in that slot.
                    to.merge && !dragged -> {
                        detach()
                        dock[i] = makeFolder(occupant)
                    }
                    // Otherwise swap places with what's there.
                    homeOrigin != null -> {
                        detach()
                        home[homeOrigin] = occupant
                        dock[i] = key
                    }
                    dockOrigin != null -> {
                        detach()
                        dock[dockOrigin] = occupant
                        dock[i] = key
                    }
                    else -> {
                        // From the drawer or a folder onto a taken slot: the nearest empty one.
                        val free = dock.indices.filter { dock[it] == EMPTY && it < maxDock }.minByOrNull { abs(it - i) }
                            ?: return Outcome.Refused("The fixed row is full")
                        detach()
                        dock[free] = key
                    }
                }
            }
        }

        val cleaned = HomeLayout(home, dock, folders.mapValues { it.value.copy(apps = it.value.apps.toList()) }).tidy()
        if (cleaned == this) return Outcome.Unchanged
        return Outcome.Changed(cleaned, created?.takeIf { it in cleaned.folders })
    }

    /** Pixel's rule: a folder with one app left turns back into that app; an empty one disappears. */
    fun tidy(): HomeLayout {
        val home = home.toMutableMap()
        val dock = dock.toMutableList()
        val folders = folders.toMutableMap()
        val placed = home.values.toSet() + dock.filter { it != EMPTY }
        folders.keys.retainAll(placed)
        for ((id, f) in folders.entries.toList()) {
            if (f.apps.size >= 2) continue
            val replacement = f.apps.firstOrNull()
            folders.remove(id)
            home.entries.firstOrNull { it.value == id }?.let { (cell, _) ->
                if (replacement != null) home[cell] = replacement else home.remove(cell)
            }
            val i = dock.indexOf(id)
            if (i >= 0) {
                dock[i] = replacement ?: EMPTY
            }
        }
        return HomeLayout(home, dock, folders)
    }

    /** Drops apps that are no longer installed (folders keep only installed apps). */
    fun pruned(installed: Set<String>): HomeLayout {
        fun ok(k: String) = isFolder(k) || k in installed
        return HomeLayout(
            home.filterValues(::ok),
            dock.map { if (it == EMPTY || ok(it)) it else EMPTY },
            folders.mapValues { (_, f) -> f.copy(apps = f.apps.filter { it in installed }) },
        ).tidy()
    }

    fun rename(folderId: String, name: String): HomeLayout {
        val f = folders[folderId] ?: return this
        return copy(folders = folders + (folderId to f.copy(name = name.trim())))
    }

    /** Takes the apps out of a folder and puts them on the home screen. */
    fun ungroup(folderId: String, columns: Int, rows: Int = HOME_ROWS): Outcome {
        val f = folders[folderId] ?: return Outcome.Unchanged
        val home = home.toMutableMap()
        val dock = dock.toMutableList()
        val cell = home.entries.firstOrNull { it.value == folderId }?.key
        val dockIndex = dock.indexOf(folderId)
        home.values.removeAll { it == folderId }
        if (dockIndex >= 0) dock[dockIndex] = EMPTY
        val apps = f.apps.toMutableList()
        // The first app takes the folder's place.
        if (cell != null && apps.isNotEmpty()) home[cell] = apps.removeAt(0)
        else if (dockIndex >= 0 && apps.isNotEmpty()) dock[dockIndex] = apps.removeAt(0)
        for (app in apps) {
            val free = nearestFree(home, cell ?: 0, columns, rows) ?: return Outcome.Refused("No room on the home screen")
            home[free] = app
        }
        return Outcome.Changed(HomeLayout(home, dock, folders - folderId))
    }

    /** The dock as exactly [size] slots. Icons beyond the size move into empty slots if there's room. */
    fun withDockSize(size: Int): HomeLayout {
        val slots = padded(dock, size)
        val overflow = slots.drop(size).filter { it != EMPTY }.toMutableList()
        val kept = slots.take(size).toMutableList()
        for (i in kept.indices) if (kept[i] == EMPTY && overflow.isNotEmpty()) kept[i] = overflow.removeAt(0)
        // Anything that still doesn't fit stays saved after the visible slots, not lost.
        return copy(dock = kept + overflow)
    }

    /** First empty slot of the dock, or null when it's full. */
    fun firstFreeDockSlot(size: Int): Int? = padded(dock, size).take(size).indexOfFirst { it == EMPTY }.takeIf { it >= 0 }

    /** All apps placed anywhere: home, dock or inside a folder. */
    fun containsApp(key: String): Boolean =
        key in home.values || key in dock || folders.values.any { key in it.apps }

    /** First free cell, row by row. */
    fun firstFree(columns: Int, rows: Int = HOME_ROWS): Int? =
        (0 until rows).flatMap { r -> (0 until columns).map { c -> r * HOME_STRIDE + c } }
            .firstOrNull { it !in home }

    companion object {
        const val FOLDER_PREFIX = "folder:"

        /** An empty dock slot. */
        const val EMPTY = ""

        /** At least [size] slots, padding with empty ones (never drops anything). */
        fun padded(dock: List<String>, size: Int): MutableList<String> =
            dock.toMutableList().apply { while (this.size < size) add(EMPTY) }

        fun isFolder(key: String) = key.startsWith(FOLDER_PREFIX)

        fun defaultFolderId() = FOLDER_PREFIX + java.lang.Long.toString(System.nanoTime(), 36)

        fun nearestFree(home: Map<Int, String>, cell: Int, columns: Int, rows: Int = HOME_ROWS): Int? {
            val r0 = cell / HOME_STRIDE
            val c0 = cell % HOME_STRIDE
            return (0 until rows).flatMap { r -> (0 until columns).map { c -> r to c } }
                .filter { (r, c) -> (r * HOME_STRIDE + c) !in home }
                .minByOrNull { (r, c) -> abs(r - r0) * 10 + abs(c - c0) * 10 + r }
                ?.let { (r, c) -> r * HOME_STRIDE + c }
        }
    }
}
