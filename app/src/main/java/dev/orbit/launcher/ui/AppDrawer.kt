package dev.orbit.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.orbit.launcher.Actions
import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.BarPosition
import dev.orbit.launcher.data.DrawerSort
import dev.orbit.launcher.data.LauncherSettings
import dev.orbit.launcher.search.SearchViewModel
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import dev.orbit.launcher.search.EnterTarget
import dev.orbit.launcher.search.Ghost
import dev.orbit.launcher.search.enterTarget
import dev.orbit.launcher.search.ghostFor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@Composable
fun AppDrawer(
    vm: SearchViewModel,
    drawer: DrawerState,
    heightPx: Float,
    settings: LauncherSettings,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val controller = LocalController.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val suggestions by vm.webSuggestions.collectAsStateWithLifecycle()
    val apps by controller.repo.apps.collectAsStateWithLifecycle()
    val counts by controller.prefs.launchCounts.collectAsStateWithLifecycle()

    val drag = LocalDrag.current
    val gridState = rememberLazyGridState()
    LaunchedEffect(drawer) {
        snapshotFlow { drawer.progress == 0f && !drag.active }.distinctUntilChanged().filter { it }.collect {
            gridState.scrollToItem(0)
        }
    }

    // Lets a downward swipe at the top of the list pull the drawer closed, and
    // hides the keyboard as soon as you scroll — both like Pixel Launcher.
    val connection = remember(drawer, heightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0f && drawer.progress < 1f) {
                    drawer.dragBy(-available.y / heightPx)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (consumed.y != 0f) keyboard?.hide()
                if (available.y > 0f) {
                    keyboard?.hide()
                    drawer.dragBy(-available.y / heightPx)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drawer.progress < 1f) {
                    drawer.settle(-available.y / heightPx, openThreshold = 0.7f)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val scope = rememberCoroutineScope()

    // What Enter will do, shown as grey text in the search box. Only once results match what's typed.
    val ghost = remember(query, results, settings.enterAction, settings.searchEngine, settings.inlineHint) {
        if (!settings.inlineHint || query.isBlank() || results.query != query.trim()) null
        else ghostFor(query, results.enterTarget(settings.enterAction), Actions.engineName(settings.searchEngine))
    }

    fun onEnter() {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
            // If Enter comes before the results for the latest keystroke, wait briefly for them,
            // so Enter always does what the grey hint says.
            val r = withTimeoutOrNull(1500) { vm.results.first { it.query == q } }
            when (val t = r?.enterTarget(settings.enterAction) ?: EnterTarget.Web) {
                is EnterTarget.App -> controller.launchApp(t.app, null)
                is EnterTarget.Shortcut -> controller.launchShortcut(t.hit.info, null)
                is EnterTarget.Contact -> controller.perform { Actions.openContact(it, t.hit) }
                is EnterTarget.Setting -> controller.perform { Actions.start(it, t.hit.intent) }
                is EnterTarget.File -> controller.perform { Actions.openFile(it, t.hit) }
                is EnterTarget.Calc -> Actions.copy(context, t.hit.value)
                EnterTarget.Web -> controller.perform { Actions.webSearch(it, q, settings) }
            }
        }
    }

    val searchAtBottom = settings.drawerSearchPosition == BarPosition.BOTTOM
    val field: @Composable (Modifier) -> Unit = { m ->
        SearchField(
            query = query,
            ghost = ghost,
            onQueryChange = vm::setQuery,
            onEnter = ::onEnter,
            onSettings = { Actions.openLauncherSettings(context) },
            focusRequester = focusRequester,
            shape = barShape(settings.searchBarShape),
            modifier = m.draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { dy -> drawer.dragBy(-dy / heightPx) },
                onDragStopped = { v -> drawer.settle(-v / heightPx, openThreshold = 0.7f) },
            ),
        )
    }

    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = settings.drawerOpacity))
            // Claim every touch inside the drawer so none fall through to the home screen.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .statusBarsPadding(),
    ) {
        if (!searchAtBottom) field(Modifier)
        Box(
            Modifier
                .weight(1f)
                .then(
                    if (searchAtBottom) Modifier
                    else Modifier.windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
                )
                .nestedScroll(connection),
        ) {
            if (query.isBlank()) {
                val visible = remember(apps, settings.hiddenApps) { apps.filter { it.key !in settings.hiddenApps } }
                AllAppsGrid(visible, counts, settings, gridState, bottomInset = !searchAtBottom)
            } else {
                SearchResultsList(
                    query = query.trim(),
                    results = results,
                    suggestions = suggestions,
                    settings = settings,
                    onFill = { vm.setQuery("$it ") },
                )
            }
        }
        // Search bar at the bottom, within thumb's reach; it rides up on top of the keyboard.
        if (searchAtBottom) field(Modifier.windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)))
    }
}

@Composable
private fun SearchField(
    query: String,
    ghost: Ghost?,
    onQueryChange: (String) -> Unit,
    onEnter: () -> Unit,
    onSettings: () -> Unit,
    focusRequester: FocusRequester,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
) {
    // TextFieldValue so the cursor jumps to the end when a suggestion fills the box.
    var field by remember { mutableStateOf(TextFieldValue(query)) }
    LaunchedEffect(query) {
        if (query != field.text) field = TextFieldValue(query, TextRange(query.length))
    }
    // Grey hint only while the cursor sits at the end of what you typed, like a browser.
    val atEnd = field.selection.collapsed && field.selection.end == field.text.length
    val ghostText = if (ghost != null && atEnd && field.text.isNotEmpty()) ghost.render(field.text) else ""
    val ghostColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    Box(modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        TextField(
            value = field,
            onValueChange = {
                field = it
                if (it.text != query) onQueryChange(it.text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
            placeholder = { Text("Search your phone and more") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Rounded.Close, "Clear") }
                } else {
                    IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, "Launcher settings") }
                }
            },
            singleLine = true,
            visualTransformation = if (ghostText.isEmpty()) VisualTransformation.None
                else GhostTransformation(ghostText, ghostColor),
            shape = shape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Search,
            ),
            keyboardActions = KeyboardActions(onSearch = { onEnter() }),
        )
    }
}

/** Draws [ghost] after the real text without making it part of it (the cursor can't enter it). */
private class GhostTransformation(private val ghost: String, private val color: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val out = buildAnnotatedString {
            append(text)
            withStyle(SpanStyle(color = color)) { append(ghost) }
        }
        val length = text.length
        return TransformedText(out, object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset
            override fun transformedToOriginal(offset: Int) = offset.coerceAtMost(length)
        })
    }

    override fun equals(other: Any?) = other is GhostTransformation && other.ghost == ghost && other.color == color
    override fun hashCode() = ghost.hashCode() * 31 + color.hashCode()
}

@Composable
private fun AllAppsGrid(
    apps: List<AppEntry>,
    counts: Map<String, Int>,
    settings: LauncherSettings,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    bottomInset: Boolean,
) {
    val columns = settings.drawerColumns
    val sorted = remember(apps, counts, settings.drawerSort) {
        when (settings.drawerSort) {
            DrawerSort.A_TO_Z -> apps
            DrawerSort.MOST_USED -> apps.sortedByDescending { counts[it.key] ?: 0 }
            DrawerSort.RECENTLY_INSTALLED -> apps.sortedByDescending { it.installTime }
        }
    }
    // "Suggested": your most-opened apps, one row, like Pixel's prediction row.
    val suggested = remember(apps, counts, columns, settings.drawerSuggestions, settings.drawerSort) {
        if (!settings.drawerSuggestions || settings.drawerSort == DrawerSort.MOST_USED) emptyList()
        else apps.filter { (counts[it.key] ?: 0) > 0 }
            .sortedByDescending { counts[it.key] ?: 0 }
            .take(columns)
    }
    val bottom = if (bottomInset) WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() else 0.dp
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = bottom + 16.dp),
    ) {
        if (suggested.isNotEmpty()) {
            items(suggested, key = { "suggested:" + it.key }) { app ->
                AppGridItem(app, themed = settings.themedIcons, showLabel = settings.drawerLabels)
            }
            item(key = "divider", span = { GridItemSpan(maxLineSpan) }) {
                HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
        items(sorted, key = { it.key }) { app ->
            AppGridItem(app, themed = settings.themedIcons, showLabel = settings.drawerLabels)
        }
    }
}
