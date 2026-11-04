package dev.orbit.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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

/** Which folder is open, and whether its name should be focused for renaming. */
@Stable
class FolderState {
    var openId by mutableStateOf<String?>(null)
        private set
    var renaming by mutableStateOf(false)
        private set

    fun open(id: String, rename: Boolean = false) {
        openId = id
        renaming = rename
    }

    fun close() {
        openId = null
        renaming = false
    }
}

val LocalFolders = staticCompositionLocalOf<FolderState> { error("No FolderState") }

/** The 2×2 preview of a folder's first apps, inside a soft circle. */
@Composable
fun FolderPreview(folder: Folder, apps: Map<String, AppEntry>, size: Dp, themed: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center,
    ) {
        val shown = folder.apps.mapNotNull(apps::get).take(4)
        val mini = size * 0.36f
        Column(verticalArrangement = Arrangement.spacedBy(size * 0.04f)) {
            shown.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(size * 0.04f)) {
                    row.forEach { AppIcon(it, mini, themed) }
                    if (row.size == 1) Spacer(Modifier.size(mini))
                }
            }
        }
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
    val token = remember { Any() }
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val latestSource by rememberUpdatedState(source)
    var menuOpen by remember { mutableStateOf(false) }
    var lifted by remember { mutableStateOf(false) }
    val interactions = remember { MutableInteractionSource() }
    // Grows a little while an app hovers over it, like Pixel's "drop into folder" cue.
    val scale by animateFloatAsState(if (lifted || hovered) 1.12f else 1f, label = "folder-scale")

    DisposableEffect(Unit) { onDispose { drag.cancel(token) } }
    val hidden = drag.isOwnedBy(token) && drag.active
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
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        lifted = true
                    },
                    onMenu = { lifted = false; menuOpen = true },
                    onDragStart = { local ->
                        lifted = false
                        drag.start(token, DragItem.Folder(id), latestSource, window(local))
                    },
                    onDrag = { local -> if (drag.isOwnedBy(token)) drag.position = window(local) },
                    onDragEnd = { drag.finish(token) },
                    onCancel = { lifted = false; drag.cancel(token) },
                )
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FolderPreview(folder, apps, iconSize, themed, Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
            if (showLabel) {
                Text(
                    text = folder.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color.White,
                        shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 6f),
                    ),
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
                )
            }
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

/** The open folder: its name (tap to rename) and its apps. Drag an app out to take it out. */
@Composable
fun FolderOverlay(themed: Boolean) {
    val state = LocalFolders.current
    val controller = LocalController.current
    val drag = LocalDrag.current
    val id = state.openId
    val folders by controller.prefs.folders.collectAsState()
    val appList by controller.repo.apps.collectAsState()
    val apps = remember(appList) { appList.associateBy { it.key } }
    // Keep showing the last folder while the close animation plays.
    val last = remember { arrayOfNulls<Pair<String, Folder>>(1) }
    val current = id?.let { folders[it] }?.let { id to it }
    if (current != null) last[0] = current
    LaunchedEffect(id, current) { if (id != null && current == null) state.close() }

    BackHandler(enabled = id != null) { state.close() }

    // While an app is dragged out, the folder fades away but stays alive so the drag keeps going.
    val draggingOut = drag.active && drag.source is DragSource.Folder

    AnimatedVisibility(
        visible = current != null,
        enter = fadeIn() + scaleIn(initialScale = 0.96f),
        exit = fadeOut() + scaleOut(targetScale = 0.96f),
        modifier = Modifier.alpha(if (draggingOut) 0f else 1f),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(interactionSource = null, indication = null) { state.close() }
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            val (folderId, folder) = last[0] ?: return@Box
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        // Taps inside the folder don't close it.
                        .clickable(interactionSource = null, indication = null) { },
                ) {
                    Column(Modifier.padding(vertical = 20.dp, horizontal = 12.dp)) {
                        FolderName(folderId, folder.name, focusOnOpen = state.renaming)
                        val members = folder.apps.mapNotNull(apps::get)
                        val columns = 4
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
                                                source = DragSource.Folder(folderId),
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
    }
}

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
