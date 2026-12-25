package com.quire.reader.core.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/**
 * Helpers for working with content URIs returned by the Storage Access
 * Framework. SAF gives us stable URI permissions across reboots once
 * [android.content.Context.takePersistableUriPermission] has been called.
 */
object FileUtils {

    /** Best-effort filename extraction from a SAF content:// URI. */
    fun displayName(context: Context, uri: Uri): String? {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)
                }
            }
        }
        return uri.lastPathSegment
    }

    fun extensionOf(name: String?): String {
        if (name.isNullOrBlank()) return ""
        val dot = name.lastIndexOf('.')
        return if (dot < 0) "" else name.substring(dot + 1)
    }

    /** Copy a SAF URI into a local file under [dir]. Returns the new file. */
    fun copyUriToFile(context: Context, uri: Uri, dir: File, suggestedName: String): File {
        if (!dir.exists()) dir.mkdirs()
        val safeName = suggestedName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(dir, safeName)
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Could not open input stream for $uri" }
            target.outputStream().use { output -> input.copyTo(output) }
        }
        return target
    }

    fun Context.openInputStreamOrNull(uri: Uri): InputStream? = runCatching {
        contentResolver.openInputStream(uri)
    }.getOrNull()

    fun File.copyTo(target: File) {
        inputStream().use { input -> target.outputStream().use { input.copyTo(it) } }
    }
}
