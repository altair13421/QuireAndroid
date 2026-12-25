package com.quire.reader.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A book in the library. The same row is used for PDF, EPUB and CBZ — the
 * [format] field tells the reader which page provider to spin up.
 *
 * The [sourceUri] is what we hand to ContentResolver to open the file. For
 * imported files we persist the SAF URI; for scanned folders we copy the
 * file into app-private storage so the row is independent of the source
 * remaining on disk.
 */
@Entity(tableName = "books")
data class Book(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,

    @ColumnInfo(name = "title")
    val title: String,

    @ColumnInfo(name = "author")
    val author: String? = null,

    @ColumnInfo(name = "format")
    val format: String, // BookFormat.name

    @ColumnInfo(name = "source_uri")
    val sourceUri: String,

    @ColumnInfo(name = "source_kind")
    val sourceKind: Int = SOURCE_KIND_LOCAL, // see constants below

    @ColumnInfo(name = "cover_path")
    val coverPath: String? = null,

    @ColumnInfo(name = "isbn")
    val isbn: String? = null,

    @ColumnInfo(name = "total_pages")
    val totalPages: Int = 0,

    @ColumnInfo(name = "current_page")
    val currentPage: Int = 0,

    @ColumnInfo(name = "current_anchor")
    val currentAnchor: String? = null, // EPUB chapter href or CBZ image index

    @ColumnInfo(name = "total_session_ms")
    val totalSessionMs: Long = 0L,

    @ColumnInfo(name = "last_opened_at")
    val lastOpenedAt: Long = 0L,

    @ColumnInfo(name = "added_at")
    val addedAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "finished_at")
    val finishedAt: Long? = null
) {
    companion object {
        const val SOURCE_KIND_LOCAL = 0
        const val SOURCE_KIND_SAF_URI = 1
    }
}
