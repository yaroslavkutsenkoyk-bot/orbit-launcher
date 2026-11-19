package dev.orbit.launcher.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.orbit.launcher.Actions
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.BarPosition
import dev.orbit.launcher.data.BarShape
import dev.orbit.launcher.data.DateStyle
import dev.orbit.launcher.data.DragSource
import dev.orbit.launcher.data.DropTarget
import dev.orbit.launcher.data.GestureAction
import dev.orbit.launcher.data.GlanceAlign
import dev.orbit.launcher.data.GlanceSize
import dev.orbit.launcher.data.HomeLayout
import dev.orbit.launcher.data.LauncherSettings
import dev.orbit.launcher.data.Prefs
import dev.orbit.launcher.launcherApp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Icon size before your icon-size setting is applied. */
private val HOME_ICON = 52.dp
private val ROW_ICON = 56.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    drawer: DrawerState,
    heightPx: Float,
    settings: LauncherSettings,
    onOpenSearch: () -> Unit,
    onGesture: (GestureAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    val dragTotal = remember { floatArrayOf(0f) }
    // Don't react to touches that fall through the open drawer.
    val interactive by remember { derivedStateOf { drawer.progress < 1f } }
    // Swipe up only drags the drawer open when that's what swipe-up is set to do.
    val swipeUpOpensDrawer = settings.swipeUp == GestureAction.OPEN_DRAWER || settings.swipeUp == GestureAction.OPEN_SEARCH

    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                // "Dim wallpaper"
                if (settings.wallpaperDim > 0f) drawRect(Color.Black.copy(alpha = settings.wallpaperDim))
            }
            .draggable(
                enabled = interactive,
                orientation = Orientation.Vertical,
                state = rememberDraggableState { dy ->
                    dragTotal[0] += dy
                    if (swipeUpOpensDrawer) drawer.dragBy(-dy / heightPx)
                },
                onDragStarted = { dragTotal[0] = 0f },
                onDragStopped = { velocity ->
                    val closed = drawer.progress <= 0.01f
                    when {
                        closed && dragTotal[0] > 60f -> onGesture(settings.swipeDown)
                        !swipeUpOpensDrawer && dragTotal[0] < -60f -> onGesture(settings.swipeUp)
                    }
                    if (swipeUpOpensDrawer) drawer.settle(-velocity / heightPx, openThreshold = 0.25f)
                },
            )
            .combinedClickable(
                interactionSource = null,
                indication = null,
                enabled = interactive,
                onClick = {},
                onDoubleClick = if (settings.doubleTap != GestureAction.NOTHING) ({ onGesture(settings.doubleTap) }) else null,
                onLongClick = {
                    if (settings.longPress == GestureAction.HOME_MENU) menuOpen = true else onGesture(settings.longPress)
                },
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize().padding(bottom = 12.dp)) {
            if (settings.showDate || settings.showClock) {
                AtAGlance(settings, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 8.dp))
            } else {
                Spacer(Modifier.height(24.dp))
            }
            if (settings.homeSearchBar && settings.homeSearchPosition == BarPosition.TOP) {
                SearchPill(settings, onOpenSearch, Modifier.padding(bottom = 8.dp))
            }
            HomeGrid(settings, Modifier.weight(1f).fillMaxWidth())
            if (settings.fixedRow) Dock(settings) else DockGone()
            if (settings.frequentRow) FrequentRow(settings)
            if (settings.homeSearchBar && settings.homeSearchPosition == BarPosition.BOTTOM) {
                Spacer(Modifier.height(8.dp))
                SearchPill(settings, onOpenSearch)
            }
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

/** Pixel's "At a Glance": an optional clock, and the date (tap for your calendar). */
@Composable
private fun AtAGlance(settings: LauncherSettings, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000 - value % 60_000)
            value = System.currentTimeMillis()
        }
    }
    val locale = Locale.getDefault()
    val date = remember(now, settings.dateStyle) {
        val skeleton = when (settings.dateStyle) {
            DateStyle.FULL -> "EEEEMMMMd"
            DateStyle.SHORT -> "EEEMMMd"
            DateStyle.DAY_MONTH -> "dMMMM"
            DateStyle.NUMERIC -> "ddMMyyyy"
        }
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(Date(now))
    }
    val time = remember(now) { DateFormat.getTimeFormat(context).format(Date(now)) }
    val shadow = Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 10f)
    val (clockStyle, dateStyle) = when (settings.glanceSize) {
        GlanceSize.SMALL -> MaterialTheme.typography.displaySmall to MaterialTheme.typography.titleMedium
        GlanceSize.MEDIUM -> MaterialTheme.typography.displayMedium to MaterialTheme.typography.headlineSmall
        GlanceSize.LARGE -> MaterialTheme.typography.displayLarge to MaterialTheme.typography.headlineMedium
    }
    val center = settings.glanceAlign == GlanceAlign.CENTER
    fun TextStyle.onWallpaper() = copy(color = Color.White, shadow = shadow, textAlign = if (center) TextAlign.Center else TextAlign.Start)
    Column(modifier, horizontalAlignment = if (center) Alignment.CenterHorizontally else Alignment.Start) {
        if (settings.showClock) {
            Text(
                time,
                style = clockStyle.copy(fontWeight = FontWeight.Light).onWallpaper(),
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { Actions.openClock(context) }
                    .padding(horizontal = 8.dp),
            )
        }
        if (settings.showDate) {
            Text(
                date,
                style = dateStyle.onWallpaper(),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { Actions.openCalendar(context) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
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
    val dockSize = LocalSettings.current.dockSize
    val layout = remember(home, dock, folders, apps, dockSize) { controller.layoutOf(home, dock, folders, apps) }
    return layout to byKey
}

/** Background behind a bottom row, if you turned it on. */
private fun Modifier.rowBackground(settings: LauncherSettings, color: Color): Modifier =
    if (settings.dockBackground) background(color.copy(alpha = settings.dockOpacity), RoundedCornerShape(28.dp)) else this

@Composable
private fun Dock(settings: LauncherSettings) {
    val drag = LocalDrag.current
    val (layout, byKey) = rememberLayout()
    val size = settings.dockSize
    // Exactly `size` fixed slots; empty ones stay empty, nothing shifts.
    val slots = layout.dock.take(size)
    SideEffect { drag.dockCount = size }
    val hover = if (drag.active) drag.targetAt(drag.position) as? DropTarget.DockSlot else null
    val highlight = Color.White.copy(alpha = 0.18f)
    val cellHeight = if (settings.dockLabels) 96.dp else 76.dp
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .rowBackground(settings, MaterialTheme.colorScheme.surfaceContainerHigh)
            .onGloballyPositioned { drag.dockBounds = it.boundsInWindow() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (index in 0 until size) {
            val key = slots.getOrNull(index)?.takeIf { it != HomeLayout.EMPTY }
            val here = hover?.index == index
            val mergeHere = here && hover.merge && key != null
            Box(
                Modifier
                    .weight(1f)
                    .height(cellHeight)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (here && !mergeHere) highlight else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                if (key != null) key(key) {
                    if (HomeLayout.isFolder(key)) {
                        layout.folders[key]?.let { folder ->
                            FolderIcon(
                                id = key, folder = folder, apps = byKey, themed = settings.themedIcons,
                                source = DragSource.Dock(index), iconSize = ROW_ICON, showLabel = settings.dockLabels,
                                hovered = mergeHere,
                            )
                        }
                    } else {
                        byKey[key]?.let { app ->
                            MergeRing(visible = mergeHere, size = ROW_ICON * settings.iconScale + 8.dp)
                            AppGridItem(
                                app = app,
                                themed = settings.themedIcons,
                                iconSize = ROW_ICON,
                                showLabel = settings.dockLabels,
                                onWallpaper = !settings.dockBackground,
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
        else layout.dock.filter { it != HomeLayout.EMPTY }.flatMapTo(HashSet()) { k -> layout.folders[k]?.apps ?: listOf(k) }
    }
    val row by frequent.row.collectAsState()
    val appsLoaded = byKey.isNotEmpty()

    // Back on the home screen (after using an app): pick again.
    LifecycleResumeEffect(fixed, appsLoaded, settings.frequentCount) {
        frequent.refresh(fixed, settings.frequentCount)
        onPauseOrDispose { }
    }

    val shown = row.mapNotNull(byKey::get).filter { it.key !in fixed }.take(settings.frequentCount)
    if (shown.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .rowBackground(settings, MaterialTheme.colorScheme.surfaceContainer)
            .heightIn(min = 72.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEach { app ->
            key(app.key) {
                // Behaves like the app drawer: tap opens, drag to put it on the home screen or fixed row.
                AppGridItem(
                    app = app,
                    themed = settings.themedIcons,
                    iconSize = ROW_ICON,
                    showLabel = settings.dockLabels,
                    onWallpaper = !settings.dockBackground,
                    source = DragSource.Drawer,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        repeat(settings.frequentCount - shown.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** The app grid on the home screen. Long-press an icon and drag to move it; drop it on another app for a folder. */
@Composable
private fun HomeGrid(settings: LauncherSettings, modifier: Modifier = Modifier) {
    val drag = LocalDrag.current
    val (layout, byKey) = rememberLayout()
    val columns = settings.homeColumns
    val rows = settings.homeRows
    SideEffect {
        drag.homeColumns = columns
        drag.homeRows = rows
    }
    val hover = if (drag.active) drag.targetAt(drag.position) else null
    val highlight = Color.White.copy(alpha = 0.18f)

    Column(
        modifier
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .onGloballyPositioned { drag.homeBounds = it.boundsInWindow() },
    ) {
        for (row in 0 until rows) {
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
                                        iconSize = HOME_ICON, showLabel = settings.homeLabels,
                                    )
                                }
                            } else {
                                byKey[itemKey]?.let { app ->
                                    Box(contentAlignment = Alignment.TopCenter) {
                                        MergeRing(visible = mergeHere, size = HOME_ICON * settings.iconScale + 12.dp, Modifier.padding(top = 2.dp))
                                        AppGridItem(
                                            app = app,
                                            themed = settings.themedIcons,
                                            iconSize = HOME_ICON,
                                            showLabel = settings.homeLabels,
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

/** The shape that appears behind an app while you hold another app over it: "drop to make a folder". */
@Composable
private fun MergeRing(visible: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val scale by animateFloatAsState(if (visible) 1f else 0.6f, label = "merge-ring")
    val alpha by animateFloatAsState(if (visible) 1f else 0f, label = "merge-ring-alpha")
    Box(
        modifier
            .size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale; this.alpha = alpha }
            .clip(iconOutline())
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

/** The shape of search bars, from your setting. */
fun barShape(shape: BarShape): Shape = when (shape) {
    BarShape.PILL -> CircleShape
    BarShape.ROUNDED -> RoundedCornerShape(16.dp)
    BarShape.SQUARE -> RoundedCornerShape(4.dp)
}

/** The search bar on the home screen. Opens the drawer with the keyboard up. */
@Composable
private fun SearchPill(settings: LauncherSettings, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = barShape(settings.searchBarShape),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = settings.searchBarOpacity),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(56.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Text(
                settings.searchBarHint.ifBlank { "Search apps, contacts, web" },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
