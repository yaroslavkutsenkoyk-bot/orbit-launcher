package dev.orbit.launcher.ui

import android.content.pm.ShortcutInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddToHomeScreen
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.LayoutCoordinates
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
import dev.orbit.launcher.data.DragSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** An app icon (+ label) that opens on tap and shows shortcuts on long-press, like Pixel. */
@Composable
fun AppGridItem(
    app: AppEntry,
    themed: Boolean,
    modifier: Modifier = Modifier,
    iconSize: Dp = 52.dp,
    showLabel: Boolean = true,
    onWallpaper: Boolean = false,
    source: DragSource = DragSource.Drawer,
) {
    val controller = LocalController.current
    val drag = LocalDrag.current
    val bounds = remember { BoundsRef() }
    var menuOpen by remember { mutableStateOf(false) }
    val token = remember { Any() }
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val latestSource by rememberUpdatedState(source)

    // If this icon disappears mid-drag (app uninstalled...), don't leave a ghost on screen.
    DisposableEffect(Unit) { onDispose { drag.cancel(token) } }

    // The icon you're dragging off the home screen or dock leaves an empty spot behind.
    val hidden = source !is DragSource.Drawer && drag.isOwnedBy(token) && drag.active
    var lifted by remember { mutableStateOf(false) }
    val lift by animateFloatAsState(if (lifted) 1.12f else 1f, label = "lift")
    val haptics = LocalHapticFeedback.current
    val interactions = remember { MutableInteractionSource() }

    fun window(local: Offset): Offset = coords[0]?.takeIf { it.isAttached }?.localToWindow(local) ?: local

    Box(modifier.alpha(if (hidden) 0f else 1f)) {
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { scaleX = lift; scaleY = lift }
                .clip(RoundedCornerShape(16.dp))
                .indication(interactions, ripple())
                .onGloballyPositioned { coords[0] = it }
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    onClick(label = "Open") { controller.launchApp(app, bounds.rect); true }
                    onLongClick(label = "More options") { menuOpen = true; true }
                }
                // Tap opens; long-press then move drags; long-press and let go shows the menu.
                .appIconGestures(
                    key = app.key,
                    interactionSource = interactions,
                    onTap = { controller.launchApp(app, bounds.rect) },
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        lifted = true
                    },
                    onMenu = {
                        lifted = false
                        menuOpen = true
                    },
                    onDragStart = { local ->
                        lifted = false
                        drag.start(token, DragItem.App(app), latestSource, window(local))
                    },
                    onDrag = { local -> if (drag.isOwnedBy(token)) drag.position = window(local) },
                    onDragEnd = { drag.finish(token) },
                    onCancel = {
                        lifted = false
                        drag.cancel(token)
                    },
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
        AppMenu(app, menuOpen, onDismiss = { menuOpen = false }, bounds = bounds, source = source)
    }
}

@Composable
private fun AppMenu(app: AppEntry, expanded: Boolean, onDismiss: () -> Unit, bounds: BoundsRef, source: DragSource) {
    val controller = LocalController.current
    val shortcuts: List<ShortcutInfo> by produceState<List<ShortcutInfo>>(emptyList(), app.key, expanded) {
        value = emptyList()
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
        val onHome = remember(expanded) { controller.isOnHome(app) }
        if (source is DragSource.Folder) {
            DropdownMenuItem(
                text = { Text("Remove from folder") },
                leadingIcon = { Icon(Icons.Outlined.Close, null) },
                onClick = {
                    onDismiss()
                    controller.removeFromFolder(app, source.id)
                },
            )
        } else if (source is DragSource.Home || (source is DragSource.Drawer && onHome)) {
            DropdownMenuItem(
                text = { Text("Remove from home screen") },
                leadingIcon = { Icon(Icons.Outlined.Close, null) },
                onClick = {
                    onDismiss()
                    controller.removeFromHome(app)
                },
            )
        } else if (source is DragSource.Drawer) {
            DropdownMenuItem(
                text = { Text("Add to home screen") },
                leadingIcon = { Icon(Icons.Outlined.AddToHomeScreen, null) },
                onClick = {
                    onDismiss()
                    controller.addToHome(app)
                },
            )
        }
        val inDock = remember(expanded) { controller.isInDock(app) }
        if (controller.prefs.settings.value.fixedRow) {
            DropdownMenuItem(
                text = { Text(if (inDock) "Remove from fixed row" else "Add to fixed row") },
                leadingIcon = { Icon(Icons.Outlined.PushPin, null) },
                onClick = {
                    onDismiss()
                    controller.toggleDock(app)
                },
            )
        }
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
