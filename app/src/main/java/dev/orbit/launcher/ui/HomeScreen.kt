package dev.orbit.launcher.ui

import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.orbit.launcher.Actions
import dev.orbit.launcher.launcherApp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.HomeLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import dev.orbit.launcher.data.DragSource
import dev.orbit.launcher.data.DropTarget
import dev.orbit.launcher.data.Prefs
import dev.orbit.launcher.data.LauncherSettings
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    drawer: DrawerState,
    heightPx: Float,
    settings: LauncherSettings,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val dragTotal = remember { floatArrayOf(0f) }
    // Don't react to touches that fall through the open drawer.
    val interactive by remember { derivedStateOf { drawer.progress < 1f } }

    Box(
        modifier
            .fillMaxSize()
            // Swipe up anywhere: drawer follows your finger. Swipe down: notification shade.
            .draggable(
                enabled = interactive,
                orientation = Orientation.Vertical,
                state = rememberDraggableState { dy ->
                    dragTotal[0] += dy
                    drawer.dragBy(-dy / heightPx)
                },
                onDragStarted = { dragTotal[0] = 0f },
                onDragStopped = { velocity ->
                    if (drawer.progress <= 0.01f && dragTotal[0] > 60f && settings.swipeDownNotifications) {
                        Actions.expandNotifications(context)
                    }
                    drawer.settle(-velocity / heightPx, openThreshold = 0.25f)
                },
            )
            .combinedClickable(
                interactionSource = null,
                indication = null,
                enabled = interactive,
                onClick = {},
                onLongClick = { menuOpen = true },
            )
            .systemBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize().padding(bottom = 12.dp)) {
            if (settings.showDate) {
                AtAGlance(Modifier.padding(start = 24.dp, top = 40.dp, bottom = 8.dp))
            } else {
                Spacer(Modifier.height(24.dp))
            }
            HomeGrid(settings, Modifier.weight(1f).fillMaxWidth())
            if (settings.fixedRow) Dock(settings) else DockGone()
            if (settings.frequentRow) FrequentRow(settings)
            Spacer(Modifier.height(8.dp))
            SearchPill(onOpenSearch)
        }

        RemoveZone(Modifier.align(Alignment.TopCenter).padding(top = 16.dp))

        Box(Modifier.align(Alignment.Center)) {
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Wallpaper & style") },
                    leadingIcon = { Icon(Icons.Outlined.Palette, null) },
                    onClick = { menuOpen = false; Actions.openWallpaperPicker(context) },
                )
                DropdownMenuItem(
                    text = { Text("Home settings") },
                    leadingIcon = { Icon(Icons.Outlined.Settings, null) },
                    onClick = { menuOpen = false; Actions.openLauncherSettings(context) },
                )
            }
        }
    }
}

/** Pixel's "At a Glance": today's date, tap for your calendar. */
@Composable
private fun AtAGlance(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000 - value % 60_000)
            value = System.currentTimeMillis()
        }
    }
    val text = remember(now) {
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMMd")
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(now))
    }
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall.copy(
            color = Color.White,
            shadow = Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 10f),
        ),
        modifier = modifier
            .clip(CircleShape)
            .clickable { Actions.openCalendar(context) }
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** Home grid + dock + folders, minus uninstalled apps. */
@Composable
private fun rememberLayout(): Pair<HomeLayout, Map<String, AppEntry>> {
    val controller = LocalController.current
    val apps by controller.repo.apps.collectAsState()
    val home by controller.prefs.home.collectAsState()
    val dock by controller.prefs.dock.collectAsState()
    val folders by controller.prefs.folders.collectAsState()
    val byKey = remember(apps) { apps.associateBy { it.key } }
    val layout = remember(home, dock, folders, apps) { controller.layoutOf(home, dock, folders, apps) }
    return layout to byKey
}

@Composable
private fun Dock(settings: LauncherSettings) {
    val drag = LocalDrag.current
    val (layout, byKey) = rememberLayout()
    val dock = layout.dock
    SideEffect { drag.dockCount = dock.size }
    val hover = if (drag.active) drag.targetAt(drag.position) else null
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                if (hover is DropTarget.DockSlot && !hover.merge) Color.White.copy(alpha = 0.18f) else Color.Transparent
            )
            .onGloballyPositioned { drag.dockBounds = it.boundsInWindow() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dock.forEachIndexed { index, key ->
            val mergeHere = hover is DropTarget.DockSlot && hover.merge && hover.index == index
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                key(key) {
                    if (HomeLayout.isFolder(key)) {
                        layout.folders[key]?.let { folder ->
                            FolderIcon(
                                id = key, folder = folder, apps = byKey, themed = settings.themedIcons,
                                source = DragSource.Dock(index), iconSize = 56.dp, showLabel = false, hovered = mergeHere,
                            )
                        }
                    } else {
                        byKey[key]?.let { app ->
                            MergeRing(visible = mergeHere, size = 64.dp)
                            AppGridItem(
                                app = app,
                                themed = settings.themedIcons,
                                iconSize = 56.dp,
                                showLabel = false,
                                source = DragSource.Dock(index),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** With the fixed row turned off there's nothing to drop onto at the bottom. */
@Composable
private fun DockGone() {
    val drag = LocalDrag.current
    SideEffect {
        drag.dockBounds = null
        drag.dockCount = 0
    }
}

/**
 * The bottom row: your most-used apps, recomputed each time you come back to the home screen
 * (never while you're looking at it). Apps already in the fixed row aren't repeated here.
 */
@Composable
private fun FrequentRow(settings: LauncherSettings) {
    val frequent = LocalContext.current.launcherApp.frequent
    val (layout, byKey) = rememberLayout()
    val fixed = remember(layout, settings.fixedRow) {
        if (!settings.fixedRow) emptySet()
        else layout.dock.flatMapTo(HashSet()) { k -> layout.folders[k]?.apps ?: listOf(k) }
    }
    val row by frequent.row.collectAsState()
    val appsLoaded = byKey.isNotEmpty()

    // Back on the home screen (after using an app): pick again.
    LifecycleResumeEffect(fixed, appsLoaded) {
        frequent.refresh(fixed, Prefs.MAX_DOCK)
        onPauseOrDispose { }
    }

    val shown = row.mapNotNull(byKey::get).filter { it.key !in fixed }
    if (shown.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .heightIn(min = 72.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEach { app ->
            key(app.key) {
                // Behaves like the app drawer: tap opens, drag to put it on the home screen or fixed row.
                AppGridItem(
                    app = app,
                    themed = settings.themedIcons,
                    iconSize = 56.dp,
                    showLabel = false,
                    source = DragSource.Drawer,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        repeat(Prefs.MAX_DOCK - shown.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** The app grid on the home screen. Long-press an icon and drag to move it; drop it on another app for a folder. */
@Composable
private fun HomeGrid(settings: LauncherSettings, modifier: Modifier = Modifier) {
    val drag = LocalDrag.current
    val (layout, byKey) = rememberLayout()
    val columns = settings.columns
    SideEffect { drag.homeColumns = columns }
    val hover = if (drag.active) drag.targetAt(drag.position) else null
    val highlight = Color.White.copy(alpha = 0.18f)

    Column(
        modifier
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .onGloballyPositioned { drag.homeBounds = it.boundsInWindow() },
    ) {
        for (row in 0 until Prefs.HOME_ROWS) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                for (col in 0 until columns) {
                    val cell = row * Prefs.HOME_STRIDE + col
                    val hoverCell = hover as? DropTarget.HomeCell
                    val here = hoverCell?.cell == cell
                    val itemKey = layout.home[cell]
                    val mergeHere = here && hoverCell.merge && itemKey != null
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(2.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (here && !mergeHere) highlight else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (itemKey != null) key(itemKey) {
                            if (HomeLayout.isFolder(itemKey)) {
                                layout.folders[itemKey]?.let { folder ->
                                    FolderIcon(
                                        id = itemKey, folder = folder, apps = byKey, themed = settings.themedIcons,
                                        source = DragSource.Home(cell), hovered = mergeHere,
                                    )
                                }
                            } else {
                                byKey[itemKey]?.let { app ->
                                    Box(contentAlignment = Alignment.TopCenter) {
                                        MergeRing(visible = mergeHere, size = 64.dp, Modifier.padding(top = 2.dp))
                                        AppGridItem(
                                            app = app,
                                            themed = settings.themedIcons,
                                            onWallpaper = true,
                                            source = DragSource.Home(cell),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The circle that appears behind an app while you hold another app over it: "drop to make a folder". */
@Composable
private fun MergeRing(visible: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val scale by animateFloatAsState(if (visible) 1f else 0.6f, label = "merge-ring")
    val alpha by animateFloatAsState(if (visible) 1f else 0f, label = "merge-ring-alpha")
    Box(
        modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha }
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)),
    )
}

/** Appears at the top while you drag an app from the home screen or dock. */
@Composable
private fun RemoveZone(modifier: Modifier = Modifier) {
    val drag = LocalDrag.current
    val visible = drag.active && drag.source !is DragSource.Drawer
    DisposableEffect(visible) {
        if (!visible) drag.removeBounds = null
        onDispose { drag.removeBounds = null }
    }
    if (!visible) return
    val hovering = drag.targetAt(drag.position) == DropTarget.Remove
    Surface(
        shape = CircleShape,
        color = if (hovering) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (hovering) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
        modifier = modifier.onGloballyPositioned { drag.removeBounds = it.boundsInWindow() },
    ) {
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Close, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Remove", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The pill at the bottom of the home screen. Opens the drawer with the keyboard up. */
@Composable
private fun SearchPill(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(56.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 20.dp)) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Text(
                "Search apps, contacts, web",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
