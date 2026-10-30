package dev.orbit.launcher.search

import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** Google's autocomplete endpoint — the same suggestions you see on google.com. */
class WebSuggestions {
    private val cache = LruCache<String, List<String>>(64)

    suspend fun fetch(query: String, limit: Int = 8): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        cache.get(q)?.let { return it }
        val result = withContext(Dispatchers.IO) {
            runCatching { request(q) }.getOrDefault(emptyList())
        }.take(limit)
        if (result.isNotEmpty()) cache.put(q, result)
        return result
    }

    private fun request(q: String): List<String> {
        val lang = Locale.getDefault().language.ifEmpty { "en" }
        val url = URL(
            "https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8" +
                "&hl=$lang&q=" + URLEncoder.encode(q, "UTF-8")
        )
        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 2500
            conn.readTimeout = 2500
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Orbit Launcher")
            if (conn.responseCode != 200) return emptyList()
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = JSONArray(body).getJSONArray(1)
            return (0 until arr.length()).map { arr.getString(it) }
                .filter { !it.equals(q, ignoreCase = true) }
        } finally {
            conn.disconnect()
        }
    }
}
