package dev.orbit.launcher.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.LauncherSettings
import dev.orbit.launcher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModel(app: Application) : AndroidViewModel(app) {

    private val launcher = app.launcherApp
    private val repo = launcher.apps
    private val prefs = launcher.prefs

    val contacts = ContactsSearch(app)
    val files = FileSearch(app)
    private val settingsSearch = SettingsSearch(app)
    private val web = WebSuggestions()
    private val history = launcher.searchHistory

    /** An app was opened while a search was typed: remember it for next time. */
    fun recordPick(app: AppEntry) {
        val q = _query.value.trim()
        if (q.isEmpty() || !prefs.settings.value.learnFromPicks) return
        viewModelScope.launch(Dispatchers.IO) { history.record(q, app.key) }
    }

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    fun setQuery(q: String) {
        _query.value = q
    }

    /** All app shortcuts, re-indexed when apps publish new ones or Orbit becomes the default home. */
    @Volatile private var shortcutIndex: Triple<Int, Boolean, List<Pair<AppEntry, android.content.pm.ShortcutInfo>>>? = null

    private fun shortcuts(): List<Pair<AppEntry, android.content.pm.ShortcutInfo>> {
        val version = repo.shortcutsVersion.value
        val allowed = repo.hasShortcutPermission()
        shortcutIndex?.let { (v, a, list) -> if (v == version && a == allowed) return list }
        val list = repo.allShortcuts()
        shortcutIndex = Triple(version, allowed, list)
        return list
    }

    init {
        // Warm up the shortcut index so the first search is instant.
        viewModelScope.launch(Dispatchers.IO) { runCatching { shortcuts() } }
        viewModelScope.launch(Dispatchers.IO) { runCatching { settingsSearch.warmUp() } }
    }

    val results: StateFlow<SearchResults> =
        combine(_query, repo.apps, prefs.settings, prefs.launchCounts, repo.shortcutsVersion) { q, apps, s, counts, _ ->
            Input(q.trim(), apps, s, counts)
        }
            .distinctUntilChanged()
            .mapLatest { input ->
                if (input.query.isEmpty()) SearchResults()
                else withContext(Dispatchers.IO) { compute(input) }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, SearchResults())

    /** Your search engine's suggestions for the current query; fetched 200 ms after typing stops. */
    val webSuggestions: StateFlow<List<String>> =
        combine(_query, prefs.settings.map { Triple(it.webSuggestions && it.webSection, it.searchEngine, Unit) }) { q, s -> Triple(q.trim(), s.first, s.second) }
            .distinctUntilChanged()
            .mapLatest { (q, on, engine) ->
                if (!on || q.isEmpty()) emptyList()
                else {
                    delay(200)
                    web.fetch(q, engine)
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private data class Input(
        val query: String,
        val apps: List<AppEntry>,
        val settings: LauncherSettings,
        val counts: Map<String, Int>,
    )

    private fun compute(input: Input): SearchResults {
        val q = input.query
        val s = input.settings

        // Apps: ones you opened after typing this before come first, then best match,
        // then how often you open them.
        val learned = if (s.learnFromPicks) history.weights(q) else emptyMap()
        // Without fuzzy search only real matches count: whole name, word starts, initials, contained.
        val minScore = if (s.fuzzySearch) 1 else 600
        val searchable = if (s.hiddenAppsInSearch) input.apps else input.apps.filter { it.key !in s.hiddenApps }
        val scored = SearchHistory.rank(
            matches = searchable.mapNotNull { app ->
                val score = Matcher.score(q, app.label)
                if (score >= minScore) app to score else null
            },
            key = { it.first.key },
            score = { it.second },
            launches = { input.counts[it.first.key] ?: 0 },
            learned = learned,
        ).map { (app, score) ->
            // A learned pick counts as a perfect match: it wins Enter and shows its shortcuts.
            app to if ((learned[app.key] ?: 0.0) >= SearchHistory.MIN_WEIGHT) 1000 else score
        }
        val apps = scored.take(s.drawerColumns * s.searchAppRows).map { it.first }

        val calc = (if (s.unitConverter) UnitConverter.convert(q)?.let { CalcHit("${it.from} =", it.to) } else null)
            ?: (if (s.calculator) Calculator.evaluate(q)?.let { CalcHit("${it.expression} =", it.value) } else null)

        val shortcuts = if (s.searchShortcuts) {
            val all = shortcuts()
            val topApp = scored.firstOrNull()?.takeIf { it.second >= 880 }?.first
            // Like Pixel: typing an app's name also shows that app's shortcuts...
            val fromTopApp = all.filter { (app, _) -> topApp != null && app.packageName == topApp.packageName && app.user == topApp.user }
                .take(3)
                .map { (app, si) -> ShortcutHit(app, si, si.shortLabel?.toString() ?: "") }
            // ...and any shortcut whose own label matches ("new message", "navigate home").
            val byLabel = all.mapNotNull { (app, si) ->
                val label = si.shortLabel?.toString() ?: return@mapNotNull null
                val score = maxOf(Matcher.score(q, label), si.longLabel?.toString()?.let { Matcher.score(q, it) } ?: 0)
                if (score >= 600) ShortcutHit(app, si, label) to score else null
            }
                .sortedByDescending { it.second }
                .map { it.first }
            (fromTopApp + byLabel).distinctBy { "${it.info.`package`}/${it.info.id}/${it.app.user.hashCode()}" }
                .filter { it.label.isNotBlank() }
                .take(5)
        } else emptyList()

        return SearchResults(
            query = q,
            apps = apps,
            calc = calc,
            shortcuts = shortcuts,
            contacts = if (s.searchContacts) this.contacts.search(q) else emptyList(),
            settings = if (s.searchSettings) settingsSearch.search(q) else emptyList(),
            files = if (s.searchFiles) this.files.search(q) else emptyList(),
            topAppScore = scored.firstOrNull()?.second ?: 0,
        )
    }
}
