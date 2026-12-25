package dev.imashk.sono.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.imashk.sono.core.model.TrackFileDetails
import dev.imashk.sono.core.model.TrackMetadataEdit
import dev.imashk.sono.core.ui.model.TrackInfoUiState
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.model.formatDuration
import dev.imashk.sono.core.ui.model.formatSampleRateKhz
import dev.imashk.sono.core.ui.theme.SonoSpacing
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TrackInfoBottomSheet(
    track: UiTrack,
    trackInfo: TrackInfoUiState,
    onDismiss: () -> Unit,
    onSaveMetadata: (TrackMetadataEdit, () -> Unit) -> Unit,
    onClearError: () -> Unit,
    onRetryLoad: () -> Unit = {},
    onGoToArtist: (() -> Unit)? = null,
    onGoToAlbum: (() -> Unit)? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val details = trackInfo.details?.takeIf { it.trackId == track.id }
    var isEditing by rememberSaveable(track.id) { mutableStateOf(false) }
    var hasUnsavedChanges by rememberSaveable(track.id) { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable(track.id) { mutableStateOf(false) }

    val handleDismissRequest = {
        if (isEditing && hasUnsavedChanges && !trackInfo.isSaving) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = handleDismissRequest,
        sheetState = sheetState,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = SonoSpacing.xl)
                    .padding(bottom = SonoSpacing.xl),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (isEditing) "Edit tags" else "Track info",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (!isEditing) {
                        FilledTonalButton(
                            onClick = {
                                onClearError()
                                isEditing = true
                            },
                            enabled = details != null && !trackInfo.isLoading && !trackInfo.isSaving,
                            shapes = ButtonDefaults.shapes(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Edit tags",
                                style = MaterialTheme.typography.labelLargeEmphasized,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(SonoSpacing.lg))

                when {
                    details == null && trackInfo.isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = SonoSpacing.xxl),
                            contentAlignment = Alignment.Center,
                        ) {
                            LoadingIndicator()
                        }
                    }

                    details == null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = SonoSpacing.xl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(SonoSpacing.md),
                        ) {
                            Text(
                                text = trackInfo.errorMessage ?: "Could not load track details.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = onRetryLoad,
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text("Retry")
                            }
                        }
                    }

                    !isEditing -> {
                        TrackInfoReadOnlyContent(
                            track = track,
                            details = details,
                            onGoToArtist = onGoToArtist,
                            onGoToAlbum = onGoToAlbum,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                        )
                    }

                    else -> {
                        TrackInfoEditContent(
                            details = details,
                            isSaving = trackInfo.isSaving,
                            errorMessage = trackInfo.errorMessage,
                            onDirtyChange = { hasUnsavedChanges = it },
                            onCancel = {
                                if (hasUnsavedChanges) {
                                    showDiscardDialog = true
                                } else {
                                    onClearError()
                                    isEditing = false
                                }
                            },
                            onSave = { edit ->
                                onSaveMetadata(edit) {
                                    hasUnsavedChanges = false
                                    isEditing = false
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                        )
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md),
            )
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard changes?") },
            text = { Text("You have unsaved tag edits for this track.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        hasUnsavedChanges = false
                        onClearError()
                        isEditing = false
                    },
                ) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep editing")
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TrackInfoReadOnlyContent(
    track: UiTrack,
    details: TrackFileDetails,
    onGoToArtist: (() -> Unit)? = null,
    onGoToAlbum: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(SonoSpacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        ) {
            TrackArtwork(
                palette = track.artworkPalette,
                artworkModel = track.artworkModel,
                contentDescription = "${details.title} artwork",
                cornerRadius = 14.dp,
                modifier = Modifier.size(56.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = details.title.ifBlank { track.title },
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = details.artists.ifBlank { track.artist },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = details.album.ifBlank { track.album },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (onGoToArtist != null || onGoToAlbum != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
            ) {
                if (onGoToArtist != null) {
                    FilledTonalButton(
                        onClick = onGoToArtist,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Go to artist",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            maxLines = 1,
                        )
                    }
                }
                if (onGoToAlbum != null) {
                    FilledTonalButton(
                        onClick = onGoToAlbum,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Go to album",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.largeIncreased,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SonoSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
            ) {
                Text(
                    text = "File & audio",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
                val formatSummary = "${details.formatLabel} · ${if (details.isLossless) "Lossless" else "Lossy"}"
                TrackInfoFieldRow(label = "Format", value = formatSummary)
                TrackInfoFieldRow(
                    label = "Bitrate",
                    value = if (details.bitrateKbps > 0) "${details.bitrateKbps} kb/s" else "—",
                )
                TrackInfoFieldRow(
                    label = "Sample rate",
                    value = formatSampleRateKhz(details.sampleRateHz) ?: "—",
                )
                TrackInfoFieldRow(
                    label = "Channels",
                    value = formatChannelCount(details.channels),
                )
                TrackInfoFieldRow(
                    label = "Duration",
                    value = formatDuration(details.durationMs),
                )
                TrackInfoFieldRow(
                    label = "File size",
                    value = formatFileSizeBytes(details.fileSizeBytes),
                )
                TrackInfoFieldRow(
                    label = "Path",
                    value = details.relativePath.ifBlank { "—" },
                )
            }
        }

        Surface(
            shape = MaterialTheme.shapes.largeIncreased,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SonoSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
            ) {
                Text(
                    text = "Tags",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.semantics { heading() },
                )
                TrackInfoFieldRow(label = "Title", value = details.title.ifBlank { "—" })
                TrackInfoFieldRow(label = "Artist", value = details.artists.ifBlank { "—" })
                TrackInfoFieldRow(label = "Album", value = details.album.ifBlank { "—" })
                TrackInfoFieldRow(label = "Album artist", value = details.albumArtist.ifBlank { "—" })
                TrackInfoFieldRow(label = "Genre", value = details.genres.ifBlank { "—" })
                TrackInfoFieldRow(label = "Year", value = details.year.ifBlank { "—" })
                TrackInfoFieldRow(label = "Track", value = details.trackNumber.ifBlank { "—" })
                TrackInfoFieldRow(label = "Disc", value = details.discNumber.ifBlank { "—" })
                TrackInfoFieldRow(label = "Comment", value = details.comment.ifBlank { "—" })
            }
        }
    }
}

@Composable
private fun TrackInfoFieldRow(
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(92.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TrackInfoEditContent(
    details: TrackFileDetails,
    isSaving: Boolean,
    errorMessage: String?,
    onDirtyChange: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onSave: (TrackMetadataEdit) -> Unit,
    modifier: Modifier = Modifier,
) {
    var title by rememberSaveable(details.trackId) { mutableStateOf(details.title) }
    var artists by rememberSaveable(details.trackId) { mutableStateOf(details.artists) }
    var album by rememberSaveable(details.trackId) { mutableStateOf(details.album) }
    var albumArtist by rememberSaveable(details.trackId) { mutableStateOf(details.albumArtist) }
    var genres by rememberSaveable(details.trackId) { mutableStateOf(details.genres) }
    var year by rememberSaveable(details.trackId) { mutableStateOf(details.year) }
    var trackNumber by rememberSaveable(details.trackId) { mutableStateOf(details.trackNumber) }
    var discNumber by rememberSaveable(details.trackId) { mutableStateOf(details.discNumber) }
    var comment by rememberSaveable(details.trackId) { mutableStateOf(details.comment) }

    val isDirty = title != details.title ||
        artists != details.artists ||
        album != details.album ||
        albumArtist != details.albumArtist ||
        genres != details.genres ||
        year != details.year ||
        trackNumber != details.trackNumber ||
        discNumber != details.discNumber ||
        comment != details.comment

    androidx.compose.runtime.LaunchedEffect(isDirty) {
        onDirtyChange(isDirty)
    }

    val yearValid = year.trim().let { it.isEmpty() || (it.toIntOrNull() in 1000..9999) }
    val trackValid = trackNumber.trim().let { it.isEmpty() || (it.toIntOrNull()?.let { n -> n >= 0 } == true) }
    val discValid = discNumber.trim().let { it.isEmpty() || (it.toIntOrNull()?.let { n -> n >= 0 } == true) }
    val allNumericValid = yearValid && trackValid && discValid

    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = artists,
                onValueChange = { artists = it },
                label = { Text("Artist") },
                supportingText = { Text("Separate multiple artists with semicolons (;)") },
                singleLine = true,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = album,
                onValueChange = { album = it },
                label = { Text("Album") },
                singleLine = true,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = albumArtist,
                onValueChange = { albumArtist = it },
                label = { Text("Album artist") },
                singleLine = true,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = genres,
                onValueChange = { genres = it },
                label = { Text("Genre") },
                supportingText = { Text("Separate multiple genres with commas") },
                singleLine = true,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
            ) {
                OutlinedTextField(
                    value = year,
                    onValueChange = { year = it },
                    label = { Text("Year") },
                    isError = !yearValid,
                    supportingText = if (!yearValid) {
                        { Text("4-digit year") }
                    } else {
                        null
                    },
                    singleLine = true,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1.2f),
                )
                OutlinedTextField(
                    value = trackNumber,
                    onValueChange = { trackNumber = it },
                    label = { Text("Track") },
                    isError = !trackValid,
                    supportingText = if (!trackValid) {
                        { Text("Number >= 0") }
                    } else {
                        null
                    },
                    singleLine = true,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = discNumber,
                    onValueChange = { discNumber = it },
                    label = { Text("Disc") },
                    isError = !discValid,
                    supportingText = if (!discValid) {
                        { Text("Number >= 0") }
                    } else {
                        null
                    },
                    singleLine = true,
                    enabled = !isSaving,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text("Comment") },
                minLines = 2,
                maxLines = 4,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            )

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(SonoSpacing.md),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(SonoSpacing.lg))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
        ) {
            OutlinedButton(
                onClick = onCancel,
                enabled = !isSaving && allNumericValid,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = "Cancel",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
            Button(
                onClick = {
                    onSave(
                        TrackMetadataEdit(
                            title = title,
                            artists = artists,
                            album = album,
                            albumArtist = albumArtist,
                            genres = genres,
                            year = year,
                            trackNumber = trackNumber,
                            discNumber = discNumber,
                            comment = comment,
                        ),
                    )
                },
                enabled = !isSaving && allNumericValid,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Text(
                    text = if (isSaving) "Saving…" else "Save",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
        }
    }
}

private fun formatChannelCount(channels: Int): String = when {
    channels <= 0 -> "—"
    channels == 1 -> "Mono"
    channels == 2 -> "Stereo"
    else -> "$channels channels"
}

private fun formatFileSizeBytes(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.getDefault(), "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.getDefault(), "%.1f MB", mb)
        kb >= 1.0 -> String.format(Locale.getDefault(), "%.0f KB", kb)
        else -> "$bytes B"
    }
}
