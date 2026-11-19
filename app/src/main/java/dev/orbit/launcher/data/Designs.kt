package dev.orbit.launcher.data

/**
 * Complete looks you can apply in one tap. Each only changes appearance (colours, shapes, sizes,
 * see-through-ness); your apps, folders, search and gesture settings are left alone, and every
 * option can still be changed afterwards.
 */
object Designs {
    data class Design(
        val id: String,
        val name: String,
        val description: String,
        val transform: (LauncherSettings) -> LauncherSettings,
    )

    val all = listOf(
        Design("default", "Default", "Orbit as it first came — undoes every look change, keeps your apps and settings") {
            it.withDefaultLook()
        },
        Design("pixel", "Pixel", "Wallpaper colours, round icons, pill search bar — like a Pixel phone") {
            it.copy(
                colorSource = ColorSource.WALLPAPER, paletteStyle = PaletteStyle.TONAL_SPOT, contrast = Contrast.STANDARD,
                pureBlack = false, font = FontChoice.SYSTEM, iconShape = IconShape.SYSTEM, iconScale = 1f,
                labelSize = LabelSize.MEDIUM, homeLabels = true, drawerLabels = true,
                searchBarShape = BarShape.PILL, searchBarOpacity = 0.92f, dockBackground = false,
                drawerOpacity = 1f, drawerBlur = false, folderStyle = FolderStyle.GRID, folderColor = FolderColor.SURFACE,
                wallpaperDim = 0f, glanceAlign = GlanceAlign.START, glanceSize = GlanceSize.MEDIUM,
            )
        },
        Design("glass", "Glass", "See-through drawer and folders over a blurred wallpaper") {
            it.copy(
                iconShape = IconShape.SQUIRCLE, searchBarShape = BarShape.PILL, searchBarOpacity = 0.45f,
                dockBackground = true, dockOpacity = 0.18f, drawerOpacity = 0.55f, drawerBlur = true,
                folderColor = FolderColor.TINTED_GLASS, wallpaperDim = 0.1f,
            )
        },
        Design("minimal", "Minimal", "No labels, monochrome colours, quiet and clean") {
            it.copy(
                paletteStyle = PaletteStyle.MONOCHROME, iconShape = IconShape.CIRCLE, themedIcons = true,
                homeLabels = false, dockLabels = false, drawerLabels = true, labelSize = LabelSize.SMALL,
                searchBarShape = BarShape.PILL, searchBarOpacity = 0.6f, dockBackground = false,
                glanceAlign = GlanceAlign.CENTER, glanceSize = GlanceSize.LARGE, showClock = true,
                folderStyle = FolderStyle.STACK, font = FontChoice.LIGHT,
            )
        },
        Design("amoled", "Black", "Pure black everything — easy on OLED batteries and eyes at night") {
            it.copy(
                themeMode = ThemeMode.DARK, pureBlack = true, paletteStyle = PaletteStyle.NEUTRAL,
                drawerOpacity = 1f, drawerBlur = false, searchBarOpacity = 1f, folderColor = FolderColor.SURFACE,
                wallpaperDim = 0.35f,
            )
        },
        Design("bold", "Bold", "Vivid colours, bigger squircle icons, chunky text") {
            it.copy(
                paletteStyle = PaletteStyle.VIBRANT, iconShape = IconShape.SQUIRCLE, iconScale = 1.15f,
                labelSize = LabelSize.LARGE, font = FontChoice.MEDIUM, textScale = 1.05f, contrast = Contrast.MEDIUM,
                searchBarShape = BarShape.ROUNDED, folderColor = FolderColor.ACCENT, dockBackground = true, dockOpacity = 0.35f,
                glanceSize = GlanceSize.LARGE,
            )
        },
        Design("classic", "Classic", "Rounded-square icons, rounded search bar, four columns") {
            it.copy(
                iconShape = IconShape.ROUNDED_SQUARE, homeColumns = 4, drawerColumns = 4, iconScale = 1.05f,
                searchBarShape = BarShape.ROUNDED, dockBackground = true, dockOpacity = 0.3f, folderStyle = FolderStyle.GRID,
                paletteStyle = PaletteStyle.TONAL_SPOT, font = FontChoice.SANS,
            )
        },
        Design("playful", "Playful", "Rainbow colours, pebble icons and a casual font") {
            it.copy(
                paletteStyle = PaletteStyle.FRUIT_SALAD, iconShape = IconShape.PEBBLE, font = FontChoice.CASUAL,
                searchBarShape = BarShape.PILL, folderColor = FolderColor.ACCENT, folderStyle = FolderStyle.STACK,
            )
        },
        Design("terminal", "Terminal", "Monospace text, square icons, high contrast") {
            it.copy(
                font = FontChoice.MONO, iconShape = IconShape.SQUARE, contrast = Contrast.HIGH,
                paletteStyle = PaletteStyle.MONOCHROME, searchBarShape = BarShape.SQUARE, themeMode = ThemeMode.DARK,
                pureBlack = true, folderColor = FolderColor.SURFACE,
            )
        },
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }

    /** Every appearance option back to its default; layout, apps, search and gestures untouched. */
    fun LauncherSettings.withDefaultLook(): LauncherSettings {
        val d = LauncherSettings()
        return copy(
            // Colours & text
            colorSource = d.colorSource, preset = d.preset, customColor = d.customColor, paletteStyle = d.paletteStyle,
            themeMode = d.themeMode, pureBlack = d.pureBlack, contrast = d.contrast, font = d.font, textScale = d.textScale,
            // Icons & labels
            iconShape = d.iconShape, iconScale = d.iconScale, iconPack = d.iconPack, themedIcons = d.themedIcons,
            reshapeLegacyIcons = d.reshapeLegacyIcons, labelSize = d.labelSize, twoLineLabels = d.twoLineLabels,
            homeLabels = d.homeLabels, drawerLabels = d.drawerLabels, dockLabels = d.dockLabels,
            // Home screen look
            homeColumns = d.homeColumns, drawerColumns = d.drawerColumns, wallpaperDim = d.wallpaperDim,
            showClock = d.showClock, showDate = d.showDate, dateStyle = d.dateStyle, glanceAlign = d.glanceAlign, glanceSize = d.glanceSize,
            searchBarShape = d.searchBarShape, searchBarOpacity = d.searchBarOpacity,
            dockBackground = d.dockBackground, dockOpacity = d.dockOpacity,
            // Drawer & folders look
            drawerOpacity = d.drawerOpacity, drawerBlur = d.drawerBlur,
            folderStyle = d.folderStyle, folderColor = d.folderColor,
        )
    }
}
