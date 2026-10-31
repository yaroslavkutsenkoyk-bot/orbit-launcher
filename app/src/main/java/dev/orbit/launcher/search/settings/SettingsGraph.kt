package dev.orbit.launcher.search.settings

/**
 * Turns the Settings app's preference XML files into a searchable list of every titled item,
 * each with a way to open it and a breadcrumb ("Display › Dark theme").
 *
 * Android doesn't let other apps read Settings' own search index, but it does let us read the
 * Settings app's resources (its preference XML) and see which of its screens are exported.
 * What's missing is the link "screen X shows file Y" — that lives in Settings' code. We get it from
 * a table built from AOSP source ([knownFragments]), and fall back to name matching for screens
 * a custom ROM added.
 *
 * Pure Kotlin so it can be tested on a computer against real Settings data.
 */
object SettingsGraph {

    data class Item(
        val key: String?,
        val title: String,
        val keywords: List<String> = emptyList(),
        /** Screen this row opens (android:fragment), if any. */
        val fragment: String? = null,
        /** An explicit <intent> child, if any. */
        val intent: IntentSpec? = null,
        val searchable: Boolean = true,
    )

    data class Xml(val name: String, val rootTitle: String?, val items: List<Item>)

    /** An exported, enabled Settings activity. */
    data class Screen(val component: String, val label: String?, val fragment: String?)

    data class IntentSpec(val action: String?, val pkg: String?, val cls: String?, val data: String?)

    sealed interface Opener {
        /** Start [component]; [highlight] is the preference key Settings should scroll to and flash. */
        data class Activity(val component: String, val highlight: String?) : Opener
        data class Intent(val spec: IntentSpec) : Opener
    }

    data class Entry(
        val title: String,
        val keywords: List<String>,
        /** Screens leading to this item, outermost first, e.g. ["Network & internet", "Wi-Fi"]. */
        val path: List<String>,
        val opener: Opener,
        /** True for whole screens (exported activities); used for ranking ties. */
        val isScreen: Boolean,
    )

    fun build(
        xmls: List<Xml>,
        screens: List<Screen>,
        knownFragments: Map<String, String>,
        settingsLabel: String?,
    ): List<Entry> {
        val xmls = xmls.filterNot { isContextual(it.name) }
        val screens = screens.filterNot { isContextual(it.component) }
        val xmlByName = xmls.associateBy { it.name }

        // ---- fragment ⇄ xml
        val allFragments = buildSet {
            screens.mapNotNullTo(this) { it.fragment }
            xmls.forEach { x -> x.items.mapNotNullTo(this) { it.fragment } }
            addAll(knownFragments.keys)
        }
        val fragToXml = HashMap<String, String>()
        for (f in allFragments) {
            val known = knownFragments[f]?.takeIf { it in xmlByName }
            val xml = known ?: guessXml(f, xmlByName.keys)
            if (xml != null) fragToXml[f] = xml
        }
        val xmlToFrags = HashMap<String, MutableList<String>>()
        fragToXml.forEach { (f, x) -> xmlToFrags.getOrPut(x) { mutableListOf() } += f }

        val screensByFrag = HashMap<String, MutableList<Screen>>()
        screens.forEach { s -> s.fragment?.let { screensByFrag.getOrPut(it) { mutableListOf() } += s } }

        // ---- links from a row to the screen it opens:  fragment → (parent xml, row)
        val parents = HashMap<String, MutableList<Pair<Xml, Item>>>()
        for (x in xmls) for (item in x.items) {
            val f = item.fragment ?: continue
            parents.getOrPut(f) { mutableListOf() } += x to item
        }

        fun bestScreen(list: List<Screen>): Screen =
            list.minWith(compareBy<Screen>({ it.label.isNullOrBlank() }, { it.component.length }))

        // ---- how to open each xml, memoised, depth-limited (cycles exist in real data)
        val openers = HashMap<String, Opener?>()
        val visiting = HashSet<String>()
        fun openerFor(xmlName: String, depth: Int = 0): Opener? {
            if (xmlName in openers) return openers[xmlName]
            if (depth > 8 || !visiting.add(xmlName)) return null
            var result: Opener? = null
            val frags = xmlToFrags[xmlName].orEmpty()
            // 1. An exported activity shows this screen directly.
            frags.firstNotNullOfOrNull { screensByFrag[it] }?.let { result = Opener.Activity(bestScreen(it).component, null) }
            // 2. Otherwise open the parent screen and highlight the row that leads here.
            if (result == null) {
                for (f in frags) {
                    for ((parent, row) in parents[f].orEmpty()) {
                        val p = openerFor(parent.name, depth + 1) ?: continue
                        result = if (p is Opener.Activity && p.highlight == null && row.key != null) {
                            Opener.Activity(p.component, row.key)
                        } else p
                        break
                    }
                    if (result != null) break
                }
            }
            visiting.remove(xmlName)
            openers[xmlName] = result
            return result
        }

        // ---- breadcrumb titles
        val screenTitle = HashMap<String, String?>()
        fun titleOf(xmlName: String): String? = screenTitle.getOrPut(xmlName) {
            val frags = xmlToFrags[xmlName].orEmpty()
            frags.firstNotNullOfOrNull { f -> screensByFrag[f]?.firstNotNullOfOrNull { it.label?.takeIf(String::isNotBlank) } }
                ?: xmlByName[xmlName]?.rootTitle?.takeIf(String::isNotBlank)
                ?: frags.firstNotNullOfOrNull { f -> parents[f]?.firstOrNull()?.second?.title }
        }
        val paths = HashMap<String, List<String>>()
        fun pathOf(xmlName: String, depth: Int = 0): List<String> {
            paths[xmlName]?.let { return it }
            val parent = if (depth > 8) null else xmlToFrags[xmlName].orEmpty()
                .firstNotNullOfOrNull { f -> parents[f]?.firstOrNull { it.first.name != xmlName }?.first }
            val own = titleOf(xmlName)?.takeIf { it != settingsLabel }
            val result = when {
                parent == null || parent.name == TOP_LEVEL -> listOfNotNull(own)
                else -> pathOf(parent.name, depth + 1) + listOfNotNull(own)
            }
            paths[xmlName] = result
            return result
        }

        // ---- entries
        val out = ArrayList<Entry>()
        for (x in xmls) {
            val opener = openerFor(x.name)
            val path = if (opener != null) pathOf(x.name) else emptyList()
            for (item in x.items) {
                if (!item.searchable) continue
                val title = cleanTitle(item.title) ?: continue
                val o: Opener = when {
                    opener is Opener.Activity && opener.highlight == null ->
                        Opener.Activity(opener.component, item.key)
                    opener != null -> opener
                    item.intent != null -> Opener.Intent(item.intent)
                    else -> continue
                }
                val itemPath = (if (x.name == TOP_LEVEL) emptyList() else path)
                    .let { p -> if (p.lastOrNull().equals(title, ignoreCase = true)) p.dropLast(1) else p }
                out += Entry(title, item.keywords, itemPath, o, isScreen = item.fragment != null)
            }
        }
        // Whole screens that only exist as activities (and give clean "open the screen" results).
        for (s in screens) {
            val label = s.label?.let(::cleanTitle) ?: continue
            if (label == settingsLabel) continue
            val path = s.fragment?.let { fragToXml[it] }?.let { pathOf(it).dropLast(1) } ?: emptyList()
            out += Entry(label, emptyList(), path, Opener.Activity(s.component, null), isScreen = true)
        }
        // Same title on the same screen once only; prefer a direct screen opener.
        return out
            .sortedByDescending { it.isScreen && (it.opener as? Opener.Activity)?.highlight == null }
            .distinctBy { it.title.lowercase() + "|" + it.path.lastOrNull().orEmpty().lowercase() }
    }

    private const val TOP_LEVEL = "top_level_settings"

    /**
     * Screens that only make sense for one app, network, device or account (they need extra data to
     * open), or that belong to setup / managed-device flows. Searching them would open broken pages.
     */
    private val contextual = listOf(
        "app_info", "appinfo", "app_notification", "appnotification", "channel", "app_bubble", "appbubble",
        "app_data_usage", "appdatausage", "app_battery", "appbattery", "advanced_power_usage", "app_storage",
        "app_launch", "applaunch", "app_locale", "applocale", "app_permission", "per_app",
        "wifi_network_details", "network_details", "bluetooth_device_details", "device_details",
        "account_type", "account_sync", "accountsync", "user_details", "userdetails",
        "setup", "suw", "for_setup", "financed", "enterprise", "managed_device",
        "conversation_list", "conversation_settings", "app_link", "zen_mode_block", "zen_mode_custom",
        "process_stats", "running_processes", "placeholder",
    )

    fun isContextual(name: String): Boolean {
        val n = name.substringAfterLast('/').replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").lowercase()
        return contextual.any { it in n }
    }

    /** Rows that are decoration, not settings. */
    private val decorTags = listOf("Intro", "Footer", "Illustration", "Layout", "Banner", "Header", "Divider", "Animated", "Lottie", "Spacer", "Placeholder")

    fun isDecoration(tag: String, key: String?): Boolean {
        val simple = tag.substringAfterLast('.')
        if (simple.endsWith("PreferenceCategory") || simple == "PreferenceScreen" && key == null) return true
        if (decorTags.any { it in simple }) return true
        val k = key.orEmpty()
        return k.endsWith("_intro") || k.endsWith("_footer") || k.contains("illustration") || k.endsWith("_header")
    }

    /**
     * Title matches beat keyword matches, so "dark" finds "Dark theme" before a "Schedule" row
     * that merely lists "dark" as a keyword.
     */
    fun score(query: String, entry: Entry, scoreOf: (String, String) -> Int): Int {
        val title = scoreOf(query, entry.title)
        val kw = entry.keywords.maxOfOrNull { scoreOf(query, it) } ?: 0
        val keyword = when {
            kw >= 1000 -> 860
            kw >= 600 -> kw - 200
            else -> 0
        }
        // Long descriptive rows ("Night Light tints your screen…") shouldn't outrank real settings.
        val lengthPenalty = ((entry.title.length - 40) / 4).coerceIn(0, 120)
        return (maxOf(title, keyword) - lengthPenalty).coerceAtLeast(0)
    }

    private val placeholder = Regex("%(\\d+\\$)?[sd]")

    fun cleanTitle(raw: String): String? {
        val t = raw.replace(placeholder, "").replace(Regex("\\s+"), " ").trim().trim(':', '-', '–', '—').trim()
        return t.takeIf { it.length >= 2 }
    }

    /** "DarkModeSettingsFragment" → dark_mode_settings, dark_mode, … whichever xml exists. */
    fun guessXml(fragmentClass: String, xmlNames: Set<String>): String? {
        val simple = fragmentClass.substringAfterLast('.').substringAfterLast('$')
        val snake = simple.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").replace(Regex("([A-Z]+)([A-Z][a-z])"), "$1_$2").lowercase()
        val stems = linkedSetOf(snake)
        for (suffix in listOf("_dashboard_fragment", "_fragment", "_dashboard", "_preference_fragment", "_preferences", "_activity")) {
            stems.toList().forEach { if (it.endsWith(suffix)) stems += it.removeSuffix(suffix) }
        }
        stems.toList().forEach { if (it.endsWith("_settings")) stems += it.removeSuffix("_settings") }
        val candidates = stems.flatMap { listOf(it, it + "_settings", it + "_preferences", it + "_prefs") }
        return candidates.firstOrNull { it in xmlNames }
    }
}
