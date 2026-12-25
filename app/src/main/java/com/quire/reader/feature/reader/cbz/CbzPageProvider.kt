package com.quire.reader.feature.reader.cbz

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.quire.reader.data.entity.Book
import com.quire.reader.feature.reader.Page
import com.quire.reader.feature.reader.PageProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * CBZ page provider. Streams the archive via [ZipInputStream] for SAF-backed
 * books and uses [ZipFile] (random access) for local files — the latter
 * avoids re-reading the whole archive when the user jumps around.
 */
class CbzPageProvider private constructor(
    private val open: suspend (Int) -> InputStream?,
    private val imageEntries: List<String>
) : PageProvider {

    override val pageCount: Int get() = imageEntries.size

    override suspend fun loadPage(index: Int): Page = withContext(Dispatchers.IO) {
        val entry = imageEntries.getOrNull(index) ?: error("page $index out of range")
        val bmp: Bitmap? = open(index)?.use { input ->
            BitmapFactory.decodeStream(input)
        }
        val safeBmp = bmp ?: error("could not decode image $entry")
        Page.BitmapPage(safeBmp, label = entry)
    }

    override suspend fun titleForPage(index: Int): String? = imageEntries.getOrNull(index)

    override fun close() {
        // Each per-page open() opens and closes its own input stream — no
        // long-lived handles to release here.
    }

    companion object {
        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

        suspend fun open(context: Context, book: Book): CbzPageProvider =
            withContext(Dispatchers.IO) {
                when (book.sourceKind) {
                    Book.SOURCE_KIND_LOCAL -> {
                        val file = File(book.sourceUri)
                        val zip = ZipFile(file)
                        val entries = zip.entries()
                            .toList()
                            .filter { entry ->
                                val dot = entry.name.lastIndexOf('.')
                                if (dot < 0) false else
                                    entry.name.substring(dot + 1).lowercase() in IMAGE_EXTS
                            }
                            .sortedBy { it.name }
                            .map { it.name }
                        val opener: suspend (Int) -> InputStream? = { idx ->
                            val name = entries.getOrNull(idx)
                            if (name == null) null else zip.getInputStream(zip.getEntry(name))
                        }
                        CbzPageProvider(opener, entries)
                    }
                    Book.SOURCE_KIND_SAF_URI -> {
                        val uri = Uri.parse(book.sourceUri)
                        // SAF URIs are stream-only — list entries by walking
                        // the ZipInputStream once, then re-stream on demand.
                        val entries = mutableListOf<String>()
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            ZipInputStream(input).use { zis ->
                                var e = zis.nextEntry
                                while (e != null) {
                                    if (!e.isDirectory) {
                                        val dot = e.name.lastIndexOf('.')
                                        if (dot >= 0 &&
                                            e.name.substring(dot + 1).lowercase() in IMAGE_EXTS
                                        ) entries.add(e.name)
                                    }
                                    zis.closeEntry()
                                    e = zis.nextEntry
                                }
                            }
                        }
                        entries.sort()
                        val opener: suspend (Int) -> InputStream? = { idx ->
                            val target = entries.getOrNull(idx)
                            if (target == null) {
                                null
                            } else {
                                // Re-stream the archive to find the entry — CBZ
                                // files are small enough (~50–500 MB) that this is
                                // cheaper than caching the whole archive in RAM.
                                val out = ByteArrayOutputStream()
                                context.contentResolver.openInputStream(uri)?.use { input ->
                                    ZipInputStream(input).use { zis ->
                                        var e = zis.nextEntry
                                        while (e != null) {
                                            if (e.name == target) {
                                                zis.copyTo(out)
                                                break
                                            }
                                            zis.closeEntry()
                                            e = zis.nextEntry
                                        }
                                    }
                                }
                                ByteArrayInputStream(out.toByteArray())
                            }
                        }
                        CbzPageProvider(opener, entries)
                    }
                    else -> error("unknown source kind ${book.sourceKind}")
                }
            }
    }
}
