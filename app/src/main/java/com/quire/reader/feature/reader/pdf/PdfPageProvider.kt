package com.quire.reader.feature.reader.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.quire.reader.data.entity.Book
import com.quire.reader.feature.reader.Page
import com.quire.reader.feature.reader.PageProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * PdfRenderer-backed page provider. Renders each page to a 32-bit ARGB bitmap
 * at the device's screen density × 1.4 (a comfortable over-render that keeps
 * text crisp without blowing through memory).
 *
 * Bitmaps are produced on demand and not cached here — the Compose layer uses
 * a small LruCache keyed by page index. This keeps memory bounded even for
 * 500-page textbooks.
 */
class PdfPageProvider private constructor(
    private val pfd: ParcelFileDescriptor,
    private val renderWidth: Int
) : PageProvider {

    private val renderer = PdfRenderer(pfd)
    override val pageCount: Int get() = renderer.pageCount

    override suspend fun loadPage(index: Int): Page = withContext(Dispatchers.IO) {
        require(index in 0 until pageCount) { "page $index out of range" }
        renderer.openPage(index).use { page ->
            val ratio = page.height.toFloat() / page.width.toFloat()
            val targetW = renderWidth
            val targetH = (targetW * ratio).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            // Fill background white for PDFs (their pages are always paper)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            Page.BitmapPage(bmp, label = "Page ${index + 1}")
        }
    }

    override suspend fun titleForPage(index: Int): String? = "Page ${index + 1}"

    override fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
    }

    companion object {
        suspend fun open(context: Context, book: Book, renderWidth: Int): PdfPageProvider =
            withContext(Dispatchers.IO) {
                val pfd = when (book.sourceKind) {
                    Book.SOURCE_KIND_LOCAL -> {
                        val file = File(book.sourceUri)
                        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    }
                    Book.SOURCE_KIND_SAF_URI -> {
                        val uri = Uri.parse(book.sourceUri)
                        context.contentResolver.openFileDescriptor(uri, "r")
                            ?: error("could not open PDF: ${book.sourceUri}")
                    }
                    else -> error("unknown source kind ${book.sourceKind}")
                }
                PdfPageProvider(pfd, renderWidth)
            }
    }
}
