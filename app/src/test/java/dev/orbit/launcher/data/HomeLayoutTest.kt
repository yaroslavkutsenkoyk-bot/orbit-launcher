package dev.orbit.launcher.data

import dev.orbit.launcher.data.HomeLayout.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {
    private fun cell(r: Int, c: Int) = r * Prefs.HOME_STRIDE + c
    private fun Outcome.layout() = (this as Outcome.Changed).layout

    @Test fun drawerToEmptyCell() {
        val l = HomeLayout(emptyMap(), listOf("phone")).drop("maps", DragSource.Drawer, DropTarget.HomeCell(cell(1, 2)), 5).layout()
        assertEquals(mapOf(cell(1, 2) to "maps"), l.home)
    }

    @Test fun drawerToOccupiedCellUsesNearestFree() {
        val l = HomeLayout(mapOf(cell(0, 0) to "a"), emptyList()).drop("b", DragSource.Drawer, DropTarget.HomeCell(cell(0, 0)), 5).layout()
        assertEquals("a", l.home[cell(0, 0)])
        assertEquals("b", l.home[cell(0, 1)])
    }

    @Test fun homeToOccupiedCellSwaps() {
        val l = HomeLayout(mapOf(cell(0, 0) to "a", cell(2, 3) to "b"), emptyList())
            .drop("a", DragSource.Home(cell(0, 0)), DropTarget.HomeCell(cell(2, 3)), 5).layout()
        assertEquals(mapOf(cell(0, 0) to "b", cell(2, 3) to "a"), l.home)
    }

    @Test fun movingFromDrawerAgainDoesNotDuplicate() {
        val l = HomeLayout(mapOf(cell(0, 0) to "a"), emptyList()).drop("a", DragSource.Drawer, DropTarget.HomeCell(cell(4, 4)), 5).layout()
        assertEquals(mapOf(cell(4, 4) to "a"), l.home)
    }

    @Test fun homeToDockAndBack() {
        val start = HomeLayout(mapOf(cell(0, 0) to "a"), listOf("x", "y"))
        val inDock = start.drop("a", DragSource.Home(cell(0, 0)), DropTarget.DockSlot(1), 5).layout()
        assertEquals(listOf("x", "a", "y"), inDock.dock)
        assertTrue(inDock.home.isEmpty())
        val back = inDock.drop("a", DragSource.Dock(1), DropTarget.HomeCell(cell(3, 1)), 5).layout()
        assertEquals(listOf("x", "y"), back.dock)
        assertEquals(mapOf(cell(3, 1) to "a"), back.home)
    }

    @Test fun reorderDock() {
        val l = HomeLayout(emptyMap(), listOf("a", "b", "c")).drop("a", DragSource.Dock(0), DropTarget.DockSlot(2), 5).layout()
        assertEquals(listOf("b", "c", "a"), l.dock)
    }

    @Test fun fullDock() {
        val full = HomeLayout(mapOf(cell(0, 0) to "h"), listOf("1", "2", "3", "4", "5"))
        assertTrue(full.drop("new", DragSource.Drawer, DropTarget.DockSlot(2), 5) is Outcome.Refused)
        val swapped = full.drop("h", DragSource.Home(cell(0, 0)), DropTarget.DockSlot(2), 5).layout()
        assertEquals(listOf("1", "2", "h", "4", "5"), swapped.dock)
        assertEquals(mapOf(cell(0, 0) to "3"), swapped.home)
    }

    @Test fun remove() {
        val l = HomeLayout(mapOf(cell(0, 0) to "a"), listOf("b"))
        assertTrue(l.drop("a", DragSource.Home(cell(0, 0)), DropTarget.Remove, 5).layout().home.isEmpty())
        assertTrue(l.drop("b", DragSource.Dock(0), DropTarget.Remove, 5).layout().dock.isEmpty())
        assertEquals(Outcome.Unchanged, l.drop("a", DragSource.Home(cell(0, 0)), DropTarget.None, 5))
    }
}
