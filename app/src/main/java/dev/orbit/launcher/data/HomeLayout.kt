package dev.orbit.launcher.data

import dev.orbit.launcher.data.Prefs.Companion.HOME_ROWS
import dev.orbit.launcher.data.Prefs.Companion.HOME_STRIDE
import dev.orbit.launcher.data.Prefs.Companion.MAX_DOCK
import kotlin.math.abs

/** Where a dragged app came from. */
sealed interface DragSource {
    data object Drawer : DragSource
    data class Home(val cell: Int) : DragSource
    data class Dock(val index: Int) : DragSource
}

/** Where it's being dropped. */
sealed interface DropTarget {
    data object None : DropTarget
    data object Remove : DropTarget
    data class HomeCell(val cell: Int) : DropTarget
    data class DockSlot(val index: Int) : DropTarget
}

/** Home grid + dock. Each app appears at most once across both. */
data class HomeLayout(val home: Map<Int, String>, val dock: List<String>) {

    sealed interface Outcome {
        data class Changed(val layout: HomeLayout) : Outcome
        data object Unchanged : Outcome
        data class Refused(val reason: String) : Outcome
    }

    fun drop(key: String, from: DragSource, to: DropTarget, columns: Int): Outcome {
        val home = home.toMutableMap()
        val dock = dock.toMutableList()
        val wasOnHome = home.entries.firstOrNull { it.value == key }?.key
        val dockIndex = dock.indexOf(key)

        when (to) {
            DropTarget.None -> return Outcome.Unchanged

            DropTarget.Remove -> {
                if (wasOnHome == null && dockIndex < 0) return Outcome.Unchanged
                home.values.removeAll { it == key }
                dock.remove(key)
            }

            is DropTarget.HomeCell -> {
                val occupant = home[to.cell]
                if (occupant == key) return Outcome.Unchanged
                home.values.removeAll { it == key }
                if (occupant != null) {
                    when {
                        // Swap places with the app that was there.
                        wasOnHome != null -> home[wasOnHome] = occupant
                        dockIndex >= 0 -> dock[dockIndex] = occupant
                        else -> {
                            // From the drawer onto an occupied cell: use the nearest free one.
                            val free = nearestFree(home, to.cell, columns)
                                ?: return Outcome.Refused("No room on the home screen")
                            home[free] = key
                            return Outcome.Changed(HomeLayout(home, dock))
                        }
                    }
                } else {
                    dock.remove(key)
                }
                home[to.cell] = key
            }

            is DropTarget.DockSlot -> {
                if (dockIndex >= 0) {
                    // Reorder within the dock.
                    val target = to.index.coerceIn(0, dock.size - 1)
                    if (target == dockIndex) return Outcome.Unchanged
                    dock.removeAt(dockIndex)
                    dock.add(target, key)
                } else if (dock.size < MAX_DOCK) {
                    home.values.removeAll { it == key }
                    dock.add(to.index.coerceIn(0, dock.size), key)
                } else if (wasOnHome != null) {
                    // Dock full: swap with the dock app under your finger.
                    val target = to.index.coerceIn(0, dock.size - 1)
                    val displaced = dock[target]
                    dock[target] = key
                    home[wasOnHome] = displaced
                } else {
                    return Outcome.Refused("The dock holds $MAX_DOCK apps")
                }
            }
        }
        return Outcome.Changed(HomeLayout(home, dock))
    }

    /** First free cell, row by row. */
    fun firstFree(columns: Int): Int? =
        (0 until HOME_ROWS).flatMap { r -> (0 until columns).map { c -> r * HOME_STRIDE + c } }
            .firstOrNull { it !in home }

    companion object {
        fun nearestFree(home: Map<Int, String>, cell: Int, columns: Int): Int? {
            val r0 = cell / HOME_STRIDE
            val c0 = cell % HOME_STRIDE
            return (0 until HOME_ROWS).flatMap { r -> (0 until columns).map { c -> r to c } }
                .filter { (r, c) -> (r * HOME_STRIDE + c) !in home }
                .minByOrNull { (r, c) -> abs(r - r0) * 10 + abs(c - c0) * 10 + r }
                ?.let { (r, c) -> r * HOME_STRIDE + c }
        }
    }
}
