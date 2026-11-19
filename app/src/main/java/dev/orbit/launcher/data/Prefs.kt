package dev.orbit.launcher.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
            KEY_SETTINGS -> read().let { if (it != _settings.value) _settings.value = it }
        }
    }

    init {
        sp.registerOnSharedPreferenceChangeListener(listener)
    }

    private fun read(): LauncherSettings {
        sp.getString(KEY_SETTINGS, null)?.let { text ->
            runCatching { return json.decodeFromString(LauncherSettings.serializer(), text).sanitized() }
        }
        // First run of 2.0: carry over the 1.x settings.
        val migrated = LauncherSettings(
            searchShortcuts = sp.getBoolean("search_shortcuts", true),
            searchContacts = sp.getBoolean("search_contacts", true),
            searchSettings = sp.getBoolean("search_settings", true),
            searchFiles = sp.getBoolean("search_files", true),
            calculator = sp.getBoolean("calculator", true),
            webSuggestions = sp.getBoolean("web_suggestions", true),
            autoKeyboard = sp.getBoolean("auto_keyboard", false),
            enterAction = enumOr(sp.getString("enter_action", null), EnterAction.TOP_RESULT),
            webTarget = enumOr(sp.getString("web_target", null), WebTarget.GOOGLE_APP),
            swipeDown = if (sp.getBoolean("swipe_down_notifications", true)) GestureAction.NOTIFICATIONS else GestureAction.NOTHING,
            themedIcons = sp.getBoolean("themed_icons", false),
            homeColumns = sp.getInt("columns", 5),
            drawerColumns = sp.getInt("columns", 5),
            showDate = sp.getBoolean("show_date", true),
            frequentRow = sp.getBoolean("frequent_row", true),
            fixedRow = sp.getBoolean("fixed_row", true),
        )
        sp.edit().putString(KEY_SETTINGS, json.encodeToString(LauncherSettings.serializer(), migrated)).apply()
        return migrated
    }

    fun update(block: (LauncherSettings) -> LauncherSettings) {
        val s = block(_settings.value).sanitized()
        if (s == _settings.value) return
        _settings.value = s
        sp.edit().putString(KEY_SETTINGS, json.encodeToString(LauncherSettings.serializer(), s)).apply()
    }

    /** Back to the defaults (home screen, folders and fixed row are kept). */
    fun resetSettings() = update { LauncherSettings() }

    // ---- Dock ----

    private fun readDock(): List<String>? =
        // Empty lines are empty slots, so positions survive a restart.
        sp.getString(KEY_DOCK, null)?.split('\n')?.map { it.trim() }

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

    // ---- Backup ----

    /** Everything Orbit knows about your setup, as one JSON file. */
    fun exportBackup(): String = json.encodeToString(
        Backup.serializer(),
        Backup(
            format = Backup.FORMAT,
            settings = _settings.value,
            home = _home.value.mapKeys { it.key.toString() },
            dock = _dock.value,
            folders = _folders.value,
            launchCounts = _launchCounts.value,
        ),
    )

    /** Replaces settings, home screen, fixed row and folders with a backup's. Throws on a bad file. */
    fun importBackup(text: String) {
        val b = json.decodeFromString(Backup.serializer(), text)
        require(b.format == Backup.FORMAT) { "Not an Orbit backup" }
        update { b.settings }
        setFolders(b.folders)
        setHome(b.home.mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to v } }.toMap())
        b.dock?.let(::setDock)
        if (b.launchCounts.isNotEmpty()) {
            usage.edit().apply { b.launchCounts.forEach { (k, n) -> putInt(k, n) } }.apply()
            _launchCounts.value = readCounts()
        }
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
        private const val KEY_SETTINGS = "settings_v2"

        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            coerceInputValues = true
            prettyPrint = false
        }
        /** Defaults; the real sizes come from settings. */
        const val MAX_DOCK = 5
        const val HOME_ROWS = 5
        /** Cells are stored as row * 8 + column, so switching 4/5 columns doesn't scramble them. */
        const val HOME_STRIDE = 8
    }
}

/** The backup file. "format" lets future versions recognise old backups. */
@kotlinx.serialization.Serializable
data class Backup(
    /** Empty when missing, so a random JSON file is never taken for a backup. */
    val format: String = "",
    val version: Int = 1,
    val settings: LauncherSettings = LauncherSettings(),
    val home: Map<String, String> = emptyMap(),
    val dock: List<String>? = null,
    val folders: Map<String, Folder> = emptyMap(),
    val launchCounts: Map<String, Int> = emptyMap(),
) {
    companion object {
        const val FORMAT = "orbit-launcher-backup"
    }
}
