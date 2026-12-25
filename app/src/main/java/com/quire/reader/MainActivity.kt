package com.quire.reader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.quire.reader.core.theme.QuireTheme
import com.quire.reader.core.util.AppRoutes
import com.quire.reader.di.AppContainer
import kotlinx.coroutines.launch

/**
 * Single-activity host. Owns the Compose tree, asks for POST_NOTIFICATIONS once,
 * and wires the [ContinueReadingObserver] that fires the continue-reading
 * notification only when the activity is foregrounded.
 */
class MainActivity : ComponentActivity() {

    private val container: AppContainer
        get() = (application as QuireApp).container

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* result ignored — notifier silently no-ops on denial */ }

    private lateinit var continueObserver: ContinueReadingObserver

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Splash → real theme as soon as Compose attaches
        setTheme(R.style.Theme_Quire)

        continueObserver = ContinueReadingObserver(container)
        lifecycle.addObserver(continueObserver)

        maybeAskNotificationPermission()

        setContent {
            QuireTheme(settingsRepository = container.settingsRepository) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    color = MaterialTheme.colorScheme.background
                ) {
                    QuireNavHost(container = container, initialIntent = intent)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        NavHostBus.emit(intent)
    }

    private fun maybeAskNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    /**
     * Lifecycle-bound observer that posts the continue-reading notification the
     * first time the activity enters STARTED in a process session. Dismissed
     * automatically when the user opens the suggested book.
     */
    private inner class ContinueReadingObserver(
        private val container: AppContainer
    ) : DefaultLifecycleObserver {

        private var firedThisSession = false

        override fun onStart(owner: LifecycleOwner) {
            if (firedThisSession) return
            firedThisSession = true
            owner.lifecycleScope.launch {
                container.continueReadingNotifier.maybePostOnLaunch()
            }
        }

        override fun onStop(owner: LifecycleOwner) {
            // Explicitly cancel any lingering in-app nudge — we never want it
            // visible while the app is closed.
            container.continueReadingNotifier.cancel()
        }
    }
}

/**
 * Tiny bus so that [MainActivity.onNewIntent] can push a fresh intent into the
 * Compose navigation graph (used when the user taps the continue-reading
 * notification while the app is already open).
 */
object NavHostBus {
    private val emitters = mutableListOf<(android.content.Intent) -> Unit>()

    fun observe(block: (android.content.Intent) -> Unit) {
        emitters.add(block)
    }

    fun forget(block: (android.content.Intent) -> Unit) {
        emitters.remove(block)
    }

    fun emit(intent: android.content.Intent) {
        emitters.toList().forEach { runCatching { it(intent) } }
    }
}
