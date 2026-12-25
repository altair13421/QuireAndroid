package com.quire.reader.feature.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.quire.reader.QuireApp
import com.quire.reader.core.util.ReadingDirection
import com.quire.reader.data.prefs.SettingsRepository
import com.quire.reader.data.prefs.ThemeMode
import com.quire.reader.di.AppContainer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontScale: Float = 1.0f,
    val fontFamily: String = "serif",
    val readingDirection: ReadingDirection = ReadingDirection.LTR,
    val continueNotify: Boolean = true,
    val lookupMetadata: Boolean = true
)

class SettingsViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val settings: SettingsRepository = container.settingsRepository

    // Combine the first 5 settings into a partial, then bolt on the 6th —
    // the typed combine() overload only supports up to 5 flows.
    private data class Partial(
        val themeMode: ThemeMode,
        val fontScale: Float,
        val fontFamily: String,
        val readingDirection: ReadingDirection,
        val continueNotify: Boolean
    )

    private val partial: Flow<Partial> = combine(
        settings.themeMode,
        settings.fontScale,
        settings.fontFamily,
        settings.readingDirection,
        settings.continueNotificationEnabled
    ) { theme, scale, family, dir, cont ->
        Partial(theme, scale, family, dir, cont)
    }

    val state: StateFlow<SettingsUiState> = combine(
        partial,
        settings.lookupMetadataEnabled
    ) { p, lookup ->
        SettingsUiState(
            themeMode = p.themeMode,
            fontScale = p.fontScale,
            fontFamily = p.fontFamily,
            readingDirection = p.readingDirection,
            continueNotify = p.continueNotify,
            lookupMetadata = lookup
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settings.setThemeMode(mode) }
    fun setFontScale(scale: Float) = viewModelScope.launch { settings.setFontScale(scale) }
    fun setFontFamily(family: String) = viewModelScope.launch { settings.setFontFamily(family) }
    fun setReadingDirection(dir: ReadingDirection) = viewModelScope.launch { settings.setReadingDirection(dir) }
    fun setContinueNotify(enabled: Boolean) = viewModelScope.launch { settings.setContinueNotificationEnabled(enabled) }
    fun setLookupMetadata(enabled: Boolean) = viewModelScope.launch { settings.setLookupMetadataEnabled(enabled) }

    companion object {
        fun factory(): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = QuireApp.get()
                SettingsViewModel(app, app.container)
            }
        }
    }
}
