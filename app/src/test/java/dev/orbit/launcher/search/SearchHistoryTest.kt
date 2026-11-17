package dev.orbit.launcher.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SearchHistoryTest {
    private val day = 86_400_000L
    private var now = 100 * day
    private val apps = listOf("Calculator", "Camera", "Chrome", "Calendar", "Contacts")

    private fun rank(h: SearchHistory, q: String): List<String> {
        val learned = h.weights(q)
        return SearchHistory.rank(
            apps.mapNotNull { a -> Matcher.score(q, a).takeIf { it > 0 }?.let { a to it } },
            key = { it.first }, score = { it.second }, launches = { 0 }, learned = learned,
        ).map { it.first }
    }

    @Test fun withoutHistoryBestMatchWins() {
        val h = SearchHistory(null) { now }
        assertEquals("Camera", rank(h, "ca").first())
    }

    @Test fun pickedAppComesFirstForSameQuery() {
        val h = SearchHistory(null) { now }
        h.record("c", "Chrome")
        assertEquals("Chrome", rank(h, "c").first())
    }

    @Test fun pickAfterLongerQueryHelpsShorterOne() {
        val h = SearchHistory(null) { now }
        h.record("cale", "Calendar")
        assertEquals("Calendar", rank(h, "ca").first())
    }

    @Test fun mostPickedWins() {
        val h = SearchHistory(null) { now }
        repeat(3) { h.record("c", "Contacts") }
        h.record("c", "Chrome")
        assertEquals(listOf("Contacts", "Chrome"), rank(h, "c").take(2))
    }

    @Test fun recentHabitsWinOverOldOnes() {
        val h = SearchHistory(null) { now }
        now -= 120 * day
        repeat(4) { h.record("c", "Calendar") }
        now += 120 * day
        h.record("c", "Camera")
        assertEquals("Camera", rank(h, "c").first())
    }

    @Test fun unrelatedQueriesDontInterfere() {
        val h = SearchHistory(null) { now }
        h.record("chr", "Chrome")
        assertTrue(h.weights("calc").isEmpty())
    }

    @Test fun survivesRestartAndClears() {
        val f = File(Files.createTempDirectory("orbit").toFile(), "picks.log")
        SearchHistory(f) { now }.record("C", "Chrome")
        val reloaded = SearchHistory(f) { now }
        assertEquals("Chrome", rank(reloaded, "c").first())
        reloaded.clear()
        assertTrue(SearchHistory(f) { now }.weights("c").isEmpty())
    }
}
