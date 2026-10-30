package dev.orbit.launcher.search

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

/**
 * Searches files by name through MediaStore.
 *  - With the photo/video/music permissions: media files.
 *  - With "All files access" (optional, in Orbit settings): PDFs, documents, downloads too.
 */
class FileSearch(private val context: Context) {

    fun hasMediaPermission(): Boolean = listOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    ).any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()

    /** Call off the main thread. */
    fun search(query: String, limit: Int = 5): List<FileHit> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val allFiles = hasAllFilesAccess()
        if (!allFiles && !hasMediaPermission()) return emptyList()

        val escaped = q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val args = Bundle().apply {
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                "${FileColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\' AND ${FileColumns.MIME_TYPE} IS NOT NULL",
            )
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("%$escaped%"))
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${FileColumns.DATE_MODIFIED} DESC")
            putInt(ContentResolver.QUERY_ARG_LIMIT, 40)
        }
        val projection = arrayOf(
            FileColumns._ID,
            FileColumns.DISPLAY_NAME,
            FileColumns.MIME_TYPE,
            FileColumns.MEDIA_TYPE,
            FileColumns.RELATIVE_PATH,
            @Suppress("DEPRECATION") FileColumns.DATA,
        )
        val hits = ArrayList<Pair<FileHit, Int>>()
        try {
            context.contentResolver.query(
                MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL), projection, args, null,
            )?.use { c ->
                var order = 0
                while (c.moveToNext() && hits.size < 40) {
                    val id = c.getLong(0)
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2) ?: continue
                    val mediaType = c.getInt(3)
                    val folder = c.getString(4)?.trimEnd('/')
                    val path = c.getString(5)
                    val kind = when {
                        mediaType == FileColumns.MEDIA_TYPE_IMAGE -> FileKind.IMAGE
                        mediaType == FileColumns.MEDIA_TYPE_VIDEO -> FileKind.VIDEO
                        mediaType == FileColumns.MEDIA_TYPE_AUDIO -> FileKind.AUDIO
                        mime.startsWith("text/") || mime == "application/pdf" ||
                            mime.contains("document") || mime.contains("sheet") || mime.contains("presentation") ||
                            mime.contains("msword") -> FileKind.DOCUMENT
                        else -> FileKind.OTHER
                    }
                    val uri = when (kind) {
                        FileKind.IMAGE -> ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                        FileKind.VIDEO -> ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                        FileKind.AUDIO -> ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                        else -> {
                            // Other apps can't open a raw MediaStore "files" URI; share via FileProvider.
                            val f = path?.let(::File)?.takeIf { allFiles && it.canRead() } ?: continue
                            runCatching {
                                FileProvider.getUriForFile(context, "${context.packageName}.files", f)
                            }.getOrNull() ?: continue
                        }
                    }
                    val score = Matcher.score(q, name.substringBeforeLast('.')).coerceAtLeast(500) - order
                    hits += FileHit(name, mime, uri, kind, folder) to score
                    order++
                }
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return hits.sortedByDescending { it.second }.take(limit).map { it.first }
    }
}
