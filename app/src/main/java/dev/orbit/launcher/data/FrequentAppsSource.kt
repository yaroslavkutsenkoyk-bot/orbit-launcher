package dev.orbit.launcher.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.Calendar

/**
 * Feeds [FrequentApps]: every app opened from Orbit is logged, and with Usage access granted,
 * apps opened from anywhere (notifications, Recents, other apps) count too.
 */
class FrequentAppsSource(private val context: Context, private val repo: AppRepository) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val logFile = File(context.filesDir, "launches.log")

    private val _row = MutableStateFlow<List<String>>(emptyList())
    /** App keys for the frequent-apps row, left to right. */
    val row: StateFlow<List<String>> = _row.asStateFlow()

    fun recordLaunch(key: String) {
        scope.launch {
            mutex.withLock {
                runCatching { logFile.appendText("$key\t${System.currentTimeMillis()}\n") }
            }
        }
    }

    fun hasUsageAccess(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }

    fun usageAccessIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Recomputes the row. Called when you return to the home screen, not while you look at it. */
    fun refresh(exclude: Set<String>, count: Int) {
        scope.launch {
            val apps = repo.apps.value
            if (apps.isEmpty()) return@launch
            val now = System.currentTimeMillis()
            val opens = mutex.withLock { readLog(now) } .let { own ->
                if (hasUsageAccess()) {
                    // Usage access already covers Orbit's own launches of personal apps;
                    // keep the log only for work-profile apps, which it can't see.
                    val workKeys = apps.filter { it.isWork }.mapTo(HashSet()) { it.key }
                    own.filter { it.key in workKeys } + usageOpens(apps, now)
                } else own
            }
            val cal = Calendar.getInstance()
            val hourOf = { t: Long ->
                cal.timeInMillis = t
                cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0
            }
            val picked = FrequentApps.pick(
                opens = opens,
                now = now,
                hourOf = hourOf,
                installed = apps.mapTo(HashSet()) { it.key },
                exclude = exclude,
                fallback = repo.defaultDock() + apps.filter { it.isSystem && !it.isWork }.map { it.key },
                count = count,
                previous = _row.value,
            )
            _row.value = picked
        }
    }

    /** Reads the log, dropping entries older than four weeks (rewrites the file now and then). */
    private fun readLog(now: Long): List<FrequentApps.Open> {
        if (!logFile.exists()) return emptyList()
        val cutoff = now - 28L * 86_400_000L
        val lines = runCatching { logFile.readLines() }.getOrDefault(emptyList())
        val opens = lines.mapNotNull { line ->
            val tab = line.lastIndexOf('\t')
            if (tab <= 0) return@mapNotNull null
            val at = line.substring(tab + 1).toLongOrNull() ?: return@mapNotNull null
            FrequentApps.Open(line.substring(0, tab), at)
        }
        val fresh = opens.filter { it.at >= cutoff }.takeLast(3000)
        if (fresh.size < opens.size) {
            runCatching { logFile.writeText(fresh.joinToString("") { "${it.key}\t${it.at}\n" }) }
        }
        return fresh
    }

    private fun usageOpens(apps: List<AppEntry>, now: Long): List<FrequentApps.Open> {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
        val byPackage = apps.filter { !it.isWork }.groupBy { it.packageName }.mapValues { it.value.first().key }
        val out = ArrayList<FrequentApps.Open>()
        try {
            val events = usm.queryEvents(now - 28L * 86_400_000L, now)
            val e = UsageEvents.Event()
            var lastPkg: String? = null
            var lastAt = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType != UsageEvents.Event.ACTIVITY_RESUMED) continue
                val pkg = e.packageName ?: continue
                if (pkg == context.packageName) continue
                // Switching between screens of one app is one open.
                if (pkg == lastPkg && e.timeStamp - lastAt < 60_000L) {
                    lastAt = e.timeStamp
                    continue
                }
                lastPkg = pkg
                lastAt = e.timeStamp
                val key = byPackage[pkg] ?: continue
                out += FrequentApps.Open(key, e.timeStamp)
            }
        } catch (e: Exception) {
            Log.w("OrbitFrequent", "Usage stats unavailable", e)
        }
        return out
    }
}
