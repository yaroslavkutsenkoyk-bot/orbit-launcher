package dev.orbit.launcher.search

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts
import androidx.core.content.ContextCompat

class ContactsSearch(private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    /** Call off the main thread. */
    fun search(query: String, limit: Int = 3): List<ContactHit> {
        if (!hasPermission() || query.isBlank()) return emptyList()
        val uri = Uri.withAppendedPath(Contacts.CONTENT_FILTER_URI, Uri.encode(query))
        val projection = arrayOf(
            Contacts._ID,
            Contacts.LOOKUP_KEY,
            Contacts.DISPLAY_NAME_PRIMARY,
            Contacts.PHOTO_THUMBNAIL_URI,
            Contacts.HAS_PHONE_NUMBER,
        )
        val found = ArrayList<Pair<ContactHit, Int>>()
        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                while (c.moveToNext() && found.size < 20) {
                    val id = c.getLong(0)
                    val name = c.getString(2) ?: continue
                    val hasPhone = c.getInt(4) > 0
                    val hit = ContactHit(
                        id = id,
                        lookupKey = c.getString(1) ?: "",
                        name = name,
                        photoUri = c.getString(3)?.let(Uri::parse),
                        phone = null,
                    )
                    // The provider also matches emails/nicknames; name matches go first.
                    found += (if (hasPhone) hit.copy(phone = "") else hit) to Matcher.score(query, name)
                }
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return found.sortedByDescending { it.second }
            .take(limit)
            .map { (hit, _) -> if (hit.phone != null) hit.copy(phone = primaryNumber(hit.id)) else hit }
    }

    private fun primaryNumber(contactId: Long): String? = try {
        context.contentResolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.NUMBER),
            "${Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            "${Phone.IS_SUPER_PRIMARY} DESC, ${Phone.IS_PRIMARY} DESC",
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (e: Exception) {
        null
    }
}
