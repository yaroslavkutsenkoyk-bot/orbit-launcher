package dev.orbit.launcher

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.widget.Toast
import dev.orbit.launcher.data.WebTarget
import dev.orbit.launcher.search.ContactHit
import dev.orbit.launcher.search.FileHit

object Actions {
    private const val GOOGLE_APP = "com.google.android.googlequicksearchbox"

    /** Google search: the Google app if you have it (and chose it), otherwise your default browser. */
    fun webSearch(context: Context, query: String, target: WebTarget) {
        val q = query.trim()
        if (q.isEmpty()) return
        if (target == WebTarget.GOOGLE_APP) {
            val intent = Intent(Intent.ACTION_WEB_SEARCH)
                .setPackage(GOOGLE_APP)
                .putExtra(SearchManager.QUERY, q)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return
            } catch (e: ActivityNotFoundException) {
                // No Google app on this ROM — fall back to the browser.
            }
        }
        val uri = Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))
        start(context, Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
    }

    fun openContact(context: Context, c: ContactHit) {
        val uri = ContactsContract.Contacts.getLookupUri(c.id, c.lookupKey)
        start(context, Intent(Intent.ACTION_VIEW, uri))
    }

    fun dial(context: Context, number: String) =
        start(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))

    fun message(context: Context, number: String) =
        start(context, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))))

    fun openFile(context: Context, f: FileHit) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(f.uri, f.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        start(context, intent, "No app can open ${f.name}")
    }

    fun copy(context: Context, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Result", text))
        // Android 13+ shows its own "copied" confirmation.
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied $text", Toast.LENGTH_SHORT).show()
    }

    fun openCalendar(context: Context) =
        start(context, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))

    fun openWallpaperPicker(context: Context) =
        start(context, Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper & style"))

    fun openLauncherSettings(context: Context) =
        start(context, Intent(context, SettingsActivity::class.java))

    /** Pulls down the notification shade (swipe down on the home screen). */
    fun expandNotifications(context: Context) {
        try {
            val sbm = context.getSystemService("statusbar") ?: return
            sbm.javaClass.getMethod("expandNotificationsPanel").invoke(sbm)
        } catch (e: Throwable) {
            // Hidden API; if a future Android blocks it, the gesture simply does nothing.
        }
    }

    fun start(context: Context, intent: Intent, error: String = "Couldn't open that") {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
        }
    }
}
