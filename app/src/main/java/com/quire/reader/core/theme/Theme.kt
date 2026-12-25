package com.quire.reader.core.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.quire.reader.data.prefs.SettingsRepository
import com.quire.reader.data.prefs.ThemeMode
import com.quire.reader.data.prefs.isDarkMode

/**
 * Material 3 theme wrapper with three explicit modes:
 *
 * - [ThemeMode.SYSTEM]    — follows Android's dark-mode toggle.
 * - [ThemeMode.LIGHT]     — forced light, useful on OLED-unfriendly screens.
 * - [ThemeMode.DARK]      — Material You dark using the device's wallpaper tint.
 * - [ThemeMode.OLED]      — true-black surfaces, optimised for AMOLED panels
 *                           (every surface is #000000 so the screen effectively
 *                           powers off in those regions).
 */
@Composable
fun QuireTheme(
    settingsRepository: SettingsRepository,
    content: @Composable () -> Unit
) {
    val themeMode by settingsRepository.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val configuration = LocalConfiguration.current
    val systemInDark = (configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
        android.content.res.Configuration.UI_MODE_NIGHT_YES
    val useDark = isDarkMode(themeMode, systemInDark)
    val context = LocalContext.current

    val colorScheme = remember(themeMode, useDark) {
        when (themeMode) {
            ThemeMode.OLED -> OledColorScheme
            else -> if (useDark) {
                runCatching { dynamicDarkColorScheme(context) }.getOrElse { DefaultDarkScheme }
            } else {
                runCatching { dynamicLightColorScheme(context) }.getOrElse { DefaultLightScheme }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = QuireTypography,
        content = content
    )
}

/** True-black palette. Every primary surface is #000000 so AMOLED pixels switch off. */
val OledColorScheme = darkColorScheme(
    primary = Color(0xFFE6E6E6),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF1A1A1A),
    onPrimaryContainer = Color(0xFFE6E6E6),
    secondary = Color(0xFFB0B0B0),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF141414),
    onSecondaryContainer = Color(0xFFE0E0E0),
    tertiary = Color(0xFFA0A0A0),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF1F1F1F),
    onTertiaryContainer = Color(0xFFE0E0E0),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF2A1414),
    onErrorContainer = Color(0xFFFFB4AB),
    background = Color(0xFF000000),
    onBackground = Color(0xFFE6E6E6),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFE6E6E6),
    surfaceVariant = Color(0xFF0C0C0C),
    onSurfaceVariant = Color(0xFFC6C6C6),
    surfaceTint = Color(0xFFE6E6E6),
    inverseSurface = Color(0xFFE6E6E6),
    inverseOnSurface = Color(0xFF000000),
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF222222),
    scrim = Color(0xFF000000)
)

val DefaultDarkScheme = darkColorScheme()
val DefaultLightScheme = lightColorScheme()
