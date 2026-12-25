package com.quire.reader.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.quire.reader.data.entity.ReadingSession
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: ReadingSession): Long

    @Query("UPDATE reading_sessions SET ended_at = :endedAt, duration_ms = :durationMs, to_page = :toPage WHERE id = :id")
    suspend fun close(id: Long, endedAt: Long, durationMs: Long, toPage: Int)

    @Query("SELECT * FROM reading_sessions WHERE book_id = :bookId ORDER BY started_at DESC")
    fun observeForBook(bookId: Long): Flow<List<ReadingSession>>

    @Query("SELECT * FROM reading_sessions WHERE id = :id")
    suspend fun getById(id: Long): ReadingSession?

    @Query("SELECT COALESCE(SUM(duration_ms), 0) FROM reading_sessions WHERE book_id = :bookId")
    suspend fun totalDurationFor(bookId: Long): Long
}
