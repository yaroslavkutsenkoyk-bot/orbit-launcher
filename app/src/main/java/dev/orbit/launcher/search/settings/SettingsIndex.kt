package dev.orbit.launcher.search.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.content.res.XmlResourceParser
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import dev.orbit.launcher.search.settings.SettingsGraph.Entry
import dev.orbit.launcher.search.settings.SettingsGraph.IntentSpec
import dev.orbit.launcher.search.settings.SettingsGraph.Item
import dev.orbit.launcher.search.settings.SettingsGraph.Opener
import dev.orbit.launcher.search.settings.SettingsGraph.Screen
import dev.orbit.launcher.search.settings.SettingsGraph.Xml
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/**
 * Reads the phone's own Settings app — its preference screens (in your language) and exported
 * activities — and builds an index of every titled setting. Rebuilt when the language changes
 * or the Settings app is updated.
 */
class SettingsIndex(private val context: Context) {

    class Indexed(val entry: Entry, val intent: Intent)

    private data class Stamp(val pkg: String, val updated: Long, val locale: Locale)

    @Volatile private var cache: Pair<Stamp, List<Indexed>>? = null

    /** Call off the main thread. First call takes a moment; later calls are instant. */
    fun entries(): List<Indexed> {
        val pkg = settingsPackage() ?: return emptyList()
        val pm = context.packageManager
        val stamp = Stamp(
            pkg,
            runCatching { pm.getPackageInfo(pkg, 0).lastUpdateTime }.getOrDefault(0L),
            context.resources.configuration.locales[0],
        )
        cache?.let { (s, list) -> if (s == stamp) return list }
        synchronized(this) {
            cache?.let { (s, list) -> if (s == stamp) return list }
            val started = System.currentTimeMillis()
            val list = runCatching { build(pkg) }
                .onFailure { Log.w(TAG, "Couldn't index Settings", it) }
                .getOrDefault(emptyList())
            Log.i(TAG, "Indexed ${list.size} settings in ${System.currentTimeMillis() - started} ms")
            cache = stamp to list
            return list
        }
    }

    private fun settingsPackage(): String? =
        context.packageManager.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName

    private fun build(pkg: String): List<Indexed> {
        val pm = context.packageManager
        val res = pm.getResourcesForApplication(pkg)
        val appLabel = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull()

        val xmls = xmlResources(res, pkg).mapNotNull { (id, name) -> runCatching { parseXml(res, id, name) }.getOrNull() }
        val screens = exportedScreens(pkg)
        val known = loadKnownFragments()
        val entries = SettingsGraph.build(xmls, screens, known, appLabel)

        return entries.mapNotNull { e ->
            val intent = when (val o = e.opener) {
                is Opener.Activity -> activityIntent(o)
                is Opener.Intent -> specIntent(o.spec)?.takeIf { pm.resolveActivity(it, 0) != null }
            } ?: return@mapNotNull null
            Indexed(e, intent)
        }
    }

    // ------------------------------------------------------------------ resources

    /** Every xml resource in the Settings app, found by walking resource ids of the "xml" type. */
    private fun xmlResources(res: Resources, pkg: String): List<Pair<Int, String>> {
        val probe = listOf("top_level_settings", "display_settings", "sound_settings", "wifi_settings", "power_usage_summary")
            .firstNotNullOfOrNull { n -> res.getIdentifier(n, "xml", pkg).takeIf { it != 0 } } ?: return emptyList()
        val base = probe and 0xFFFF0000.toInt()
        val out = ArrayList<Pair<Int, String>>()
        var misses = 0
        var entry = 0
        while (misses < 16 && entry < 0xFFFF) {
            val id = base or entry
            val name = try {
                res.getResourceEntryName(id)
            } catch (e: Resources.NotFoundException) {
                null
            }
            if (name == null) misses++ else {
                misses = 0
                out += id to name
            }
            entry++
        }
        return out
    }

    private fun parseXml(res: Resources, id: Int, name: String): Xml? {
        val parser = res.getXml(id)
        val items = ArrayList<Item>()
        var rootTitle: String? = null
        var sawRoot = false
        var looksLikePreferences = false
        // Collect the item being built so an <intent> child can attach to it.
        var pending: Item? = null
        var pendingDepth = -1
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = parser.name
                        if (!sawRoot) {
                            sawRoot = true
                            // Only preference screens; other xml files (backup rules, configs…) are skipped.
                            looksLikePreferences = tag.endsWith("PreferenceScreen") || tag.endsWith("Preference") || tag.contains("Preference")
                            if (!looksLikePreferences) return null
                            rootTitle = attr(res, parser, "title")
                        } else if (tag == "intent") {
                            if (pending != null && pending.intent == null) {
                                pending = pending.copy(
                                    intent = IntentSpec(
                                        action = raw(parser, "action"),
                                        pkg = raw(parser, "targetPackage"),
                                        cls = raw(parser, "targetClass"),
                                        data = raw(parser, "data"),
                                    )
                                )
                            }
                        } else if (tag != "extra") {
                            pending?.let { items += it }
                            pending = null
                            val key = attr(res, parser, "key")
                            val title = attr(res, parser, "title")
                            if (title != null && !SettingsGraph.isDecoration(tag, key)) {
                                pending = Item(
                                    key = key,
                                    title = title,
                                    keywords = attr(res, parser, "keywords")
                                        ?.split(',', ';', '，', '、')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
                                    fragment = raw(parser, "fragment"),
                                    searchable = raw(parser, "searchable") != "false",
                                )
                                pendingDepth = parser.depth
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (pending != null && parser.depth == pendingDepth && parser.name != "intent") {
                            items += pending
                            pending = null
                        }
                    }
                }
                event = parser.next()
            }
        } finally {
            parser.close()
        }
        pending?.let { items += it }
        return Xml(name, rootTitle, items)
    }

    /** A text attribute by local name, with @string references resolved in the current language. */
    private fun attr(res: Resources, p: XmlResourceParser, name: String): String? {
        for (i in 0 until p.attributeCount) {
            if (p.getAttributeName(i) != name) continue
            val refId = p.getAttributeResourceValue(i, 0)
            if (refId != 0) {
                return try {
                    res.getText(refId)?.toString()
                } catch (e: Exception) {
                    null
                }
            }
            return p.getAttributeValue(i)?.takeIf { !it.startsWith("@") && !it.startsWith("?") }
        }
        return null
    }

    private fun raw(p: XmlResourceParser, name: String): String? {
        for (i in 0 until p.attributeCount) if (p.getAttributeName(i) == name) return p.getAttributeValue(i)
        return null
    }

    // ------------------------------------------------------------------ activities

    private fun exportedScreens(pkg: String): List<Screen> {
        val pm = context.packageManager
        val flags = (PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA).toLong()
        val activities: Array<ActivityInfo> = runCatching {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(flags)).activities
        }.getOrNull() ?: return emptyList()
        return activities.mapNotNull { ai ->
            if (!ai.exported || !isEnabled(ai)) return@mapNotNull null
            ai.permission?.let { perm ->
                if (context.checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) return@mapNotNull null
            }
            val label = if (ai.labelRes != 0 || ai.nonLocalizedLabel != null) {
                runCatching { ai.loadLabel(pm).toString() }.getOrNull()
            } else null
            Screen(
                component = ComponentName(ai.packageName, ai.name).flattenToString(),
                label = label,
                fragment = ai.metaData?.getString(FRAGMENT_CLASS_META),
            )
        }
    }

    private fun isEnabled(ai: ActivityInfo): Boolean =
        when (context.packageManager.getComponentEnabledSetting(ComponentName(ai.packageName, ai.name))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> ai.enabled
            else -> false
        }

    private fun loadKnownFragments(): Map<String, String> = runCatching {
        context.assets.open("settings_fragments.tsv").bufferedReader().useLines { lines ->
            lines.filter { '\t' in it && !it.startsWith("#") }
                .associate { it.substringBefore('\t') to it.substringAfter('\t').trim() }
        }
    }.getOrDefault(emptyMap())

    // ------------------------------------------------------------------ intents

    private fun activityIntent(o: Opener.Activity): Intent? {
        val cn = ComponentName.unflattenFromString(o.component) ?: return null
        return Intent(Intent.ACTION_MAIN).setComponent(cn).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            o.highlight?.let { key ->
                // How Settings' own search scrolls to a row and flashes it.
                putExtra(EXTRA_FRAGMENT_ARG_KEY, key)
                putExtra(EXTRA_SHOW_FRAGMENT_ARGUMENTS, Bundle().apply { putString(EXTRA_FRAGMENT_ARG_KEY, key) })
            }
        }
    }

    private fun specIntent(s: IntentSpec): Intent? {
        if (s.action == null && s.cls == null) return null
        return Intent(s.action ?: Intent.ACTION_MAIN).apply {
            if (s.pkg != null && s.cls != null) setClassName(s.pkg, s.cls)
            else if (s.pkg != null) setPackage(s.pkg)
            s.data?.let { data = Uri.parse(it) }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    companion object {
        private const val TAG = "OrbitSettingsIndex"
        private const val FRAGMENT_CLASS_META = "com.android.settings.FRAGMENT_CLASS"
        private const val EXTRA_FRAGMENT_ARG_KEY = ":settings:fragment_args_key"
        private const val EXTRA_SHOW_FRAGMENT_ARGUMENTS = ":settings:show_fragment_args"
    }
}
