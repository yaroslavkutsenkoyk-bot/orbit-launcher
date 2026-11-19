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
        // Slot 2 is empty: "a" lands there, nothing else moves.
        val inDock = start.drop("a", DragSource.Home(cell(0, 0)), DropTarget.DockSlot(2), 5).layout()
        assertEquals(slots("x", "y", "a"), inDock.dock)
        assertTrue(inDock.home.isEmpty())
        val back = inDock.drop("a", DragSource.Dock(2), DropTarget.HomeCell(cell(3, 1)), 5).layout()
        assertEquals(slots("x", "y"), back.dock)
        assertEquals(mapOf(cell(3, 1) to "a"), back.home)
    }

    @Test fun reorderDock() {
        // Moving onto a taken slot swaps the two; the others stay put.
        val l = HomeLayout(emptyMap(), listOf("a", "b", "c")).drop("a", DragSource.Dock(0), DropTarget.DockSlot(2), 5).layout()
        assertEquals(slots("c", "b", "a"), l.dock)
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
        assertTrue(l.drop("b", DragSource.Dock(0), DropTarget.Remove, 5).layout().dock.all { it == HomeLayout.EMPTY })
        assertEquals(Outcome.Unchanged, l.drop("a", DragSource.Home(cell(0, 0)), DropTarget.None, 5))
    }

    // ------------------------------------------------------------------ folders

    private val ids = generateSequence(1) { it + 1 }.map { "folder:$it" }.iterator()
    private fun next() = ids.next()

    @Test fun appOntoAppMakesFolder() {
        val start = HomeLayout(mapOf(cell(0, 0) to "a", cell(0, 1) to "b"), emptyList())
        val out = start.drop("b", DragSource.Home(cell(0, 1)), DropTarget.HomeCell(cell(0, 0), merge = true), 5, ::next)
        val l = out.layout()
        assertEquals("folder:1", (out as Outcome.Changed).newFolder)
        assertEquals(mapOf(cell(0, 0) to "folder:1"), l.home)
        assertEquals(listOf("a", "b"), l.folders["folder:1"]!!.apps)
    }

    @Test fun drawerAppOntoFolderJoinsIt() {
        val start = HomeLayout(mapOf(cell(1, 1) to "folder:x"), emptyList(), mapOf("folder:x" to Folder("Games", listOf("a", "b"))))
        val l = start.drop("c", DragSource.Drawer, DropTarget.HomeCell(cell(1, 1), merge = true), 5, ::next).layout()
        assertEquals(listOf("a", "b", "c"), l.folders["folder:x"]!!.apps)
        assertEquals("Games", l.folders["folder:x"]!!.name)
    }

    @Test fun draggingOutOfTwoAppFolderLeavesAnApp() {
        val start = HomeLayout(mapOf(cell(0, 0) to "folder:x"), emptyList(), mapOf("folder:x" to Folder("F", listOf("a", "b"))))
        val l = start.drop("b", DragSource.Folder("folder:x"), DropTarget.HomeCell(cell(2, 2)), 5, ::next).layout()
        assertEquals(mapOf(cell(0, 0) to "a", cell(2, 2) to "b"), l.home)
        assertTrue(l.folders.isEmpty())
    }

    @Test fun removeFromFolderKeepsOthers() {
        val start = HomeLayout(mapOf(cell(0, 0) to "folder:x"), emptyList(), mapOf("folder:x" to Folder("F", listOf("a", "b", "c"))))
        val l = start.drop("b", DragSource.Folder("folder:x"), DropTarget.Remove, 5, ::next).layout()
        assertEquals(listOf("a", "c"), l.folders["folder:x"]!!.apps)
    }

    @Test fun folderOntoAppSwapsInsteadOfNesting() {
        val start = HomeLayout(mapOf(cell(0, 0) to "folder:x", cell(0, 1) to "a"), emptyList(), mapOf("folder:x" to Folder("F", listOf("b", "c"))))
        val l = start.drop("folder:x", DragSource.Home(cell(0, 0)), DropTarget.HomeCell(cell(0, 1), merge = true), 5, ::next).layout()
        assertEquals(mapOf(cell(0, 0) to "a", cell(0, 1) to "folder:x"), l.home)
    }

    @Test fun movingFolderKeepsItsApps() {
        val start = HomeLayout(mapOf(cell(0, 0) to "folder:x"), listOf("d"), mapOf("folder:x" to Folder("F", listOf("b", "c"))))
        val l = start.drop("folder:x", DragSource.Home(cell(0, 0)), DropTarget.DockSlot(1), 5, ::next).layout()
        assertEquals(slots("d", "folder:x"), l.dock)
        assertEquals(listOf("b", "c"), l.folders["folder:x"]!!.apps)
        assertTrue(l.home.isEmpty())
    }

    @Test fun removingFolderRemovesIt() {
        val start = HomeLayout(mapOf(cell(0, 0) to "folder:x"), emptyList(), mapOf("folder:x" to Folder("F", listOf("b", "c"))))
        val l = start.drop("folder:x", DragSource.Home(cell(0, 0)), DropTarget.Remove, 5, ::next).layout()
        assertTrue(l.home.isEmpty())
        assertTrue(l.folders.isEmpty())
    }

    @Test fun dockMergeMakesFolder() {
        val start = HomeLayout(mapOf(cell(0, 0) to "a"), listOf("x", "y"))
        val l = start.drop("a", DragSource.Home(cell(0, 0)), DropTarget.DockSlot(1, merge = true), 5, ::next).layout()
        assertEquals(slots("x", "folder:1"), l.dock)
        assertEquals(listOf("y", "a"), l.folders["folder:1"]!!.apps)
    }

    @Test fun ungroupPutsAppsBackOnHome() {
        val start = HomeLayout(mapOf(cell(0, 0) to "folder:x"), emptyList(), mapOf("folder:x" to Folder("F", listOf("a", "b", "c"))))
        val l = start.ungroup("folder:x", 5).layout()
        assertEquals("a", l.home[cell(0, 0)])
        assertEquals(setOf("a", "b", "c"), l.home.values.toSet())
        assertTrue(l.folders.isEmpty())
    }

    @Test fun renameTrims() {
        val start = HomeLayout(mapOf(cell(0, 0) to "folder:x"), emptyList(), mapOf("folder:x" to Folder("F", listOf("a", "b"))))
        assertEquals("Social", start.rename("folder:x", "  Social ").folders["folder:x"]!!.name)
    }

    @Test fun uninstalledAppsArePruned() {
        val start = HomeLayout(mapOf(cell(0, 0) to "folder:x", cell(0, 1) to "gone"), listOf("gone2", "d"), mapOf("folder:x" to Folder("F", listOf("a", "gone3"))))
        val l = start.pruned(setOf("a", "d"))
        assertEquals(mapOf(cell(0, 0) to "a"), l.home) // the folder had one app left, so it became that app
        assertEquals(listOf(HomeLayout.EMPTY, "d"), l.dock) // "gone2"'s slot stays, empty
        assertTrue(l.folders.isEmpty())
        assertTrue(l.containsApp("a"))
    }

    // ------------------------------------------------------------------ fixed row = fixed slots

    /** A 5-slot dock with these in the first slots and the rest empty. */
    private fun slots(vararg keys: String) = HomeLayout.padded(keys.toList(), 5)

    @Test fun removingFromDockLeavesAGapNotAShift() {
        val l = HomeLayout(emptyMap(), listOf("a", "b", "c", "d")).drop("b", DragSource.Dock(1), DropTarget.Remove, 5).layout()
        assertEquals(listOf("a", HomeLayout.EMPTY, "c", "d", HomeLayout.EMPTY), l.dock)
    }

    @Test fun droppingIntoAnEmptySlotPutsItExactlyThere() {
        val l = HomeLayout(emptyMap(), listOf("a")).drop("z", DragSource.Drawer, DropTarget.DockSlot(4), 5).layout()
        assertEquals(listOf("a", HomeLayout.EMPTY, HomeLayout.EMPTY, HomeLayout.EMPTY, "z"), l.dock)
    }

    @Test fun movingWithinDockToEmptySlotMovesOnlyThatIcon() {
        val l = HomeLayout(emptyMap(), listOf("a", "b", "c")).drop("a", DragSource.Dock(0), DropTarget.DockSlot(4), 5).layout()
        assertEquals(listOf(HomeLayout.EMPTY, "b", "c", HomeLayout.EMPTY, "a"), l.dock)
    }

    @Test fun drawerOntoTakenSlotUsesNearestEmptySlot() {
        val l = HomeLayout(emptyMap(), listOf("a", "b", HomeLayout.EMPTY, "d", HomeLayout.EMPTY)).drop("z", DragSource.Drawer, DropTarget.DockSlot(1), 5).layout()
        assertEquals(listOf("a", "b", "z", "d", HomeLayout.EMPTY), l.dock)
    }

    @Test fun droppingOnItsOwnSlotChangesNothing() {
        val start = HomeLayout(emptyMap(), listOf("a", "b"))
        assertEquals(Outcome.Unchanged, start.drop("b", DragSource.Dock(1), DropTarget.DockSlot(1), 5))
        assertEquals(Outcome.Unchanged, start.drop("b", DragSource.Dock(1), DropTarget.DockSlot(1, merge = true), 5))
    }

    @Test fun dockToHomeSwapKeepsSlot() {
        val start = HomeLayout(mapOf(cell(0, 0) to "h"), listOf("a", "b", "c"))
        val l = start.drop("b", DragSource.Dock(1), DropTarget.HomeCell(cell(0, 0)), 5).layout()
        assertEquals(slots("a", "h", "c"), l.dock)
        assertEquals(mapOf(cell(0, 0) to "b"), l.home)
    }

    @Test fun shrinkingTheRowKeepsIconsWhenThereIsRoom() {
        val l = HomeLayout(emptyMap(), listOf("a", HomeLayout.EMPTY, "c", HomeLayout.EMPTY, "e")).withDockSize(3)
        assertEquals(listOf("a", "e", "c"), l.dock)
        assertEquals(1, HomeLayout(emptyMap(), listOf("a", HomeLayout.EMPTY, "c")).firstFreeDockSlot(3))
    }

    @Test fun folderInDockKeepsSlotWhenEmptiedToOneApp() {
        val start = HomeLayout(emptyMap(), listOf("a", "folder:x", "c"), mapOf("folder:x" to Folder("F", listOf("p", "q"))))
        val l = start.drop("q", DragSource.Folder("folder:x"), DropTarget.Remove, 5).layout()
        assertEquals(slots("a", "p", "c"), l.dock)
    }
}
