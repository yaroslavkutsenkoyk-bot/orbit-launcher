package dev.orbit.launcher.search

import android.util.LruCache
import dev.orbit.launcher.data.SearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * Autocomplete suggestions from your search engine (the same ones its website shows).
 * All of these return the standard OpenSearch format: ["query", ["suggestion", …]].
 */
class WebSuggestions {
    private val cache = LruCache<String, List<String>>(64)

    suspend fun fetch(query: String, engine: SearchEngine, limit: Int = 8): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val url = endpoint(engine, q) ?: return emptyList()
        cache.get(url)?.let { return it }
        val result = withContext(Dispatchers.IO) {
            runCatching { request(url, q) }.getOrDefault(emptyList())
        }.take(limit)
        if (result.isNotEmpty()) cache.put(url, result)
        return result
    }

    private fun endpoint(engine: SearchEngine, q: String): String? {
        val lang = Locale.getDefault().language.ifEmpty { "en" }
        val e = URLEncoder.encode(q, "UTF-8")
        return when (engine) {
            SearchEngine.GOOGLE -> "https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8&hl=$lang&q=$e"
            SearchEngine.DUCKDUCKGO, SearchEngine.STARTPAGE, SearchEngine.CUSTOM -> "https://duckduckgo.com/ac/?type=list&q=$e"
            SearchEngine.BING -> "https://api.bing.com/osjson.aspx?query=$e"
            SearchEngine.BRAVE -> "https://search.brave.com/api/suggest?q=$e"
            SearchEngine.ECOSIA -> "https://ac.ecosia.org/autocomplete?type=list&q=$e"
            SearchEngine.YANDEX -> "https://suggest.yandex.com/suggest-ff.cgi?part=$e"
        }
    }

    private fun request(url: String, q: String): List<String> {
        val conn = URL(url).openConnection() as HttpURLConnection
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
