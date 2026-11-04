package dev.orbit.launcher.data

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/**
 * Picks the apps for the frequent-apps row.
 *
 * Each time you open an app counts, with recent opens counting more (a week-old open is worth
 * half) and opens around the current time of day counting more (an app you use every morning
 * rises in the morning). Positions stay put where they can, so the row doesn't reshuffle every
 * time you go home.
 */
object FrequentApps {

    /** One app open: app key and when (epoch millis). */
    data class Open(val key: String, val at: Long)

    private const val DAY = 86_400_000L
    private const val HALF_LIFE_DAYS = 7.0
    private const val WINDOW_DAYS = 28

    /**
     * @param hourOf hour of day (0–24, fractional) for a timestamp, in the phone's time zone.
     * @param exclude apps not to suggest (already in the fixed row).
     * @param fallback used to fill the row while there's little history (phone, messages, browser…).
     * @param previous what the row showed last time, to keep apps in their slots.
     */
    fun pick(
        opens: List<Open>,
        now: Long,
        hourOf: (Long) -> Double,
        installed: Set<String>,
        exclude: Set<String>,
        fallback: List<String>,
        count: Int,
        previous: List<String> = emptyList(),
    ): List<String> {
        val nowHour = hourOf(now)
        val scores = HashMap<String, Double>()
        for (o in opens) {
            if (o.key !in installed || o.key in exclude) continue
            val ageDays = (now - o.at).coerceAtLeast(0L).toDouble() / DAY
            if (ageDays > WINDOW_DAYS) continue
            val recency = 0.5.pow(ageDays / HALF_LIFE_DAYS)
            val hourGap = circularGap(hourOf(o.at), nowHour)
            val timeOfDay = 1.0 + 1.5 * (1.0 - min(hourGap, 2.0) / 2.0)
            scores[o.key] = (scores[o.key] ?: 0.0) + recency * timeOfDay
        }
        val ranked = scores.entries
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
            .map { it.key }
            .toMutableList()
        for (f in fallback) {
            if (f in installed && f !in exclude && f !in ranked) ranked += f
        }
        val top = ranked.take(count)
        return keepSlots(previous, top, count)
    }

    /** Apps still in the row keep their slot; new ones fill the gaps in rank order. */
    fun keepSlots(previous: List<String>, top: List<String>, count: Int): List<String> {
        val slots = arrayOfNulls<String>(min(count, top.size))
        val topSet = top.toSet()
        previous.take(slots.size).forEachIndexed { i, key -> if (key in topSet) slots[i] = key }
        val placed = slots.filterNotNull().toSet()
        val incoming = top.filter { it !in placed }.iterator()
        for (i in slots.indices) if (slots[i] == null && incoming.hasNext()) slots[i] = incoming.next()
        return slots.filterNotNull()
    }

    private fun circularGap(a: Double, b: Double): Double {
        val d = abs(a - b) % 24.0
        return min(d, 24.0 - d)
    }
}
