package com.quire.reader.di

import android.content.Context
import androidx.room.Room
import com.quire.reader.data.dao.BookDao
import com.quire.reader.data.dao.SessionDao
import com.quire.reader.data.dao.TagDao
import com.quire.reader.data.db.QuireDatabase
import com.quire.reader.data.prefs.SettingsRepository
import com.quire.reader.data.repo.BookRepository
import com.quire.reader.data.repo.OpenLibraryClient
import com.quire.reader.data.repo.SessionRepository
import com.quire.reader.service.ContinueReadingNotifier

/**
 * Tiny manual DI container — no Hilt, no Koin. Holds the singletons the app
 * needs across the activity lifetime and exposes them as plain fields. Each
 * ViewModelFactory reaches into [get] to wire up its dependencies.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: QuireDatabase by lazy {
        Room.databaseBuilder(appContext, QuireDatabase::class.java, "quire.db")
            .fallbackToDestructiveMigration()
            .build()
    }

    val bookDao: BookDao get() = database.bookDao()
    val sessionDao: SessionDao get() = database.sessionDao()
    val tagDao: TagDao get() = database.tagDao()

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(appContext)
    }

    val bookRepository: BookRepository by lazy {
        BookRepository(appContext, bookDao, sessionDao)
    }

    val sessionRepository: SessionRepository by lazy {
        SessionRepository(sessionDao)
    }

    val openLibraryClient: OpenLibraryClient by lazy {
        OpenLibraryClient(appContext)
    }

    val continueReadingNotifier: ContinueReadingNotifier by lazy {
        ContinueReadingNotifier(appContext, bookRepository, settingsRepository)
    }
}
