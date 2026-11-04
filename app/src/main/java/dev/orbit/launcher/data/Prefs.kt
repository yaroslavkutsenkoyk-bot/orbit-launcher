package dev.orbit.launcher.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class EnterAction { TOP_RESULT, WEB_SEARCH }
enum class WebTarget { GOOGLE_APP, BROWSER }

/** Everything the user can change in Orbit settings. */
data class LauncherSettings(
    // Search sources
    val searchShortcuts: Boolean = true,
    val searchContacts: Boolean = true,
    val searchSettings: Boolean = true,
    val searchFiles: Boolean = true,
    val calculator: Boolean = true,
    val webSuggestions: Boolean = true,
    // Behaviour
    val autoKeyboard: Boolean = false,
    val enterAction: EnterAction = EnterAction.TOP_RESULT,
    val webTarget: WebTarget = WebTarget.GOOGLE_APP,
    val swipeDownNotifications: Boolean = true,
    // Look
    val themedIcons: Boolean = false,
    val columns: Int = 5,
    val showDate: Boolean = true,
    // Bottom rows
    /** Bottom row: the apps you use most, changing over time. */
    val frequentRow: Boolean = true,
    /** Your pinned apps and folders, shown above the frequent row. */
    val fixedRow: Boolean = true,
)

class Prefs(context: Context) {
    private val sp: SharedPreferences =
        context.getSharedPreferences("orbit_settings", Context.MODE_PRIVATE)
    private val usage: SharedPreferences =
        context.getSharedPreferences("orbit_usage", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<LauncherSettings> = _settings.asStateFlow()

    private val _dock = MutableStateFlow(readDock())
    /** Keys of apps pinned to the dock, or null if the user never customised it. */
    val dock: StateFlow<List<String>?> = _dock.asStateFlow()

    private val _home = MutableStateFlow(readHome())
    /** Home-screen grid: cell index (row * HOME_STRIDE + column) → app key. */
    val home: StateFlow<Map<Int, String>> = _home.asStateFlow()

    private val _folders = MutableStateFlow(readFolders())
    /** Folder id → name and apps. Folders sit in home cells or dock slots by id. */
    val folders: StateFlow<Map<String, Folder>> = _folders.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            KEY_DOCK -> _dock.value = readDock()
            KEY_HOME -> _home.value = readHome()
            KEY_FOLDERS -> _folders.value = readFolders()
            else -> _settings.value = read()
        }
    }

    init {
        sp.registerOnSharedPreferenceChangeListener(listener)
    }

    private fun read() = LauncherSettings(
        searchShortcuts = sp.getBoolean("search_shortcuts", true),
        searchContacts = sp.getBoolean("search_contacts", true),
        searchSettings = sp.getBoolean("search_settings", true),
        searchFiles = sp.getBoolean("search_files", true),
        calculator = sp.getBoolean("calculator", true),
        webSuggestions = sp.getBoolean("web_suggestions", true),
        autoKeyboard = sp.getBoolean("auto_keyboard", false),
        enterAction = enumOr(sp.getString("enter_action", null), EnterAction.TOP_RESULT),
        webTarget = enumOr(sp.getString("web_target", null), WebTarget.GOOGLE_APP),
        swipeDownNotifications = sp.getBoolean("swipe_down_notifications", true),
        themedIcons = sp.getBoolean("themed_icons", false),
        columns = sp.getInt("columns", 5),
        showDate = sp.getBoolean("show_date", true),
        frequentRow = sp.getBoolean("frequent_row", true),
        fixedRow = sp.getBoolean("fixed_row", true),
    )

    fun update(block: (LauncherSettings) -> LauncherSettings) {
        val s = block(_settings.value)
        sp.edit()
            .putBoolean("search_shortcuts", s.searchShortcuts)
            .putBoolean("search_contacts", s.searchContacts)
            .putBoolean("search_settings", s.searchSettings)
            .putBoolean("search_files", s.searchFiles)
            .putBoolean("calculator", s.calculator)
            .putBoolean("web_suggestions", s.webSuggestions)
            .putBoolean("auto_keyboard", s.autoKeyboard)
            .putString("enter_action", s.enterAction.name)
            .putString("web_target", s.webTarget.name)
            .putBoolean("swipe_down_notifications", s.swipeDownNotifications)
            .putBoolean("themed_icons", s.themedIcons)
            .putInt("columns", s.columns)
            .putBoolean("show_date", s.showDate)
            .putBoolean("frequent_row", s.frequentRow)
            .putBoolean("fixed_row", s.fixedRow)
            .apply()
        _settings.value = s
    }

    // ---- Dock ----

    private fun readDock(): List<String>? =
        sp.getString(KEY_DOCK, null)?.split('\n')?.filter { it.isNotBlank() }

    fun setDock(keys: List<String>) {
        sp.edit().putString(KEY_DOCK, keys.joinToString("\n")).apply()
        _dock.value = keys
    }

    // ---- Home grid ----

    private fun readHome(): Map<Int, String> =
        sp.getString(KEY_HOME, null).orEmpty().split('\n').mapNotNull { line ->
            val i = line.indexOf('=')
            if (i <= 0) null else line.substring(0, i).toIntOrNull()?.let { it to line.substring(i + 1) }
        }.toMap()

    fun setHome(cells: Map<Int, String>) {
        sp.edit().putString(KEY_HOME, cells.entries.joinToString("\n") { "${it.key}=${it.value}" }).apply()
        _home.value = cells.toMap()
    }

    // ---- Folders ----

    private fun readFolders(): Map<String, Folder> = runCatching {
        val json = JSONObject(sp.getString(KEY_FOLDERS, null) ?: return emptyMap())
        json.keys().asSequence().associateWith { id ->
            val o = json.getJSONObject(id)
            val apps = o.getJSONArray("apps")
            Folder(o.optString("name"), (0 until apps.length()).map { apps.getString(it) })
        }
    }.getOrDefault(emptyMap())

    fun setFolders(folders: Map<String, Folder>) {
        val json = JSONObject()
        folders.forEach { (id, f) ->
            json.put(id, JSONObject().put("name", f.name).put("apps", JSONArray(f.apps)))
        }
        sp.edit().putString(KEY_FOLDERS, json.toString()).apply()
        _folders.value = folders.toMap()
    }

    /** Saves home grid, dock and folders together. */
    fun setLayout(layout: HomeLayout) {
        setFolders(layout.folders)
        setHome(layout.home)
        setDock(layout.dock)
    }

    // ---- Launch counts (used to rank apps and fill "Suggested") ----

    private val _launchCounts = MutableStateFlow(readCounts())
    val launchCounts: StateFlow<Map<String, Int>> = _launchCounts.asStateFlow()

    private fun readCounts(): Map<String, Int> =
        usage.all.mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }.toMap()

    fun recordLaunch(key: String) {
        val n = (usage.getInt(key, 0) + 1)
        usage.edit().putInt(key, n).apply()
        _launchCounts.value = _launchCounts.value + (key to n)
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        name?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default

    companion object {
        private const val KEY_DOCK = "dock"
        private const val KEY_HOME = "home_grid"
        private const val KEY_FOLDERS = "folders"
        const val MAX_DOCK = 5
        const val HOME_ROWS = 5
        /** Cells are stored as row * 8 + column, so switching 4/5 columns doesn't scramble them. */
        const val HOME_STRIDE = 8
    }
}
