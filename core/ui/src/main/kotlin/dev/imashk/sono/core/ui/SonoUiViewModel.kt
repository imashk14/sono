package dev.imashk.sono.core.ui

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.imashk.sono.core.data.backup.ListeningBackupManager
import dev.imashk.sono.core.data.playlist.PlaylistCover
import dev.imashk.sono.core.data.playlist.PlaylistCoverCodec
import dev.imashk.sono.core.data.preferences.AppThemeMode
import dev.imashk.sono.core.data.preferences.ArtistInfoPreferences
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
import dev.imashk.sono.core.media.cast.CastState
import dev.imashk.sono.core.model.ArtistInfo
import dev.imashk.sono.core.model.ArtistInfoStatus
import dev.imashk.sono.core.model.LibraryScanState
import dev.imashk.sono.core.model.ListeningEvent
import dev.imashk.sono.core.model.PlaybackQueueSource
import dev.imashk.sono.core.model.PlaybackQueueSourceType
import dev.imashk.sono.core.model.Playlist
import dev.imashk.sono.core.model.Track
import dev.imashk.sono.core.model.TrackMetadataEdit
import dev.imashk.sono.core.ui.coil.TrackCoverRequest
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import dev.imashk.sono.core.ui.model.AudioQualityUi
import dev.imashk.sono.core.ui.model.AutoTimePlaylist
import dev.imashk.sono.core.ui.model.HomeListeningSummary
import dev.imashk.sono.core.ui.model.LibraryGrouping
import dev.imashk.sono.core.ui.model.ListeningStatsCalculator
import dev.imashk.sono.core.ui.model.LyricsUiState
import dev.imashk.sono.core.ui.model.PlaybackUiState
import dev.imashk.sono.core.ui.model.SonoArtworkPalettes
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.model.TrackInfoUiState
import dev.imashk.sono.core.ui.model.UiAlbum
import dev.imashk.sono.core.ui.model.UiArtist
import dev.imashk.sono.core.ui.model.UiLyricLine
import dev.imashk.sono.core.ui.model.UiLyricWord
import dev.imashk.sono.core.ui.model.UiPlaylist
import dev.imashk.sono.core.ui.model.UiPlaylistCover
import dev.imashk.sono.core.ui.model.UiPlaylistEntry
import dev.imashk.sono.core.ui.model.UiStatusEvent
import dev.imashk.sono.core.ui.model.UiTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.Collections
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

private data class LocalUiState(
    val searchQueries: Map<SonoTopLevelTab, String> = emptyMap(),
    val lyrics: LyricsUiState = LyricsUiState(),
    val trackInfo: TrackInfoUiState = TrackInfoUiState(),
    val isRefreshingPlaylists: Boolean = false,
    val loadingArtistNames: Set<String> = emptySet(),
    val showCastSheet: Boolean = false,
)

private data class LibraryDerivedData(
    val isLoaded: Boolean = false,
    val musicTreeUri: String? = null,
    val sortedDomainTracks: List<Track> = emptyList(),
    val domainTracksById: Map<Long, Track> = emptyMap(),
    val domainPlaylists: List<Playlist> = emptyList(),
    val uiTracks: List<UiTrack> = emptyList(),
    val uiTracksById: Map<Long, UiTrack> = emptyMap(),
    val uiAlbums: List<UiAlbum> = emptyList(),
    val uiArtists: List<UiArtist> = emptyList(),
    val tracksByAlbumKey: Map<String, List<UiTrack>> = emptyMap(),
    val tracksByArtistName: Map<String, List<UiTrack>> = emptyMap(),
    val uiPlaylists: List<UiPlaylist> = emptyList(),
    val liveConflicts: List<String> = emptyList(),
    val songSortOrder: SongSortOrder = SongSortOrder.TITLE_ASC,
    val listeningPreferences: ListeningPreferences = ListeningPreferences(),
    val listeningEvents: List<ListeningEvent> = emptyList(),
    val homeListeningSummary: HomeListeningSummary = HomeListeningSummary(),
    val autoTimePlaylists: List<AutoTimePlaylist> = emptyList(),
    val artistMetadataByName: Map<String, ArtistInfo> = emptyMap(),
)

private data class PreferenceSnapshot(
    val recentTrackIds: List<Long> = emptyList(),
    val themePreferences: ThemePreferences = ThemePreferences(),
    val audioPreferences: AudioPreferences = AudioPreferences(),
    val lyricsPreferences: LyricsPreferences = LyricsPreferences(),
    val artistInfoPreferences: ArtistInfoPreferences = ArtistInfoPreferences(),
    val backupPreferences: BackupPreferences = BackupPreferences(),
)

@HiltViewModel
class SonoUiViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val playerConnection: PlayerConnection,
    private val listeningBackupManager: ListeningBackupManager,
) : ViewModel() {

    private val localUiState = MutableStateFlow(LocalUiState())
    private val statusEventId = AtomicLong(0L)
    private val statusEventChannel = Channel<UiStatusEvent>(Channel.BUFFERED)
    val statusEvents: Flow<UiStatusEvent> = statusEventChannel.receiveAsFlow()

    @Volatile
    private var lastRecordedTrackId: Long? = null
    private var lyricsLoadJob: Job? = null
    private var trackInfoLoadJob: Job? = null
    private val backfilledAudioPropertyTrackIds = Collections.synchronizedSet(HashSet<Long>())
    private val inFlightAudioBackfillIds = Collections.synchronizedSet(HashSet<Long>())
    private val inFlightArtistInfoKeys = Collections.synchronizedSet(HashSet<String>())
    private val autoRequestedArtistKeys = Collections.synchronizedSet(HashSet<String>())
    private val artistAutoFetchSemaphore = Semaphore(1)

    private val libraryDerivedState: StateFlow<LibraryDerivedData> = combine(
        userPreferencesRepository.musicTreeUri,
        libraryRepository.tracks,
        libraryRepository.playlists,
        libraryRepository.conflictFiles,
        libraryRepository.folderArtUris,
        userPreferencesRepository.songSortOrder,
        libraryRepository.listeningEvents,
        userPreferencesRepository.listeningPreferences,
        libraryRepository.playlistCovers,
        libraryRepository.artistMetadataByName,
    ) { values ->
        val treeUri = values[0] as String?
        @Suppress("UNCHECKED_CAST")
        val domainTracks = values[1] as List<Track>
        @Suppress("UNCHECKED_CAST")
        val domainPlaylists = values[2] as List<Playlist>
        @Suppress("UNCHECKED_CAST")
        val liveConflicts = values[3] as List<String>
        @Suppress("UNCHECKED_CAST")
        val folderArtUris = values[4] as Map<String, String>
        val songSortOrder = values[5] as SongSortOrder
        @Suppress("UNCHECKED_CAST")
        val listeningEvents = values[6] as List<ListeningEvent>
        val listeningPreferences = values[7] as ListeningPreferences
        @Suppress("UNCHECKED_CAST")
        val playlistCovers = values[8] as Map<String, PlaylistCover>
        @Suppress("UNCHECKED_CAST")
        val artistMetadataByName = values[9] as Map<String, ArtistInfo>

        val sortedTracks = LibraryGrouping.sortTracks(domainTracks, songSortOrder)
        val domainTracksById = sortedTracks.associateBy { it.id }
        val uiTracks = sortedTracks.map { track ->
            track.toUiTrack(folderArtUri = folderArtUris[track.folderPath])
        }
        val uiTracksById = uiTracks.associateBy { it.id }

        val uiAlbums = LibraryGrouping.groupAlbums(sortedTracks, uiTracksById)
        val uiArtists = LibraryGrouping.groupArtists(sortedTracks, uiTracksById).map { artist ->
            val cachedInfo = artistMetadataByName[normalizeArtistKey(artist.name)]
            if (cachedInfo?.imageFilePath != null) {
                artist.copy(imageFilePath = cachedInfo.imageFilePath)
            } else {
                artist
            }
        }
        val uiAlbumsByKey = uiAlbums.associateBy { it.albumKey }
        val uiArtistsByName = uiArtists.associateBy { it.name }

        val tracksByAlbumKey = uiAlbums.associate { album ->
            album.albumKey to album.trackIds.mapNotNull { uiTracksById[it] }
        }
        val tracksByArtistName = uiArtists.associate { artist ->
            artist.name to artist.trackIds.mapNotNull { uiTracksById[it] }
        }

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

        LibraryDerivedData(
            isLoaded = true,
            musicTreeUri = treeUri,
            sortedDomainTracks = sortedTracks,
            domainTracksById = domainTracksById,
            domainPlaylists = domainPlaylists,
            uiTracks = uiTracks,
            uiTracksById = uiTracksById,
            uiAlbums = uiAlbums,
            uiArtists = uiArtists,
            tracksByAlbumKey = tracksByAlbumKey,
            tracksByArtistName = tracksByArtistName,
            uiPlaylists = uiPlaylists,
            liveConflicts = liveConflicts,
            songSortOrder = songSortOrder,
            listeningPreferences = listeningPreferences,
            listeningEvents = listeningEvents,
            homeListeningSummary = homeListeningSummary,
            autoTimePlaylists = autoTimePlaylists,
            artistMetadataByName = artistMetadataByName,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = LibraryDerivedData(isLoaded = false),
        )

    private val preferenceSnapshotFlow = combine(
        userPreferencesRepository.recentTrackIds,
        userPreferencesRepository.themePreferences,
        userPreferencesRepository.audioPreferences,
        userPreferencesRepository.lyricsPreferences,
        userPreferencesRepository.artistInfoPreferences,
        userPreferencesRepository.backupPreferences,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val recentTrackIds = values[0] as List<Long>
        val themePreferences = values[1] as ThemePreferences
        val audioPreferences = values[2] as AudioPreferences
        val lyricsPreferences = values[3] as LyricsPreferences
        val artistInfoPreferences = values[4] as ArtistInfoPreferences
        val backupPreferences = values[5] as BackupPreferences
        PreferenceSnapshot(
            recentTrackIds = recentTrackIds,
            themePreferences = themePreferences,
            audioPreferences = audioPreferences,
            lyricsPreferences = lyricsPreferences,
            artistInfoPreferences = artistInfoPreferences,
            backupPreferences = backupPreferences,
        )
    }

    val isInitialLoadComplete: StateFlow<Boolean> = combine(
        libraryDerivedState,
        preferenceSnapshotFlow,
    ) { derived, _ ->
        derived.isLoaded
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = false,
    )

    val castState: StateFlow<CastState> = playerConnection.castState

    private val playbackAndCastFlow = combine(
        playerConnection.playerState,
        playerConnection.castState,
    ) { playerState, castState ->
        playerState to castState
    }

    val uiState: StateFlow<SonoUiState> = combine(
        libraryDerivedState,
        libraryRepository.scanState,
        preferenceSnapshotFlow,
        playbackAndCastFlow,
        localUiState,
    ) { derived, scanState, prefs, (playerState, castState), localState ->
        val currentTrack = playerState.currentTrackId?.let { derived.uiTracksById[it] }
        val positionMs = if (playerState.currentTrackId != null) {
            playerState.positionMs.coerceIn(0L, currentTrack?.durationMs ?: Long.MAX_VALUE)
        } else {
            0L
        }

        val recentTracks = if (prefs.recentTrackIds.isNotEmpty()) {
            prefs.recentTrackIds.mapNotNull { id -> derived.uiTracksById[id] }
        } else {
            val currentId = currentTrack?.id
            derived.uiTracks.filter { it.id != currentId }.take(12)
        }

        val mergedScanState = if (derived.liveConflicts != scanState.conflictFiles) {
            scanState.copy(conflictFiles = derived.liveConflicts)
        } else {
            scanState
        }

        SonoUiState(
            isPreferencesLoaded = derived.isLoaded,
            musicTreeUri = derived.musicTreeUri,
            tracks = derived.uiTracks,
            tracksById = derived.uiTracksById,
            tracksByAlbumKey = derived.tracksByAlbumKey,
            tracksByArtistName = derived.tracksByArtistName,
            albums = derived.uiAlbums,
            artists = derived.uiArtists,
            recentTrackIds = prefs.recentTrackIds,
            recentTracks = recentTracks,
            playlists = derived.uiPlaylists,
            playback = PlaybackUiState(
                currentTrack = currentTrack,
                previousTrack = derived.uiTracksById[playerState.previousTrackId],
                nextTrack = derived.uiTracksById[playerState.nextTrackId],
                positionMs = positionMs,
                isPlaying = playerState.isPlaying,
                queueTrackIds = playerState.queueTrackIds,
                currentQueueIndex = playerState.currentIndex,
                shuffleEnabled = playerState.shuffleEnabled,
                repeatMode = playerState.repeatMode,
                audioQuality = resolveAudioQuality(currentTrack, playerState),
                playbackError = playerState.playbackError,
                bitPerfectStatus = playerState.bitPerfectStatus,
                sleepTimer = playerState.sleepTimer,
                queueSource = playerState.queueSource,
            ),
            searchQueries = localState.searchQueries,
            songSortOrder = derived.songSortOrder,
            themePreferences = prefs.themePreferences,
            audioPreferences = prefs.audioPreferences,
            lyricsPreferences = prefs.lyricsPreferences,
            artistInfoPreferences = prefs.artistInfoPreferences,
            listeningPreferences = derived.listeningPreferences,
            backupPreferences = prefs.backupPreferences,
            artistInfoByName = derived.artistMetadataByName,
            loadingArtistNames = localState.loadingArtistNames,
            lyrics = localState.lyrics,
            trackInfo = localState.trackInfo,
            scanState = mergedScanState,
            isRefreshingPlaylists = localState.isRefreshingPlaylists,
            listeningEvents = derived.listeningEvents,
            homeListeningSummary = derived.homeListeningSummary,
            autoTimePlaylists = derived.autoTimePlaylists,
            castState = castState,
            showCastSheet = localState.showCastSheet,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SonoUiState(isPreferencesLoaded = false),
    )

    init {
        launchSafe("observeMusicTreeUri") {
            userPreferencesRepository.musicTreeUri
                .filterNotNull()
                .distinctUntilChanged()
                .collect {
                    libraryRepository.syncLibrary()
                }
        }

        launchSafe("observePlayerState") {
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
        launchSafe("onMusicFolderSelected") {
            val previous = libraryDerivedState.value.musicTreeUri
            userPreferencesRepository.setMusicTreeUri(uriString)
            if (previous == uriString) {
                libraryRepository.syncLibrary(forceFullRescan = true)
            }
        }
    }

    fun rescanLibrary() {
        launchSafe("rescanLibrary") {
            libraryRepository.syncLibrary()
        }
    }

    fun forceRescanLibrary() {
        launchSafe("forceRescanLibrary") {
            libraryRepository.syncLibrary(forceFullRescan = true)
        }
    }

    fun refreshPlaylists() {
        if (localUiState.value.isRefreshingPlaylists) return
        launchSafe("refreshPlaylists") {
            localUiState.update { it.copy(isRefreshingPlaylists = true) }
            try {
                libraryRepository.syncPlaylistsNow()
                showStatus("Playlists synced")
            } finally {
                localUiState.update { it.copy(isRefreshingPlaylists = false) }
            }
        }
    }

    fun dismissConflictFile(conflictFileName: String) {
        launchSafe("dismissConflictFile") {
            libraryRepository.dismissConflictFile(conflictFileName)
                .onSuccess { showStatus("Removed conflict \"$conflictFileName\"") }
                .onFailure { error -> showStatus(error.message ?: "Failed to remove conflict") }
        }
    }

    fun keepConflictPlaylist(conflictFileName: String) {
        launchSafe("keepConflictPlaylist") {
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
        val track = libraryDerivedState.value.domainTracksById[trackId] ?: return
        ensureAudioPropertiesBackfilled(trackId)
        lyricsLoadJob?.cancel()
        localUiState.update {
            it.copy(lyrics = LyricsUiState(trackId = trackId, isLoading = true))
        }
        lyricsLoadJob = launchSafe("loadLyricsForTrack") {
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
        val track = libraryDerivedState.value.domainTracksById[trackId] ?: return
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
        trackInfoLoadJob = launchSafe("loadTrackInfo") {
            try {
                val details = libraryRepository.loadTrackFileDetails(track)
                localUiState.update { state ->
                    if (state.trackInfo.trackId != trackId) {
                        state
                    } else {
                        state.copy(
                            trackInfo = state.trackInfo.copy(
                                details = details,
                                isLoading = false,
                                errorMessage = null,
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                localUiState.update { state ->
                    if (state.trackInfo.trackId != trackId) {
                        state
                    } else {
                        state.copy(
                            trackInfo = state.trackInfo.copy(
                                isLoading = false,
                                errorMessage = e.message ?: "Failed to load track info",
                            ),
                        )
                    }
                }
            }
        }
    }

    fun saveTrackMetadata(
        trackId: Long,
        edit: TrackMetadataEdit,
        onSaved: () -> Unit = {},
    ) {
        val track = libraryDerivedState.value.domainTracksById[trackId] ?: return
        localUiState.update { state ->
            state.copy(
                trackInfo = state.trackInfo.copy(
                    trackId = trackId,
                    isSaving = true,
                    errorMessage = null,
                ),
            )
        }
        launchSafe("saveTrackMetadata") {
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
        launchSafe("setThemeMode") {
            userPreferencesRepository.setThemeMode(mode)
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        launchSafe("setDynamicColor") {
            userPreferencesRepository.setDynamicColor(enabled)
        }
    }

    fun setAlbumDynamicColor(enabled: Boolean) {
        launchSafe("setAlbumDynamicColor") {
            userPreferencesRepository.setAlbumDynamicColor(enabled)
        }
    }

    fun setAmoledBlack(enabled: Boolean) {
        launchSafe("setAmoledBlack") {
            userPreferencesRepository.setAmoledBlack(enabled)
        }
    }

    fun setBitPerfectUsbAudio(enabled: Boolean) {
        launchSafe("setBitPerfectUsbAudio") {
            userPreferencesRepository.setBitPerfectUsbAudio(enabled)
        }
    }

    fun setAudioOffloadEnabled(enabled: Boolean) {
        launchSafe("setAudioOffloadEnabled") {
            userPreferencesRepository.setAudioOffloadEnabled(enabled)
        }
    }

    fun setAutoFetchLyrics(enabled: Boolean) {
        launchSafe("setAutoFetchLyrics") {
            userPreferencesRepository.setAutoFetchLyrics(enabled)
        }
    }

    fun setAutoFetchArtistInfo(enabled: Boolean) {
        launchSafe("setAutoFetchArtistInfo") {
            if (enabled) {
                autoRequestedArtistKeys.clear()
            }
            userPreferencesRepository.setAutoFetchArtistInfo(enabled)
        }
    }

    fun fetchArtistInfo(artistName: String, forceRefresh: Boolean = false) {
        val key = normalizeArtistKey(artistName)
        if (key.isEmpty() || !inFlightArtistInfoKeys.add(key)) return
        localUiState.update { state ->
            state.copy(loadingArtistNames = state.loadingArtistNames + key)
        }
        launchSafe("fetchArtistInfo") {
            try {
                val result = libraryRepository.fetchArtistInfo(
                    artistName = artistName,
                    forceRefresh = forceRefresh,
                )
                if (forceRefresh) {
                    val message = when (result.status) {
                        ArtistInfoStatus.FOUND -> "Updated artist info"
                        ArtistInfoStatus.NOT_FOUND -> "No artist info found"
                        ArtistInfoStatus.ERROR -> "Could not fetch artist info"
                        else -> null
                    }
                    message?.let(::showStatus)
                }
            } finally {
                inFlightArtistInfoKeys.remove(key)
                localUiState.update { state ->
                    state.copy(loadingArtistNames = state.loadingArtistNames - key)
                }
            }
        }
    }

    fun requestArtistInfoIfNeeded(artistName: String) {
        if (!uiState.value.artistInfoPreferences.autoFetchArtistInfo) return
        val key = normalizeArtistKey(artistName)
        if (key.isEmpty()) return
        val cached = libraryDerivedState.value.artistMetadataByName[key]
        if (cached != null && libraryRepository.isArtistInfoCacheValid(cached)) {
            return
        }
        if (!autoRequestedArtistKeys.add(key) || !inFlightArtistInfoKeys.add(key)) return
        localUiState.update { state ->
            state.copy(loadingArtistNames = state.loadingArtistNames + key)
        }
        launchSafe("requestArtistInfoIfNeeded") {
            try {
                artistAutoFetchSemaphore.withPermit {
                    libraryRepository.fetchArtistInfo(
                        artistName = artistName,
                        forceRefresh = false,
                    )
                }
            } finally {
                inFlightArtistInfoKeys.remove(key)
                localUiState.update { state ->
                    state.copy(loadingArtistNames = state.loadingArtistNames - key)
                }
            }
        }
    }

    fun setTrackListeningStats(enabled: Boolean) {
        launchSafe("setTrackListeningStats") {
            userPreferencesRepository.setTrackListeningStats(enabled)
        }
    }

    fun setAutoMixesEnabled(enabled: Boolean) {
        launchSafe("setAutoMixesEnabled") {
            userPreferencesRepository.setAutoMixesEnabled(enabled)
        }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        launchSafe("setAutoBackupEnabled") {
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
        launchSafe("exportBackup") {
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
        launchSafe("importBackup") {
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

    fun clearListeningHistory() {
        launchSafe("clearListeningHistory") {
            libraryRepository.clearListeningHistory()
            showStatus("Cleared listening history")
        }
    }

    fun clearCaches() {
        launchSafe("clearCaches") {
            libraryRepository.clearTransientCaches()
            libraryRepository.clearArtistMetadataCache()
            autoRequestedArtistKeys.clear()
            showStatus("Cleared cover, lyrics & artist cache")
        }
    }

    private fun normalizeArtistKey(name: String): String = name.trim().lowercase(Locale.ROOT)

    fun setSongSortOrder(order: SongSortOrder) {
        launchSafe("setSongSortOrder") {
            userPreferencesRepository.setSongSortOrder(order)
        }
    }

    fun onSearchQueryChange(tab: SonoTopLevelTab, query: String) {
        localUiState.update { state ->
            val updated = state.searchQueries.toMutableMap()
            if (query.isEmpty()) {
                updated.remove(tab)
            } else {
                updated[tab] = query
            }
            state.copy(searchQueries = updated)
        }
    }

    fun selectTrack(trackId: Long) {
        val derived = libraryDerivedState.value
        val target = derived.domainTracksById[trackId] ?: return
        playTrackWithQueue(
            target = target,
            queue = derived.sortedDomainTracks,
            queueSource = PlaybackQueueSource(PlaybackQueueSourceType.LIBRARY, "All songs"),
        )
    }

    fun shuffleAll() {
        val tracks = libraryDerivedState.value.sortedDomainTracks
        if (tracks.isEmpty()) return
        playerConnection.shuffleAndPlay(
            tracks = tracks,
            queueSource = PlaybackQueueSource(PlaybackQueueSourceType.LIBRARY, "All songs"),
        )
    }

    fun playAlbum(
        albumKey: String,
        shuffle: Boolean = false,
        startTrackId: Long? = null,
    ) {
        val albumTracks = libraryDerivedState.value.sortedDomainTracks
            .filter { it.albumKey == albumKey }
            .sortedWith(
                compareBy<Track> { it.discNumber }
                    .thenBy { it.trackNumber }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
        if (albumTracks.isEmpty()) return
        val source = PlaybackQueueSource(PlaybackQueueSourceType.ALBUM, albumTracks.first().albumTitle)
        if (shuffle) {
            playerConnection.shuffleAndPlay(tracks = albumTracks, queueSource = source)
        } else {
            val target = startTrackId?.let { id -> albumTracks.find { it.id == id } }
                ?: albumTracks.first()
            playTrackWithQueue(target = target, queue = albumTracks, queueSource = source)
        }
    }

    fun playArtist(
        artistName: String,
        shuffle: Boolean = false,
        startTrackId: Long? = null,
    ) {
        val artistTracks = libraryDerivedState.value.sortedDomainTracks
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
        val source = PlaybackQueueSource(PlaybackQueueSourceType.ARTIST, artistName)
        if (shuffle) {
            playerConnection.shuffleAndPlay(tracks = artistTracks, queueSource = source)
        } else {
            val target = startTrackId?.let { id -> artistTracks.find { it.id == id } }
                ?: artistTracks.first()
            playTrackWithQueue(target = target, queue = artistTracks, queueSource = source)
        }
    }

    fun playFolder(
        trackIds: List<Long>,
        shuffled: Boolean = false,
        folderName: String? = null,
    ) {
        val byId = libraryDerivedState.value.domainTracksById
        val queue = trackIds.mapNotNull { byId[it] }
        if (queue.isEmpty()) return
        val resolvedFolderName = folderName?.trim()?.takeIf { it.isNotEmpty() }
            ?: queue.first().folderPath.substringAfterLast('/').ifBlank { "Music" }
        val source = PlaybackQueueSource(PlaybackQueueSourceType.FOLDER, resolvedFolderName)
        if (shuffled) {
            playerConnection.shuffleAndPlay(tracks = queue, queueSource = source)
        } else {
            playTrackWithQueue(target = queue.first(), queue = queue, queueSource = source)
        }
    }

    fun playFolderTracks(
        trackIds: List<Long>,
        startTrackId: Long,
        folderName: String? = null,
    ) {
        val byId = libraryDerivedState.value.domainTracksById
        val queue = trackIds.mapNotNull { byId[it] }
        if (queue.isEmpty()) return
        val target = queue.find { it.id == startTrackId } ?: queue.first()
        val resolvedFolderName = folderName?.trim()?.takeIf { it.isNotEmpty() }
            ?: target.folderPath.substringAfterLast('/').ifBlank { "Music" }
        playTrackWithQueue(
            target = target,
            queue = queue,
            queueSource = PlaybackQueueSource(PlaybackQueueSourceType.FOLDER, resolvedFolderName),
        )
    }

    fun playPlaylist(
        playlistId: Long,
        shuffle: Boolean = false,
        startTrackId: Long? = null,
    ) {
        val playlist = libraryDerivedState.value.domainPlaylists.find { it.id == playlistId } ?: return
        val playlistTracks = playlist.entries.mapNotNull { it.track }
        if (playlistTracks.isEmpty()) return
        val source = PlaybackQueueSource(PlaybackQueueSourceType.PLAYLIST, playlist.name)
        if (shuffle) {
            playerConnection.shuffleAndPlay(
                tracks = playlistTracks,
                playlistId = playlist.id,
                playlistName = playlist.name,
                queueSource = source,
            )
        } else {
            val target = startTrackId?.let { id -> playlistTracks.find { it.id == id } }
                ?: playlistTracks.first()
            playTrackWithQueue(
                target = target,
                queue = playlistTracks,
                playlistId = playlist.id,
                playlistName = playlist.name,
                queueSource = source,
            )
        }
    }

    fun playAutoPlaylist(
        slotKey: String,
        shuffle: Boolean = false,
        startTrackId: Long? = null,
    ) {
        val derived = libraryDerivedState.value
        val mix = derived.autoTimePlaylists.find { it.slotKey == slotKey } ?: return
        val mixTracks = mix.trackIds.mapNotNull { derived.domainTracksById[it] }
        if (mixTracks.isEmpty()) return
        val source = PlaybackQueueSource(PlaybackQueueSourceType.MIX, mix.title)
        if (shuffle) {
            playerConnection.shuffleAndPlay(tracks = mixTracks, queueSource = source)
        } else {
            val target = startTrackId?.let { id -> mixTracks.find { it.id == id } }
                ?: mixTracks.first()
            playTrackWithQueue(target = target, queue = mixTracks, queueSource = source)
        }
    }

    fun saveAutoPlaylistAsM3u(slotKey: String) {
        val derived = libraryDerivedState.value
        val mix = derived.autoTimePlaylists.find { it.slotKey == slotKey } ?: return
        val mixTracks = mix.trackIds.mapNotNull { derived.domainTracksById[it] }
        if (mixTracks.isEmpty()) return
        launchSafe("saveAutoPlaylistAsM3u") {
            libraryRepository.createPlaylist(name = mix.title, initialTracks = mixTracks)
                .onSuccess {
                    showStatus("Saved \"${mix.title}\" as .m3u")
                }
                .onFailure { error ->
                    showStatus(error.message ?: "Failed to save playlist")
                }
        }
    }

    fun saveQueueAsPlaylist(name: String) {
        val derived = libraryDerivedState.value
        val queueTracks = playerConnection.playerState.value.queueTrackIds.mapNotNull { derived.domainTracksById[it] }
        if (queueTracks.isEmpty()) {
            showStatus("Queue is empty")
            return
        }
        val cleanName = name.trim().ifEmpty { "Queue" }
        launchSafe("saveQueueAsPlaylist") {
            libraryRepository.createPlaylist(name = cleanName, initialTracks = queueTracks)
                .onSuccess {
                    showStatus("Saved \"$cleanName\" as .m3u")
                }
                .onFailure { error ->
                    showStatus(error.message ?: "Failed to save queue")
                }
        }
    }

    fun createPlaylist(name: String, initialTrackId: Long? = null) {
        launchSafe("createPlaylist") {
            val initialTracks = initialTrackId?.let { id ->
                libraryDerivedState.value.domainTracksById[id]?.let(::listOf)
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
        val derived = libraryDerivedState.value
        val track = derived.domainTracksById[trackId] ?: return
        val playlistName = derived.domainPlaylists.find { it.id == playlistId }?.name ?: "playlist"
        launchSafe("addTrackToPlaylist") {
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
        launchSafe("removePlaylistEntry") {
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
        launchSafe("movePlaylistEntry") {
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
        launchSafe("renamePlaylist") {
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
        val playlistName = libraryDerivedState.value.domainPlaylists.find { it.id == playlistId }?.name ?: "playlist"
        launchSafe("deletePlaylist") {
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
        launchSafe("setPlaylistImageCover") {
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
        launchSafe("setPlaylistIconCover") {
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
        launchSafe("clearPlaylistCover") {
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
            val tracks = libraryDerivedState.value.sortedDomainTracks
            if (tracks.isNotEmpty()) {
                lastRecordedTrackId = tracks.first().id
                playerConnection.playTracks(
                    tracks = tracks,
                    startIndex = 0,
                    startPositionMs = 0L,
                    autoPlay = true,
                    queueSource = PlaybackQueueSource(PlaybackQueueSourceType.LIBRARY, "All songs"),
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
        if (playerState.queueTrackIds.isEmpty()) return
        playerConnection.skipToNext()
    }

    fun skipPrevious() {
        val playerState = playerConnection.playerState.value
        if (playerState.queueTrackIds.isEmpty()) return
        playerConnection.skipToPrevious()
    }

    fun skipPreviousTrack() {
        val playerState = playerConnection.playerState.value
        if (playerState.queueTrackIds.isEmpty()) return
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

    fun clearQueue() {
        playerConnection.clearQueue()
        showStatus("Cleared queue")
    }

    fun clearPlaybackError() {
        playerConnection.clearPlaybackError()
    }

    fun openCastSheet() {
        localUiState.update { it.copy(showCastSheet = true) }
    }

    fun dismissCastSheet() {
        localUiState.update { it.copy(showCastSheet = false) }
    }

    fun startCastDiscovery() {
        playerConnection.startCastDiscovery()
    }

    fun stopCastDiscovery() {
        playerConnection.stopCastDiscovery()
    }

    fun connectToCastDevice(routeId: String) {
        playerConnection.connectToCastDevice(routeId)
    }

    fun disconnectCast() {
        playerConnection.disconnectCast()
    }

    val isCastingActive: Boolean
        get() = castState.value.isCasting

    fun setCastVolume(volume: Float, immediate: Boolean = false) {
        playerConnection.setCastVolume(volume, immediate)
    }

    fun adjustCastVolumeByStep(delta: Float): Boolean =
        playerConnection.adjustCastVolumeByStep(delta)

    fun clearCastError() {
        playerConnection.clearCastError()
    }

    fun setSleepTimer(durationMs: Long) {
        playerConnection.setSleepTimer(durationMs)
    }

    fun setSleepTimerEndOfTrack() {
        playerConnection.setSleepTimerEndOfTrack()
    }

    fun cancelSleepTimer() {
        playerConnection.cancelSleepTimer()
    }

    fun playExternalUri(uri: Uri, title: String? = null) {
        playerConnection.playExternalUri(uri = uri, title = title)
    }

    fun playNext(trackId: Long) {
        val track = libraryDerivedState.value.domainTracksById[trackId] ?: return
        playerConnection.playNext(track)
        showStatus("Playing \"${track.title}\" next")
    }

    fun addToQueue(trackId: Long) {
        val track = libraryDerivedState.value.domainTracksById[trackId] ?: return
        playerConnection.addToQueue(track)
        showStatus("Added \"${track.title}\" to queue")
    }

    private fun playTrackWithQueue(
        target: Track,
        queue: List<Track>,
        playlistId: Long? = null,
        playlistName: String? = null,
        queueSource: PlaybackQueueSource? = null,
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
            queueSource = queueSource,
        )
    }

    fun showStatus(message: String) {
        statusEventChannel.trySend(
            UiStatusEvent(
                id = statusEventId.incrementAndGet(),
                message = message,
            ),
        )
    }

    private fun recordRecentTrack(
        trackId: Long,
        excludingId: Long,
    ) {
        val currentRecent = uiState.value.recentTrackIds
        val updated = buildList {
            add(trackId)
            currentRecent
                .filterNot { it == trackId || it == excludingId }
                .forEach(::add)
        }.take(12)
        launchSafe("recordRecentTrack") {
            userPreferencesRepository.saveRecentTrackIds(updated)
        }
    }

    private fun ensureAudioPropertiesBackfilled(trackId: Long) {
        val track = libraryDerivedState.value.domainTracksById[trackId] ?: return
        if (track.bitrateKbps > 0 && track.sampleRateHz > 0) return
        if (backfilledAudioPropertyTrackIds.contains(trackId)) return
        if (!inFlightAudioBackfillIds.add(trackId)) return
        launchSafe("ensureAudioPropertiesBackfilled") {
            try {
                libraryRepository.ensureTrackAudioProperties(track)
                backfilledAudioPropertyTrackIds.add(trackId)
            } finally {
                inFlightAudioBackfillIds.remove(trackId)
            }
        }
    }

    private fun launchSafe(
        context: String,
        block: suspend CoroutineScope.() -> Unit,
    ): Job = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "$context failed", t)
        }
    }

    private fun resolveAudioQuality(
        track: UiTrack?,
        playerState: SonoPlayerState,
    ): AudioQualityUi? {
        if (track == null) return null
        val isPlayerForTrack = playerState.currentTrackId == track.id
        val mime = if (isPlayerForTrack) playerState.audioMimeType?.lowercase(Locale.ROOT) else null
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
                lastModified = lastModified,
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
        formatLabel = fileExtension.takeIf { it.isNotEmpty() }?.uppercase(Locale.ROOT),
        genres = genres,
        artists = artists,
        albumKey = albumKey,
    )

    companion object {
        private const val TAG = "SonoUiViewModel"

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
