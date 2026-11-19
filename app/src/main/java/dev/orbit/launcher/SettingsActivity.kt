package dev.orbit.launcher

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.orbit.launcher.search.ContactsSearch
import dev.orbit.launcher.search.FileSearch
import dev.orbit.launcher.ui.OrbitTheme
import dev.orbit.launcher.ui.settings.Page
import dev.orbit.launcher.ui.settings.SettingsEnv
import dev.orbit.launcher.ui.settings.SettingsPage
import dev.orbit.launcher.ui.settings.settingsPage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { OrbitTheme { SettingsScreen() } }
    }
}

@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    val app = context.launcherApp
    val prefs = app.prefs
    val s by prefs.settings.collectAsStateWithLifecycle()
    val apps by app.apps.apps.collectAsStateWithLifecycle()

    // Pages you've opened, so Back goes up one level.
    var stack by remember { mutableStateOf(listOf(Page.MAIN)) }
    val page = stack.last()
    BackHandler(enabled = stack.size > 1) { stack = stack.dropLast(1) }

    // Re-check permissions and the default-home role whenever we come back to this screen.
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumes++
        onPauseOrDispose { }
    }
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    val contacts = remember { ContactsSearch(context) }
    val files = remember { FileSearch(context) }
    val isDefaultHome = remember(resumes) { roleManager.isRoleHeld(RoleManager.ROLE_HOME) }
    val hasContacts = remember(resumes) { contacts.hasPermission() }
    val hasMedia = remember(resumes) { files.hasMediaPermission() }
    val hasAllFiles = remember(resumes) { files.hasAllFilesAccess() }
    val hasUsageAccess = remember(resumes) { app.frequent.hasUsageAccess() }
    val iconPacks = remember(resumes) { app.apps.iconPacks.installed() }

    // Icons are cached as pictures; a new shape or pack means drawing them again.
    LaunchedEffect(s.iconShape, s.iconPack, s.reshapeLegacyIcons, s.themedIcons) { app.apps.clearIconCache() }

    val homeRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { resumes++ }
    val contactsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        resumes++
        if (granted) prefs.update { it.copy(searchContacts = true) }
    }
    val mediaPerms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        resumes++
        if (result.values.any { it }) prefs.update { it.copy(searchFiles = true) }
    }
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)!!.bufferedWriter().use { it.write(prefs.exportBackup()) }
            }.isSuccess
            Toast.makeText(context, if (ok) "Backup saved" else "Couldn't save the backup", Toast.LENGTH_SHORT).show()
        }
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val result = runCatching {
                prefs.importBackup(context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() })
            }
            Toast.makeText(
                context,
                if (result.isSuccess) "Backup restored" else "That file isn't an Orbit backup",
                Toast.LENGTH_SHORT,
            ).show()
            app.apps.clearIconCache()
        }
    }

    val env = SettingsEnv(
        settings = s,
        update = prefs::update,
        open = { stack = stack + it },
        isDefaultHome = isDefaultHome,
        requestDefaultHome = {
            if (roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) homeRole.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
            else Actions.start(context, Intent(Settings.ACTION_HOME_SETTINGS))
        },
        hasContacts = hasContacts,
        requestContacts = { contactsPerm.launch(Manifest.permission.READ_CONTACTS) },
        hasMedia = hasMedia,
        hasAllFiles = hasAllFiles,
        requestMedia = {
            mediaPerms.launch(arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO))
        },
        requestAllFiles = {
            Actions.start(context, Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
        },
        hasUsageAccess = hasUsageAccess,
        requestUsageAccess = { Actions.start(context, app.frequent.usageAccessIntent()) },
        iconPacks = iconPacks,
        apps = apps,
        originalLabel = { a -> app.apps.originalLabel(a) ?: a.label },
        exportBackup = {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            exportFile.launch("orbit-backup-$date.json")
        },
        importBackup = { importFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
        resetSettings = {
            prefs.resetSettings()
            app.apps.clearIconCache()
            Toast.makeText(context, "Settings reset", Toast.LENGTH_SHORT).show()
        },
        clearSearchHistory = {
            app.searchHistory.clear()
            Toast.makeText(context, "Search history cleared", Toast.LENGTH_SHORT).show()
        },
        versionName = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "",
        openUrl = { url -> Actions.start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url))) },
    )

    AnimatedContent(
        targetState = page,
        transitionSpec = {
            val forward = targetState.ordinal > initialState.ordinal || initialState == Page.MAIN
            (slideInHorizontally { w -> if (forward) w / 4 else -w / 4 } + fadeIn()) togetherWith
                (slideOutHorizontally { w -> if (forward) -w / 4 else w / 4 } + fadeOut())
        },
        label = "settings-page",
    ) { p ->
        SettingsPage(p.title, onBack = if (p == Page.MAIN) null else ({ stack = stack.dropLast(1) })) {
            settingsPage(p, env)
        }
    }
}
