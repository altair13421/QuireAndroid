package com.quire.reader.data.repo

import android.util.Log
import com.quire.reader.data.dao.SessionDao
import com.quire.reader.data.entity.ReadingSession

/**
 * Tracks active reading sessions. Each call to [start] should be balanced by
 * a single call to [end] with the resulting [ReadingSession.id].
 */
class SessionRepository(
    private val sessionDao: SessionDao
) {
    suspend fun start(bookId: Long, fromPage: Int): Long {
        val now = System.currentTimeMillis()
        return sessionDao.insert(
            ReadingSession(
                bookId = bookId,
                startedAt = now,
                fromPage = fromPage,
                toPage = fromPage
            )
        )
    }

    /**
     * Close the session. Returns the elapsed milliseconds since [start] so the
     * caller can fold it into [com.quire.reader.data.entity.Book.totalSessionMs].
     */
    suspend fun end(sessionId: Long, toPage: Int): Long {
        val now = System.currentTimeMillis()
        val started = sessionDao.getById(sessionId)?.startedAt ?: now
        val duration = (now - started).coerceAtLeast(0L)
        runCatching {
            sessionDao.close(sessionId, now, duration, toPage)
        }.onFailure { Log.w(TAG, "end session failed: ${it.message}") }
        return duration
    }

    fun observeForBook(bookId: Long) = sessionDao.observeForBook(bookId)

    suspend fun totalDurationFor(bookId: Long): Long = sessionDao.totalDurationFor(bookId)

    companion object { private const val TAG = "SessionRepository" }
}
