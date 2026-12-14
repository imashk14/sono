package dev.imashk.sono.core.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.imashk.sono.core.data.backup.ListeningBackupManager
import dev.imashk.sono.core.data.playlist.PlaylistCover
import dev.imashk.sono.core.data.playlist.PlaylistCoverCodec
import dev.imashk.sono.core.data.preferences.AppThemeMode
import dev.imashk.sono.core.data.preferences.AudioPreferences
import dev.imashk.sono.core.data.preferences.BackupPreferences
import dev.imashk.sono.core.data.preferences.ListeningPreferences
import dev.imashk.sono.core.data.preferences.LyricsPreferences
import dev.imashk.sono.core.data.preferences.SongSortOrder
import dev.imashk.sono.core.data.preferences.ThemePreferences
import dev.imashk.sono.core.data.preferences.UserPreferencesRepository
import dev.imashk.sono.core.data.repository.LibraryRepository
import dev.imashk.sono.core.media.PlayerConnection
import dev.imashk.sono.core.media.SonoPlayerState
import dev.imashk.sono.core.model.LibraryScanState
import dev.imashk.sono.core.model.ListeningEvent
import dev.imashk.sono.core.model.Playlist
import dev.imashk.sono.core.model.Track
import dev.imashk.sono.core.model.TrackMetadataEdit
import dev.imashk.sono.core.ui.coil.TrackCoverRequest
import dev.imashk.sono.core.ui.model.AudioQualityUi
import dev.imashk.sono.core.ui.model.AutoTimePlaylist
import dev.imashk.sono.core.ui.model.LibraryGrouping
import dev.imashk.sono.core.ui.model.ListeningStatsCalculator
import dev.imashk.sono.core.ui.model.LyricsUiState
import dev.imashk.sono.core.ui.model.PlaybackUiState
import dev.imashk.sono.core.ui.model.SonoArtworkPalettes
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.model.TrackInfoUiState
import dev.imashk.sono.core.ui.model.UiLyricLine
import dev.imashk.sono.core.ui.model.UiLyricWord
import dev.imashk.sono.core.ui.model.UiPlaylist
import dev.imashk.sono.core.ui.model.UiPlaylistCover
import dev.imashk.sono.core.ui.model.UiPlaylistEntry
import dev.imashk.sono.core.ui.model.UiTrack
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

private data class LocalUiState(
    val searchQuery: String = "",
    val favoriteTrackIds: Set<Long> = emptySet(),
    val lyrics: LyricsUiState = LyricsUiState(),
    val trackInfo: TrackInfoUiState = TrackInfoUiState(),
    val statusMessage: String? = null,
)

@HiltViewModel
class SonoUiViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val playerConnection: PlayerConnection,
    private val listeningBackupManager: ListeningBackupManager,
) : ViewModel() {

    private val localUiState = MutableStateFlow(LocalUiState())
    private var latestSortedDomainTracks: List<Track> = emptyList()
    private var latestDomainPlaylists: List<Playlist> = emptyList()
    private var latestAutoTimePlaylists: List<AutoTimePlaylist> = emptyList()
    private var latestRecentIds: List<Long> = emptyList()
    private var lastRecordedTrackId: Long? = null
    private var lyricsLoadJob: Job? = null
    private var trackInfoLoadJob: Job? = null
    private val backfilledAudioPropertyTrackIds = HashSet<Long>()

    val uiState: StateFlow<SonoUiState> = combine(
        userPreferencesRepository.musicTreeUri,
        libraryRepository.tracks,
        libraryRepository.playlists,
        libraryRepository.scanState,
        libraryRepository.conflictFiles,
        libraryRepository.folderArtUris,
        userPreferencesRepository.recentTrackIds,
        userPreferencesRepository.themePreferences,
        userPreferencesRepository.songSortOrder,
        playerConnection.playerState,
        localUiState,
        userPreferencesRepository.audioPreferences,
        userPreferencesRepository.lyricsPreferences,
        libraryRepository.listeningEvents,
        userPreferencesRepository.backupPreferences,
        userPreferencesRepository.listeningPreferences,
        libraryRepository.playlistCovers,
    ) { values ->
        val treeUri = values[0] as String?
        @Suppress("UNCHECKED_CAST")
        val domainTracks = values[1] as List<Track>
        @Suppress("UNCHECKED_CAST")
        val domainPlaylists = values[2] as List<Playlist>
        val scanState = values[3] as LibraryScanState
        @Suppress("UNCHECKED_CAST")
        val liveConflicts = values[4] as List<String>
        @Suppress("UNCHECKED_CAST")
        val folderArtUris = values[5] as Map<String, String>
        @Suppress("UNCHECKED_CAST")
        val persistedRecentIds = values[6] as List<Long>
        val themePreferences = values[7] as ThemePreferences
        val songSortOrder = values[8] as SongSortOrder
        val playerState = values[9] as SonoPlayerState
        val localState = values[10] as LocalUiState
        val audioPreferences = values[11] as AudioPreferences
        val lyricsPreferences = values[12] as LyricsPreferences
        @Suppress("UNCHECKED_CAST")
        val listeningEvents = values[13] as List<ListeningEvent>
        val backupPreferences = values[14] as BackupPreferences
        val listeningPreferences = values[15] as ListeningPreferences
        @Suppress("UNCHECKED_CAST")
        val playlistCovers = values[16] as Map<String, PlaylistCover>

        val sortedTracks = LibraryGrouping.sortTracks(domainTracks, songSortOrder)
        latestSortedDomainTracks = sortedTracks
        latestDomainPlaylists = domainPlaylists
        latestRecentIds = persistedRecentIds

        val uiTracks = sortedTracks.map { track ->
            track.toUiTrack(folderArtUri = folderArtUris[track.folderPath])
        }
        val uiTracksById = uiTracks.associateBy { it.id }

        val uiAlbums = LibraryGrouping.groupAlbums(sortedTracks, uiTracksById)
        val uiArtists = LibraryGrouping.groupArtists(sortedTracks, uiTracksById)
        val uiAlbumsByKey = uiAlbums.associateBy { it.albumKey }
        val uiArtistsByName = uiArtists.associateBy { it.name }
        val homeListeningSummary = ListeningStatsCalculator.computeHomeSummary(
            events = listeningEvents,
            tracksById = uiTracksById,
            albumsByKey = uiAlbumsByKey,
            artistsByName = uiArtistsByName,
        )
        val autoTimePlaylists = if (listeningPreferences.trackListeningStats && listeningPreferences.autoMixesEnabled) {
            ListeningStatsCalculator.computeAutoTimePlaylists(
                events = listeningEvents,
                tracksById = uiTracksById,
            )
        } else {
            emptyList()
        }
        latestAutoTimePlaylists = autoTimePlaylists

        val uiPlaylists = domainPlaylists.map { playlist ->
            val uiEntries = playlist.entries.map { entry ->
                val resolvedUiTrack = entry.track?.let { uiTracksById[it.id] }
                val fallbackTitle = entry.extinfTitle?.takeIf { it.isNotBlank() }
                    ?: entry.rawRelativePath.substringAfterLast('/').substringBeforeLast('.')
                UiPlaylistEntry(
                    entryId = entry.id,
                    position = entry.position,
                    title = resolvedUiTrack?.title ?: fallbackTitle,
                    relativePath = entry.rawRelativePath,
                    track = resolvedUiTrack,
                )
            }
            val customCover = playlistCovers[PlaylistCoverCodec.normalizeKey(playlist.relativePath)]
            val uiCustomCover = when (customCover) {
                is PlaylistCover.Image -> UiPlaylistCover.Image(customCover.filePath)
                is PlaylistCover.Icon -> UiPlaylistCover.Icon(
                    iconKey = customCover.iconKey,
                    colorKey = customCover.colorKey,
                )
                null -> null
            }
            val artworkModel = when (uiCustomCover) {
                is UiPlaylistCover.Image -> File(uiCustomCover.filePath)
                is UiPlaylistCover.Icon -> null
                null -> uiEntries.firstNotNullOfOrNull { it.track?.artworkModel }
            }
            UiPlaylist(
                id = playlist.id,
                name = playlist.name,
                trackIds = playlist.trackIds,
                entries = uiEntries,
                unresolvedCount = playlist.unresolvedCount,
                artworkModel = artworkModel,
                customCover = uiCustomCover,
            )
        }

        val currentTrack = uiTracksById[playerState.currentTrackId]
            ?: uiTracks.firstOrNull()
        val positionMs = if (playerState.currentTrackId != null) {
            playerState.positionMs.coerceIn(0L, currentTrack?.durationMs ?: Long.MAX_VALUE)
        } else {
            0L
        }

        val mergedScanState = if (liveConflicts != scanState.conflictFiles) {
            scanState.copy(conflictFiles = liveConflicts)
        } else {
            scanState
        }

        SonoUiState(
            isPreferencesLoaded = true,
            musicTreeUri = treeUri,
            tracks = uiTracks,
            albums = uiAlbums,
            artists = uiArtists,
            recentTrackIds = persistedRecentIds,
            playlists = uiPlaylists,
            playback = PlaybackUiState(
                currentTrack = currentTrack,
                previousTrack = uiTracksById[playerState.previousTrackId],
                nextTrack = uiTracksById[playerState.nextTrackId],
                positionMs = positionMs,
                isPlaying = playerState.isPlaying,
                queueTrackIds = playerState.queueTrackIds,
                currentQueueIndex = playerState.currentIndex,
                shuffleEnabled = playerState.shuffleEnabled,
                repeatMode = playerState.repeatMode,
                audioQuality = resolveAudioQuality(currentTrack, playerState),
            ),
            favoriteTrackIds = localState.favoriteTrackIds,
            searchQuery = localState.searchQuery,
            songSortOrder = songSortOrder,
            themePreferences = themePreferences,
            audioPreferences = audioPreferences,
            lyricsPreferences = lyricsPreferences,
            listeningPreferences = listeningPreferences,
            backupPreferences = backupPreferences,
            lyrics = localState.lyrics,
            trackInfo = localState.trackInfo,
            scanState = mergedScanState,
            listeningEvents = listeningEvents,
            homeListeningSummary = homeListeningSummary,
            autoTimePlaylists = autoTimePlaylists,
            statusMessage = localState.statusMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SonoUiState(isPreferencesLoaded = false),
    )

    init {
        viewModelScope.launch {
            userPreferencesRepository.musicTreeUri
                .filterNotNull()
                .distinctUntilChanged()
                .collect {
                    libraryRepository.syncLibrary()
                }
        }

        viewModelScope.launch {
            playerConnection.playerState.collect { playerState ->
                val activeId = playerState.currentTrackId
                if (activeId != null) {
                    ensureAudioPropertiesBackfilled(activeId)
                }
                if (activeId != null && playerState.isPlaying && activeId != lastRecordedTrackId) {
                    val previousId = lastRecordedTrackId
                    lastRecordedTrackId = activeId
                    if (previousId != null) {
                        recordRecentTrack(previousId, excludingId = activeId)
                    }
                }
            }
        }
    }

    fun onMusicFolderSelected(uriString: String) {
        viewModelScope.launch {
            val previous = uiState.value.musicTreeUri
            userPreferencesRepository.setMusicTreeUri(uriString)
            if (previous == uriString) {
                libraryRepository.syncLibrary(forceFullRescan = true)
            }
        }
    }

    fun rescanLibrary() {
        viewModelScope.launch {
            libraryRepository.syncLibrary()
        }
    }

    fun forceRescanLibrary() {
        viewModelScope.launch {
            libraryRepository.syncLibrary(forceFullRescan = true)
        }
    }

    fun refreshPlaylists() {
        viewModelScope.launch {
            libraryRepository.syncPlaylistsNow()
        }
    }

    fun dismissConflictFile(conflictFileName: String) {
        viewModelScope.launch {
            libraryRepository.dismissConflictFile(conflictFileName)
                .onSuccess { showStatus("Removed conflict \"$conflictFileName\"") }
                .onFailure { error -> showStatus(error.message ?: "Failed to remove conflict") }
        }
    }

    fun keepConflictPlaylist(conflictFileName: String) {
        viewModelScope.launch {
            libraryRepository.keepConflictPlaylist(conflictFileName)
                .onSuccess { showStatus("Restored playlist from conflict copy") }
                .onFailure { error -> showStatus(error.message ?: "Failed to restore conflict") }
        }
    }

    fun loadLyricsForTrack(trackId: Long) {
        loadLyricsForTrackInternal(trackId = trackId, forceFetchOnline = false)
    }

    fun fetchLyricsForTrack(trackId: Long) {
        loadLyricsForTrackInternal(trackId = trackId, forceFetchOnline = true)
    }

    private fun loadLyricsForTrackInternal(
        trackId: Long,
        forceFetchOnline: Boolean,
    ) {
        val track = latestSortedDomainTracks.find { it.id == trackId } ?: return
        ensureAudioPropertiesBackfilled(trackId)
        lyricsLoadJob?.cancel()
        localUiState.update {
            it.copy(lyrics = LyricsUiState(trackId = trackId, isLoading = true))
        }
        lyricsLoadJob = viewModelScope.launch {
            val result = libraryRepository.loadLyricsForTrack(
                track = track,
                forceFetchOnline = forceFetchOnline,
            )
            val parsed = result.parsed
            localUiState.update { state ->
                if (state.lyrics.trackId != trackId) {
                    state
                } else {
                    state.copy(
                        lyrics = LyricsUiState(
                            trackId = trackId,
                            lines = parsed?.lines?.map { line ->
                                UiLyricLine(
                                    timestampMs = line.timestampMs,
                                    text = line.text,
                                    words = line.words.map { word ->
                                        UiLyricWord(
                                            startMs = word.startMs,
                                            endMs = word.endMs,
                                            text = word.text,
                                        )
                                    },
                                )
                            }.orEmpty(),
                            isSynced = parsed?.isSynced == true,
                            isLoading = false,
                            statusMessage = result.errorMessage,
                        ),
                    )
                }
            }
            if (forceFetchOnline && result.savedToSidecar) {
                showStatus("Saved lyrics as .lrc")
            }
        }
    }

    fun loadTrackInfo(trackId: Long) {
        val track = latestSortedDomainTracks.find { it.id == trackId } ?: return
        trackInfoLoadJob?.cancel()
        localUiState.update { state ->
            state.copy(
                trackInfo = TrackInfoUiState(
                    trackId = trackId,
                    details = if (state.trackInfo.trackId == trackId) state.trackInfo.details else null,
                    isLoading = true,
                    isSaving = false,
                    errorMessage = null,
                ),
            )
        }
        trackInfoLoadJob = viewModelScope.launch {
            val details = libraryRepository.loadTrackFileDetails(track)
            localUiState.update { state ->
                if (state.trackInfo.trackId != trackId) {
                    state
                } else {
                    state.copy(
                        trackInfo = state.trackInfo.copy(
                            details = details,
                            isLoading = false,
                        ),
                    )
                }
            }
        }
    }

    fun saveTrackMetadata(
        trackId: Long,
        edit: TrackMetadataEdit,
        onSaved: () -> Unit = {},
    ) {
        val track = latestSortedDomainTracks.find { it.id == trackId } ?: return
        localUiState.update { state ->
            state.copy(
                trackInfo = state.trackInfo.copy(
                    trackId = trackId,
                    isSaving = true,
                    errorMessage = null,
                ),
            )
        }
        viewModelScope.launch {
            libraryRepository.updateTrackMetadata(track = track, edit = edit)
                .onSuccess { updatedTrack ->
                    playerConnection.updateQueuedTrackMetadata(updatedTrack)
                    val refreshedDetails = libraryRepository.loadTrackFileDetails(updatedTrack)
                    localUiState.update { state ->
                        state.copy(
                            trackInfo = TrackInfoUiState(
                                trackId = trackId,
                                details = refreshedDetails,
                                isLoading = false,
                                isSaving = false,
                                errorMessage = null,
                            ),
                        )
                    }
                    showStatus("Saved track metadata")
                    onSaved()
                }
                .onFailure { error ->
                    localUiState.update { state ->
                        state.copy(
                            trackInfo = state.trackInfo.copy(
                                isSaving = false,
                                errorMessage = error.message ?: "Failed to save track metadata",
                            ),
                        )
                    }
                }
        }
    }

    fun clearTrackInfoError() {
        localUiState.update { state ->
            state.copy(
                trackInfo = state.trackInfo.copy(errorMessage = null),
            )
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            userPreferencesRepository.setThemeMode(mode)
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setDynamicColor(enabled)
        }
    }

    fun setAlbumDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAlbumDynamicColor(enabled)
        }
    }

    fun setAmoledBlack(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAmoledBlack(enabled)
        }
    }

    fun setBitPerfectUsbAudio(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setBitPerfectUsbAudio(enabled)
        }
    }

    fun setAudioOffloadEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAudioOffloadEnabled(enabled)
        }
    }

    fun setAutoFetchLyrics(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoFetchLyrics(enabled)
        }
    }

    fun setTrackListeningStats(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setTrackListeningStats(enabled)
        }
    }

    fun setAutoMixesEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoMixesEnabled(enabled)
        }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setAutoBackupEnabled(enabled)
            if (enabled) {
                listeningBackupManager.syncWithMusicFolder(forceWriteIfLocalHasData = true)
                    .onSuccess { summary ->
                        if (summary != null) {
                            val label = if (summary.eventCount == 1) "1 play" else "${summary.eventCount} plays"
                            showStatus("Synced backup ($label)")
                        }
                    }
                    .onFailure { error ->
                        showStatus(error.message ?: "Auto-backup sync failed")
                    }
            }
        }
    }

    fun exportBackup(destinationUri: Uri) {
        viewModelScope.launch {
            listeningBackupManager.exportBackupToUri(destinationUri)
                .onSuccess { summary ->
                    val label = if (summary.eventCount == 1) "1 play" else "${summary.eventCount} plays"
                    showStatus(if (summary.eventCount > 0) "Exported backup ($label)" else "Exported backup")
                }
                .onFailure { error ->
                    showStatus(error.message ?: "Failed to export backup")
                }
        }
    }

    fun importBackup(sourceUri: Uri) {
        viewModelScope.launch {
            listeningBackupManager.importBackupFromUri(sourceUri)
                .onSuccess { summary ->
                    val message = when {
                        summary.importedEvents > 0 -> {
                            val label = if (summary.importedEvents == 1) "1 play" else "${summary.importedEvents} plays"
                            "Restored $label"
                        }
                        summary.relinkedEvents > 0 -> "Re-linked ${summary.relinkedEvents} plays to your library"
                        else -> "Backup is already up to date (${summary.totalEventsAfter} plays)"
                    }
                    showStatus(message)
                }
                .onFailure { error ->
                    showStatus(error.message ?: "Failed to restore backup")
                }
        }
    }

    fun setSongSortOrder(order: SongSortOrder) {
        viewModelScope.launch {
            userPreferencesRepository.setSongSortOrder(order)
        }
    }

    fun onSearchQueryChange(query: String) {
        localUiState.update { it.copy(searchQuery = query) }
    }

    fun clearStatusMessage() {
        localUiState.update { it.copy(statusMessage = null) }
    }

    fun selectTrack(trackId: Long) {
        val tracks = latestSortedDomainTracks
        val target = tracks.find { it.id == trackId } ?: return
        playTrackWithQueue(target = target, queue = tracks)
    }

    fun shuffleAll() {
        val tracks = latestSortedDomainTracks
        if (tracks.isEmpty()) return
        playerConnection.shuffleAndPlay(tracks)
    }

    fun playFavorites() {
        val favoriteIds = localUiState.value.favoriteTrackIds
        val favoriteTracks = latestSortedDomainTracks.filter { it.id in favoriteIds }
        if (favoriteTracks.isEmpty()) return
        playTrackWithQueue(target = favoriteTracks.first(), queue = favoriteTracks)
    }

    fun playAlbum(
        albumKey: String,
        shuffle: Boolean = false,
        startTrackId: Long? = null,
    ) {
        val albumTracks = latestSortedDomainTracks
            .filter { it.albumKey == albumKey }
            .sortedWith(
                compareBy<Track> { it.discNumber }
                    .thenBy { it.trackNumber }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
        if (albumTracks.isEmpty()) return
        if (shuffle) {
            playerConnection.shuffleAndPlay(albumTracks)
        } else {
            val target = startTrackId?.let { id -> albumTracks.find { it.id == id } }
                ?: albumTracks.first()
            playTrackWithQueue(target = target, queue = albumTracks)
        }
    }

    fun playArtist(
        artistName: String,
        shuffle: Boolean = false,
        startTrackId: Long? = null,
    ) {
        val artistTracks = latestSortedDomainTracks
            .filter { track ->
                if (track.artists.isNotEmpty()) {
                    track.artists.any { it.trim() == artistName }
                } else {
                    track.artistsDisplay.trim() == artistName
                }
            }
            .sortedWith(
                compareBy<Track, String>(String.CASE_INSENSITIVE_ORDER) { it.albumTitle }
                    .thenBy { it.discNumber }
                    .thenBy { it.trackNumber }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
        if (artistTracks.isEmpty()) return
        if (shuffle) {
            playerConnection.shuffleAndPlay(artistTracks)
        } else {
            val target = startTrackId?.let { id -> artistTracks.find { it.id == id } }
                ?: artistTracks.first()
            playTrackWithQueue(target = target, queue = artistTracks)
        }
    }

    fun playFolderTracks(trackIds: List<Long>, startTrackId: Long) {
        val byId = latestSortedDomainTracks.associateBy { it.id }
        val queue = trackIds.mapNotNull { byId[it] }
        if (queue.isEmpty()) return
        val target = queue.find { it.id == startTrackId } ?: queue.first()
        playTrackWithQueue(target = target, queue = queue)
    }

    fun playPlaylist(playlistId: Long, startTrackId: Long? = null) {
        val playlist = latestDomainPlaylists.find { it.id == playlistId } ?: return
        val playlistTracks = playlist.entries.mapNotNull { it.track }
        if (playlistTracks.isEmpty()) return
        val target = startTrackId?.let { id -> playlistTracks.find { it.id == id } }
            ?: playlistTracks.first()
        playTrackWithQueue(
            target = target,
            queue = playlistTracks,
            playlistId = playlist.id,
            playlistName = playlist.name,
        )
    }

    fun playAutoPlaylist(
        slotKey: String,
        shuffle: Boolean = false,
        startTrackId: Long? = null,
    ) {
        val mix = latestAutoTimePlaylists.find { it.slotKey == slotKey } ?: return
        val byId = latestSortedDomainTracks.associateBy { it.id }
        val mixTracks = mix.trackIds.mapNotNull { byId[it] }
        if (mixTracks.isEmpty()) return
        if (shuffle) {
            playerConnection.shuffleAndPlay(mixTracks)
        } else {
            val target = startTrackId?.let { id -> mixTracks.find { it.id == id } }
                ?: mixTracks.first()
            playTrackWithQueue(target = target, queue = mixTracks)
        }
    }

    fun saveAutoPlaylistAsM3u(slotKey: String) {
        val mix = latestAutoTimePlaylists.find { it.slotKey == slotKey } ?: return
        val byId = latestSortedDomainTracks.associateBy { it.id }
        val mixTracks = mix.trackIds.mapNotNull { byId[it] }
        if (mixTracks.isEmpty()) return
        viewModelScope.launch {
            libraryRepository.createPlaylist(name = mix.title, initialTracks = mixTracks)
                .onSuccess {
                    showStatus("Saved \"${mix.title}\" as .m3u")
                }
                .onFailure { error ->
                    showStatus(error.message ?: "Failed to save playlist")
                }
        }
    }

    fun createPlaylist(name: String, initialTrackId: Long? = null) {
        viewModelScope.launch {
            val initialTracks = initialTrackId?.let { id ->
                latestSortedDomainTracks.find { it.id == id }?.let(::listOf)
            } ?: emptyList()

            libraryRepository.createPlaylist(name = name, initialTracks = initialTracks)
                .onSuccess {
                    val cleanName = name.trim().ifEmpty { "Playlist" }
                    showStatus("Created \"$cleanName\"")
                }
                .onFailure { error ->
                    showStatus(error.message ?: "Failed to create playlist")
                }
        }
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        val track = latestSortedDomainTracks.find { it.id == trackId } ?: return
        val playlistName = latestDomainPlaylists.find { it.id == playlistId }?.name ?: "playlist"
        viewModelScope.launch {
            libraryRepository.addTracksToPlaylist(playlistId = playlistId, tracks = listOf(track))
                .onSuccess {
                    showStatus("Added to \"$playlistName\"")
                }
                .onFailure { error ->
                    showStatus(error.message ?: "Failed to update playlist")
                }
        }
    }

    fun removePlaylistEntry(playlistId: Long, entryId: Long, position: Int) {
        viewModelScope.launch {
            libraryRepository.removePlaylistEntry(
                playlistId = playlistId,
                entryId = entryId,
                position = position,
            ).onFailure { error ->
                showStatus(error.message ?: "Failed to remove track")
            }
        }
    }

    fun movePlaylistEntry(playlistId: Long, fromPosition: Int, toPosition: Int) {
        viewModelScope.launch {
            libraryRepository.movePlaylistEntry(
                playlistId = playlistId,
                fromPosition = fromPosition,
                toPosition = toPosition,
            ).onFailure { error ->
                showStatus(error.message ?: "Failed to reorder playlist")
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch {
            libraryRepository.renamePlaylist(playlistId = playlistId, newName = newName)
                .onSuccess {
                    showStatus("Renamed playlist")
                }
                .onFailure { error ->
                    showStatus(error.message ?: "Failed to rename playlist")
                }
        }
    }

    fun deletePlaylist(playlistId: Long) {
        val playlistName = latestDomainPlaylists.find { it.id == playlistId }?.name ?: "playlist"
        viewModelScope.launch {
            libraryRepository.deletePlaylist(playlistId = playlistId)
                .onSuccess {
                    showStatus("Deleted \"$playlistName\"")
                }
                .onFailure { error ->
                    showStatus(error.message ?: "Failed to delete playlist")
                }
        }
    }

    fun setPlaylistImageCover(playlistId: Long, imageUri: Uri) {
        viewModelScope.launch {
            libraryRepository.setPlaylistImageCover(
                playlistId = playlistId,
                imageUri = imageUri,
            ).onSuccess {
                showStatus("Updated playlist cover")
            }.onFailure { error ->
                showStatus(error.message ?: "Failed to update playlist cover")
            }
        }
    }

    fun setPlaylistIconCover(playlistId: Long, iconKey: String, colorKey: String) {
        viewModelScope.launch {
            libraryRepository.setPlaylistIconCover(
                playlistId = playlistId,
                iconKey = iconKey,
                colorKey = colorKey,
            ).onSuccess {
                showStatus("Updated playlist icon")
            }.onFailure { error ->
                showStatus(error.message ?: "Failed to update playlist icon")
            }
        }
    }

    fun clearPlaylistCover(playlistId: Long) {
        viewModelScope.launch {
            libraryRepository.clearPlaylistCover(playlistId)
                .onSuccess {
                    showStatus("Reset playlist cover")
                }
                .onFailure { error ->
                    showStatus(error.message ?: "Failed to reset playlist cover")
                }
        }
    }

    fun togglePlayPause() {
        val playerState = playerConnection.playerState.value
        if (playerState.queueTrackIds.isEmpty()) {
            val tracks = latestSortedDomainTracks
            val currentId = uiState.value.playback.currentTrack?.id
            val startIndex = tracks.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
            if (tracks.isNotEmpty()) {
                lastRecordedTrackId = tracks[startIndex].id
                playerConnection.playTracks(
                    tracks = tracks,
                    startIndex = startIndex,
                    startPositionMs = 0L,
                    autoPlay = true,
                )
            }
            return
        }
        playerConnection.togglePlayPause()
    }

    fun seekTo(positionMs: Long) {
        playerConnection.seekTo(positionMs)
    }

    fun skipNext() {
        val playerState = playerConnection.playerState.value
        if (playerState.queueTrackIds.isEmpty() && latestSortedDomainTracks.isNotEmpty()) {
            playerConnection.playTracks(latestSortedDomainTracks, startIndex = 0, autoPlay = true)
            return
        }
        playerConnection.skipToNext()
    }

    fun skipPrevious() {
        val playerState = playerConnection.playerState.value
        if (playerState.queueTrackIds.isEmpty() && latestSortedDomainTracks.isNotEmpty()) {
            playerConnection.playTracks(latestSortedDomainTracks, startIndex = 0, autoPlay = true)
            return
        }
        playerConnection.skipToPrevious()
    }

    fun skipPreviousTrack() {
        val playerState = playerConnection.playerState.value
        if (playerState.queueTrackIds.isEmpty() && latestSortedDomainTracks.isNotEmpty()) {
            playerConnection.playTracks(
                tracks = latestSortedDomainTracks,
                startIndex = latestSortedDomainTracks.lastIndex,
                autoPlay = true,
            )
            return
        }
        playerConnection.skipToPrevious(forcePrevious = true)
    }

    fun toggleShuffle() {
        playerConnection.toggleShuffle()
    }

    fun cycleRepeatMode() {
        playerConnection.cycleRepeatMode()
    }

    fun jumpToQueueIndex(index: Int) {
        playerConnection.jumpToQueueIndex(index)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        playerConnection.moveQueueItem(fromIndex, toIndex)
    }

    fun removeQueueItem(index: Int) {
        playerConnection.removeQueueItem(index)
    }

    fun playNext(trackId: Long) {
        val track = latestSortedDomainTracks.find { it.id == trackId } ?: return
        playerConnection.playNext(track)
        showStatus("Playing \"${track.title}\" next")
    }

    fun addToQueue(trackId: Long) {
        val track = latestSortedDomainTracks.find { it.id == trackId } ?: return
        playerConnection.addToQueue(track)
        showStatus("Added \"${track.title}\" to queue")
    }

    fun toggleFavorite(trackId: Long) {
        localUiState.update { local ->
            val updated = if (trackId in local.favoriteTrackIds) {
                local.favoriteTrackIds - trackId
            } else {
                local.favoriteTrackIds + trackId
            }
            local.copy(favoriteTrackIds = updated)
        }
    }

    private fun playTrackWithQueue(
        target: Track,
        queue: List<Track>,
        playlistId: Long? = null,
        playlistName: String? = null,
    ) {
        val previousId = playerConnection.playerState.value.currentTrackId
        if (previousId != null && previousId != target.id) {
            recordRecentTrack(previousId, excludingId = target.id)
        }
        lastRecordedTrackId = target.id
        playerConnection.playTrack(
            track = target,
            queue = queue,
            playlistId = playlistId,
            playlistName = playlistName,
        )
    }

    private fun showStatus(message: String) {
        localUiState.update { it.copy(statusMessage = message) }
    }

    private fun recordRecentTrack(
        trackId: Long,
        excludingId: Long,
    ) {
        val updated = buildList {
            add(trackId)
            latestRecentIds
                .filterNot { it == trackId || it == excludingId }
                .forEach(::add)
        }.take(12)
        latestRecentIds = updated
        viewModelScope.launch {
            userPreferencesRepository.saveRecentTrackIds(updated)
        }
    }

    private fun ensureAudioPropertiesBackfilled(trackId: Long) {
        val track = latestSortedDomainTracks.find { it.id == trackId } ?: return
        if (track.bitrateKbps > 0 && track.sampleRateHz > 0) return
        if (!backfilledAudioPropertyTrackIds.add(trackId)) return
        viewModelScope.launch {
            libraryRepository.ensureTrackAudioProperties(track)
        }
    }

    private fun resolveAudioQuality(
        track: UiTrack?,
        playerState: SonoPlayerState,
    ): AudioQualityUi? {
        if (track == null) return null
        val isPlayerForTrack = playerState.currentTrackId == track.id
        val mime = if (isPlayerForTrack) playerState.audioMimeType?.lowercase() else null
        val isLossless = when {
            mime != null && mime in LOSSLESS_MIME_TYPES -> true
            mime != null && mime in LOSSY_MIME_TYPES -> false
            else -> track.isLossless
        }
        val bitrateKbps = when {
            track.bitrateKbps > 0 -> track.bitrateKbps
            isPlayerForTrack && playerState.audioBitrateKbps > 0 -> playerState.audioBitrateKbps
            else -> 0
        }
        val sampleRateHz = when {
            isPlayerForTrack && playerState.audioSampleRateHz > 0 -> playerState.audioSampleRateHz
            track.sampleRateHz > 0 -> track.sampleRateHz
            else -> 0
        }
        val formatLabel = formatLabelFromMime(mime) ?: track.formatLabel
        val quality = AudioQualityUi(
            isLossless = isLossless,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            formatLabel = formatLabel,
        )
        return quality.takeIf { it.hasDetails }
    }

    private fun formatLabelFromMime(mime: String?): String? = when (mime) {
        "audio/flac", "audio/x-flac" -> "FLAC"
        "audio/alac" -> "ALAC"
        "audio/wav", "audio/x-wav", "audio/raw" -> "WAV"
        "audio/aiff", "audio/x-aiff" -> "AIFF"
        "audio/mpeg", "audio/mp3" -> "MP3"
        "audio/mp4a-latm", "audio/aac" -> "AAC"
        "audio/opus" -> "OPUS"
        "audio/vorbis", "audio/ogg" -> "OGG"
        else -> null
    }

    private fun Track.toUiTrack(folderArtUri: String?): UiTrack = UiTrack(
        id = id,
        title = title,
        artist = artistsDisplay,
        album = albumTitle,
        durationMs = durationMs,
        artworkPalette = SonoArtworkPalettes.forKey(albumKey),
        artworkModel = if (hasEmbeddedArt || !folderArtUri.isNullOrBlank()) {
            TrackCoverRequest(
                documentUri = documentUri,
                hasEmbeddedArt = hasEmbeddedArt,
                folderArtUri = folderArtUri,
            )
        } else {
            null
        },
        folderPath = folderPath,
        trackNumber = trackNumber,
        discNumber = discNumber,
        releaseYear = releaseYear,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        isLossless = isLossless,
        formatLabel = fileExtension.takeIf { it.isNotEmpty() }?.uppercase(),
        genres = genres,
    )

    companion object {
        private val LOSSLESS_MIME_TYPES = setOf(
            "audio/flac",
            "audio/x-flac",
            "audio/alac",
            "audio/raw",
            "audio/wav",
            "audio/x-wav",
            "audio/aiff",
            "audio/x-aiff",
            "audio/dsd",
            "audio/true-hd",
            "audio/mlp",
        )
        private val LOSSY_MIME_TYPES = setOf(
            "audio/mpeg",
            "audio/mp3",
            "audio/mp4a-latm",
            "audio/aac",
            "audio/opus",
            "audio/vorbis",
            "audio/ogg",
            "audio/ac3",
            "audio/eac3",
        )
    }
}
