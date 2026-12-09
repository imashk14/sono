package dev.imashk.sono.core.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.imashk.sono.core.data.preferences.UserPreferencesRepository
import dev.imashk.sono.core.data.repository.LibraryRepository
import dev.imashk.sono.core.model.Playlist
import dev.imashk.sono.core.model.Track
import dev.imashk.sono.core.ui.coil.TrackCoverRequest
import dev.imashk.sono.core.ui.model.PlaybackUiState
import dev.imashk.sono.core.ui.model.SonoArtworkPalettes
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.model.UiPlaylist
import dev.imashk.sono.core.ui.model.UiTrack
import kotlinx.coroutines.delay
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
import kotlin.time.Duration.Companion.seconds

private data class LocalInteractionState(
    val searchQuery: String = "",
    val recentTrackIds: List<Long> = emptyList(),
    val favoriteTrackIds: Set<Long> = emptySet(),
    val activeTrackId: Long? = null,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
)

@HiltViewModel
class SonoUiViewModel @Inject constructor(
    private val libraryRepository: LibraryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    private val localState = MutableStateFlow(LocalInteractionState())

    val uiState: StateFlow<SonoUiState> = combine(
        userPreferencesRepository.musicTreeUri,
        libraryRepository.tracks,
        libraryRepository.playlists,
        libraryRepository.scanState,
        libraryRepository.folderArtUris,
        localState,
    ) { values ->
        val treeUri = values[0] as String?
        @Suppress("UNCHECKED_CAST")
        val domainTracks = values[1] as List<Track>
        @Suppress("UNCHECKED_CAST")
        val domainPlaylists = values[2] as List<Playlist>
        val scanState = values[3] as dev.imashk.sono.core.model.LibraryScanState
        @Suppress("UNCHECKED_CAST")
        val folderArtUris = values[4] as Map<String, String>
        val local = values[5] as LocalInteractionState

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

        val currentTrack = uiTracks.find { it.id == local.activeTrackId } ?: uiTracks.firstOrNull()
        val clampedPosition = if (currentTrack != null) {
            local.positionMs.coerceIn(0L, currentTrack.durationMs)
        } else {
            0L
        }

        SonoUiState(
            isPreferencesLoaded = true,
            musicTreeUri = treeUri,
            tracks = uiTracks,
            recentTrackIds = local.recentTrackIds,
            playlists = uiPlaylists,
            playback = PlaybackUiState(
                currentTrack = currentTrack,
                positionMs = clampedPosition,
                isPlaying = local.isPlaying && currentTrack != null,
            ),
            favoriteTrackIds = local.favoriteTrackIds,
            searchQuery = local.searchQuery,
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
            while (true) {
                delay(1.seconds)
                val current = uiState.value
                val track = current.playback.currentTrack ?: continue
                if (current.playback.isPlaying) {
                    val nextPosition = current.playback.positionMs + 1_000L
                    if (nextPosition >= track.durationMs && track.durationMs > 0L) {
                        skipNext()
                    } else {
                        localState.update { it.copy(positionMs = nextPosition) }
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
        localState.update { it.copy(searchQuery = query) }
    }

    fun selectTrack(trackId: Long) {
        val currentState = uiState.value
        val target = currentState.tracks.find { it.id == trackId } ?: return
        val previousTrackId = currentState.playback.currentTrack?.id
        val isSameTrack = previousTrackId == target.id

        localState.update { local ->
            val updatedRecents = buildList {
                if (!isSameTrack && previousTrackId != null) {
                    add(previousTrackId)
                }
                local.recentTrackIds
                    .filterNot { it == target.id || it == previousTrackId }
                    .forEach(::add)
            }.take(12)

            local.copy(
                activeTrackId = target.id,
                recentTrackIds = updatedRecents,
                positionMs = if (isSameTrack) local.positionMs else 0L,
                isPlaying = true,
            )
        }
    }

    fun playPlaylist(playlistId: Long) {
        val firstTrackId = uiState.value.playlists
            .find { it.id == playlistId }
            ?.trackIds
            ?.firstOrNull() ?: return
        selectTrack(firstTrackId)
    }

    fun togglePlayPause() {
        val track = uiState.value.playback.currentTrack ?: return
        localState.update { local ->
            local.copy(
                activeTrackId = local.activeTrackId ?: track.id,
                isPlaying = !local.isPlaying,
            )
        }
    }

    fun seekTo(positionMs: Long) {
        val durationMs = uiState.value.playback.currentTrack?.durationMs ?: return
        localState.update { local ->
            local.copy(positionMs = positionMs.coerceIn(0L, durationMs))
        }
    }

    fun skipNext() {
        val tracks = uiState.value.tracks
        if (tracks.isEmpty()) return
        val currentId = uiState.value.playback.currentTrack?.id
        val currentIndex = tracks.indexOfFirst { it.id == currentId }
        val nextTrack = tracks[(currentIndex + 1).mod(tracks.size)]
        localState.update { local ->
            local.copy(
                activeTrackId = nextTrack.id,
                positionMs = 0L,
            )
        }
    }

    fun skipPrevious() {
        val tracks = uiState.value.tracks
        if (tracks.isEmpty()) return
        if (uiState.value.playback.positionMs > 3_000L) {
            localState.update { it.copy(positionMs = 0L) }
            return
        }
        val currentId = uiState.value.playback.currentTrack?.id
        val currentIndex = tracks.indexOfFirst { it.id == currentId }
        val previousTrack = tracks[(currentIndex - 1).mod(tracks.size)]
        localState.update { local ->
            local.copy(
                activeTrackId = previousTrack.id,
                positionMs = 0L,
            )
        }
    }

    fun toggleFavorite(trackId: Long) {
        localState.update { local ->
            val updated = if (trackId in local.favoriteTrackIds) {
                local.favoriteTrackIds - trackId
            } else {
                local.favoriteTrackIds + trackId
            }
            local.copy(favoriteTrackIds = updated)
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
