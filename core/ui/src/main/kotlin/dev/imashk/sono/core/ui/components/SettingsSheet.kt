package dev.imashk.sono.core.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.imashk.sono.core.data.preferences.AppThemeMode
import dev.imashk.sono.core.data.preferences.AudioPreferences
import dev.imashk.sono.core.data.preferences.BackupPreferences
import dev.imashk.sono.core.data.preferences.ListeningPreferences
import dev.imashk.sono.core.data.preferences.LyricsPreferences
import dev.imashk.sono.core.data.preferences.ThemePreferences
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsBottomSheet(
    themePreferences: ThemePreferences,
    audioPreferences: AudioPreferences,
    lyricsPreferences: LyricsPreferences,
    listeningPreferences: ListeningPreferences = ListeningPreferences(),
    backupPreferences: BackupPreferences = BackupPreferences(),
    isScanning: Boolean,
    onDismiss: () -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onAlbumDynamicColorChange: (Boolean) -> Unit,
    onAmoledBlackChange: (Boolean) -> Unit,
    onBitPerfectUsbAudioChange: (Boolean) -> Unit,
    onAudioOffloadChange: (Boolean) -> Unit,
    onAutoFetchLyricsChange: (Boolean) -> Unit,
    onTrackListeningStatsChange: (Boolean) -> Unit = {},
    onAutoMixesEnabledChange: (Boolean) -> Unit = {},
    onAutoBackupChange: (Boolean) -> Unit = {},
    onExportBackupClick: () -> Unit = {},
    onImportBackupClick: () -> Unit = {},
    onForceRescanClick: () -> Unit,
    onChangeFolderClick: () -> Unit,
) {
    val isBitPerfectUsbSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val blockUpwardSheetNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = if (available.y < 0f) available else Offset.Zero

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity = if (available.y < 0f) available else Velocity.Zero
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .nestedScroll(blockUpwardSheetNestedScroll)
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "Theme",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val modes = AppThemeMode.entries
                modes.forEachIndexed { index, mode ->
                    val label = when (mode) {
                        AppThemeMode.SYSTEM -> "System"
                        AppThemeMode.LIGHT -> "Light"
                        AppThemeMode.DARK -> "Dark"
                    }
                    val selected = themePreferences.themeMode == mode
                    val shapes = when (index) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        modes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    }
                    ToggleButton(
                        checked = selected,
                        onCheckedChange = { onThemeModeChange(mode) },
                        shapes = shapes,
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .semantics { role = Role.RadioButton },
                    ) {
                        Text(
                            text = label,
                            style = if (selected) {
                                MaterialTheme.typography.labelLargeEmphasized
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsSwitchRow(
                    title = "Dynamic color",
                    subtitle = "Adapt accents from your wallpaper",
                    checked = themePreferences.dynamicColor,
                    onCheckedChange = onDynamicColorChange,
                    index = 0,
                    count = 3,
                )
                SettingsSwitchRow(
                    title = "Album art colors",
                    subtitle = "Adapt player palette from track artwork",
                    checked = themePreferences.albumDynamicColor,
                    onCheckedChange = onAlbumDynamicColorChange,
                    index = 1,
                    count = 3,
                )
                SettingsSwitchRow(
                    title = "AMOLED pure black",
                    subtitle = "Use #000000 surfaces in dark theme",
                    checked = themePreferences.amoledBlack,
                    onCheckedChange = onAmoledBlackChange,
                    index = 2,
                    count = 3,
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Audio",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsSwitchRow(
                    title = "Bit-perfect USB audio",
                    subtitle = if (isBitPerfectUsbSupported) {
                        "Bypass Android mixer on compatible USB DACs (disables software volume and mixing)"
                    } else {
                        "Requires Android 14 or newer"
                    },
                    checked = audioPreferences.bitPerfectUsbAudio && isBitPerfectUsbSupported,
                    onCheckedChange = onBitPerfectUsbAudioChange,
                    enabled = isBitPerfectUsbSupported,
                    index = 0,
                    count = 2,
                )
                SettingsSwitchRow(
                    title = "Hardware audio offload",
                    subtitle = "Use device audio DSP when gapless offload is supported",
                    checked = audioPreferences.audioOffloadEnabled,
                    onCheckedChange = onAudioOffloadChange,
                    index = 1,
                    count = 2,
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Lyrics",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsSwitchRow(
                    title = "Auto-fetch lyrics",
                    subtitle = "Download missing lyrics from LRCLIB and save as .lrc sidecars",
                    checked = lyricsPreferences.autoFetchLyrics,
                    onCheckedChange = onAutoFetchLyricsChange,
                    index = 0,
                    count = 1,
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Listening",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsSwitchRow(
                    title = "Track listening stats",
                    subtitle = "Record play time, streaks, and top artists locally",
                    checked = listeningPreferences.trackListeningStats,
                    onCheckedChange = onTrackListeningStatsChange,
                    index = 0,
                    count = 2,
                )
                SettingsSwitchRow(
                    title = "Automatic mixes",
                    subtitle = if (listeningPreferences.trackListeningStats) {
                        "Generate time-of-day mixes from your listening habits"
                    } else {
                        "Requires listening stats"
                    },
                    checked = listeningPreferences.trackListeningStats && listeningPreferences.autoMixesEnabled,
                    onCheckedChange = onAutoMixesEnabledChange,
                    enabled = listeningPreferences.trackListeningStats,
                    index = 1,
                    count = 2,
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Backup",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(10.dp))

            val backupSubtitle = if (backupPreferences.autoBackupEnabled && backupPreferences.lastBackupTimestampMs != null) {
                val formattedTime = formatBackupTimestamp(backupPreferences.lastBackupTimestampMs!!)
                val countLabel = if (backupPreferences.lastBackupEventCount == 1) {
                    "1 play"
                } else {
                    "${backupPreferences.lastBackupEventCount} plays"
                }
                "Saves stats & auto mixes to your music folder · Last: $formattedTime ($countLabel)"
            } else {
                "Automatically saves listening stats & auto mixes to your music folder"
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsSwitchRow(
                    title = "Auto-backup stats & mixes",
                    subtitle = backupSubtitle,
                    checked = backupPreferences.autoBackupEnabled,
                    onCheckedChange = onAutoBackupChange,
                    index = 0,
                    count = 1,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onExportBackupClick()
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Upload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Export",
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onImportBackupClick()
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Restore",
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Library",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = {
                        onForceRescanClick()
                        onDismiss()
                    },
                    enabled = !isScanning,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Full rescan",
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onChangeFolderClick()
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Folder",
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    index: Int,
    count: Int,
    enabled: Boolean = true,
) {
    val shape = segmentedListItemShape(index = index, count = count)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                    },
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    },
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                thumbContent = if (checked) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

private fun formatBackupTimestamp(timestampMs: Long): String {
    val formatter = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.getDefault())
    return Instant.ofEpochMilli(timestampMs)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}
