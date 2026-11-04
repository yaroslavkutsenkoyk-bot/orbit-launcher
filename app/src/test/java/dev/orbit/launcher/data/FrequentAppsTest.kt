package dev.orbit.launcher.data

import dev.orbit.launcher.data.FrequentApps.Open
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrequentAppsTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    // A fake clock: "now" is day 30 at 09:00.
    private val now = 30 * day + 9 * hour
    private val hourOf = { t: Long -> ((t % day).toDouble() / hour) }
    private val installed = setOf("chat", "maps", "music", "bank", "phone", "camera", "news")

    private fun pick(opens: List<Open>, exclude: Set<String> = emptySet(), previous: List<String> = emptyList(), count: Int = 3) =
        FrequentApps.pick(opens, now, hourOf, installed, exclude, fallback = listOf("phone", "camera"), count = count, previous = previous)

    private fun times(key: String, n: Int, daysAgo: Int, atHour: Int) =
        (0 until n).map { Open(key, now - daysAgo * day - (9 - atHour) * hour - it * 60_000L) }

    @Test fun mostUsedFirst() {
        val opens = times("chat", 10, 1, 9) + times("maps", 3, 1, 9) + times("music", 6, 1, 9)
        assertEquals(listOf("chat", "music", "maps"), pick(opens))
    }

    @Test fun recentUseBeatsOldUse() {
        val opens = times("news", 8, 20, 9) + times("maps", 4, 0, 9)
        assertEquals("maps", pick(opens).first())
    }

    @Test fun timeOfDayMatters() {
        // Same number of opens; bank is used in the morning (it's 09:00), music at night.
        val opens = times("bank", 5, 2, 9) + times("music", 5, 2, 22)
        assertEquals("bank", pick(opens).first())
    }

    @Test fun fixedRowAppsAreNotRepeated() {
        val opens = times("chat", 10, 1, 9) + times("maps", 3, 1, 9)
        assertTrue("chat" !in pick(opens, exclude = setOf("chat")))
    }

    @Test fun fillsWithDefaultsWhenLittleHistory() {
        assertEquals(listOf("chat", "phone", "camera"), pick(times("chat", 1, 0, 9)))
    }

    @Test fun appsKeepTheirSlots() {
        val opens = times("chat", 10, 1, 9) + times("music", 6, 1, 9) + times("maps", 3, 1, 9)
        // Last time the row was maps, chat, bank: maps and chat stay put, music takes bank's slot.
        assertEquals(listOf("maps", "chat", "music"), pick(opens, previous = listOf("maps", "chat", "bank")))
    }

    @Test fun uninstalledAndAncientIgnored() {
        val opens = listOf(Open("gone", now)) + times("news", 50, 40, 9) + times("maps", 1, 0, 9)
        val row = pick(opens)
        assertTrue("gone" !in row)
        assertTrue("news" !in row)
    }
}
