package dev.imashk.sono.core.ui.components

import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.imashk.sono.core.data.preferences.AppThemeMode
import dev.imashk.sono.core.data.preferences.ArtistInfoPreferences
import dev.imashk.sono.core.data.preferences.AudioPreferences
import dev.imashk.sono.core.data.preferences.BackupPreferences
import dev.imashk.sono.core.data.preferences.ListeningPreferences
import dev.imashk.sono.core.data.preferences.LyricsPreferences
import dev.imashk.sono.core.data.preferences.ThemePreferences
import dev.imashk.sono.core.media.BitPerfectAudioStatus
import dev.imashk.sono.core.ui.theme.LocalSonoThemeConfig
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
    artistInfoPreferences: ArtistInfoPreferences = ArtistInfoPreferences(),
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
    onAutoFetchArtistInfoChange: (Boolean) -> Unit = {},
    onTrackListeningStatsChange: (Boolean) -> Unit = {},
    onAutoMixesEnabledChange: (Boolean) -> Unit = {},
    onAutoBackupChange: (Boolean) -> Unit = {},
    onExportBackupClick: () -> Unit = {},
    onImportBackupClick: () -> Unit = {},
    onForceRescanClick: () -> Unit,
    onChangeFolderClick: () -> Unit,
    musicTreeUri: String? = null,
    bitPerfectStatus: BitPerfectAudioStatus = BitPerfectAudioStatus.Inactive,
    appVersionName: String = "",
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onClearListeningHistory: () -> Unit = {},
    onClearCaches: () -> Unit = {},
) {
    val isBitPerfectUsbSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scrollState = rememberScrollState()
    val uriHandler = LocalUriHandler.current

    var showRestoreConfirmDialog by remember { mutableStateOf(false) }
    var showChangeFolderConfirmDialog by remember { mutableStateOf(false) }
    var showClearHistoryConfirmDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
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

    val isAmoledDark = LocalSonoThemeConfig.current.let { it.isDark && it.amoledBlack }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (isAmoledDark) {
            MaterialTheme.colorScheme.surface
        } else {
            BottomSheetDefaults.ContainerColor
        },
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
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

            Spacer(modifier = Modifier.height(10.dp))

            BitPerfectStatusRow(status = bitPerfectStatus)

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Lyrics & artist info",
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
                    count = 2,
                )
                SettingsSwitchRow(
                    title = "Auto-fetch artist info",
                    subtitle = "Look up artist photos, bios, and metadata via MusicBrainz, Wikipedia, and Deezer",
                    checked = artistInfoPreferences.autoFetchArtistInfo,
                    onCheckedChange = onAutoFetchArtistInfoChange,
                    index = 1,
                    count = 2,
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
                    onClick = { showRestoreConfirmDialog = true },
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

            val folderDisplay = remember(musicTreeUri) {
                formatMusicFolderDisplay(musicTreeUri)
            }
            if (folderDisplay != null) {
                Surface(
                    shape = MaterialTheme.shapes.largeIncreased,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = "Current Music folder",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = folderDisplay,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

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
                    onClick = { showChangeFolderConfirmDialog = true },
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

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Storage & history",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsActionRow(
                    title = "Clear cover, lyrics & artist cache",
                    subtitle = "Clears in-memory artwork, lyrics, and cached artist info/photos",
                    icon = Icons.Rounded.CleaningServices,
                    onClick = onClearCaches,
                    index = 0,
                    count = 2,
                )
                SettingsActionRow(
                    title = "Clear listening history",
                    subtitle = "Deletes recorded play history and stats on this device",
                    icon = Icons.Rounded.DeleteForever,
                    onClick = { showClearHistoryConfirmDialog = true },
                    index = 1,
                    count = 2,
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "About",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(10.dp))

            val resolvedVersion = appVersionName.ifBlank { "0.1.0" }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SettingsActionRow(
                    title = "Sono v$resolvedVersion",
                    subtitle = "MIT License · Source on GitHub",
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    onClick = { uriHandler.openUri("https://github.com/imashk/Sono") },
                    index = 0,
                    count = 3,
                )
                SettingsActionRow(
                    title = "Privacy notice",
                    subtitle = "100% local playback · Optional opt-in LRCLIB lyrics lookups",
                    icon = Icons.Rounded.PrivacyTip,
                    onClick = { showPrivacyDialog = true },
                    index = 1,
                    count = 3,
                )
                SettingsActionRow(
                    title = "Open-source licenses",
                    subtitle = "Libraries used by Sono",
                    icon = Icons.Rounded.Gavel,
                    onClick = { showLicensesDialog = true },
                    index = 2,
                    count = 3,
                )
            }
        }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }

    if (showRestoreConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirmDialog = false },
            title = { Text("Restore backup?") },
            text = { Text("Importing a backup will merge its listening history and settings into your current library.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreConfirmDialog = false
                        onDismiss()
                        onImportBackupClick()
                    },
                ) {
                    Text("Choose file")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirmDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showChangeFolderConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showChangeFolderConfirmDialog = false },
            title = { Text("Change Music folder?") },
            text = { Text("Changing your Music folder will clear the current cached library and scan the newly selected folder.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showChangeFolderConfirmDialog = false
                        onDismiss()
                        onChangeFolderClick()
                    },
                ) {
                    Text("Choose folder")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangeFolderConfirmDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showClearHistoryConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirmDialog = false },
            title = { Text("Clear listening history?") },
            text = { Text("This permanently deletes your recorded listening stats and resets automatic mixes.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearHistoryConfirmDialog = false
                        onClearListeningHistory()
                    },
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirmDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy notice") },
            text = {
                Text(
                    "Sono is an offline-first music player. Your music files, playlists, and listening stats stay on your device in your chosen Music folder.\n\n" +
                        "No analytics, telemetry, or crash reports are collected. If you opt in to auto-fetch lyrics or tap Fetch lyrics, Sono sends only the track title, artist, album, and duration to LRCLIB (lrclib.net) to look up .lrc lyrics.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("OK")
                }
            },
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open-source licenses") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val libs = listOf(
                        "Jetpack Compose & Material 3 (Apache-2.0)",
                        "AndroidX Media3 / ExoPlayer (Apache-2.0)",
                        "AndroidX Room, Navigation3 & Lifecycle (Apache-2.0)",
                        "Dagger Hilt (Apache-2.0)",
                        "Coil 3 (Apache-2.0)",
                        "TagLib / taglib-android (LGPL-2.1 / MPL-1.1)",
                        "MaterialKolor (MIT)",
                        "Kotlinx Serialization & Coroutines (Apache-2.0)",
                    )
                    libs.forEach { lib ->
                        Text(
                            text = "• $lib",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicensesDialog = false }) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
private fun BitPerfectStatusRow(status: BitPerfectAudioStatus) {
    val (title, subtitle) = when (status) {
        BitPerfectAudioStatus.Inactive -> "USB DAC status" to "No bit-perfect USB DAC active"
        BitPerfectAudioStatus.UnsupportedAndroidVersion -> "USB DAC status" to "Requires Android 14 or newer"
        is BitPerfectAudioStatus.Active -> {
            val khz = if (status.sampleRateHz % 1000 == 0) {
                "${status.sampleRateHz / 1000} kHz"
            } else {
                "${status.sampleRateHz / 1000.0} kHz"
            }
            "Bit-perfect active · ${status.deviceName}" to "$khz · ${status.bitDepth}-bit PCM"
        }
        is BitPerfectAudioStatus.Fallback -> "USB DAC fallback" to status.reason
    }
    Surface(
        shape = MaterialTheme.shapes.largeIncreased,
        color = if (status is BitPerfectAudioStatus.Active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Usb,
                contentDescription = null,
                tint = if (status is BitPerfectAudioStatus.Active) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (status is BitPerfectAudioStatus.Active) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status is BitPerfectAudioStatus.Active) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    index: Int,
    count: Int,
) {
    val shape = segmentedListItemShape(index = index, count = count)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        ListItem(
            supportingContent = {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            leadingContent = {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
        }
    }
}

private fun formatMusicFolderDisplay(uriString: String?): String? {
    if (uriString.isNullOrBlank()) return null
    val decoded = Uri.decode(uriString)
    val docPart = decoded.substringAfterLast("/tree/", decoded)
    val relative = docPart.substringAfter(':', docPart)
    return relative.ifBlank { docPart }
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
