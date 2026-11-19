package dev.orbit.launcher.ui

import android.content.pm.ShortcutInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.IconShape
import dev.orbit.launcher.data.IconStyle
import dev.orbit.launcher.data.LauncherSettings
import dev.orbit.launcher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The icon style your settings ask for. */
fun LauncherSettings.iconStyle(themedOverride: Boolean? = null) = IconStyle(
    themed = themedOverride ?: themedIcons,
    shape = iconShape,
    pack = iconPack,
    reshapeLegacy = reshapeLegacyIcons,
)

/** The outline icons and folders use (a circle when icons keep their own shape). */
@Composable
fun iconOutline() = IconShapes.composeShape(LocalSettings.current.iconShape.let { if (it == IconShape.SYSTEM) IconShape.CIRCLE else it })

/** [size] is the final size; callers apply your icon-size setting. */
@Composable
fun AppIcon(app: AppEntry, size: Dp, themed: Boolean, modifier: Modifier = Modifier) {
    val repo = LocalContext.current.launcherApp.apps
    val settings = LocalSettings.current
    val style = settings.iconStyle(themed)
    val sizePx = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(1)
    // Monochrome layers are 108dp with the glyph in the middle 72dp, so load them larger.
    val loadPx = if (style.themed) sizePx * 3 / 2 else sizePx
    // State is created per app and style: a reused slot never shows the previous app's icon.
    val state = remember(app.key, loadPx, style) { mutableStateOf(repo.cachedIcon(app, loadPx, style)) }
    LaunchedEffect(state) {
        if (state.value == null) state.value = withContext(Dispatchers.IO) { repo.loadIcon(app, loadPx, style) }
    }
    val icon by state
    val outline = iconOutline()
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val img = icon
        when {
            img == null -> Box(Modifier.size(size).clip(outline).background(MaterialTheme.colorScheme.surfaceVariant))
            img.isMonochrome -> Box(
                Modifier.size(size).clip(outline).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = img.bitmap,
                    contentDescription = null,
                    modifier = Modifier.requiredSize(size * 1.5f),
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimaryContainer),
                )
            }
            else -> Image(img.bitmap, contentDescription = null, modifier = Modifier.size(size))
        }
    }
}

@Composable
fun ShortcutIcon(info: ShortcutInfo, size: Dp, modifier: Modifier = Modifier) {
    val repo = LocalContext.current.launcherApp.apps
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    val state = remember(info.`package`, info.id, info.userHandle, sizePx) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(state) { state.value = withContext(Dispatchers.IO) { repo.shortcutIcon(info, sizePx) } }
    val bmp: ImageBitmap? by state
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(b, contentDescription = null, modifier = Modifier.size(size))
        } else {
            Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
        }
    }
}
