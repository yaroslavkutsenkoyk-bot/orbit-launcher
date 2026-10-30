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
        if (settings.showDate) {
            AtAGlance(Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 40.dp))
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 12.dp),
        ) {
            Dock(settings)
            Spacer(Modifier.height(8.dp))
            SearchPill(onOpenSearch)
        }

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

@Composable
private fun Dock(settings: LauncherSettings) {
    val controller = LocalController.current
    val apps by controller.repo.apps.collectAsState()
    val pinned by controller.prefs.dock.collectAsState()
    val dock = remember(apps, pinned) {
        (pinned ?: controller.repo.defaultDock()).mapNotNull { key -> apps.firstOrNull { it.key == key } }
    }
    if (dock.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dock.forEach { app ->
            AppGridItem(
                app = app,
                themed = settings.themedIcons,
                iconSize = 56.dp,
                showLabel = false,
                modifier = Modifier.weight(1f),
            )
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
