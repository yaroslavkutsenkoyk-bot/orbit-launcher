package dev.orbit.launcher.search

import android.content.Intent
import android.content.pm.ShortcutInfo
import android.net.Uri
import dev.orbit.launcher.data.AppEntry

data class CalcHit(val expression: String, val value: String)

data class ShortcutHit(val app: AppEntry, val info: ShortcutInfo, val label: String)

data class ContactHit(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val photoUri: Uri?,
    val phone: String?,
)

/** [path] is where it lives in Settings, e.g. "Network & internet › Wi‑Fi". */
data class SettingHit(val title: String, val intent: Intent, val path: String?)

enum class FileKind { IMAGE, VIDEO, AUDIO, DOCUMENT, OTHER }

data class FileHit(
    val name: String,
    val mime: String,
    val uri: Uri,
    val kind: FileKind,
    val folder: String?,
)

data class SearchResults(
    val query: String = "",
    val apps: List<AppEntry> = emptyList(),
    val calc: CalcHit? = null,
    val shortcuts: List<ShortcutHit> = emptyList(),
    val contacts: List<ContactHit> = emptyList(),
    val settings: List<SettingHit> = emptyList(),
    val files: List<FileHit> = emptyList(),
    /** Match score of apps.first() (see Matcher), so a weak app match doesn't win Enter. */
    val topAppScore: Int = 0,
) {
    /** False when nothing on the phone matched — the drawer then leads with Google. */
    val hasLocalMatches: Boolean
        get() = apps.isNotEmpty() || calc != null || shortcuts.isNotEmpty() ||
            contacts.isNotEmpty() || settings.isNotEmpty() || files.isNotEmpty()
}
