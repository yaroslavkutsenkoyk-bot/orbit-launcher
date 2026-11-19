package dev.orbit.launcher.ui

import android.graphics.BitmapFactory
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Message
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.orbit.launcher.Actions
import dev.orbit.launcher.data.LauncherSettings
import dev.orbit.launcher.search.ContactHit
import dev.orbit.launcher.search.FileHit
import dev.orbit.launcher.search.FileKind
import dev.orbit.launcher.search.SearchResults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SearchResultsList(
    query: String,
    results: SearchResults,
    suggestions: List<String>,
    settings: LauncherSettings,
    onFill: (String) -> Unit,
) {
    val controller = LocalController.current
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Results lag the query by a few ms while they're computed; don't flash "no results" meanwhile.
    val ready = results.query == query
    val nothingLocal = ready && !results.hasLocalMatches

    // New results always start at the top. Without this, the list keeps whichever section was
    // first before (e.g. the Google row) in view when apps appear above it while you type.
    val listState = rememberLazyListState()
    val shown = remember { arrayOfNulls<SearchResults>(1) }
    if (shown[0] !== results) {
        shown[0] = results
        listState.requestScrollToItem(0)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = bottom + 16.dp),
    ) {
        if (nothingLocal) {
            // No app, contact, file... matched: web search takes over the whole list.
            item(key = "web") {
                if (settings.webSection) {
                    WebSection(query, suggestions, prominent = true, settings = settings, onFill = onFill)
                } else {
                    Text(
                        "Nothing on your phone matches “$query”",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            return@LazyColumn
        }

        results.calc?.let { calc ->
            item(key = "calc") {
                ResultCard(null) {
                    val context = LocalContext.current
                    ResultRow(
                        leading = { IconCircle(Icons.Outlined.Calculate) },
                        title = AnnotatedString(calc.value),
                        subtitle = calc.expression,
                        titleLarge = true,
                        onClick = { Actions.copy(context, calc.value) },
                    )
                }
            }
        }

        if (results.apps.isNotEmpty()) {
            item(key = "apps") {
                ResultCard(null) {
                    results.apps.chunked(settings.drawerColumns).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                            row.forEach { app ->
                                key(app.key) {
                                    AppGridItem(app, themed = settings.themedIcons, showLabel = settings.drawerLabels, modifier = Modifier.weight(1f))
                                }
                            }
                            repeat(settings.drawerColumns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        if (results.shortcuts.isNotEmpty()) {
            item(key = "shortcuts") {
                ResultCard("Shortcuts") {
                    results.shortcuts.forEach { hit ->
                        ResultRow(
                            leading = { ShortcutIcon(hit.info, 36.dp) },
                            title = AnnotatedString(hit.label),
                            subtitle = hit.app.label,
                            onClick = { controller.launchShortcut(hit.info, null) },
                        )
                    }
                }
            }
        }

        if (results.contacts.isNotEmpty()) {
            item(key = "contacts") {
                ResultCard("Contacts") {
                    results.contacts.forEach { key(it.id) { ContactRow(it) } }
                }
            }
        }

        if (results.settings.isNotEmpty()) {
            item(key = "settings") {
                ResultCard("Settings") {
                    results.settings.forEach { hit ->
                        ResultRow(
                            leading = { IconCircle(Icons.Outlined.Settings) },
                            title = AnnotatedString(hit.title),
                            subtitle = hit.path,
                            onClick = { controller.perform { Actions.start(it, hit.intent) } },
                        )
                    }
                }
            }
        }

        if (results.files.isNotEmpty()) {
            item(key = "files") {
                ResultCard("Files") {
                    results.files.forEach { key(it.uri) { FileRow(it) } }
                }
            }
        }

        if (settings.webSection) {
            item(key = "web") {
                WebSection(query, suggestions, prominent = false, settings = settings, onFill = onFill)
            }
        }
    }
}

// ------------------------------------------------------------------ building blocks

@Composable
private fun ResultCard(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(vertical = 6.dp)) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp),
            )
        }
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(vertical = 4.dp), content = content)
        }
    }
}

@Composable
private fun ResultRow(
    leading: @Composable () -> Unit,
    title: AnnotatedString,
    subtitle: String?,
    onClick: () -> Unit,
    titleLarge: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { leading() }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                maxLines = if (titleLarge) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                style = if (titleLarge) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing()
    }
}

@Composable
private fun IconCircle(icon: ImageVector) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ContactRow(c: ContactHit) {
    val controller = LocalController.current
    val context = LocalContext.current
    val photoState = remember(c.id, c.photoUri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(photoState) {
        val uri = c.photoUri ?: return@LaunchedEffect
        photoState.value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
            }.getOrNull()
        }
    }
    val photo by photoState
    ResultRow(
        leading = {
            val p = photo
            if (p != null) {
                Image(p, null, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(CircleShape))
            } else {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        c.name.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        },
        title = AnnotatedString(c.name),
        subtitle = c.phone,
        onClick = { controller.perform { Actions.openContact(it, c) } },
        trailing = {
            val number = c.phone
            if (!number.isNullOrBlank()) {
                IconButton(onClick = { controller.perform { Actions.message(it, number) } }) {
                    @Suppress("DEPRECATION")
                    Icon(Icons.Outlined.Message, "Message")
                }
                IconButton(onClick = { controller.perform { Actions.dial(it, number) } }) {
                    Icon(Icons.Outlined.Call, "Call")
                }
            }
        },
    )
}

@Composable
private fun FileRow(f: FileHit) {
    val controller = LocalController.current
    val context = LocalContext.current
    val thumbState = remember(f.uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(thumbState) {
        if (f.kind == FileKind.IMAGE || f.kind == FileKind.VIDEO) {
            thumbState.value = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.loadThumbnail(f.uri, Size(160, 160), null).asImageBitmap() }.getOrNull()
            }
        }
    }
    val thumb by thumbState
    ResultRow(
        leading = {
            val t = thumb
            if (t != null) {
                Image(t, null, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
            } else {
                IconCircle(
                    when (f.kind) {
                        FileKind.IMAGE -> Icons.Outlined.Image
                        FileKind.VIDEO -> Icons.Outlined.Movie
                        FileKind.AUDIO -> Icons.Outlined.Audiotrack
                        FileKind.DOCUMENT -> Icons.Outlined.Description
                        FileKind.OTHER -> @Suppress("DEPRECATION") Icons.Outlined.InsertDriveFile
                    }
                )
            }
        },
        title = AnnotatedString(f.name),
        subtitle = f.folder,
        onClick = { controller.perform { Actions.openFile(it, f) } },
    )
}

/** "Search Google for …" plus live suggestions. Leads the list when nothing local matched. */
@Composable
private fun WebSection(
    query: String,
    suggestions: List<String>,
    prominent: Boolean,
    settings: LauncherSettings,
    onFill: (String) -> Unit,
) {
    val controller = LocalController.current
    fun search(q: String) = controller.perform { Actions.webSearch(it, q, settings) }

    ResultCard(if (prominent) null else "Search the web") {
        ResultRow(
            leading = { IconCircle(Icons.Rounded.Public) },
            title = buildAnnotatedString {
                append("Search ${Actions.engineName(settings.searchEngine)} for ")
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("“$query”") }
            },
            subtitle = null,
            onClick = { search(query) },
        )
        suggestions.take(if (prominent) 8 else 4).forEach { s ->
            ResultRow(
                leading = {
                    Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                },
                title = highlightCompletion(s, query),
                subtitle = null,
                onClick = { search(s) },
                trailing = {
                    IconButton(onClick = { onFill(s) }) {
                        Icon(Icons.Rounded.NorthWest, "Put in search box", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
            )
        }
    }
}

/** Google-style: what you typed stays normal, the suggested completion is bold. */
private fun highlightCompletion(suggestion: String, query: String): AnnotatedString = buildAnnotatedString {
    if (suggestion.startsWith(query, ignoreCase = true)) {
        append(suggestion.substring(0, query.length))
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(suggestion.substring(query.length)) }
    } else {
        append(suggestion)
    }
}
