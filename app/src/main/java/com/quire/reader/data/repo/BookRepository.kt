package com.quire.reader.data.repo

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.quire.reader.core.util.BookFormat
import com.quire.reader.core.util.FileUtils
import com.quire.reader.data.entity.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Repository that owns the [Book] table and all the import / scan / delete
 * flows around it.
 *
 * Importantly, this class is the *only* place that decides how a book's
 * `sourceUri` is stored:
 * - **Imported from a single SAF document** — we persist the URI grant and
 *   read straight from the source, no copies. `sourceKind = SOURCE_KIND_SAF_URI`.
 * - **Scanned from a folder** — we copy the file into the app's private
 *   storage so the book keeps working even if the original is moved or the
 *   folder revoked. `sourceKind = SOURCE_KIND_LOCAL`.
 */
class BookRepository(
    private val context: Context,
    private val bookDao: com.quire.reader.data.dao.BookDao,
    private val sessionDao: com.quire.reader.data.dao.SessionDao
) {

    private val booksDir: File by lazy {
        File(context.filesDir, "books").apply { mkdirs() }
    }

    fun observeAll(): Flow<List<Book>> = bookDao.observeAll()

    fun observeRecent(limit: Int = 8): Flow<List<Book>> = bookDao.observeRecent(limit)

    fun observeById(id: Long): Flow<Book?> = bookDao.observeById(id)

    fun observeReadNext(): Flow<Book?> = bookDao.observeReadNext()

    fun search(query: String): Flow<List<Book>> =
        if (query.isBlank()) bookDao.observeAll() else bookDao.search(query)

    suspend fun getById(id: Long): Book? = withContext(Dispatchers.IO) { bookDao.getById(id) }

    /**
     * Import a single SAF document as a new book. The URI grant must already
     * have been taken persistably by the caller.
     */
    suspend fun importFromSaf(uri: Uri, displayName: String?): Book? = withContext(Dispatchers.IO) {
        val name = displayName ?: FileUtils.displayName(context, uri) ?: "book"
        val ext = FileUtils.extensionOf(name)
        val format = BookFormat.fromExtension(ext)
        if (format == BookFormat.UNKNOWN) {
            Log.w(TAG, "Ignoring unknown file type: $name")
            return@withContext null
        }

        val titleGuess = name.substringBeforeLast('.', name)
        val book = Book(
            title = titleGuess,
            format = format.name,
            sourceUri = uri.toString(),
            sourceKind = Book.SOURCE_KIND_SAF_URI
        )
        val id = bookDao.insert(book)
        bookDao.getById(id)
    }

    /**
     * Walk a SAF tree, importing any PDF/EPUB/CBZ file found. Files are
     * copied into private storage so subsequent reads don't depend on the
     * source folder remaining accessible.
     *
     * Returns the number of books added.
     */
    suspend fun scanFolder(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext 0
        var added = 0
        walk(root) { doc ->
            if (!doc.isFile) return@walk
            val name = doc.name ?: return@walk
            val ext = FileUtils.extensionOf(name)
            val format = BookFormat.fromExtension(ext)
            if (format == BookFormat.UNKNOWN) return@walk

            val localFile = runCatching {
                context.contentResolver.openInputStream(doc.uri)?.use { input ->
                    val target = File(booksDir, "${System.currentTimeMillis()}_$name")
                        .apply { parentFile?.mkdirs() }
                    target.outputStream().use { input.copyTo(it) }
                    target
                }
            }.getOrNull() ?: return@walk

            val titleGuess = name.substringBeforeLast('.', name)
            val book = Book(
                title = titleGuess,
                format = format.name,
                sourceUri = localFile.absolutePath,
                sourceKind = Book.SOURCE_KIND_LOCAL
            )
            bookDao.insert(book)
            added++
        }
        added
    }

    private suspend fun walk(doc: DocumentFile, visit: suspend (DocumentFile) -> Unit) {
        visit(doc)
        for (child in doc.listFiles()) walk(child, visit)
    }

    suspend fun updateProgress(bookId: Long, page: Int, anchor: String?) {
        bookDao.updateProgress(bookId, page, anchor, System.currentTimeMillis())
    }

    suspend fun addReadingTime(bookId: Long, deltaMs: Long) {
        bookDao.addReadingTime(bookId, deltaMs, System.currentTimeMillis())
    }

    suspend fun markFinished(bookId: Long, finished: Boolean) {
        if (finished) bookDao.markFinished(bookId, System.currentTimeMillis())
        else bookDao.markUnfinished(bookId)
    }

    suspend fun setTotalPages(bookId: Long, total: Int) {
        val b = bookDao.getById(bookId) ?: return
        if (b.totalPages == total) return
        bookDao.update(b.copy(totalPages = total))
    }

    suspend fun setMetadata(
        bookId: Long,
        title: String? = null,
        author: String? = null,
        coverPath: String? = null,
        isbn: String? = null
    ) {
        val b = bookDao.getById(bookId) ?: return
        bookDao.update(
            b.copy(
                title = title ?: b.title,
                author = author ?: b.author,
                coverPath = coverPath ?: b.coverPath,
                isbn = isbn ?: b.isbn
            )
        )
    }

    suspend fun deleteBook(bookId: Long) = withContext(Dispatchers.IO) {
        val b = bookDao.getById(bookId) ?: return@withContext
        if (b.sourceKind == Book.SOURCE_KIND_LOCAL) {
            runCatching { File(b.sourceUri).delete() }
        }
        bookDao.deleteById(bookId)
    }

    suspend fun totalReadingTimeMs(bookId: Long): Long = sessionDao.totalDurationFor(bookId)

    companion object {
        private const val TAG = "BookRepository"
    }
}
