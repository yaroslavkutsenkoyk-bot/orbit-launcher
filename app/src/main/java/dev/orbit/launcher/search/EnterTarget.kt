package dev.orbit.launcher.search

import dev.orbit.launcher.data.AppEntry
import dev.orbit.launcher.data.EnterAction
import dev.orbit.launcher.data.WebTarget

/** What the keyboard's Enter key will do for the current results. */
sealed interface EnterTarget {
    data class Calc(val hit: CalcHit) : EnterTarget
    data class App(val app: AppEntry) : EnterTarget
    data class Shortcut(val hit: ShortcutHit) : EnterTarget
    data class Contact(val hit: ContactHit) : EnterTarget
    data class Setting(val hit: SettingHit) : EnterTarget
    data class File(val hit: FileHit) : EnterTarget
    data object Web : EnterTarget
}

fun SearchResults.enterTarget(action: EnterAction): EnterTarget {
    if (action == EnterAction.WEB_SEARCH) return EnterTarget.Web
    calc?.let { return EnterTarget.Calc(it) }
    val app = apps.firstOrNull()
    // A good app match wins; a loose one (letters scattered, a typo) loses to an exact shortcut/contact/setting.
    if (app != null && topAppScore >= 600) return EnterTarget.App(app)
    shortcuts.firstOrNull()?.let { return EnterTarget.Shortcut(it) }
    contacts.firstOrNull()?.let { return EnterTarget.Contact(it) }
    settings.firstOrNull()?.let { return EnterTarget.Setting(it) }
    app?.let { return EnterTarget.App(it) }
    files.firstOrNull()?.let { return EnterTarget.File(it) }
    return EnterTarget.Web
}

/**
 * Grey text shown after what you typed, like a browser's address bar:
 *  - [completion]: the rest of the name when what you typed is its beginning ("neo" → "Launcher").
 *  - [note]: shown after a dash when the outcome isn't obvious from the name alone.
 */
data class Ghost(val completion: String, val note: String?) {
    fun render(typed: String): String = buildString {
        append(completion)
        if (note != null) {
            if (!(typed + completion).endsWith(' ')) append(' ')
            append("— ").append(note)
        }
    }
}

fun ghostFor(typed: String, target: EnterTarget, webTarget: WebTarget): Ghost {
    /** The untyped rest of [label] if [typed] is its beginning, else null. */
    fun rest(label: String): String? =
        if (label.startsWith(typed, ignoreCase = true)) label.substring(typed.length) else null

    return when (target) {
        is EnterTarget.App -> {
            val work = if (target.app.isWork) " (Work)" else ""
            rest(target.app.label)?.let { Ghost(it + work, null) } ?: Ghost("", target.app.label + work)
        }
        is EnterTarget.Shortcut -> {
            val app = target.hit.app.label
            rest(target.hit.label)?.let { Ghost(it, app) } ?: Ghost("", "${target.hit.label} · $app")
        }
        is EnterTarget.Contact ->
            rest(target.hit.name)?.let { Ghost(it, "Contact") } ?: Ghost("", "${target.hit.name} · Contact")
        is EnterTarget.Setting -> {
            val where = target.hit.path?.substringAfterLast(" › ")?.let { "Settings › $it" } ?: "Settings"
            rest(target.hit.title)?.let { Ghost(it, where) } ?: Ghost("", "${target.hit.title} · $where")
        }
        is EnterTarget.File ->
            rest(target.hit.name)?.let { Ghost(it, "File") } ?: Ghost("", "${target.hit.name} · File")
        is EnterTarget.Calc -> Ghost(" = ${target.hit.value}", "Copy")
        EnterTarget.Web -> Ghost("", if (webTarget == WebTarget.GOOGLE_APP) "Search Google" else "Search Google in browser")
    }
}
