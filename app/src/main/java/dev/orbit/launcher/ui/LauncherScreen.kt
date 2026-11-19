package dev.orbit.launcher.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.orbit.launcher.Actions
import dev.orbit.launcher.data.GestureAction
import dev.orbit.launcher.data.ThemeMode
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.orbit.launcher.launcherApp
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.orbit.launcher.data.DragSource
import kotlin.math.roundToInt
import dev.orbit.launcher.search.SearchViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Composable
fun LauncherScreen(vm: SearchViewModel, homePresses: Flow<Unit>) {
    val context = LocalContext.current
    val view = LocalView.current
    val app = context.launcherApp
    val settings by app.prefs.settings.collectAsStateWithLifecycle()
    val latestSettings by rememberUpdatedState(settings)
    val scope = rememberCoroutineScope()
    val drawer = remember { DrawerState(scope) { latestSettings.animationScale } }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val folders = remember { FolderState() }
    val controller = remember(view) {
        LauncherController(context, view, app.apps, app.prefs) {
            // Reset to the home screen once the opened app is in front.
            scope.launch {
                delay(400)
                drawer.snapTo(0f)
                folders.close(animate = false)
            }
        }
    }

    // Opening an app while a search is typed teaches search to put that app first next time.
    SideEffect { controller.onAppOpened = vm::recordPick }

    val drag = remember(controller) {
        AppDragState(
            onStart = { from ->
                if (from is DragSource.Drawer) {
                    // Dragging out of the drawer: drop it away so the home screen is underneath.
                    keyboard?.hide()
                    drawer.animateTo(0f)
                }
            },
            onDrop = { key, from, to ->
                controller.drop(key, from, to)
                if (from is DragSource.Folder) folders.close(animate = false)
            },
        )
    }

    val drawerVisible by remember { derivedStateOf { drawer.progress > 0f } }
    val drawerMostlyOpen by remember { derivedStateOf { drawer.progress > 0.5f } }

    // Drawer finished opening: pop the keyboard if the user wants that.
    LaunchedEffect(drawer) {
        snapshotFlow { drawer.progress >= 1f }.collect { open ->
            if (open && (latestSettings.autoKeyboard || latestSettings.swipeUp == GestureAction.OPEN_SEARCH)) {
                runCatching { focusRequester.requestFocus() }
                keyboard?.show()
            }
        }
    }
    // Drawer closed: clear the search.
    LaunchedEffect(drawer) {
        // Waits until a drag that started in the drawer is dropped, so the dragged icon stays alive.
        snapshotFlow { drawer.progress <= 0f && !drag.active }.collect { closed ->
            if (closed) {
                vm.setQuery("")
                focusManager.clearFocus(force = true)
                keyboard?.hide()
            }
        }
    }
    // Home button while the drawer is open closes it.
    LaunchedEffect(homePresses) {
        homePresses.collect {
            folders.close()
            drawer.animateTo(0f)
        }
    }
    BackHandler(enabled = drawerVisible) { drawer.animateTo(0f) }

    // Light status-bar icons over the wallpaper, dark ones over a light drawer.
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    LaunchedEffect(drawerMostlyOpen, dark, settings.showStatusBar, settings.drawerOpacity) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).apply {
            val light = drawerMostlyOpen && !dark && settings.drawerOpacity > 0.75f
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
            if (settings.showStatusBar) {
                show(WindowInsetsCompat.Type.statusBars())
            } else {
                // Hidden; a swipe from the top edge shows it for a moment.
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    // "Blur wallpaper behind drawer": the system blurs everything behind Orbit's window — which
    // is just the wallpaper — while the drawer is open.
    LaunchedEffect(drawer, settings.drawerBlur, settings.drawerOpacity) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        val wm = context.getSystemService(android.view.WindowManager::class.java)
        val enabled = settings.drawerBlur && settings.drawerOpacity < 1f && wm.isCrossWindowBlurEnabled
        snapshotFlow { if (enabled) (drawer.progress * 10).toInt() else 0 }.distinctUntilChanged().collect { step ->
            val radius = step * 6
            window.attributes = window.attributes.apply {
                if (radius > 0) flags = flags or android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                else flags = flags and android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
                blurBehindRadius = radius
            }
        }
    }

    fun onGesture(action: GestureAction) {
        when (action) {
            GestureAction.NOTHING, GestureAction.HOME_MENU -> Unit
            GestureAction.NOTIFICATIONS -> Actions.expandNotifications(context)
            GestureAction.QUICK_SETTINGS -> Actions.expandQuickSettings(context)
            GestureAction.OPEN_DRAWER -> drawer.animateTo(1f)
            GestureAction.OPEN_SEARCH -> {
                runCatching { focusRequester.requestFocus() }
                keyboard?.show()
                drawer.animateTo(1f)
            }
            GestureAction.LAUNCHER_SETTINGS -> Actions.openLauncherSettings(context)
        }
    }

    CompositionLocalProvider(LocalController provides controller, LocalDrag provides drag, LocalFolders provides folders) {
        val rootCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
        BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { rootCoords[0] = it }) {
            val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            HomeScreen(
                drawer = drawer,
                heightPx = heightPx,
                settings = settings,
                onGesture = ::onGesture,
                onOpenSearch = {
                    runCatching { focusRequester.requestFocus() }
                    keyboard?.show()
                    drawer.animateTo(1f)
                },
                modifier = Modifier.graphicsLayer {
                    val p = drawer.progress
                    alpha = 1f - p
                    val s = 1f - 0.05f * p
                    scaleX = s
                    scaleY = s
                },
            )

            AppDrawer(
                vm = vm,
                drawer = drawer,
                heightPx = heightPx,
                settings = settings,
                focusRequester = focusRequester,
                modifier = Modifier.graphicsLayer {
                    val p = drawer.progress
                    // Slides up from the bottom and fades in; fully off-screen (and untouchable) when closed.
                    translationY = (1f - p) * heightPx
                    alpha = (p * 1.5f).coerceAtMost(1f)
                },
            )

            FolderOverlay(settings.themedIcons)


            // The icon following your finger while you move an app or folder.
            drag.item?.let { item ->
                val iconSize = 60.dp
                val half = with(LocalDensity.current) { iconSize.toPx() / 2f }
                val savedFolders by app.prefs.folders.collectAsStateWithLifecycle()
                val appList by app.apps.apps.collectAsStateWithLifecycle()
                val floating = Modifier
                        .offset {
                            val p = rootCoords[0]?.takeIf { it.isAttached }?.windowToLocal(drag.position) ?: drag.position
                            IntOffset((p.x - half).roundToInt(), (p.y - half * 1.6f).roundToInt())
                        }
                        .graphicsLayer {
                            scaleX = 1.12f
                            scaleY = 1.12f
                            shadowElevation = 12f
                            shape = CircleShape
                        }
                when (item) {
                    is DragItem.App -> AppIcon(item.app, iconSize * settings.iconScale, settings.themedIcons, floating)
                    is DragItem.Folder -> savedFolders[item.id]?.let { f ->
                        FolderPreview(f, remember(appList) { appList.associateBy { it.key } }, iconSize, settings.themedIcons, floating)
                    }
                }
            }
        }
    }
}
