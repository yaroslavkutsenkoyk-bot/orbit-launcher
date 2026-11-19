package dev.orbit.launcher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.orbit.launcher.data.Folder
import dev.orbit.launcher.data.GlanceAlign
import dev.orbit.launcher.launcherApp
import dev.orbit.launcher.ui.AppIcon
import dev.orbit.launcher.ui.AppLabel
import dev.orbit.launcher.ui.FolderPreview
import dev.orbit.launcher.ui.LocalSettings
import dev.orbit.launcher.ui.barShape
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A small home screen drawn with your current settings — colours, font, icon shape and size,
 * labels, folder style, search bar — so you can see a change before going back home.
 */
@Composable
fun LivePreview() {
    val context = LocalContext.current
    val s = LocalSettings.current
    val apps by context.launcherApp.apps.apps.collectAsStateWithLifecycle()
    val counts by context.launcherApp.prefs.launchCounts.collectAsStateWithLifecycle()
    // Your most-used apps make the preview feel like your own phone.
    val sample = remember(apps, counts) {
        apps.sortedByDescending { counts[it.key] ?: 0 }.take(8)
    }
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val c = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(28.dp))
            // Stand-in wallpaper in your colours.
            .background(Brush.linearGradient(listOf(c.primary, c.tertiary, c.secondaryContainer)))
            .background(Color.Black.copy(alpha = s.wallpaperDim)),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            val center = s.glanceAlign == GlanceAlign.CENTER
            Text(
                SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date()),
                style = MaterialTheme.typography.titleLarge.copy(color = Color.White, shadow = Shadow(Color.Black.copy(alpha = 0.4f), blurRadius = 8f)),
                modifier = if (center) Modifier.align(Alignment.CenterHorizontally) else Modifier,
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                sample.take(3).forEach { app ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(app, 48.dp * s.iconScale, s.themedIcons)
                        if (s.homeLabels) AppLabel(app.label, onWallpaper = true)
                    }
                }
                if (sample.size >= 5) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        FolderPreview(Folder("Folder", sample.drop(3).take(4).map { it.key }), byKey, 48.dp * s.iconScale, s.themedIcons)
                        if (s.homeLabels) AppLabel("Folder", onWallpaper = true)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (s.homeSearchBar) {
                Surface(
                    shape = barShape(s.searchBarShape),
                    color = c.surfaceContainerHigh.copy(alpha = s.searchBarOpacity),
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp)) {
                        Icon(Icons.Rounded.Search, null, tint = c.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            s.searchBarHint.ifBlank { "Search apps, contacts, web" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
