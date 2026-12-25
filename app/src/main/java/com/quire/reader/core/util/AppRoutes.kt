package com.quire.reader.core.util

/**
 * Centralised route constants so the navigation graph and the notification
 * intent extra stay in sync.
 */
object AppRoutes {
    const val HOME = "home"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val READER = "reader/{bookId}"

    const val ARG_BOOK_ID = "bookId"
    const val EXTRA_BOOK_ID = "com.quire.reader.book_id"
    const val ACTION_OPEN_BOOK = "com.quire.reader.OPEN_BOOK"

    fun reader(bookId: Long): String = "reader/$bookId"
}

/**
 * Supported book container formats.
 */
enum class BookFormat { PDF, EPUB, CBZ, UNKNOWN;

    companion object {
        fun fromExtension(ext: String): BookFormat = when (ext.lowercase().trimStart('.')) {
            "pdf" -> PDF
            "epub" -> EPUB
            "cbz" -> CBZ
            else -> UNKNOWN
        }

        fun fromMime(mime: String?): BookFormat {
            if (mime == null) return UNKNOWN
            return when (mime.lowercase()) {
                "application/pdf" -> PDF
                "application/epub+zip" -> EPUB
                "application/vnd.comicbook+zip", "application/x-cbz", "application/zip" -> CBZ
                else -> UNKNOWN
            }
        }
    }
}

/**
 * Direction the user wants pages to advance.
 */
enum class ReadingDirection { LTR, RTL, VERTICAL }
