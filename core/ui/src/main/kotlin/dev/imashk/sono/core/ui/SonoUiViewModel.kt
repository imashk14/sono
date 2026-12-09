package dev.imashk.sono.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.imashk.sono.core.data.preferences.UserPreferencesRepository
import dev.imashk.sono.core.data.repository.LibraryRepository
import dev.imashk.sono.core.media.PlayerConnection
import dev.imashk.sono.core.media.SonoPlayerState
import dev.imashk.sono.core.model.LibraryScanState
import dev.imashk.sono.core.model.Playlist
import dev.imashk.sono.core.model.Track
import dev.imashk.sono.core.ui.coil.TrackCoverRequest
import dev.imashk.sono.core.ui.model.PlaybackUiState
import dev.imashk.sono.core.ui.model.SonoArtworkPalettes
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.model.UiPlaylist
import dev.imashk.sono.core.ui.model.UiTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private data class LocalUiFilterState(
    val searchQuery: String = "",
    val favoriteTrackIds: Set<Long> = emptySet(),
)

@HiltViewModel
class SonoUiViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val playerConnection: PlayerConnection,
) : ViewModel() {

    private val localFilterState = MutableStateFlow(LocalUiFilterState())
    private var latestDomainTracks: List<Track> = emptyList()
    private var latestRecentIds: List<Long> = emptyList()
    private var lastRecordedTrackId: Long? = null

    val uiState: StateFlow<SonoUiState> = combine(
        userPreferencesRepository.musicTreeUri,
        libraryRepository.tracks,
        libraryRepository.playlists,
        libraryRepository.scanState,
        libraryRepository.folderArtUris,
        userPreferencesRepository.recentTrackIds,
        playerConnection.playerState,
        localFilterState,
    ) { values ->
        val treeUri = values[0] as String?
        @Suppress("UNCHECKED_CAST")
        val domainTracks = values[1] as List<Track>
        @Suppress("UNCHECKED_CAST")
        val domainPlaylists = values[2] as List<Playlist>
        val scanState = values[3] as LibraryScanState
        @Suppress("UNCHECKED_CAST")
        val folderArtUris = values[4] as Map<String, String>
        @Suppress("UNCHECKED_CAST")
        val persistedRecentIds = values[5] as List<Long>
        val playerState = values[6] as SonoPlayerState
        val localFilter = values[7] as LocalUiFilterState

        latestDomainTracks = domainTracks
        latestRecentIds = persistedRecentIds

        val uiTracks = domainTracks.map { track ->
            track.toUiTrack(folderArtUri = folderArtUris[track.folderPath])
        }
        val uiPlaylists = domainPlaylists.map { playlist ->
            UiPlaylist(
                id = playlist.id,
                name = playlist.name,
                trackIds = emptyList(),
            )
        }

        val currentTrack = uiTracks.find { it.id == playerState.currentTrackId }
            ?: uiTracks.firstOrNull()
        val positionMs = if (playerState.currentTrackId != null) {
            playerState.positionMs.coerceIn(0L, currentTrack?.durationMs ?: Long.MAX_VALUE)
        } else {
            0L
        }

        SonoUiState(
            isPreferencesLoaded = true,
            musicTreeUri = treeUri,
            tracks = uiTracks,
            recentTrackIds = persistedRecentIds,
            playlists = uiPlaylists,
            playback = PlaybackUiState(
                currentTrack = currentTrack,
                positionMs = positionMs,
                isPlaying = playerState.isPlaying,
            ),
            favoriteTrackIds = localFilter.favoriteTrackIds,
            searchQuery = localFilter.searchQuery,
            scanState = scanState,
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

    fun onSearchQueryChange(query: String) {
        localFilterState.update { it.copy(searchQuery = query) }
    }

    fun selectTrack(trackId: Long) {
        val tracks = latestDomainTracks
        val target = tracks.find { it.id == trackId } ?: return
        val previousId = playerConnection.playerState.value.currentTrackId
        if (previousId != null && previousId != target.id) {
            recordRecentTrack(previousId, excludingId = target.id)
        }
        lastRecordedTrackId = target.id
        playerConnection.playTrack(track = target, queue = tracks)
    }

    fun playPlaylist(playlistId: Long) {
        val firstTrackId = uiState.value.playlists
            .find { it.id == playlistId }
            ?.trackIds
            ?.firstOrNull() ?: return
        selectTrack(firstTrackId)
    }

    fun togglePlayPause() {
        val playerState = playerConnection.playerState.value
        if (playerState.queueTrackIds.isEmpty()) {
            val tracks = latestDomainTracks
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
        if (playerState.queueTrackIds.isEmpty() && latestDomainTracks.isNotEmpty()) {
            playerConnection.playTracks(latestDomainTracks, startIndex = 0, autoPlay = true)
            return
        }
        playerConnection.skipToNext()
    }

    fun skipPrevious() {
        val playerState = playerConnection.playerState.value
        if (playerState.queueTrackIds.isEmpty() && latestDomainTracks.isNotEmpty()) {
            playerConnection.playTracks(latestDomainTracks, startIndex = 0, autoPlay = true)
            return
        }
        playerConnection.skipToPrevious()
    }

    fun toggleFavorite(trackId: Long) {
        localFilterState.update { local ->
            val updated = if (trackId in local.favoriteTrackIds) {
                local.favoriteTrackIds - trackId
            } else {
                local.favoriteTrackIds + trackId
            }
            local.copy(favoriteTrackIds = updated)
        }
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
    )
}
