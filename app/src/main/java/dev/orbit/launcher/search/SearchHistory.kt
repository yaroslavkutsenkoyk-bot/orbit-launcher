package dev.orbit.launcher.search

import java.io.File
import kotlin.math.pow

/**
 * Remembers which app you opened after typing what, so the app you picked comes first next time:
 * type "c", open Chrome → from then on "c" (and "ch", "chr"…) puts Chrome first, even if
 * Calculator or Camera match better.
 *
 * Recent picks count more (a pick from a month ago is worth half), so if your habits change, the
 * order follows. Stored in a small file on the phone, nowhere else.
 */
class SearchHistory(private val file: File?, private val clock: () -> Long = System::currentTimeMillis) {

    data class Pick(val query: String, val key: String, val at: Long)

    private val picks = ArrayList<Pick>()
    private var loaded = false

    @Synchronized
    fun record(query: String, appKey: String) {
        val q = normalize(query)
        if (q.isEmpty()) return
        load()
        val pick = Pick(q, appKey, clock())
        picks += pick
        if (picks.size > MAX) {
            repeat(picks.size - MAX) { picks.removeAt(0) }
            save()
        } else {
            runCatching { file?.appendText(line(pick)) }
        }
    }

    /**
     * How strongly each app was chosen for [query] before. Picks made after typing exactly this
     * count most; picks after typing something that starts with it ("chr" when you now type "c")
     * or that it starts with count a bit less.
     */
    @Synchronized
    fun weights(query: String): Map<String, Double> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyMap()
        load()
        val now = clock()
        val out = HashMap<String, Double>()
        for (p in picks) {
            val match = when {
                p.query == q -> 1.0
                p.query.startsWith(q) -> 0.7
                q.startsWith(p.query) -> 0.5
                else -> continue
            }
            val ageDays = (now - p.at).coerceAtLeast(0L) / 86_400_000.0
            out[p.key] = (out[p.key] ?: 0.0) + match * 0.5.pow(ageDays / HALF_LIFE_DAYS)
        }
        return out
    }

    @Synchronized
    fun clear() {
        picks.clear()
        loaded = true
        runCatching { file?.delete() }
    }

    private fun load() {
        if (loaded) return
        loaded = true
        val f = file ?: return
        if (!f.exists()) return
        runCatching {
            f.readLines().mapNotNullTo(picks) { line ->
                val parts = line.split('\t')
                if (parts.size != 3) return@mapNotNullTo null
                Pick(parts[0], parts[1], parts[2].toLongOrNull() ?: return@mapNotNullTo null)
            }
        }
        if (picks.size > MAX) {
            val keep = picks.takeLast(MAX)
            picks.clear()
            picks += keep
            save()
        }
    }

    private fun save() {
        runCatching { file?.writeText(picks.joinToString("") { line(it) }) }
    }

    private fun line(p: Pick) = "${p.query.replace('\t', ' ')}\t${p.key}\t${p.at}\n"

    companion object {
        private const val MAX = 1000
        private const val HALF_LIFE_DAYS = 30.0

        /** Below this, a pick is too old or too loosely related to reorder results. */
        const val MIN_WEIGHT = 0.15

        fun normalize(q: String) = Matcher.normalize(q).trim().replace(Regex("\\s+"), " ")

        /**
         * Orders matching apps: apps you picked for this query before come first (most picked
         * first), then the rest by how well they match, then by how often you open them.
         */
        fun <T> rank(
            matches: List<T>,
            key: (T) -> String,
            score: (T) -> Int,
            launches: (T) -> Int,
            learned: Map<String, Double>,
        ): List<T> = matches.sortedWith(
            compareByDescending<T> { (learned[key(it)] ?: 0.0).takeIf { w -> w >= MIN_WEIGHT } ?: 0.0 }
                .thenByDescending(score)
                .thenByDescending(launches),
        )
    }
}
