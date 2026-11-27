package dev.orbit.launcher.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Interests
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.orbit.launcher.Actions
import dev.orbit.launcher.data.AnimationSpeed
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.BarPosition
import dev.orbit.launcher.data.BarShape
import dev.orbit.launcher.data.ColorSource
import dev.orbit.launcher.data.Contrast
import dev.orbit.launcher.data.DateStyle
import dev.orbit.launcher.data.Designs
import dev.orbit.launcher.data.DrawerSort
import dev.orbit.launcher.data.EnterAction
import dev.orbit.launcher.data.FolderColor
import dev.orbit.launcher.data.FolderStyle
import dev.orbit.launcher.data.FontChoice
import dev.orbit.launcher.data.GestureAction
import dev.orbit.launcher.data.GlanceAlign
import dev.orbit.launcher.data.GlanceSize
import dev.orbit.launcher.data.IconPacks
import dev.orbit.launcher.data.IconShape
import dev.orbit.launcher.data.LabelSize
import dev.orbit.launcher.data.LauncherSettings
import dev.orbit.launcher.data.PaletteStyle
import dev.orbit.launcher.data.SearchEngine
import dev.orbit.launcher.data.ThemeMode
import dev.orbit.launcher.data.WebTarget
import dev.orbit.launcher.ui.ColorPresets
import dev.orbit.launcher.ui.OrbitTheme
import dev.orbit.launcher.ui.fontFamilyFor
import kotlin.math.roundToInt

enum class Page(val title: String) {
    MAIN("Orbit settings"),
    DESIGNS("Designs"),
    COLORS("Colours & theme"),
    TEXT("Text"),
    ICONS("Icons & labels"),
    HOME("Home screen"),
    ROWS("Bottom rows"),
    DRAWER("App drawer"),
    FOLDERS("Folders"),
    SEARCH("Search"),
    GESTURES("Gestures"),
    FEEL("Animations & feel"),
    APPS("Hidden & renamed apps"),
    BACKUP("Backup & reset"),
    ABOUT("About Orbit"),
}

/** Things pages need from the activity: permissions, file pickers, navigation. */
class SettingsEnv(
    val settings: LauncherSettings,
    val update: ((LauncherSettings) -> LauncherSettings) -> Unit,
    val open: (Page) -> Unit,
    val isDefaultHome: Boolean,
    val requestDefaultHome: () -> Unit,
    val hasContacts: Boolean,
    val requestContacts: () -> Unit,
    val hasMedia: Boolean,
    val hasAllFiles: Boolean,
    val requestMedia: () -> Unit,
    val requestAllFiles: () -> Unit,
    val hasUsageAccess: Boolean,
    val requestUsageAccess: () -> Unit,
    val iconPacks: List<IconPacks.Pack>,
    val apps: List<AppEntry>,
    val originalLabel: (AppEntry) -> String,
    val exportBackup: () -> Unit,
    val importBackup: () -> Unit,
    val resetSettings: () -> Unit,
    val clearSearchHistory: () -> Unit,
    val versionName: String,
    val openUrl: (String) -> Unit,
)

fun LazyListScope.settingsPage(page: Page, env: SettingsEnv) {
    when (page) {
        Page.MAIN -> mainPage(env)
        Page.DESIGNS -> designsPage(env)
        Page.COLORS -> colorsPage(env)
        Page.TEXT -> textPage(env)
        Page.ICONS -> iconsPage(env)
        Page.HOME -> homePage(env)
        Page.ROWS -> rowsPage(env)
        Page.DRAWER -> drawerPage(env)
        Page.FOLDERS -> foldersPage(env)
        Page.SEARCH -> searchPage(env)
        Page.GESTURES -> gesturesPage(env)
        Page.FEEL -> feelPage(env)
        Page.APPS -> appsPage(env)
        Page.BACKUP -> backupPage(env)
        Page.ABOUT -> aboutPage(env)
    }
}

// -------------------------------------------------------------------------------- main

private fun LazyListScope.mainPage(env: SettingsEnv) {
    if (!env.isDefaultHome) {
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Orbit isn't your home app yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Set it as the default so Home opens Orbit. App shortcuts in search and menus also need this.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = env.requestDefaultHome, modifier = Modifier.padding(top = 12.dp)) { Text("Set as home app") }
                }
            }
        }
    }
    item { LivePreview() }
    item { CategoryRow(Icons.Outlined.AutoAwesome, "Designs", "Complete looks in one tap") { env.open(Page.DESIGNS) } }
    item { CategoryRow(Icons.Outlined.Palette, "Colours & theme", "Wallpaper, preset or your own colour; light, dark, black") { env.open(Page.COLORS) } }
    item { CategoryRow(Icons.Outlined.TextFields, "Text", "Font and text size") { env.open(Page.TEXT) } }
    item { CategoryRow(Icons.Outlined.Interests, "Icons & labels", "Shape, size, icon packs, names under icons") { env.open(Page.ICONS) } }
    item { CategoryRow(Icons.Outlined.Home, "Home screen", "Grid, clock and date, search bar, wallpaper dim") { env.open(Page.HOME) } }
    item { CategoryRow(Icons.Outlined.ViewDay, "Bottom rows", "Frequent apps and the fixed row") { env.open(Page.ROWS) } }
    item { CategoryRow(Icons.Outlined.Apps, "App drawer", "Columns, sorting, see-through, blur") { env.open(Page.DRAWER) } }
    item { CategoryRow(Icons.Outlined.Folder, "Folders", "Look, colour, naming, animation") { env.open(Page.FOLDERS) } }
    item { CategoryRow(Icons.Outlined.Search, "Search", "What to search, search engine, Enter key") { env.open(Page.SEARCH) } }
    item { CategoryRow(Icons.Outlined.Gesture, "Gestures", "Swipes, double tap, long press") { env.open(Page.GESTURES) } }
    item { CategoryRow(Icons.Outlined.Vibration, "Animations & feel", "Speed, vibration, opening effects") { env.open(Page.FEEL) } }
    item { CategoryRow(Icons.Outlined.VisibilityOff, "Hidden & renamed apps", "${env.settings.hiddenApps.size} hidden, ${env.settings.customLabels.size} renamed") { env.open(Page.APPS) } }
    item { CategoryRow(Icons.Outlined.Backup, "Backup & reset", "Save your setup to a file, or start over") { env.open(Page.BACKUP) } }
    item { CategoryRow(Icons.Outlined.Info, "About Orbit", "Version ${env.versionName} · open source (GPL-3.0)") { env.open(Page.ABOUT) } }
}

// ------------------------------------------------------------------------------ designs

private fun LazyListScope.designsPage(env: SettingsEnv) {
    item { Note("Each design sets colours, shapes, sizes and see-through-ness together. Your apps, folders, search and gestures stay as they are, and you can fine-tune anything afterwards.") }
    items(Designs.all, key = { it.id }) { d ->
        val preview = remember(env.settings, d.id) { d.transform(env.settings) }
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            OrbitTheme(settingsOverride = preview) { LivePreview() }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(d.name, style = MaterialTheme.typography.titleMedium)
                    Text(d.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.width(12.dp))
                val active = preview == env.settings
                OutlinedButton(onClick = { env.update { d.transform(it) } }, enabled = !active) { Text(if (active) "In use" else "Use") }
            }
        }
    }
}

// ------------------------------------------------------------------------------ colours

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.colorsPage(env: SettingsEnv) {
    val s = env.settings
    item { LivePreview() }
    item {
        ChoiceRow(
            "Colours from",
            listOf("Wallpaper" to ColorSource.WALLPAPER, "Preset" to ColorSource.PRESET, "My colour" to ColorSource.CUSTOM),
            s.colorSource,
        ) { v -> env.update { it.copy(colorSource = v) } }
    }
    when (s.colorSource) {
        ColorSource.WALLPAPER -> item {
            Note("Uses the colours your phone picked from your wallpaper (Wallpaper & style). With the Tonal style and Standard contrast, Orbit matches the rest of the phone exactly.")
        }
        ColorSource.PRESET -> item {
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ColorPresets.all.forEach { p ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Swatch(Color(p.seed), selected = s.preset == p.id) { env.update { it.copy(preset = p.id) } }
                        Text(p.name, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        ColorSource.CUSTOM -> item {
            var picking by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Swatch(Color(s.customColor), selected = true) { picking = true }
                Spacer(Modifier.width(16.dp))
                OutlinedButton(onClick = { picking = true }) { Text("Choose colour") }
            }
            if (picking) {
                ColorPickerDialog(s.customColor, onDismiss = { picking = false }) { c ->
                    picking = false
                    env.update { it.copy(customColor = c) }
                }
            }
        }
    }
    item {
        ChoiceRow(
            "Style",
            listOf(
                "Tonal" to PaletteStyle.TONAL_SPOT, "Neutral" to PaletteStyle.NEUTRAL, "Vibrant" to PaletteStyle.VIBRANT,
                "Expressive" to PaletteStyle.EXPRESSIVE, "Rainbow" to PaletteStyle.RAINBOW, "Fruit salad" to PaletteStyle.FRUIT_SALAD,
                "Monochrome" to PaletteStyle.MONOCHROME, "Faithful" to PaletteStyle.FIDELITY, "Content" to PaletteStyle.CONTENT,
            ),
            s.paletteStyle,
            subtitle = "How one colour becomes a full set of colours",
        ) { v -> env.update { it.copy(paletteStyle = v) } }
    }
    item {
        ChoiceRow("Theme", listOf("Follow phone" to ThemeMode.SYSTEM, "Light" to ThemeMode.LIGHT, "Dark" to ThemeMode.DARK), s.themeMode) { v ->
            env.update { it.copy(themeMode = v) }
        }
    }
    item {
        SwitchRow("Pure black", "True black backgrounds in dark theme; saves battery on OLED screens", s.pureBlack) { v ->
            env.update { it.copy(pureBlack = v) }
        }
    }
    item {
        ChoiceRow("Contrast", listOf("Standard" to Contrast.STANDARD, "Medium" to Contrast.MEDIUM, "High" to Contrast.HIGH), s.contrast) { v ->
            env.update { it.copy(contrast = v) }
        }
    }
}

// --------------------------------------------------------------------------------- text

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.textPage(env: SettingsEnv) {
    val s = env.settings
    item { LivePreview() }
    item { Header("Font") }
    item {
        val fonts = listOf(
            "System" to FontChoice.SYSTEM, "Sans" to FontChoice.SANS, "Serif" to FontChoice.SERIF, "Mono" to FontChoice.MONO,
            "Condensed" to FontChoice.CONDENSED, "Light" to FontChoice.LIGHT, "Medium" to FontChoice.MEDIUM,
            "Casual" to FontChoice.CASUAL, "Cursive" to FontChoice.CURSIVE,
        )
        Column(Modifier.fillMaxWidth()) {
            fonts.forEach { (name, f) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .then(Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.RadioButton(selected = s.font == f, onClick = { env.update { it.copy(font = f) } })
                    Text(
                        "$name — The quick brown fox",
                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = fontFamilyFor(f)),
                    )
                }
            }
        }
    }
    item {
        SliderRow("Text size", s.textScale, 0.8f..1.4f, steps = 11, subtitle = "All of Orbit's text") { v ->
            env.update { it.copy(textScale = (v * 20).roundToInt() / 20f) }
        }
    }
}

// -------------------------------------------------------------------------------- icons

private fun LazyListScope.iconsPage(env: SettingsEnv) {
    val s = env.settings
    item { LivePreview() }
    item {
        ChoiceRow(
            "Icon shape",
            listOf(
                "App's own" to IconShape.SYSTEM, "Circle" to IconShape.CIRCLE, "Squircle" to IconShape.SQUIRCLE,
                "Rounded square" to IconShape.ROUNDED_SQUARE, "Square" to IconShape.SQUARE, "Teardrop" to IconShape.TEARDROP,
                "Pebble" to IconShape.PEBBLE, "Hexagon" to IconShape.HEXAGON,
            ),
            s.iconShape,
        ) { v -> env.update { it.copy(iconShape = v) } }
    }
    item {
        SliderRow("Icon size", s.iconScale, 0.7f..1.35f, steps = 12) { v -> env.update { it.copy(iconScale = (v * 20).roundToInt() / 20f) } }
    }
    item {
        SwitchRow(
            "Themed icons",
            if (Build.VERSION.SDK_INT >= 33) "Tint icons in your colours (apps that support it)" else "Needs Android 13",
            s.themedIcons,
            enabled = Build.VERSION.SDK_INT >= 33,
        ) { v -> env.update { it.copy(themedIcons = v) } }
    }
    item {
        SwitchRow(
            "Reshape old icons",
            "Put old-style square icons on a background in your icon shape, so every icon matches",
            s.reshapeLegacyIcons,
            enabled = s.iconShape != IconShape.SYSTEM,
        ) { v -> env.update { it.copy(reshapeLegacyIcons = v) } }
    }
    item { Header("Icon pack") }
    item {
        ChoiceRow(
            "Use icons from",
            listOf("The apps" to null) + env.iconPacks.map { it.label to it.packageName },
            s.iconPack,
            subtitle = if (env.iconPacks.isEmpty()) "No icon packs installed. Any pack made for Nova, Lawnchair or ADW works — several free ones are on F-Droid." else null,
        ) { v -> env.update { it.copy(iconPack = v) } }
    }
    item { Header("Labels") }
    item {
        ChoiceRow("Label size", listOf("Small" to LabelSize.SMALL, "Medium" to LabelSize.MEDIUM, "Large" to LabelSize.LARGE), s.labelSize) { v ->
            env.update { it.copy(labelSize = v) }
        }
    }
    item { SwitchRow("Two-line labels", "Long names wrap instead of ending in “…”", s.twoLineLabels) { v -> env.update { it.copy(twoLineLabels = v) } } }
    item { SwitchRow("Labels on home screen", null, s.homeLabels) { v -> env.update { it.copy(homeLabels = v) } } }
    item { SwitchRow("Labels in app drawer", null, s.drawerLabels) { v -> env.update { it.copy(drawerLabels = v) } } }
    item { SwitchRow("Labels in bottom rows", null, s.dockLabels) { v -> env.update { it.copy(dockLabels = v) } } }
}

// --------------------------------------------------------------------------------- home

private fun LazyListScope.homePage(env: SettingsEnv) {
    val s = env.settings
    item { LivePreview() }
    item { Header("Grid") }
    item { CountRow("Columns", s.homeColumns, 3..7) { v -> env.update { it.copy(homeColumns = v) } } }
    item { CountRow("Rows", s.homeRows, 3..8) { v -> env.update { it.copy(homeRows = v) } } }
    item { SwitchRow("Lock layout", "Stops icons and folders being moved by accident", s.lockLayout) { v -> env.update { it.copy(lockLayout = v) } } }
    item { Header("Clock & date") }
    item { SwitchRow("Show clock", "Tap it to open your alarms", s.showClock) { v -> env.update { it.copy(showClock = v) } } }
    item { SwitchRow("Show date", "Tap it to open your calendar", s.showDate) { v -> env.update { it.copy(showDate = v) } } }
    item {
        ChoiceRow(
            "Date style",
            listOf("Thursday, November 20" to DateStyle.FULL, "Thu, Nov 20" to DateStyle.SHORT, "20 November" to DateStyle.DAY_MONTH, "20.11.2026" to DateStyle.NUMERIC),
            s.dateStyle,
        ) { v -> env.update { it.copy(dateStyle = v) } }
    }
    item { ChoiceRow("Position", listOf("Left" to GlanceAlign.START, "Centre" to GlanceAlign.CENTER), s.glanceAlign) { v -> env.update { it.copy(glanceAlign = v) } } }
    item { ChoiceRow("Size", listOf("Small" to GlanceSize.SMALL, "Medium" to GlanceSize.MEDIUM, "Large" to GlanceSize.LARGE), s.glanceSize) { v -> env.update { it.copy(glanceSize = v) } } }
    item { Header("Search bar") }
    item { SwitchRow("Search bar on home screen", null, s.homeSearchBar) { v -> env.update { it.copy(homeSearchBar = v) } } }
    item { ChoiceRow("Position", listOf("Top" to BarPosition.TOP, "Bottom" to BarPosition.BOTTOM), s.homeSearchPosition) { v -> env.update { it.copy(homeSearchPosition = v) } } }
    item { ChoiceRow("Shape", listOf("Pill" to BarShape.PILL, "Rounded" to BarShape.ROUNDED, "Square" to BarShape.SQUARE), s.searchBarShape, subtitle = "Also used for the search bar in the app drawer") { v -> env.update { it.copy(searchBarShape = v) } } }
    item { SliderRow("Solidness", s.searchBarOpacity, 0f..1f, steps = 19, subtitle = "0% = see-through") { v -> env.update { it.copy(searchBarOpacity = v) } } }
    item { TextRow("Text in the bar", s.searchBarHint, "Search apps, contacts, web") { v -> env.update { it.copy(searchBarHint = v) } } }
    item { Header("Wallpaper & status bar") }
    item { SliderRow("Dim wallpaper", s.wallpaperDim, 0f..0.7f, steps = 13, subtitle = "Makes icons and text easier to read on bright wallpapers") { v -> env.update { it.copy(wallpaperDim = v) } } }
    item { SwitchRow("Show status bar", "Off: hidden on the home screen; swipe down from the top edge to peek", s.showStatusBar) { v -> env.update { it.copy(showStatusBar = v) } } }
}

// ---------------------------------------------------------------------------- bottom rows

private fun LazyListScope.rowsPage(env: SettingsEnv) {
    val s = env.settings
    item { Header("Frequent apps") }
    item {
        SwitchRow("Frequent apps row", "The bottom row shows the apps you use most. It changes as your habits do, and with the time of day", s.frequentRow) { v ->
            env.update { it.copy(frequentRow = v) }
        }
    }
    item { CountRow("Apps in the row", s.frequentCount, 3..7) { v -> env.update { it.copy(frequentCount = v) } } }
    if (s.frequentRow && !env.hasUsageAccess) {
        item {
            ClickRow(
                "Count apps opened from anywhere",
                "Without Usage access, only apps opened from Orbit count. Grant it so apps opened from notifications and Recents count too",
                env.requestUsageAccess,
            )
        }
    }
    item { Header("Fixed row") }
    item {
        SwitchRow("Fixed row", if (s.frequentRow) "Your own apps and folders that never change, above the frequent apps" else "Your own apps and folders that never change", s.fixedRow) { v ->
            env.update { it.copy(fixedRow = v) }
        }
    }
    item { CountRow("Apps in the row", s.dockSize, 3..7) { v -> env.update { it.copy(dockSize = v) } } }
    item { Header("Look") }
    item { SwitchRow("Background behind the rows", null, s.dockBackground) { v -> env.update { it.copy(dockBackground = v) } } }
    item { SliderRow("Background solidness", s.dockOpacity, 0.05f..1f, steps = 18) { v -> env.update { it.copy(dockOpacity = v) } } }
    item { SwitchRow("Labels", null, s.dockLabels) { v -> env.update { it.copy(dockLabels = v) } } }
}

// -------------------------------------------------------------------------------- drawer

private fun LazyListScope.drawerPage(env: SettingsEnv) {
    val s = env.settings
    item { CountRow("Columns", s.drawerColumns, 3..7, subtitle = "Also used for apps in search results") { v -> env.update { it.copy(drawerColumns = v) } } }
    item {
        ChoiceRow("Sort apps", listOf("A–Z" to DrawerSort.A_TO_Z, "Most used" to DrawerSort.MOST_USED, "Newest first" to DrawerSort.RECENTLY_INSTALLED), s.drawerSort) { v ->
            env.update { it.copy(drawerSort = v) }
        }
    }
    item { SwitchRow("Most-used row at the top", "Disappears when sorting by most used", s.drawerSuggestions) { v -> env.update { it.copy(drawerSuggestions = v) } } }
    item { SwitchRow("Labels", null, s.drawerLabels) { v -> env.update { it.copy(drawerLabels = v) } } }
    item { Header("Look") }
    item { SliderRow("Solidness", s.drawerOpacity, 0.3f..1f, steps = 13, subtitle = "Lower it to see your wallpaper through the drawer") { v -> env.update { it.copy(drawerOpacity = v) } } }
    item {
        SwitchRow(
            "Blur the wallpaper",
            "Behind a see-through drawer. Needs a phone that supports window blur (most Android 12+ phones)",
            s.drawerBlur,
            enabled = s.drawerOpacity < 1f,
        ) { v -> env.update { it.copy(drawerBlur = v) } }
    }
    item { ChoiceRow("Search bar position", listOf("Top" to BarPosition.TOP, "Bottom (easy to reach)" to BarPosition.BOTTOM), s.drawerSearchPosition) { v -> env.update { it.copy(drawerSearchPosition = v) } } }
    item { SwitchRow("Keyboard opens with the drawer", "Like Pixel's “Show keyboard” option", s.autoKeyboard) { v -> env.update { it.copy(autoKeyboard = v) } } }
    item { ClickRow("Hidden & renamed apps", "${s.hiddenApps.size} hidden, ${s.customLabels.size} renamed") { env.open(Page.APPS) } }
}

// ------------------------------------------------------------------------------- folders

private fun LazyListScope.foldersPage(env: SettingsEnv) {
    val s = env.settings
    item { LivePreview() }
    item { ChoiceRow("Folder icon", listOf("Grid of 4" to FolderStyle.GRID, "Stack" to FolderStyle.STACK, "First app" to FolderStyle.FIRST_APP), s.folderStyle) { v -> env.update { it.copy(folderStyle = v) } } }
    item { ChoiceRow("Colour", listOf("Plain" to FolderColor.SURFACE, "Accent" to FolderColor.ACCENT, "Glass" to FolderColor.TINTED_GLASS), s.folderColor) { v -> env.update { it.copy(folderColor = v) } } }
    item { CountRow("Columns in an open folder", s.folderColumns, 3..5) { v -> env.update { it.copy(folderColumns = v) } } }
    item { SwitchRow("Name new folders automatically", "After the apps' category, like “Games” or “Social”", s.autoNameFolders) { v -> env.update { it.copy(autoNameFolders = v) } } }
    item { SwitchRow("Open from the icon", "Folders grow out of their icon. Off: they fade in", s.folderOpenAnimation) { v -> env.update { it.copy(folderOpenAnimation = v) } } }
}

// -------------------------------------------------------------------------------- search

private fun LazyListScope.searchPage(env: SettingsEnv) {
    val s = env.settings
    item { Header("What to search") }
    item { SwitchRow("App shortcuts", if (env.isDefaultHome) null else "Works once Orbit is your home app", s.searchShortcuts) { v -> env.update { it.copy(searchShortcuts = v) } } }
    item {
        SwitchRow("Contacts", if (env.hasContacts) null else "Needs contacts permission", s.searchContacts && env.hasContacts) { v ->
            if (v && !env.hasContacts) env.requestContacts() else env.update { it.copy(searchContacts = v) }
        }
    }
    item { SwitchRow("Settings", "Every setting on your phone", s.searchSettings) { v -> env.update { it.copy(searchSettings = v) } } }
    item {
        SwitchRow(
            "Files",
            when {
                env.hasAllFiles -> "All files, including documents and downloads"
                env.hasMedia -> "Photos, videos and music"
                else -> "Needs photo & media permission"
            },
            s.searchFiles && (env.hasMedia || env.hasAllFiles),
        ) { v -> if (v && !env.hasMedia && !env.hasAllFiles) env.requestMedia() else env.update { it.copy(searchFiles = v) } }
    }
    if (!env.hasAllFiles) item { ClickRow("Also search documents & downloads", "Grant “All files access” so PDFs, documents and downloads show up", env.requestAllFiles) }
    item { SwitchRow("Calculator", "“24*7”, “15% of 80”, “sqrt(2)”", s.calculator) { v -> env.update { it.copy(calculator = v) } } }
    item { SwitchRow("Unit converter", "“5 km to mi”, “100 f in c”", s.unitConverter) { v -> env.update { it.copy(unitConverter = v) } } }
    item { CountRow("Rows of apps in results", s.searchAppRows, 1..4) { v -> env.update { it.copy(searchAppRows = v) } } }
    item { Header("Matching") }
    item { SwitchRow("Forgive typos", "Find “Telegram” from “telegarm”, “YouTube Music” from “ytm”", s.fuzzySearch) { v -> env.update { it.copy(fuzzySearch = v) } } }
    item { SwitchRow("Learn from what you open", "Apps you open after typing something come first next time", s.learnFromPicks) { v -> env.update { it.copy(learnFromPicks = v) } } }
    item { ClickRow("Forget which apps you picked", "Resets what search has learned", env.clearSearchHistory) }
    item { SwitchRow("Hidden apps in search", "Apps hidden from the drawer still turn up when you search for them", s.hiddenAppsInSearch) { v -> env.update { it.copy(hiddenAppsInSearch = v) } } }
    item { Header("Enter key & hint") }
    item { SwitchRow("Show what Enter opens", "Grey text after what you type, like a browser's address bar", s.inlineHint) { v -> env.update { it.copy(inlineHint = v) } } }
    item { ChoiceRow("Enter key", listOf("Open top result" to EnterAction.TOP_RESULT, "Search the web" to EnterAction.WEB_SEARCH), s.enterAction) { v -> env.update { it.copy(enterAction = v) } } }
    item { Header("Web") }
    item { SwitchRow("Web search section", "Off: search only looks on your phone", s.webSection) { v -> env.update { it.copy(webSection = v) } } }
    item {
        ChoiceRow(
            "Search engine",
            listOf(
                "Google" to SearchEngine.GOOGLE, "DuckDuckGo" to SearchEngine.DUCKDUCKGO, "Bing" to SearchEngine.BING,
                "Brave" to SearchEngine.BRAVE, "Startpage" to SearchEngine.STARTPAGE, "Ecosia" to SearchEngine.ECOSIA,
                "Yandex" to SearchEngine.YANDEX, "Custom" to SearchEngine.CUSTOM,
            ),
            s.searchEngine,
        ) { v -> env.update { it.copy(searchEngine = v) } }
    }
    if (s.searchEngine == SearchEngine.CUSTOM) {
        item {
            TextRow("Search address", s.customSearchUrl, "https://example.com/search?q=%s", help = "%s is replaced with what you typed") { v ->
                env.update { it.copy(customSearchUrl = v) }
            }
        }
    }
    if (s.searchEngine == SearchEngine.GOOGLE) {
        item { ChoiceRow("Open Google searches in", listOf("Google app" to WebTarget.GOOGLE_APP, "Browser" to WebTarget.BROWSER), s.webTarget) { v -> env.update { it.copy(webTarget = v) } } }
    }
    item {
        SwitchRow(
            "Search suggestions",
            "Sends what you type in the drawer to ${Actions.engineName(s.searchEngine).let { if (it == "the web") "DuckDuckGo" else it }} as you type",
            s.webSuggestions,
            enabled = s.webSection,
        ) { v -> env.update { it.copy(webSuggestions = v) } }
    }
}

// ------------------------------------------------------------------------------ gestures

private val gestureOptions = listOf(
    "App drawer" to GestureAction.OPEN_DRAWER,
    "Search" to GestureAction.OPEN_SEARCH,
    "Notifications" to GestureAction.NOTIFICATIONS,
    "Quick settings" to GestureAction.QUICK_SETTINGS,
    "Orbit settings" to GestureAction.LAUNCHER_SETTINGS,
    "Nothing" to GestureAction.NOTHING,
)

private fun LazyListScope.gesturesPage(env: SettingsEnv) {
    val s = env.settings
    item { ChoiceRow("Swipe up", gestureOptions, s.swipeUp, subtitle = "“App drawer” and “Search” follow your finger") { v -> env.update { it.copy(swipeUp = v) } } }
    item { ChoiceRow("Swipe down", gestureOptions, s.swipeDown) { v -> env.update { it.copy(swipeDown = v) } } }
    item { ChoiceRow("Double tap", gestureOptions, s.doubleTap) { v -> env.update { it.copy(doubleTap = v) } } }
    item { ChoiceRow("Long press on empty space", listOf("Home menu" to GestureAction.HOME_MENU) + gestureOptions, s.longPress) { v -> env.update { it.copy(longPress = v) } } }
    if (s.swipeUp != GestureAction.OPEN_DRAWER && s.swipeUp != GestureAction.OPEN_SEARCH && s.doubleTap != GestureAction.OPEN_DRAWER &&
        s.swipeDown != GestureAction.OPEN_DRAWER && s.longPress != GestureAction.OPEN_DRAWER
    ) {
        item { Note("No gesture opens the app drawer now — you can still reach your apps through the search bar.") }
    }
}

// ---------------------------------------------------------------------------------- feel

private fun LazyListScope.feelPage(env: SettingsEnv) {
    val s = env.settings
    item {
        ChoiceRow(
            "Animation speed",
            listOf("Off" to AnimationSpeed.OFF, "Fast" to AnimationSpeed.FAST, "Normal" to AnimationSpeed.NORMAL, "Relaxed" to AnimationSpeed.SLOW),
            s.animationSpeed,
            subtitle = "App drawer and folders",
        ) { v -> env.update { it.copy(animationSpeed = v) } }
    }
    item { SwitchRow("Apps open from their icon", "Off: your phone's standard opening animation", s.openAppAnimation) { v -> env.update { it.copy(openAppAnimation = v) } } }
    item { SwitchRow("Vibrate on long press", null, s.haptics) { v -> env.update { it.copy(haptics = v) } } }
}

// ---------------------------------------------------------------------------------- apps

private fun LazyListScope.appsPage(env: SettingsEnv) {
    val s = env.settings
    item { Note("To hide or rename an app, long-press it anywhere in Orbit.") }
    item { Header("Hidden from the app drawer") }
    val hidden = env.apps.filter { it.key in s.hiddenApps }
    if (hidden.isEmpty()) item { Note("No hidden apps.") }
    items(hidden, key = { "h" + it.key }) { app ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            dev.orbit.launcher.ui.AppIcon(app, 36.dp, false)
            Spacer(Modifier.width(16.dp))
            Text(app.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            TextButton(onClick = { env.update { it.copy(hiddenApps = it.hiddenApps - app.key) } }) { Text("Show") }
        }
    }
    item { Header("Renamed") }
    val renamed = env.apps.filter { it.key in s.customLabels }
    if (renamed.isEmpty()) item { Note("No renamed apps.") }
    items(renamed, key = { "r" + it.key }) { app ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            dev.orbit.launcher.ui.AppIcon(app, 36.dp, false)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.bodyLarge)
                Text("Originally “${env.originalLabel(app)}”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { env.update { it.copy(customLabels = it.customLabels - app.key) } }) { Text("Reset") }
        }
    }
}

// -------------------------------------------------------------------------------- backup

private fun LazyListScope.backupPage(env: SettingsEnv) {
    item {
        ClickRow("Save a backup", "All settings, your home screen, folders and fixed row, as one file you can keep anywhere", env.exportBackup)
    }
    item {
        ClickRow("Restore from a backup", "Replaces your current settings and home screen with the backup's", env.importBackup)
    }
    item { Note("Coming from Orbit 1.x? It was a separate app and can't hand over its home screen. Keep it installed while you set this one up so you can copy your layout, then uninstall it. From now on, a backup here carries everything over.") }
    item {
        var confirm by remember { mutableStateOf(false) }
        ClickRow("Reset all settings", "Back to how Orbit started. Your home screen, folders and fixed row stay") { confirm = true }
        if (confirm) {
            AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("Reset all settings?") },
                text = { Text("Colours, icons, gestures, search and every other option go back to their defaults. Saving a backup first lets you undo this.") },
                confirmButton = { TextButton(onClick = { confirm = false; env.resetSettings() }) { Text("Reset") } },
                dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
            )
        }
    }
}

// --------------------------------------------------------------------------------- about

private const val SOURCE_URL = "https://github.com/yaroslavkutsenkoyk-bot/orbit-launcher"

private fun LazyListScope.aboutPage(env: SettingsEnv) {
    item {
        Column(Modifier.fillMaxWidth().padding(24.dp)) {
            Text("Orbit", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Medium))
            Text("Version ${env.versionName}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.size(12.dp))
            Text(
                "A fast, private home screen with Pixel-style search. No ads, no accounts, no tracking — nothing leaves your phone except web searches and suggestions you ask for.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    item { ClickRow("Source code", SOURCE_URL) { env.openUrl(SOURCE_URL) } }
    item { ClickRow("Licence", "GNU General Public License v3.0") { env.openUrl("https://www.gnu.org/licenses/gpl-3.0.html") } }
    item { ClickRow("Made by", "Yaroslav Kutsenko") { env.openUrl(SOURCE_URL) } }
    item { Note("Settings search uses a table of screen names from the Android Open Source Project (Apache 2.0). Colours by material-color-utilities (MIT).") }
}
