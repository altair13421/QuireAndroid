package com.quire.reader.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.quire.reader.MainActivity
import com.quire.reader.R
import com.quire.reader.core.util.AppRoutes
import com.quire.reader.data.entity.Book
import com.quire.reader.data.prefs.SettingsRepository
import com.quire.reader.data.repo.BookRepository
import kotlinx.coroutines.flow.first

/**
 * Posts (and dismisses) the "Continue reading" notification.
 *
 * CRITICAL DESIGN CONSTRAINT — there is no foreground or background service.
 * This notifier is invoked exactly once per app session, from
 * [com.quire.reader.MainActivity]'s lifecycle observer the first time the
 * activity enters STARTED. The notification is dismissed automatically when:
 *
 *   - the user opens the suggested book (handled by [com.quire.reader.QuireNavHost]
 *     calling [cancel] after a navigation to the reader route), or
 *   - the activity leaves the foreground (handled by the lifecycle observer
 *     calling [cancel] in its onStop).
 *
 * The notification is constructed with a low importance channel so it shows
 * silently and does not interrupt the user.
 */
class ContinueReadingNotifier(
    private val context: Context,
    private val bookRepository: BookRepository,
    private val settings: SettingsRepository
) {

    suspend fun maybePostOnLaunch() {
        val enabled = settings.continueNotificationEnabled.first()
        if (!enabled) return

        val book: Book = bookRepository.observeReadNext().first() ?: return
        post(book)
    }

    fun post(book: Book) {
        ensureChannel()
        val intent = Intent(context, MainActivity::class.java).apply {
            action = AppRoutes.ACTION_OPEN_BOOK
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AppRoutes.EXTRA_BOOK_ID, book.id)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        else PendingIntent.FLAG_UPDATE_CURRENT
        val pi = PendingIntent.getActivity(context, book.id.toInt(), intent, flags)

        val title = context.getString(R.string.notif_continue_title)
        val text = if (book.totalPages > 0) {
            context.getString(R.string.notif_continue_text, book.currentPage + 1, book.totalPages)
        } else {
            context.getString(R.string.notif_continue_tap)
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setSubText(book.title)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(NOTIFICATION_ID, notif)
        }
    }

    fun cancel() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private var channelCreated = false
    private fun ensureChannel() {
        if (channelCreated) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_reading),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.channel_reading_desc)
                setShowBadge(false)
            }
            mgr.createNotificationChannel(channel)
        }
        channelCreated = true
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "quire.reading"
    }
}
