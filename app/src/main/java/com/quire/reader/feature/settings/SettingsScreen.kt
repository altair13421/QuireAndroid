package com.quire.reader.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.quire.reader.R
import com.quire.reader.core.util.ReadingDirection
import com.quire.reader.data.prefs.ThemeMode
import com.quire.reader.di.AppContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory())
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            // Theme
            item {
                SettingsCard(stringResource(R.string.settings_theme)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeChip(
                            label = stringResource(R.string.settings_theme_system),
                            selected = state.themeMode == ThemeMode.SYSTEM,
                            onClick = { vm.setThemeMode(ThemeMode.SYSTEM) }
                        )
                        ThemeChip(
                            label = stringResource(R.string.settings_theme_light),
                            selected = state.themeMode == ThemeMode.LIGHT,
                            onClick = { vm.setThemeMode(ThemeMode.LIGHT) }
                        )
                        ThemeChip(
                            label = stringResource(R.string.settings_theme_dark),
                            selected = state.themeMode == ThemeMode.DARK,
                            onClick = { vm.setThemeMode(ThemeMode.DARK) }
                        )
                        ThemeChip(
                            label = stringResource(R.string.settings_theme_oled),
                            selected = state.themeMode == ThemeMode.OLED,
                            onClick = { vm.setThemeMode(ThemeMode.OLED) }
                        )
                    }
                }
            }

            // Reading direction
            item {
                SettingsCard(stringResource(R.string.reader_reading_mode)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeChip(
                            label = stringResource(R.string.reader_mode_ltr),
                            selected = state.readingDirection == ReadingDirection.LTR,
                            onClick = { vm.setReadingDirection(ReadingDirection.LTR) }
                        )
                        ThemeChip(
                            label = stringResource(R.string.reader_mode_rtl),
                            selected = state.readingDirection == ReadingDirection.RTL,
                            onClick = { vm.setReadingDirection(ReadingDirection.RTL) }
                        )
                        ThemeChip(
                            label = stringResource(R.string.reader_mode_vertical),
                            selected = state.readingDirection == ReadingDirection.VERTICAL,
                            onClick = { vm.setReadingDirection(ReadingDirection.VERTICAL) }
                        )
                    }
                }
            }

            // Font size
            item {
                SettingsCard(stringResource(R.string.settings_font_size)) {
                    Slider(
                        value = state.fontScale,
                        onValueChange = vm::setFontScale,
                        valueRange = 0.6f..2.2f,
                        steps = 15
                    )
                    Text(
                        text = "${(state.fontScale * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Continue notification toggle
            item {
                SettingsCard(stringResource(R.string.settings_continue_notify)) {
                    Column {
                        Text(
                            text = stringResource(R.string.settings_continue_notify_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.size(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (state.continueNotify) "On" else "Off",
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = state.continueNotify,
                                onCheckedChange = vm::setContinueNotify
                            )
                        }
                    }
                }
            }

            // OpenLibrary lookup toggle
            item {
                SettingsCard(stringResource(R.string.settings_look_up_metadata)) {
                    Column {
                        Text(
                            text = stringResource(R.string.settings_look_up_metadata_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.size(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (state.lookupMetadata) "On" else "Off",
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = state.lookupMetadata,
                                onCheckedChange = vm::setLookupMetadata
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.size(12.dp))
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) }
    )
}
