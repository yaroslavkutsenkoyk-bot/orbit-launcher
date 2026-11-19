package dev.orbit.launcher.ui

import android.content.Context
import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.DynamicScheme
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import dev.orbit.launcher.data.ColorSource
import dev.orbit.launcher.data.Contrast
import dev.orbit.launcher.data.FontChoice
import dev.orbit.launcher.data.LauncherSettings
import dev.orbit.launcher.data.PaletteStyle
import dev.orbit.launcher.data.ThemeMode
import dev.orbit.launcher.launcherApp

/** The current settings, available to every screen. */
val LocalSettings = staticCompositionLocalOf { LauncherSettings() }

/**
 * Orbit's look: colours from your wallpaper, a preset or your own colour, turned into a full
 * Material You scheme in the style you picked; plus your font and text size.
 */
@Composable
fun OrbitTheme(settingsOverride: LauncherSettings? = null, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val saved by context.launcherApp.prefs.settings.collectAsStateWithLifecycle()
    val settings = settingsOverride ?: saved
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val scheme = remember(
        settings.colorSource, settings.preset, settings.customColor, settings.paletteStyle,
        settings.contrast, settings.pureBlack, dark,
    ) { colorSchemeFor(context, settings, dark) }
    val typography = remember(settings.font, settings.textScale) { typographyFor(settings.font, settings.textScale) }
    CompositionLocalProvider(LocalSettings provides settings) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}

// ------------------------------------------------------------------------------- colours

/** Ready-made colours for the "Preset" colour source. */
object ColorPresets {
    data class Preset(val id: String, val name: String, val seed: Int)

    val all = listOf(
        Preset("ocean", "Ocean", 0xFF1E6FD9.toInt()),
        Preset("sky", "Sky", 0xFF29B6F6.toInt()),
        Preset("mint", "Mint", 0xFF26A69A.toInt()),
        Preset("forest", "Forest", 0xFF2E7D32.toInt()),
        Preset("lime", "Lime", 0xFF9CCC65.toInt()),
        Preset("sand", "Sand", 0xFFC0A062.toInt()),
        Preset("amber", "Amber", 0xFFFFB300.toInt()),
        Preset("sunset", "Sunset", 0xFFF4511E.toInt()),
        Preset("cherry", "Cherry", 0xFFC62828.toInt()),
        Preset("rose", "Rose", 0xFFD81B60.toInt()),
        Preset("grape", "Grape", 0xFF8E24AA.toInt()),
        Preset("lavender", "Lavender", 0xFF7E57C2.toInt()),
        Preset("slate", "Slate", 0xFF607D8B.toInt()),
        Preset("cocoa", "Cocoa", 0xFF6D4C41.toInt()),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all.first()
}

/** The colour everything is built from, for the current colour source. */
fun seedColor(context: Context, s: LauncherSettings): Int = when (s.colorSource) {
    ColorSource.WALLPAPER -> context.getColor(android.R.color.system_accent1_500)
    ColorSource.PRESET -> ColorPresets.byId(s.preset).seed
    ColorSource.CUSTOM -> s.customColor
}

fun colorSchemeFor(context: Context, s: LauncherSettings, dark: Boolean): ColorScheme {
    // Wallpaper colours in the default style: use exactly what the rest of the phone uses.
    val base = if (s.colorSource == ColorSource.WALLPAPER && s.paletteStyle == PaletteStyle.TONAL_SPOT && s.contrast == Contrast.STANDARD) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        schemeFromSeed(seedColor(context, s), s.paletteStyle, dark, s.contrast)
    }
    return if (dark && s.pureBlack) base.blackened() else base
}

fun schemeFromSeed(seed: Int, style: PaletteStyle, dark: Boolean, contrast: Contrast): ColorScheme {
    val hct = Hct.fromInt(seed)
    val level = when (contrast) {
        Contrast.STANDARD -> 0.0
        Contrast.MEDIUM -> 0.5
        Contrast.HIGH -> 1.0
    }
    val ds: DynamicScheme = when (style) {
        PaletteStyle.TONAL_SPOT -> SchemeTonalSpot(hct, dark, level)
        PaletteStyle.NEUTRAL -> SchemeNeutral(hct, dark, level)
        PaletteStyle.VIBRANT -> SchemeVibrant(hct, dark, level)
        PaletteStyle.EXPRESSIVE -> SchemeExpressive(hct, dark, level)
        PaletteStyle.RAINBOW -> SchemeRainbow(hct, dark, level)
        PaletteStyle.FRUIT_SALAD -> SchemeFruitSalad(hct, dark, level)
        PaletteStyle.MONOCHROME -> SchemeMonochrome(hct, dark, level)
        PaletteStyle.FIDELITY -> SchemeFidelity(hct, dark, level)
        PaletteStyle.CONTENT -> SchemeContent(hct, dark, level)
    }
    val m = MaterialDynamicColors()
    fun c(dc: com.materialkolor.dynamiccolor.DynamicColor) = Color(dc.getArgb(ds))
    return lightColorScheme(
        primary = c(m.primary()), onPrimary = c(m.onPrimary()),
        primaryContainer = c(m.primaryContainer()), onPrimaryContainer = c(m.onPrimaryContainer()),
        inversePrimary = c(m.inversePrimary()),
        secondary = c(m.secondary()), onSecondary = c(m.onSecondary()),
        secondaryContainer = c(m.secondaryContainer()), onSecondaryContainer = c(m.onSecondaryContainer()),
        tertiary = c(m.tertiary()), onTertiary = c(m.onTertiary()),
        tertiaryContainer = c(m.tertiaryContainer()), onTertiaryContainer = c(m.onTertiaryContainer()),
        background = c(m.background()), onBackground = c(m.onBackground()),
        surface = c(m.surface()), onSurface = c(m.onSurface()),
        surfaceVariant = c(m.surfaceVariant()), onSurfaceVariant = c(m.onSurfaceVariant()),
        surfaceTint = c(m.surfaceTint()),
        inverseSurface = c(m.inverseSurface()), inverseOnSurface = c(m.inverseOnSurface()),
        error = c(m.error()), onError = c(m.onError()),
        errorContainer = c(m.errorContainer()), onErrorContainer = c(m.onErrorContainer()),
        outline = c(m.outline()), outlineVariant = c(m.outlineVariant()),
        scrim = c(m.scrim()),
        surfaceBright = c(m.surfaceBright()), surfaceDim = c(m.surfaceDim()),
        surfaceContainer = c(m.surfaceContainer()),
        surfaceContainerHigh = c(m.surfaceContainerHigh()),
        surfaceContainerHighest = c(m.surfaceContainerHighest()),
        surfaceContainerLow = c(m.surfaceContainerLow()),
        surfaceContainerLowest = c(m.surfaceContainerLowest()),
    )
}

/** Pure black backgrounds; containers step up in near-black greys so cards still stand out. */
private fun ColorScheme.blackened() = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF111111),
    surfaceContainerHigh = Color(0xFF191919),
    surfaceContainerHighest = Color(0xFF222222),
    surfaceBright = Color(0xFF2A2A2A),
)

// ---------------------------------------------------------------------------------- text

fun fontFamilyFor(font: FontChoice): FontFamily = when (font) {
    FontChoice.SYSTEM -> FontFamily.Default
    FontChoice.SANS -> FontFamily.SansSerif
    FontChoice.SERIF -> FontFamily.Serif
    FontChoice.MONO -> FontFamily.Monospace
    FontChoice.CURSIVE -> FontFamily.Cursive
    FontChoice.CONDENSED -> FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
    FontChoice.LIGHT -> FontFamily(Typeface.create("sans-serif-light", Typeface.NORMAL))
    FontChoice.MEDIUM -> FontFamily(Typeface.create("sans-serif-medium", Typeface.NORMAL))
    FontChoice.CASUAL -> FontFamily(Typeface.create("casual", Typeface.NORMAL))
}

fun typographyFor(font: FontChoice, scale: Float): Typography {
    val family = fontFamilyFor(font)
    fun TextUnit.scaled() = if (isSpecified) this * scale else this
    fun TextStyle.adjust() = copy(
        fontFamily = if (font == FontChoice.SYSTEM) fontFamily else family,
        fontSize = fontSize.scaled(),
        lineHeight = lineHeight.scaled(),
    )
    val t = Typography()
    return Typography(
        displayLarge = t.displayLarge.adjust(), displayMedium = t.displayMedium.adjust(), displaySmall = t.displaySmall.adjust(),
        headlineLarge = t.headlineLarge.adjust(), headlineMedium = t.headlineMedium.adjust(), headlineSmall = t.headlineSmall.adjust(),
        titleLarge = t.titleLarge.adjust(), titleMedium = t.titleMedium.adjust(), titleSmall = t.titleSmall.adjust(),
        bodyLarge = t.bodyLarge.adjust(), bodyMedium = t.bodyMedium.adjust(), bodySmall = t.bodySmall.adjust(),
        labelLarge = t.labelLarge.adjust(), labelMedium = t.labelMedium.adjust(), labelSmall = t.labelSmall.adjust(),
    )
}
