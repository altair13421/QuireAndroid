package com.quire.reader

import android.app.Application
import com.quire.reader.di.AppContainer

/**
 * Application entry point. Holds the [AppContainer] that owns singletons
 * (database, repositories, settings, notifier) for the lifetime of the process.
 *
 * No background services, no WorkManager, no scheduled jobs — Quire is fully
 * silent while the user is not interacting with it.
 */
class QuireApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        container = AppContainer(this)
    }

    companion object {
        @Volatile
        private var instance: QuireApp? = null

        fun get(): QuireApp =
            instance ?: error("QuireApp not yet initialised")
    }
}
