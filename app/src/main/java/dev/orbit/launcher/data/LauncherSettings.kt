package dev.orbit.launcher.data

import kotlinx.serialization.Serializable

// ---------------------------------------------------------------------------- choices

enum class EnterAction { TOP_RESULT, WEB_SEARCH }
enum class WebTarget { GOOGLE_APP, BROWSER }

/** Where Orbit's colours come from. */
enum class ColorSource { WALLPAPER, PRESET, CUSTOM }

/** How a colour is turned into a full scheme (Material You's "styles"). */
enum class PaletteStyle { TONAL_SPOT, NEUTRAL, VIBRANT, EXPRESSIVE, RAINBOW, FRUIT_SALAD, MONOCHROME, FIDELITY, CONTENT }

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class Contrast { STANDARD, MEDIUM, HIGH }

/** Fonts already on every Android phone, so nothing is downloaded or bundled. */
enum class FontChoice { SYSTEM, SANS, SERIF, MONO, CONDENSED, LIGHT, MEDIUM, CASUAL, CURSIVE }

enum class IconShape { SYSTEM, CIRCLE, SQUIRCLE, ROUNDED_SQUARE, SQUARE, TEARDROP, PEBBLE, HEXAGON }

enum class LabelSize { SMALL, MEDIUM, LARGE }

enum class DateStyle { FULL, SHORT, DAY_MONTH, NUMERIC }
enum class GlanceAlign { START, CENTER }
enum class GlanceSize { SMALL, MEDIUM, LARGE }

enum class BarShape { PILL, ROUNDED, SQUARE }
enum class BarPosition { TOP, BOTTOM }

enum class DrawerSort { A_TO_Z, MOST_USED, RECENTLY_INSTALLED }

enum class FolderStyle { GRID, STACK, FIRST_APP }
enum class FolderColor { SURFACE, ACCENT, TINTED_GLASS }

enum class SearchEngine { GOOGLE, DUCKDUCKGO, BING, BRAVE, STARTPAGE, ECOSIA, YANDEX, CUSTOM }

/** What a home-screen gesture does. Not every action is offered for every gesture. */
enum class GestureAction { NOTHING, NOTIFICATIONS, QUICK_SETTINGS, OPEN_DRAWER, OPEN_SEARCH, LAUNCHER_SETTINGS, HOME_MENU }

enum class AnimationSpeed { OFF, FAST, NORMAL, SLOW }

// ---------------------------------------------------------------------------- settings

/**
 * Everything you can change in Orbit. Saved as one JSON document, so a missing option (from an
 * older version or an old backup) just takes its default here.
 */
@Serializable
data class LauncherSettings(
    // ---- Colours
    val colorSource: ColorSource = ColorSource.WALLPAPER,
    /** Id from [ColorPresets] when [colorSource] is PRESET. */
    val preset: String = "ocean",
    /** ARGB when [colorSource] is CUSTOM. */
    val customColor: Int = 0xFF6750A4.toInt(),
    val paletteStyle: PaletteStyle = PaletteStyle.TONAL_SPOT,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** True black backgrounds in dark mode (saves power on OLED screens). */
    val pureBlack: Boolean = false,
    val contrast: Contrast = Contrast.STANDARD,

    // ---- Text
    val font: FontChoice = FontChoice.SYSTEM,
    /** Multiplies all of Orbit's text sizes. */
    val textScale: Float = 1f,

    // ---- Icons
    val iconShape: IconShape = IconShape.SYSTEM,
    /** Multiplies icon sizes everywhere (0.75 – 1.3). */
    val iconScale: Float = 1f,
    /** Package of an installed icon pack, or null for the apps' own icons. */
    val iconPack: String? = null,
    val themedIcons: Boolean = false,
    /** Put old-style (non-adaptive) icons on a shaped background so every icon matches. */
    val reshapeLegacyIcons: Boolean = true,
    val labelSize: LabelSize = LabelSize.MEDIUM,
    /** Long names on two lines instead of "…". */
    val twoLineLabels: Boolean = false,

    // ---- Home screen
    val homeColumns: Int = 5,
    val homeRows: Int = 5,
    val homeLabels: Boolean = true,
    /** Stops icons being moved by accident. */
    val lockLayout: Boolean = false,
    /** Darkens the wallpaper behind the home screen (0 – 0.7). */
    val wallpaperDim: Float = 0f,
    val showStatusBar: Boolean = true,
    val showDate: Boolean = true,
    val showClock: Boolean = false,
    val dateStyle: DateStyle = DateStyle.FULL,
    val glanceAlign: GlanceAlign = GlanceAlign.START,
    val glanceSize: GlanceSize = GlanceSize.MEDIUM,

    // ---- Home search bar
    val homeSearchBar: Boolean = true,
    val homeSearchPosition: BarPosition = BarPosition.BOTTOM,
    val searchBarShape: BarShape = BarShape.PILL,
    /** 0 = see-through, 1 = solid. */
    val searchBarOpacity: Float = 0.92f,
    /** Placeholder text; empty = "Search apps, contacts, web". */
    val searchBarHint: String = "",

    // ---- Bottom rows
    /** Bottom row: the apps you use most, changing over time. */
    val frequentRow: Boolean = true,
    val frequentCount: Int = 5,
    /** Your pinned apps and folders, shown above the frequent row. */
    val fixedRow: Boolean = true,
    val dockSize: Int = 5,
    val dockBackground: Boolean = false,
    val dockOpacity: Float = 0.3f,
    val dockLabels: Boolean = false,

    // ---- App drawer
    val drawerColumns: Int = 5,
    val drawerSort: DrawerSort = DrawerSort.A_TO_Z,
    /** The "most used" row at the top of the drawer. */
    val drawerSuggestions: Boolean = true,
    val drawerLabels: Boolean = true,
    /** 0.5 = see the wallpaper through it, 1 = solid. */
    val drawerOpacity: Float = 1f,
    /** Blurs the wallpaper behind a see-through drawer (Android 12+, if the phone supports it). */
    val drawerBlur: Boolean = false,
    val drawerSearchPosition: BarPosition = BarPosition.TOP,
    val autoKeyboard: Boolean = false,
    /** App keys hidden from the drawer. */
    val hiddenApps: Set<String> = emptySet(),
    /** Hidden apps still turn up when you search for them. */
    val hiddenAppsInSearch: Boolean = true,
    /** Your own names for apps: app key → name. */
    val customLabels: Map<String, String> = emptyMap(),

    // ---- Folders
    val folderColumns: Int = 4,
    val folderStyle: FolderStyle = FolderStyle.GRID,
    val folderColor: FolderColor = FolderColor.SURFACE,
    /** Name new folders after the apps' category ("Games", "Social"). */
    val autoNameFolders: Boolean = true,
    /** Folders grow out of their icon (off: fade in). */
    val folderOpenAnimation: Boolean = true,

    // ---- Search
    val searchShortcuts: Boolean = true,
    val searchContacts: Boolean = true,
    val searchSettings: Boolean = true,
    val searchFiles: Boolean = true,
    val calculator: Boolean = true,
    val unitConverter: Boolean = true,
    val webSuggestions: Boolean = true,
    /** Show the "Search the web" section. */
    val webSection: Boolean = true,
    val enterAction: EnterAction = EnterAction.TOP_RESULT,
    val webTarget: WebTarget = WebTarget.GOOGLE_APP,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    /** For [SearchEngine.CUSTOM]: a URL with %s where the search goes. */
    val customSearchUrl: String = "",
    /** Grey text in the search box showing what Enter will open. */
    val inlineHint: Boolean = true,
    /** Put apps you opened after typing something first next time. */
    val learnFromPicks: Boolean = true,
    /** Allow typos and initials ("telegarm", "ytm"). */
    val fuzzySearch: Boolean = true,
    /** Apps shown in search results: rows of [drawerColumns]. */
    val searchAppRows: Int = 2,

    // ---- Gestures
    val swipeUp: GestureAction = GestureAction.OPEN_DRAWER,
    val swipeDown: GestureAction = GestureAction.NOTIFICATIONS,
    val doubleTap: GestureAction = GestureAction.NOTHING,
    val longPress: GestureAction = GestureAction.HOME_MENU,

    // ---- Feel
    val haptics: Boolean = true,
    val animationSpeed: AnimationSpeed = AnimationSpeed.NORMAL,
    /** Apps zoom open from their icon (off: the system's default animation). */
    val openAppAnimation: Boolean = true,
) {
    /** Label to show for an app: your own name if you gave it one. */
    fun labelFor(key: String, original: String): String = customLabels[key]?.takeIf { it.isNotBlank() } ?: original

    /** Animation durations multiply by this (0 = no animation). */
    val animationScale: Float
        get() = when (animationSpeed) {
            AnimationSpeed.OFF -> 0f
            AnimationSpeed.FAST -> 0.6f
            AnimationSpeed.NORMAL -> 1f
            AnimationSpeed.SLOW -> 1.6f
        }

    /** Keeps numbers within what the UI can show (protects against odd backups). */
    fun sanitized(): LauncherSettings = copy(
        textScale = textScale.coerceIn(0.8f, 1.4f),
        iconScale = iconScale.coerceIn(0.7f, 1.35f),
        homeColumns = homeColumns.coerceIn(3, 7),
        homeRows = homeRows.coerceIn(3, 8),
        wallpaperDim = wallpaperDim.coerceIn(0f, 0.7f),
        searchBarOpacity = searchBarOpacity.coerceIn(0f, 1f),
        frequentCount = frequentCount.coerceIn(3, 7),
        dockSize = dockSize.coerceIn(3, 7),
        dockOpacity = dockOpacity.coerceIn(0f, 1f),
        drawerColumns = drawerColumns.coerceIn(3, 7),
        drawerOpacity = drawerOpacity.coerceIn(0.3f, 1f),
        folderColumns = folderColumns.coerceIn(3, 5),
        searchAppRows = searchAppRows.coerceIn(1, 4),
        searchBarHint = searchBarHint.take(60),
        customSearchUrl = customSearchUrl.take(500),
    )
}
