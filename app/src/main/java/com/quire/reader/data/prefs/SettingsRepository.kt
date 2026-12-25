package com.quire.reader.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.quire.reader.core.util.ReadingDirection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "quire_settings")

/** Theme mode picked by the user. */
enum class ThemeMode { SYSTEM, LIGHT, DARK, OLED }

/**
 * Whether the surface colors should be dark for the given [mode]. The SYSTEM
 * case is resolved by the caller via [android.content.res.Configuration].
 */
fun isDarkMode(mode: ThemeMode, systemInDark: Boolean): Boolean = when (mode) {
    ThemeMode.SYSTEM -> systemInDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK, ThemeMode.OLED -> true
}

/**
 * Wrapper around the preferences DataStore. Exposes typed flows so the UI can
 * react to setting changes without manual key handling.
 */
class SettingsRepository(context: Context) {

    private val ds = context.applicationContext.dataStore

    val themeMode: Flow<ThemeMode> = ds.data.map { p ->
        runCatching { ThemeMode.valueOf(p[KEY_THEME_MODE] ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)
    }

    val fontScale: Flow<Float> = ds.data.map { p ->
        (p[KEY_FONT_SCALE] ?: 100) / 100f
    }

    val fontFamily: Flow<String> = ds.data.map { p ->
        p[KEY_FONT_FAMILY] ?: "serif"
    }

    val readingDirection: Flow<ReadingDirection> = ds.data.map { p ->
        runCatching { ReadingDirection.valueOf(p[KEY_READING_DIR] ?: ReadingDirection.LTR.name) }
            .getOrDefault(ReadingDirection.LTR)
    }

    val continueNotificationEnabled: Flow<Boolean> = ds.data.map { p ->
        p[KEY_CONTINUE_NOTIFY] ?: true
    }

    val lookupMetadataEnabled: Flow<Boolean> = ds.data.map { p ->
        p[KEY_LOOKUP_METADATA] ?: true
    }

    val brightnessOverride: Flow<Float?> = ds.data.map { p ->
        val v = p[KEY_BRIGHTNESS]
        if (v == null || v < 0 || v > 100) null else v / 100f
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        ds.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setFontScale(scale: Float) {
        ds.edit { it[KEY_FONT_SCALE] = (scale * 100).toInt().coerceIn(60, 220) }
    }

    suspend fun setFontFamily(family: String) {
        ds.edit { it[KEY_FONT_FAMILY] = family }
    }

    suspend fun setReadingDirection(dir: ReadingDirection) {
        ds.edit { it[KEY_READING_DIR] = dir.name }
    }

    suspend fun setContinueNotificationEnabled(enabled: Boolean) {
        ds.edit { it[KEY_CONTINUE_NOTIFY] = enabled }
    }

    suspend fun setLookupMetadataEnabled(enabled: Boolean) {
        ds.edit { it[KEY_LOOKUP_METADATA] = enabled }
    }

    suspend fun setBrightnessOverride(value: Float?) {
        ds.edit {
            if (value == null) it.remove(KEY_BRIGHTNESS)
            else it[KEY_BRIGHTNESS] = (value * 100).toInt().coerceIn(0, 100)
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_FONT_SCALE = intPreferencesKey("font_scale")
        private val KEY_FONT_FAMILY = stringPreferencesKey("font_family")
        private val KEY_READING_DIR = stringPreferencesKey("reading_direction")
        private val KEY_CONTINUE_NOTIFY = booleanPreferencesKey("continue_notification")
        private val KEY_LOOKUP_METADATA = booleanPreferencesKey("lookup_metadata")
        private val KEY_BRIGHTNESS = intPreferencesKey("brightness_override")
    }
}
