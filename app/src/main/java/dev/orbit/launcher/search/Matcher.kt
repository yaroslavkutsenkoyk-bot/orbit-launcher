package dev.orbit.launcher.search

import java.text.Normalizer

/**
 * Pixel-style fuzzy matching. [score] returns 0 for "no match" and higher numbers
 * for better matches:
 *
 *  1000  exact                         "maps"      → Maps
 *   9xx  whole name starts with query  "goo"       → Google
 *   8xx  a word starts with query      "music"     → YouTube Music
 *   700  initials                      "gm", "ytm" → Google Maps, YouTube Music
 *   6xx  contains (2+ chars)           "gram"      → Instagram
 *   400  one typo (4+ chars)           "telegarm"  → Telegram
 *   3xx  letters in order, close       "spfy"      → Spotify
 */
object Matcher {
    private val combiningMarks = Regex("\\p{Mn}+")

    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(combiningMarks, "").lowercase()

    /** Splits "YouTube Music", "myFitnessPal", "Wi-Fi 2" into lower-case words. */
    fun words(original: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var prev: Char? = null
        fun flush() {
            if (sb.isNotEmpty()) out += normalize(sb.toString())
            sb.setLength(0)
        }
        for (c in original) {
            if (!c.isLetterOrDigit()) {
                flush(); prev = null; continue
            }
            val p = prev
            if (p != null && ((c.isUpperCase() && p.isLowerCase()) || (c.isDigit() != p.isDigit()))) flush()
            sb.append(c)
            prev = c
        }
        flush()
        return out
    }

    fun score(query: String, target: String): Int {
        val q = normalize(query).trim()
        if (q.isEmpty() || target.isEmpty()) return 0
        val t = normalize(target)
        if (t == q) return 1000
        if (t.startsWith(q)) return 900 - (t.length - q.length).coerceAtMost(99)

        val cq = q.filter { it.isLetterOrDigit() }
        if (cq.isEmpty()) return 0
        val ct = t.filter { it.isLetterOrDigit() }
        if (ct == cq) return 950
        if (ct.startsWith(cq)) return 880

        val ws = words(target)
        for (i in 1 until ws.size) {
            val rest = ws.subList(i, ws.size).joinToString("")
            if (rest.startsWith(cq)) return 800 - i * 10
        }

        val initials = ws.joinToString("") { it.take(1) }
        if (cq.length >= 2 && initials.startsWith(cq)) return 700

        if (cq.length >= 2) {
            val idx = ct.indexOf(cq)
            if (idx >= 0) return 600 - idx.coerceAtMost(99)
        }

        if (cq.length >= 4) {
            for (w in ws + ct) {
                for (len in (cq.length - 1)..(cq.length + 1)) {
                    if (len > w.length || len < 3) continue
                    if (osaDistance(cq, w.substring(0, len)) <= 1) return 400
                }
            }
        }

        if (cq.length >= 3) {
            val span = subsequenceSpan(cq, ct)
            if (span in 1..(cq.length * 2 + 1)) return 300 - span
        }
        return 0
    }

    /** Length of the shortest window of [t] containing [q]'s letters in order, or -1. */
    private fun subsequenceSpan(q: String, t: String): Int {
        var best = -1
        var start = t.indexOf(q[0])
        while (start >= 0) {
            var qi = 1
            var ti = start + 1
            while (qi < q.length && ti < t.length) {
                if (t[ti] == q[qi]) qi++
                ti++
            }
            if (qi == q.length) {
                val span = ti - start
                if (best < 0 || span < best) best = span
            }
            start = t.indexOf(q[0], start + 1)
        }
        return best
    }

    /** Optimal string alignment distance (Levenshtein + adjacent transpositions). */
    fun osaDistance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            var v = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, d[i - 2][j - 2] + 1)
            d[i][j] = v
        }
        return d[a.length][b.length]
    }
}
