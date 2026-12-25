package com.quire.reader.feature.reader

import android.graphics.Bitmap

/**
 * Sealed hierarchy of things the reader pager can render.
 *
 * - [BitmapPage] — a pre-rendered bitmap (PDF, CBZ).
 * - [HtmlPage]   — an HTML chunk to hand to a WebView (EPUB).
 *
 * This abstraction lets the same Compose pager host all three formats without
 * caring about the underlying container format.
 */
sealed interface Page {
    data class BitmapPage(val bitmap: Bitmap, val label: String? = null) : Page
    data class HtmlPage(val html: String, val baseUrl: String? = null, val label: String? = null) : Page
}

/**
 * Implemented by each format backend. All methods are suspending because they
 * may do disk or zip I/O; the reader ViewModel calls them on Dispatchers.IO.
 */
interface PageProvider : AutoCloseable {
    val pageCount: Int
    suspend fun loadPage(index: Int): Page
    /** Optional: chapter / section title for the current page. */
    suspend fun titleForPage(index: Int): String? = null
}
