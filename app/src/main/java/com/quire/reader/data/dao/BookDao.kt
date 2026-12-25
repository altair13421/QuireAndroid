package com.quire.reader.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.quire.reader.data.entity.Book
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {

    @Query("SELECT * FROM books ORDER BY added_at DESC")
    fun observeAll(): Flow<List<Book>>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun getById(id: Long): Book?

    @Query("SELECT * FROM books WHERE id = :id")
    fun observeById(id: Long): Flow<Book?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(book: Book): Long

    @Update
    suspend fun update(book: Book)

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** Books with a recorded last-opened timestamp, newest first. */
    @Query("SELECT * FROM books WHERE last_opened_at > 0 ORDER BY last_opened_at DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<Book>>

    /**
     * Read-next recommendation: the most recently opened book whose
     * progress has not been marked finished.
     */
    @Query(
        """
        SELECT * FROM books
        WHERE last_opened_at > 0
          AND finished_at IS NULL
          AND (total_pages = 0 OR current_page < total_pages)
        ORDER BY last_opened_at DESC
        LIMIT 1
        """
    )
    fun observeReadNext(): Flow<Book?>

    @Query("UPDATE books SET current_page = :page, current_anchor = :anchor, last_opened_at = :now WHERE id = :id")
    suspend fun updateProgress(id: Long, page: Int, anchor: String?, now: Long)

    @Query("UPDATE books SET total_session_ms = total_session_ms + :deltaMs, last_opened_at = :now WHERE id = :id")
    suspend fun addReadingTime(id: Long, deltaMs: Long, now: Long)

    @Query("UPDATE books SET finished_at = :now WHERE id = :id")
    suspend fun markFinished(id: Long, now: Long)

    @Query("UPDATE books SET finished_at = NULL WHERE id = :id")
    suspend fun markUnfinished(id: Long)

    @Query("SELECT * FROM books WHERE title LIKE '%' || :q || '%' OR author LIKE '%' || :q || '%' ORDER BY last_opened_at DESC")
    fun search(q: String): Flow<List<Book>>
}
