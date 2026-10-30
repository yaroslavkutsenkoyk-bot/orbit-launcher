package dev.orbit.launcher.ui

import android.content.pm.ShortcutInfo
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.orbit.launcher.data.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app icon (+ label) that opens on tap and shows shortcuts on long-press, like Pixel. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppGridItem(
    app: AppEntry,
    themed: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 52.dp,
    showLabel: Boolean = true,
    onWallpaper: Boolean = false,
) {
    val controller = LocalController.current
    val bounds = remember { BoundsRef() }
    var menuOpen by remember { mutableStateOf(false) }

    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(
                    onClick = { controller.launchApp(app, bounds.rect) },
                    onLongClick = { menuOpen = true }, // combinedClickable already vibrates
                )
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIcon(app, iconSize, themed, Modifier.onGloballyPositioned { bounds.update(it) })
            if (showLabel) {
                Text(
                    text = app.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = if (onWallpaper) {
                        MaterialTheme.typography.bodySmall.copy(
                            color = Color.White,
                            shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 6f),
                        )
                    } else {
                        MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface)
                    },
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
                )
            }
        }
        AppMenu(app, menuOpen, onDismiss = { menuOpen = false }, bounds = bounds)
    }
}

@Composable
private fun AppMenu(app: AppEntry, expanded: Boolean, onDismiss: () -> Unit, bounds: BoundsRef) {
    val controller = LocalController.current
    val shortcuts: List<ShortcutInfo> by produceState<List<ShortcutInfo>>(emptyList(), app.key, expanded) {
        if (expanded) value = withContext(Dispatchers.IO) { controller.repo.shortcutsFor(app).take(4) }
    }
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
    ) {
        shortcuts.forEach { si ->
            DropdownMenuItem(
                text = { Text(si.shortLabel?.toString() ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { ShortcutIcon(si, 24.dp) },
                onClick = {
                    onDismiss()
                    controller.launchShortcut(si, bounds.rect)
                },
            )
        }
        if (shortcuts.isNotEmpty()) HorizontalDivider()
        DropdownMenuItem(
            text = { Text("App info") },
            leadingIcon = { Icon(Icons.Outlined.Info, null) },
            onClick = {
                onDismiss()
                controller.repo.openAppInfo(app)
            },
        )
        val inDock = remember(expanded) { controller.isInDock(app) }
        DropdownMenuItem(
            text = { Text(if (inDock) "Remove from dock" else "Add to dock") },
            leadingIcon = { Icon(Icons.Outlined.PushPin, null) },
            onClick = {
                onDismiss()
                controller.toggleDock(app)
            },
        )
        if (!app.isSystem && !app.isWork) {
            DropdownMenuItem(
                text = { Text("Uninstall") },
                leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                onClick = {
                    onDismiss()
                    controller.repo.uninstall(app)
                },
            )
        }
    }
}
