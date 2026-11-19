package dev.orbit.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.DragSource
import dev.orbit.launcher.data.Folder
import dev.orbit.launcher.data.FolderColor
import dev.orbit.launcher.data.FolderStyle

/**
 * Which folder is open, and how far its open animation has got (0 = the folder icon, 1 = fully open).
 * Folder icons report where they are on screen, so the open folder can grow out of its icon and
 * shrink back into it.
 */
@Stable
class FolderState {
    /** The folder shown, including while it's closing. */
    var openId by mutableStateOf<String?>(null)
        private set
    /** True while opening/open, false while closing. */
    var isOpen by mutableStateOf(false)
        private set
    var renaming by mutableStateOf(false)
        private set
    /** Bumped to skip the close animation (e.g. after launching an app from the folder). */
    var snapClose by mutableStateOf(0)
        private set

    val progress = Animatable(0f)

    /** Where each folder icon is, in window coordinates. */
    val iconBounds = HashMap<String, Rect>()

    fun open(id: String, rename: Boolean = false) {
        openId = id
        isOpen = true
        renaming = rename
    }

    fun close(animate: Boolean = true) {
        if (openId == null) return
        isOpen = false
        renaming = false
        if (!animate) snapClose++
    }

    /** Called by the overlay when the close animation has finished. */
    internal fun closed() {
        openId = null
    }
}

val LocalFolders = staticCompositionLocalOf<FolderState> { error("No FolderState") }

/** The 2×2 preview of a folder's first apps, inside a soft circle. */
@Composable
fun FolderPreview(folder: Folder, apps: Map<String, AppEntry>, size: Dp, themed: Boolean, modifier: Modifier = Modifier) {
    val settings = LocalSettings.current
    val shown = folder.apps.mapNotNull(apps::get)
    Box(
        modifier
            .size(size)
            .clip(iconOutline())
            .background(folderColor(settings.folderColor, preview = true)),
        contentAlignment = Alignment.Center,
    ) {
        when (settings.folderStyle) {
            FolderStyle.GRID -> {
                val mini = size * 0.36f
                Column(verticalArrangement = Arrangement.spacedBy(size * 0.04f)) {
                    shown.take(4).chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(size * 0.04f)) {
                            row.forEach { AppIcon(it, mini, themed) }
                            if (row.size == 1) Spacer(Modifier.size(mini))
                        }
                    }
                }
            }
            FolderStyle.STACK -> {
                // Up to three icons fanned out, the first on top.
                val mini = size * 0.5f
                Box(Modifier.size(size), contentAlignment = Alignment.Center) {
                    shown.take(3).reversed().forEachIndexed { i, app ->
                        val step = (shown.take(3).size - 1 - i)
                        AppIcon(
                            app, mini, themed,
                            Modifier.graphicsLayer {
                                translationX = (step - 1) * size.toPx() * 0.12f
                                translationY = (step - 1) * size.toPx() * -0.06f
                                rotationZ = (step - 1) * 8f
                            },
                        )
                    }
                }
            }
            FolderStyle.FIRST_APP -> {
                shown.firstOrNull()?.let { AppIcon(it, size * 0.62f, themed) }
            }
        }
    }
}

/** Background of folders: the preview circle and the open panel. */
@Composable
fun folderColor(choice: FolderColor, preview: Boolean): Color {
    val c = MaterialTheme.colorScheme
    return when (choice) {
        FolderColor.SURFACE -> if (preview) c.surfaceContainerHighest.copy(alpha = 0.88f) else c.surfaceContainer
        FolderColor.ACCENT -> if (preview) c.primaryContainer.copy(alpha = 0.92f) else c.primaryContainer
        FolderColor.TINTED_GLASS -> if (preview) c.surfaceContainerHighest.copy(alpha = 0.45f) else c.surfaceContainerHigh.copy(alpha = 0.72f)
    }
}

/** A folder on the home screen or dock: tap opens, long-press + move drags, long-press + let go shows the menu. */
@Composable
fun FolderIcon(
    id: String,
    folder: Folder,
    apps: Map<String, AppEntry>,
    themed: Boolean,
    source: DragSource,
    modifier: Modifier = Modifier,
    iconSize: Dp = 52.dp,
    showLabel: Boolean = true,
    hovered: Boolean = false,
) {
    val controller = LocalController.current
    val drag = LocalDrag.current
    val folders = LocalFolders.current
    val haptics = LocalHapticFeedback.current
    val settingsNow = LocalSettings.current
    val token = remember { Any() }
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val latestSource by rememberUpdatedState(source)
    var menuOpen by remember { mutableStateOf(false) }
    var lifted by remember { mutableStateOf(false) }
    val interactions = remember { MutableInteractionSource() }
    // Grows a little while an app hovers over it, like Pixel's "drop into folder" cue.
    val scale by animateFloatAsState(if (lifted || hovered) 1.12f else 1f, label = "folder-scale")

    DisposableEffect(Unit) { onDispose { drag.cancel(token) } }
    val draggingOutOfIt = drag.active && (drag.source as? DragSource.Folder)?.id == id
    val hidden = drag.isOwnedBy(token) && drag.active
    // While open, the circle is hidden (the open folder *is* the circle, grown); the name stays.
    val previewHidden = folders.openId == id && !draggingOutOfIt
    fun window(local: Offset): Offset = coords[0]?.takeIf { it.isAttached }?.localToWindow(local) ?: local

    Box(modifier.alpha(if (hidden) 0f else 1f)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .indication(interactions, ripple())
                .onGloballyPositioned { coords[0] = it }
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    onClick(label = "Open folder") { folders.open(id); true }
                    onLongClick(label = "More options") { menuOpen = true; true }
                }
                .appIconGestures(
                    key = id,
                    interactionSource = interactions,
                    onTap = { folders.open(id) },
                    onLongPress = {
                        if (settingsNow.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        lifted = true
                    },
                    onMenu = { lifted = false; menuOpen = true },
                    onDragStart = { local ->
                        lifted = false
                        if (!settingsNow.lockLayout) drag.start(token, DragItem.Folder(id), latestSource, window(local))
                    },
                    onDrag = { local -> if (drag.isOwnedBy(token)) drag.position = window(local) },
                    onDragEnd = { drag.finish(token) },
                    onCancel = { lifted = false; drag.cancel(token) },
                )
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FolderPreview(
                folder, apps, iconSize * LocalSettings.current.iconScale, themed,
                Modifier
                    .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (previewHidden) 0f else 1f }
                    .onGloballyPositioned { folders.iconBounds[id] = it.boundsInWindow() },
            )
            if (showLabel) AppLabel(folder.name, onWallpaper = true)
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, shape = RoundedCornerShape(20.dp)) {
            DropdownMenuItem(
                text = { Text("Rename") },
                leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                onClick = { menuOpen = false; folders.open(id, rename = true) },
            )
            DropdownMenuItem(
                text = { Text("Ungroup") },
                leadingIcon = { Icon(Icons.Outlined.GridView, null) },
                onClick = { menuOpen = false; controller.ungroupFolder(id) },
            )
            DropdownMenuItem(
                text = { Text("Remove from home screen") },
                leadingIcon = { Icon(Icons.Outlined.Close, null) },
                onClick = { menuOpen = false; controller.removeFolder(id) },
            )
        }
    }
}

/**
 * The open folder: its name (tap to rename) and its apps. Drag an app out to take it out.
 *
 * Opening, the folder's circle grows into the panel from wherever the icon is (and the apps fade
 * in as it lands); closing, it shrinks back into the icon.
 */
@Composable
fun FolderOverlay(themed: Boolean) {
    val state = LocalFolders.current
    val controller = LocalController.current
    val drag = LocalDrag.current
    val id = state.openId
    val folders by controller.prefs.folders.collectAsState()
    val appList by controller.repo.apps.collectAsState()
    val apps = remember(appList) { appList.associateBy { it.key } }
    val folder = id?.let { folders[it] }

    // Folder deleted while open (e.g. its last apps uninstalled).
    LaunchedEffect(id, folder) { if (id != null && folder == null) state.close(animate = false) }

    val settings = LocalSettings.current
    val speed = settings.animationScale
    LaunchedEffect(id, state.isOpen) {
        if (id == null) return@LaunchedEffect
        if (state.isOpen) {
            if (speed == 0f) state.progress.snapTo(1f)
            else state.progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow / (speed * speed)))
        } else {
            if (speed == 0f) state.progress.snapTo(0f)
            else state.progress.animateTo(0f, spring(dampingRatio = 1f, stiffness = Spring.StiffnessMedium / (speed * speed)))
            state.closed()
        }
    }
    LaunchedEffect(state.snapClose) {
        if (state.snapClose > 0) {
            state.progress.snapTo(0f)
            state.closed()
        }
    }

    BackHandler(enabled = id != null && state.isOpen) { state.close() }
    if (id == null || folder == null) return

    // While an app is dragged out, the folder fades away but stays alive so the drag keeps going.
    val draggingOut = drag.active && drag.source is DragSource.Folder
    val panelColor = folderColor(settings.folderColor, preview = false)
    // "Grow out of the icon" off: the folder simply fades in where it opens.
    val grow = settings.folderOpenAnimation
    val density = LocalDensity.current
    val panelRadius = with(density) { 32.dp.toPx() }
    val overlayCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var panel by remember { mutableStateOf<Rect?>(null) }

    /** The folder icon's rect, in this overlay's coordinates. */
    fun origin(): Rect? {
        if (!grow) return panel
        val window = state.iconBounds[id] ?: return null
        val c = overlayCoords[0]?.takeIf { it.isAttached } ?: return window
        val tl = c.windowToLocal(window.topLeft)
        return Rect(tl, window.size)
    }

    Box(
        Modifier
            .fillMaxSize()
            .alpha(if (draggingOut) 0f else 1f)
            .onGloballyPositioned { overlayCoords[0] = it }
            .drawBehind {
                val p = state.progress.value
                // Dim the home screen.
                drawRect(Color.Black.copy(alpha = 0.35f * p.coerceIn(0f, 1f)))
                // The folder's background, morphing from the icon's circle to the panel.
                val to = panel ?: return@drawBehind
                val from = origin() ?: Rect(to.center, 0f)
                val r = lerp(from, to, p)
                val radius = lerp(from.minDimension / 2f, panelRadius, p.coerceIn(0f, 1f))
                    .coerceAtMost(r.minDimension / 2f)
                drawRoundRect(
                    color = if (grow) panelColor else panelColor.copy(alpha = panelColor.alpha * p.coerceIn(0f, 1f)),
                    topLeft = r.topLeft,
                    size = r.size,
                    cornerRadius = CornerRadius(radius),
                )
            }
            .clickable(interactionSource = null, indication = null, enabled = state.isOpen) { state.close() }
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .onGloballyPositioned { c ->
                    val o = overlayCoords[0]?.takeIf { it.isAttached }
                    panel = o?.localBoundingBoxOf(c, clipBounds = false) ?: c.boundsInParent()
                }
                // Taps inside the folder don't close it.
                .clickable(interactionSource = null, indication = null) { }
                .graphicsLayer {
                    // Contents ride along with the growing background and fade in as it lands.
                    val p = state.progress.value
                    val to = panel
                    val from = origin()
                    alpha = if (grow) ((p - 0.45f) / 0.55f).coerceIn(0f, 1f) else p.coerceIn(0f, 1f)
                    if (to != null && from != null) {
                        val k = (1f - p).coerceIn(0f, 1f)
                        translationX = (from.center.x - to.center.x) * k
                        translationY = (from.center.y - to.center.y) * k
                        val sc = lerp(from.width / to.width, 1f, p.coerceIn(0f, 1f)).coerceIn(0.2f, 1.1f)
                        scaleX = sc
                        scaleY = sc
                    }
                }
                .padding(vertical = 20.dp, horizontal = 12.dp),
        ) {
            FolderName(id, folder.name, focusOnOpen = state.renaming)
            val members = folder.apps.mapNotNull(apps::get)
            val columns = settings.folderColumns
            Column(
                Modifier
                    .padding(top = 12.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                members.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { app ->
                            androidx.compose.runtime.key(app.key) {
                                AppGridItem(
                                    app = app,
                                    themed = themed,
                                    source = DragSource.Folder(id),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun lerp(a: Rect, b: Rect, t: Float) = Rect(
    lerp(a.left, b.left, t), lerp(a.top, b.top, t), lerp(a.right, b.right, t), lerp(a.bottom, b.bottom, t),
)

/** The folder's name. Tap it to rename; saved as you type. */
@Composable
private fun FolderName(id: String, name: String, focusOnOpen: Boolean) {
    val controller = LocalController.current
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var text by remember(id) { mutableStateOf(name) }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(id, focusOnOpen) {
        if (focusOnOpen) {
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }
    DisposableEffect(id) { onDispose { controller.renameFolder(id, text) } }

    val style = MaterialTheme.typography.titleLarge.copy(
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (focused) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
            .padding(vertical = 8.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicTextField(
            value = text,
            onValueChange = {
                text = it.take(40)
                controller.renameFolder(id, text)
            },
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                focusManager.clearFocus()
                keyboard?.hide()
            }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center) {
                    if (text.isEmpty()) {
                        Text("Folder name", style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                    }
                    inner()
                }
            },
        )
    }
}
