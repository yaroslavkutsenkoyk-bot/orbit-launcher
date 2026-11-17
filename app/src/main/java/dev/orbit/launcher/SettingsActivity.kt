package dev.orbit.launcher

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.orbit.launcher.data.EnterAction
import dev.orbit.launcher.data.WebTarget
import dev.orbit.launcher.search.ContactsSearch
import dev.orbit.launcher.search.FileSearch
import dev.orbit.launcher.ui.OrbitTheme

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { OrbitTheme { SettingsScreen() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    val app = context.launcherApp
    val prefs = app.prefs
    val s by prefs.settings.collectAsStateWithLifecycle()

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

    val homeRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { resumes++ }
    val contactsPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        resumes++
        if (granted) prefs.update { it.copy(searchContacts = true) }
    }
    val mediaPerms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        resumes++
        if (result.values.any { it }) prefs.update { it.copy(searchFiles = true) }
    }

    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { LargeTopAppBar(title = { Text("Orbit settings") }, scrollBehavior = scroll) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item { Header("Home") }
            item {
                ClickRow(
                    title = if (isDefaultHome) "Orbit is your home app" else "Set Orbit as home app",
                    subtitle = if (isDefaultHome) "Tap to change" else "Required for app shortcuts in search and long-press menus",
                ) {
                    if (!isDefaultHome && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                        homeRole.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME))
                    } else {
                        Actions.start(context, Intent(Settings.ACTION_HOME_SETTINGS))
                    }
                }
            }
            item {
                SwitchRow("Show date", "Today's date at the top, tap it for your calendar", s.showDate) { v ->
                    prefs.update { it.copy(showDate = v) }
                }
            }
            item { Header("Bottom rows") }
            item {
                SwitchRow(
                    "Frequent apps",
                    "The bottom row shows the apps you use most. It changes as your habits do, and with the time of day",
                    s.frequentRow,
                ) { v -> prefs.update { it.copy(frequentRow = v) } }
            }
            item {
                SwitchRow(
                    "Fixed row",
                    if (s.frequentRow) "Your own apps and folders that never change, above the frequent apps"
                    else "Your own apps and folders that never change",
                    s.fixedRow,
                ) { v -> prefs.update { it.copy(fixedRow = v) } }
            }
            if (s.frequentRow && !hasUsageAccess) {
                item {
                    ClickRow(
                        "Count apps opened from anywhere",
                        "Without Usage access, only apps opened from Orbit count. Grant it so apps opened from notifications and Recents count too",
                    ) { Actions.start(context, app.frequent.usageAccessIntent()) }
                }
            }
            item { Header("Gestures & look") }
            item {
                SwitchRow("Swipe down for notifications", null, s.swipeDownNotifications) { v ->
                    prefs.update { it.copy(swipeDownNotifications = v) }
                }
            }
            item {
                SwitchRow("Themed icons", "Tint icons to match your wallpaper (apps that support it)", s.themedIcons) { v ->
                    prefs.update { it.copy(themedIcons = v) }
                }
            }
            item {
                ChoiceRow("App grid columns", listOf("4" to 4, "5" to 5), s.columns) { v ->
                    prefs.update { it.copy(columns = v) }
                }
            }

            item { Header("Search behaviour") }
            item {
                SwitchRow("Show keyboard when opening the app drawer", "Like Pixel's \"Show keyboard\" option", s.autoKeyboard) { v ->
                    prefs.update { it.copy(autoKeyboard = v) }
                }
            }
            item {
                ChoiceRow(
                    "Keyboard search key",
                    listOf("Open top result" to EnterAction.TOP_RESULT, "Search Google" to EnterAction.WEB_SEARCH),
                    s.enterAction,
                ) { v -> prefs.update { it.copy(enterAction = v) } }
            }
            item {
                ChoiceRow(
                    "Open Google searches in",
                    listOf("Google app" to WebTarget.GOOGLE_APP, "Browser" to WebTarget.BROWSER),
                    s.webTarget,
                ) { v -> prefs.update { it.copy(webTarget = v) } }
            }

            item {
                ClickRow(
                    "Forget which apps you picked",
                    "Search puts apps you opened after typing something first next time. This resets that",
                ) {
                    app.searchHistory.clear()
                    android.widget.Toast.makeText(context, "Search history cleared", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            item { Header("Search sources") }
            item {
                SwitchRow("App shortcuts", if (isDefaultHome) null else "Works once Orbit is your home app", s.searchShortcuts) { v ->
                    prefs.update { it.copy(searchShortcuts = v) }
                }
            }
            item {
                SwitchRow(
                    "Contacts",
                    if (hasContacts) null else "Needs contacts permission",
                    s.searchContacts && hasContacts,
                ) { v ->
                    if (v && !hasContacts) contactsPerm.launch(Manifest.permission.READ_CONTACTS)
                    else prefs.update { it.copy(searchContacts = v) }
                }
            }
            item {
                SwitchRow("Settings pages", "Wi-Fi, Bluetooth, battery, display…", s.searchSettings) { v ->
                    prefs.update { it.copy(searchSettings = v) }
                }
            }
            item {
                SwitchRow(
                    "Files",
                    when {
                        hasAllFiles -> "All files, including documents and downloads"
                        hasMedia -> "Photos, videos and music"
                        else -> "Needs photo & media permission"
                    },
                    s.searchFiles && (hasMedia || hasAllFiles),
                ) { v ->
                    if (v && !hasMedia && !hasAllFiles) {
                        mediaPerms.launch(
                            arrayOf(
                                Manifest.permission.READ_MEDIA_IMAGES,
                                Manifest.permission.READ_MEDIA_VIDEO,
                                Manifest.permission.READ_MEDIA_AUDIO,
                            )
                        )
                    } else {
                        prefs.update { it.copy(searchFiles = v) }
                    }
                }
            }
            if (!hasAllFiles) {
                item {
                    ClickRow(
                        "Also search documents & downloads",
                        "Grant \"All files access\" so PDFs, docs and downloads show up",
                    ) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:${context.packageName}"),
                        )
                        Actions.start(context, intent)
                    }
                }
            }
            item {
                SwitchRow("Calculator & unit conversions", "\"24*7\", \"15% of 80\", \"5 km to mi\"", s.calculator) { v ->
                    prefs.update { it.copy(calculator = v) }
                }
            }
            item {
                SwitchRow(
                    "Google search suggestions",
                    "Sends what you type in the drawer to Google as you type",
                    s.webSuggestions,
                ) { v -> prefs.update { it.copy(webSuggestions = v) } }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ClickRow(title: String, subtitle: String?, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ChoiceRow(title: String, options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            options.forEach { (label, value) ->
                FilterChip(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    label = { Text(label) },
                )
            }
        }
    }
}
