package dev.orbit.launcher.data

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.util.Log
import android.util.LruCache
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator

/** One launchable activity. Work-profile copies of an app are separate entries. */
data class AppEntry(
    val key: String,
    val label: String,
    val packageName: String,
    val component: ComponentName,
    val user: UserHandle,
    val isWork: Boolean,
    val isSystem: Boolean,
    /** When it was installed (for "recently installed" sorting). */
    val installTime: Long = 0L,
)

/** How icons should look; part of the icon cache key. */
data class IconStyle(
    val themed: Boolean = false,
    val shape: IconShape = IconShape.SYSTEM,
    val pack: String? = null,
    val reshapeLegacy: Boolean = true,
)

/** A rendered icon. Monochrome icons are tinted by the UI ("themed icons"). */
class IconImage(val bitmap: ImageBitmap, val isMonochrome: Boolean)

class AppRepository(private val context: Context, private val prefs: Prefs) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())

    /** Every launchable app, with your own names applied and sorted A–Z by them. */
    val apps: StateFlow<List<AppEntry>> = combine(
        _apps,
        prefs.settings.map { it.customLabels }.distinctUntilChanged(),
    ) { list, labels ->
        if (labels.isEmpty()) list
        else {
            val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
            list.map { e -> labels[e.key]?.takeIf { it.isNotBlank() }?.let { e.copy(label = it) } ?: e }
                .sortedWith(compareBy<AppEntry, String>(collator) { it.label }.thenBy { it.isWork })
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val iconPacks = IconPacks(context)

    /** Bumped whenever any app's shortcuts change, so search re-indexes them. */
    private val _shortcutsVersion = MutableStateFlow(0)
    val shortcutsVersion: StateFlow<Int> = _shortcutsVersion.asStateFlow()

    /** Called after an app is opened from Orbit (feeds the frequent-apps row). */
    var onLaunch: ((String) -> Unit)? = null

    @Volatile private var infos: Map<String, LauncherActivityInfo> = emptyMap()
    private var reloadJob: Job? = null
    private val iconCache = LruCache<String, IconImage>(500)
    private val shortcutIconCache = LruCache<String, ImageBitmap>(200)

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = changed()
        override fun onPackageAdded(packageName: String, user: UserHandle) = changed()
        override fun onPackageChanged(packageName: String, user: UserHandle) = changed()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = changed()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = changed()
        override fun onPackagesSuspended(packageNames: Array<out String>, user: UserHandle) = changed()
        override fun onPackagesUnsuspended(packageNames: Array<out String>, user: UserHandle) = changed()
        override fun onShortcutsChanged(packageName: String, shortcuts: MutableList<ShortcutInfo>, user: UserHandle) {
            shortcutIconCache.evictAll()
            _shortcutsVersion.value++
        }
    }

    private val profileReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) = reload()
    }

    init {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
        }
        ContextCompat.registerReceiver(context, profileReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        reload()
    }

    private fun changed() {
        iconCache.evictAll()
        reload()
    }

    /** Reloads the app list; bursts of package events are coalesced. */
    fun reload() {
        reloadJob?.cancel()
        reloadJob = scope.launch {
            delay(150)
            runCatching { load() }.onFailure { Log.e(TAG, "Failed to load apps", it) }
        }
    }

    private fun load() {
        val me = Process.myUserHandle()
        val list = ArrayList<AppEntry>()
        val map = HashMap<String, LauncherActivityInfo>()
        for (user in launcherApps.profiles) {
            if (user != me && userManager.isQuietModeEnabled(user)) continue // paused work profile
            val activities = try {
                launcherApps.getActivityList(null, user)
            } catch (e: SecurityException) {
                continue
            }
            for (info in activities) {
                val cn = info.componentName
                val key = keyOf(cn, user)
                list += AppEntry(
                    key = key,
                    label = info.label?.toString()?.trim().orEmpty().ifEmpty { cn.packageName },
                    packageName = cn.packageName,
                    component = cn,
                    user = user,
                    isWork = user != me,
                    isSystem = (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                    installTime = info.firstInstallTime,
                )
                map[key] = info
            }
        }
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        list.sortWith(compareBy<AppEntry, String>(collator) { it.label }.thenBy { it.isWork })
        infos = map
        _apps.value = list
    }

    fun keyOf(cn: ComponentName, user: UserHandle): String =
        "${cn.flattenToString()}#${userManager.getSerialNumberForUser(user)}"

    // ---------------------------------------------------------------- icons

    private fun cacheKey(entry: AppEntry, sizePx: Int, style: IconStyle) = "${entry.key}|$sizePx|$style"

    fun cachedIcon(entry: AppEntry, sizePx: Int, style: IconStyle): IconImage? =
        iconCache.get(cacheKey(entry, sizePx, style))

    /** Call off the main thread. */
    fun loadIcon(entry: AppEntry, sizePx: Int, style: IconStyle): IconImage? {
        val key = cacheKey(entry, sizePx, style)
        iconCache.get(key)?.let { return it }
        val info = infos[entry.key] ?: return null
        val density = context.resources.displayMetrics.densityDpi
        val image = try {
            val fromPack = style.pack?.let { iconPacks.iconFor(it, entry.component, density) }
            val raw = fromPack ?: info.getIcon(density)
            val mono = if (style.themed && fromPack == null && Build.VERSION.SDK_INT >= 33) (raw as? AdaptiveIconDrawable)?.monochrome else null
            when {
                mono != null -> IconImage(mono.toBitmap(sizePx, sizePx).asImageBitmap(), true)
                fromPack == null && style.shape == IconShape.SYSTEM ->
                    IconImage(info.getBadgedIcon(density).toBitmap(sizePx, sizePx).asImageBitmap(), false)
                else -> {
                    // Pack icons are already designed; only adaptive ones get our shape.
                    val shaped = IconRenderer.render(raw, style.shape, sizePx, reshapeLegacy = style.reshapeLegacy && fromPack == null)
                    val badged = context.packageManager.getUserBadgedIcon(android.graphics.drawable.BitmapDrawable(context.resources, shaped), entry.user)
                    IconImage(badged.toBitmap(sizePx, sizePx).asImageBitmap(), false)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Icon failed for ${entry.key}", e)
            return null
        }
        iconCache.put(key, image)
        return image
    }

    /** Drop rendered icons (after changing shape, icon pack…). */
    fun clearIconCache() {
        iconCache.evictAll()
        iconPacks.invalidate()
    }

    // ------------------------------------------------------------ launching

    fun launch(entry: AppEntry, bounds: Rect?, options: Bundle?) {
        try {
            launcherApps.startMainActivity(entry.component, entry.user, bounds, options)
            prefs.recordLaunch(entry.key)
            onLaunch?.invoke(entry.key)
        } catch (e: Exception) {
            Toast.makeText(context, "Couldn't open ${entry.label}", Toast.LENGTH_SHORT).show()
        }
    }

    fun openAppInfo(entry: AppEntry) {
        runCatching { launcherApps.startAppDetailsActivity(entry.component, entry.user, null, null) }
    }

    fun uninstall(entry: AppEntry) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${entry.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    // ------------------------------------------------------------ shortcuts

    /** True only while Orbit is the default home app — Android's rule, not ours. */
    fun hasShortcutPermission(): Boolean =
        runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)

    fun shortcutsFor(entry: AppEntry): List<ShortcutInfo> {
        if (!hasShortcutPermission()) return emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(entry.packageName)
            .setActivity(entry.component)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
            )
        return try {
            launcherApps.getShortcuts(query, entry.user).orEmpty()
                .filter { it.isEnabled }
                .sortedWith(compareBy<ShortcutInfo> { if (it.isDeclaredInManifest) 0 else 1 }.thenBy { it.rank })
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Every app shortcut on the device, paired with its app. Call off the main thread. */
    fun allShortcuts(): List<Pair<AppEntry, ShortcutInfo>> {
        if (!hasShortcutPermission()) return emptyList()
        val byComponent = apps.value.associateBy { keyOf(it.component, it.user) }
        val out = ArrayList<Pair<AppEntry, ShortcutInfo>>()
        for (app in apps.value.distinctBy { it.packageName to it.user }) {
            val query = LauncherApps.ShortcutQuery()
                .setPackage(app.packageName)
                .setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST
                )
            val shortcuts = try {
                launcherApps.getShortcuts(query, app.user).orEmpty()
            } catch (e: Exception) {
                continue
            }
            for (si in shortcuts) {
                if (!si.isEnabled) continue
                val owner = si.activity?.let { byComponent[keyOf(it, app.user)] } ?: app
                out += owner to si
            }
        }
        return out
    }

    fun shortcutIcon(si: ShortcutInfo, sizePx: Int): ImageBitmap? {
        val cacheKey = "${si.`package`}/${si.id}#${si.userHandle.hashCode()}|$sizePx"
        shortcutIconCache.get(cacheKey)?.let { return it }
        val drawable = try {
            launcherApps.getShortcutIconDrawable(si, context.resources.displayMetrics.densityDpi)
        } catch (e: Exception) {
            null
        } ?: return null
        return drawable.toBitmap(sizePx, sizePx).asImageBitmap().also { shortcutIconCache.put(cacheKey, it) }
    }

    fun startShortcut(si: ShortcutInfo, bounds: Rect?, options: Bundle?) {
        try {
            launcherApps.startShortcut(si, bounds, options)
        } catch (e: Exception) {
            Toast.makeText(context, "Couldn't open shortcut", Toast.LENGTH_SHORT).show()
        }
    }

    // ----------------------------------------------------------------- dock

    /** Phone, messages, browser and camera — whatever the defaults are on this device. */
    fun defaultDock(): List<String> {
        val pm = context.packageManager
        val me = Process.myUserHandle()
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        val apps = apps.value.filter { it.user == me }
        return intents.mapNotNull { intent ->
            val pkg = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            apps.firstOrNull { it.packageName == pkg }?.key
        }.distinct()
    }

    /** The app's own name (ignoring your rename). */
    fun originalLabel(app: AppEntry): String? = _apps.value.firstOrNull { it.key == app.key }?.label

    fun find(key: String): AppEntry? = apps.value.firstOrNull { it.key == key }

    companion object {
        private const val TAG = "OrbitApps"
    }
}
