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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.IconImage
import dev.orbit.launcher.launcherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppIcon(app: AppEntry, size: Dp, themed: Boolean, modifier: Modifier = Modifier) {
    val repo = LocalContext.current.launcherApp.apps
    val sizePx = with(LocalDensity.current) { size.roundToPx() }
    // Monochrome layers are 108dp with the glyph in the middle 72dp, so load them larger.
    val loadPx = if (themed) sizePx * 3 / 2 else sizePx
    val icon: IconImage? by produceState(repo.cachedIcon(app, loadPx, themed), app.key, loadPx, themed) {
        if (value == null) value = withContext(Dispatchers.IO) { repo.loadIcon(app, loadPx, themed) }
    }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val img = icon
        when {
            img == null -> Box(
                Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
            )
            img.isMonochrome -> Box(
                Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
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
    val bmp: ImageBitmap? by produceState<ImageBitmap?>(null, info.id, info.`package`, sizePx) {
        value = withContext(Dispatchers.IO) { repo.shortcutIcon(info, sizePx) }
    }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(b, contentDescription = null, modifier = Modifier.size(size))
        } else {
            Box(Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
        }
    }
}
