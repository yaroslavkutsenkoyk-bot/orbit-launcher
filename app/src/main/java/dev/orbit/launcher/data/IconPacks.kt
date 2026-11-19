package dev.orbit.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Log
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * Icon packs from the Play Store or F-Droid (the common "ADW / Nova" format: a list in
 * appfilter.xml saying which drawable to use for which app). Apps a pack doesn't cover keep
 * their own icon.
 */
class IconPacks(private val context: Context) {

    data class Pack(val packageName: String, val label: String)

    private val actions = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.teslacoilsw.launcher.THEME",
        "com.gau.go.launcherex.theme",
        "app.lawnchair.icons.THEMED_ICON",
    )

    fun installed(): List<Pack> {
        val pm = context.packageManager
        return actions.flatMap { a -> pm.queryIntentActivities(Intent(a), 0) }
            .map { it.activityInfo.packageName }
            .distinct()
            .mapNotNull { pkg ->
                runCatching { Pack(pkg, pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()) }.getOrNull()
            }
            .sortedBy { it.label.lowercase() }
    }

    private class Loaded(val pkg: String, val res: Resources, val map: Map<String, String>)

    @Volatile private var loaded: Loaded? = null

    /** The pack's icon for [component], or null if the pack has none. Call off the main thread. */
    fun iconFor(packPackage: String, component: ComponentName, densityDpi: Int): Drawable? {
        val l = load(packPackage) ?: return null
        val name = l.map[component.flattenToString()] ?: l.map[component.packageName] ?: return null
        val id = l.res.getIdentifier(name, "drawable", l.pkg).takeIf { it != 0 } ?: return null
        return runCatching { l.res.getDrawableForDensity(id, densityDpi, null) }.getOrNull()
    }

    private fun load(pkg: String): Loaded? {
        loaded?.let { if (it.pkg == pkg) return it }
        synchronized(this) {
            loaded?.let { if (it.pkg == pkg) return it }
            val res = runCatching { context.packageManager.getResourcesForApplication(pkg) }.getOrNull() ?: return null
            val map = HashMap<String, String>()
            runCatching {
                val parser: XmlPullParser = res.getIdentifier("appfilter", "xml", pkg).takeIf { it != 0 }
                    ?.let { res.getXml(it) }
                    ?: XmlPullParserFactory.newInstance().newPullParser().apply {
                        setInput(res.assets.open("appfilter.xml"), "UTF-8")
                    }
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "item") {
                        val comp = parser.getAttributeValue(null, "component")
                        val drawable = parser.getAttributeValue(null, "drawable")
                        if (comp != null && drawable != null) {
                            // "ComponentInfo{com.app/com.app.Main}" → "com.app/com.app.Main"
                            val inner = comp.substringAfter('{', "").substringBefore('}', "")
                            ComponentName.unflattenFromString(inner)?.let { cn ->
                                map.putIfAbsent(cn.flattenToString(), drawable)
                                map.putIfAbsent(cn.packageName, drawable)
                            }
                        }
                    }
                    event = parser.next()
                }
            }.onFailure { Log.w("OrbitIconPacks", "Couldn't read $pkg", it) }
            return Loaded(pkg, res, map).also { loaded = it }
        }
    }

    fun invalidate() {
        loaded = null
    }
}
