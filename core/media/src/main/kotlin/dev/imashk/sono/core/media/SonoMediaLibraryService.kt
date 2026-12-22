package dev.imashk.sono.core.media

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import dev.imashk.sono.core.data.preferences.AudioPreferences
import dev.imashk.sono.core.data.preferences.PersistedPlaybackState
import dev.imashk.sono.core.data.preferences.UserPreferencesRepository
import dev.imashk.sono.core.data.repository.LibraryRepository
import dev.imashk.sono.core.media.cast.CastServiceBridge
import dev.imashk.sono.core.media.cast.SonoCastManager
import dev.imashk.sono.core.model.PlaybackQueueSource
import dev.imashk.sono.core.model.PlaybackQueueSourceType
import dev.imashk.sono.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Optional
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

@OptIn(UnstableApi::class)
@AndroidEntryPoint
class SonoMediaLibraryService : MediaLibraryService() {

    @Inject
    lateinit var libraryRepository: LibraryRepository

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    @Inject
    lateinit var sonoBitmapLoader: SonoBitmapLoader

    @Inject
    lateinit var widgetNotifier: Optional<PlaybackWidgetNotifier>

    @Inject
    lateinit var castManager: SonoCastManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var localExoPlayer: ExoPlayer? = null
    private var activeRemotePlayer: Player? = null
    private var isUsingRemoteCastPlayer: Boolean = false
    private var castHandoffJob: Job? = null
    private var lastKnownCastTrackId: Long? = null
    private var lastKnownCastPositionMs: Long = 0L
    private var lastKnownCastRepeatMode: Int = Player.REPEAT_MODE_OFF
    private var lastKnownCastShuffleEnabled: Boolean = false
    private var persistenceTickerJob: Job? = null
    private var bitPerfectAudioOutputProvider: BitPerfectUsbAudioOutputProvider? = null
    private var activeListeningTrackId: Long? = null
    private var activeListeningPlaylistId: Long? = null
    private var activeListeningPlaylistName: String? = null
    private var accumulatedListeningMs: Long = 0L
    private var listeningStartedAtElapsedMs: Long? = null
    private var consecutiveErrorCount: Int = 0
    private var openedAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var lastPersistedState: PersistedPlaybackState? = null
    private var lastPlaybackError: String? = null
    private var lastBitPerfectStatus: BitPerfectAudioStatus = BitPerfectAudioStatus.Inactive
    private var playbackResumptionInProgress: Boolean = false

    private val castServiceBridge = object : CastServiceBridge {
        override fun onCastSessionStarted(remotePlayer: Player, deviceName: String?) {
            handoffLocalToCast(remotePlayer, deviceName)
        }

        override fun onCastSessionEnding(remotePlayer: Player?) {
            captureCastPosition(remotePlayer)
            handoffCastToLocal(remotePlayer)
        }

        override fun onCastSessionEnded() {
            if (isUsingRemoteCastPlayer) {
                handoffCastToLocal(activeRemotePlayer)
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val currentPlayer = mediaLibrarySession?.player
            val currentItem = currentPlayer?.currentMediaItem
            val currentTrackId = currentItem?.mediaId?.toLongOrNull()
            if (isUsingRemoteCastPlayer && currentPlayer != null) {
                captureCastPosition(currentPlayer)
            }
            if (isPlaying) {
                consecutiveErrorCount = 0
                if (lastPlaybackError != null) {
                    lastPlaybackError = null
                    publishSessionExtras()
                }
                if (activeListeningTrackId != null && activeListeningTrackId != currentTrackId) {
                    finalizeListeningSession()
                }
                if (activeListeningTrackId == null) {
                    activeListeningTrackId = currentTrackId
                    activeListeningPlaylistId = MediaItemMapper.playlistIdFrom(currentItem)
                    activeListeningPlaylistName = MediaItemMapper.playlistNameFrom(currentItem)
                    accumulatedListeningMs = 0L
                }
                if (listeningStartedAtElapsedMs == null && activeListeningTrackId != null) {
                    listeningStartedAtElapsedMs = SystemClock.elapsedRealtime()
                }
                startPersistenceTicker()
            } else {
                pauseListeningAccumulator()
                persistenceTickerJob?.cancel()
                persistCurrentState(includeQueue = false)
            }
            notifyWidgetFromPlayer()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            finalizeListeningSession()
            val newTrackId = mediaItem?.mediaId?.toLongOrNull()
            if (isUsingRemoteCastPlayer) {
                lastKnownCastTrackId = newTrackId
                lastKnownCastPositionMs = mediaLibrarySession?.player?.currentPosition?.coerceAtLeast(0L) ?: 0L
            }
            activeListeningTrackId = newTrackId
            activeListeningPlaylistId = MediaItemMapper.playlistIdFrom(mediaItem)
            activeListeningPlaylistName = MediaItemMapper.playlistNameFrom(mediaItem)
            accumulatedListeningMs = 0L
            listeningStartedAtElapsedMs = if (mediaLibrarySession?.player?.isPlaying == true && newTrackId != null) {
                SystemClock.elapsedRealtime()
            } else {
                null
            }
            persistCurrentState(includeQueue = true)
            notifyWidgetFromPlayer()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY && mediaLibrarySession?.player?.playWhenReady == true) {
                consecutiveErrorCount = 0
            }
            if (playbackState == Player.STATE_ENDED) {
                finalizeListeningSession()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "Playback error (${error.errorCodeName}): ${error.message}", error)
            consecutiveErrorCount++
            val message = error.cause?.localizedMessage
                ?: error.localizedMessage
                ?: "Playback error (${error.errorCodeName})"
            lastPlaybackError = message
            publishSessionExtras()

            val player = mediaLibrarySession?.player
            if (player != null &&
                consecutiveErrorCount <= MAX_CONSECUTIVE_ERRORS &&
                player.hasNextMediaItem()
            ) {
                Log.w(
                    TAG,
                    "Auto-skipping to next item after playback error ($consecutiveErrorCount/$MAX_CONSECUTIVE_ERRORS)",
                )
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
            } else {
                Log.e(
                    TAG,
                    "Stopping playback after $consecutiveErrorCount consecutive error(s); hasNext=${player?.hasNextMediaItem() == true}",
                )
                notifyWidgetFromPlayer(forceIsPlaying = false)
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (!isUsingRemoteCastPlayer) {
                updateAudioEffectSession(audioSessionId)
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                persistCurrentState(includeQueue = true)
            }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            persistCurrentState(includeQueue = true)
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION &&
                oldPosition.mediaItemIndex == newPosition.mediaItemIndex
            ) {
                // Repeat-one looped the same track; record the completed play and start a new session.
                val currentItem = mediaLibrarySession?.player?.currentMediaItem
                val trackId = currentItem?.mediaId?.toLongOrNull()
                finalizeListeningSession()
                activeListeningTrackId = trackId
                activeListeningPlaylistId = MediaItemMapper.playlistIdFrom(currentItem)
                activeListeningPlaylistName = MediaItemMapper.playlistNameFrom(currentItem)
                accumulatedListeningMs = 0L
                listeningStartedAtElapsedMs = if (mediaLibrarySession?.player?.isPlaying == true && trackId != null) {
                    SystemClock.elapsedRealtime()
                } else {
                    null
                }
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            persistCurrentState(includeQueue = true)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            persistCurrentState(includeQueue = true)
        }
    }

    private val librarySessionCallback = object : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future {
            val root = if (params?.isRecent == true) {
                MediaItemMapper.browsableFolderItem(
                    mediaId = MediaItemMapper.RECENT_ID,
                    title = "Recent",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                )
            } else {
                MediaItemMapper.browsableFolderItem(
                    mediaId = MediaItemMapper.ROOT_ID,
                    title = "Sono",
                )
            }
            LibraryResult.ofItem(root, params)
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future {
            val folderArts = libraryRepository.folderArtUris.value
            val items: List<MediaItem> = when {
                parentId == MediaItemMapper.ROOT_ID -> listOf(
                    MediaItemMapper.browsableFolderItem(
                        mediaId = MediaItemMapper.SONGS_ID,
                        title = "Songs",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                    ),
                    MediaItemMapper.browsableFolderItem(
                        mediaId = MediaItemMapper.ALBUMS_ID,
                        title = "Albums",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS,
                    ),
                    MediaItemMapper.browsableFolderItem(
                        mediaId = MediaItemMapper.ARTISTS_ID,
                        title = "Artists",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS,
                    ),
                    MediaItemMapper.browsableFolderItem(
                        mediaId = MediaItemMapper.PLAYLISTS_ID,
                        title = "Playlists",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
                    ),
                )

                parentId == MediaItemMapper.RECENT_ID -> {
                    val saved = userPreferencesRepository.persistedPlaybackState.first()
                    val allTracks = libraryRepository.tracks.first()
                    val tracksById = allTracks.associateBy { it.id }
                    val recentTracks = buildList {
                        saved.currentTrackId?.let { tracksById[it] }?.let(::add)
                        for (id in saved.queueTrackIds) {
                            val t = tracksById[id]
                            if (t != null && none { it.id == t.id }) {
                                add(t)
                            }
                        }
                    }.ifEmpty { allTracks.take(20) }
                    recentTracks.map { track ->
                        MediaItemMapper.toMediaItem(
                            track = track,
                            folderArtUri = folderArts[track.folderPath],
                            queueSource = PlaybackQueueSource(PlaybackQueueSourceType.LIBRARY, "Recent"),
                        )
                    }
                }

                parentId == MediaItemMapper.SONGS_ID -> {
                    val librarySource = PlaybackQueueSource(PlaybackQueueSourceType.LIBRARY, "All songs")
                    libraryRepository.tracks.first()
                        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                        .map { track ->
                            MediaItemMapper.toMediaItem(
                                track = track,
                                folderArtUri = folderArts[track.folderPath],
                                queueSource = librarySource,
                            )
                        }
                }

                parentId == MediaItemMapper.ALBUMS_ID -> {
                    libraryRepository.tracks.first()
                        .groupBy { it.albumKey }
                        .entries
                        .map { (albumKey, tracks) ->
                            val first = tracks.minWith(
                                compareBy<Track> { it.discNumber }
                                    .thenBy { it.trackNumber }
                                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
                            )
                            val artUri = tracks.firstNotNullOfOrNull { t ->
                                MediaItemMapper.artworkUriString(t, folderArts[t.folderPath])?.toUri()
                            }
                            MediaItemMapper.browsableFolderItem(
                                mediaId = "${MediaItemMapper.ALBUM_PREFIX}$albumKey",
                                title = first.albumTitle,
                                mediaType = MediaMetadata.MEDIA_TYPE_ALBUM,
                                subtitle = first.albumArtist ?: first.artistsDisplay,
                                artworkUri = artUri,
                            )
                        }
                        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) {
                            it.mediaMetadata.title?.toString().orEmpty()
                        })
                }

                parentId == MediaItemMapper.ARTISTS_ID -> {
                    val tracks = libraryRepository.tracks.first()
                    val byArtist = LinkedHashMap<String, MutableList<Track>>()
                    for (track in tracks) {
                        val names = track.artists.ifEmpty { listOf(track.artistsDisplay) }
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                        for (name in names) {
                            byArtist.getOrPut(name) { ArrayList() }.add(track)
                        }
                    }
                    byArtist.entries
                        .map { (artistName, artistTracks) ->
                            val artUri = artistTracks.firstNotNullOfOrNull { t ->
                                MediaItemMapper.artworkUriString(t, folderArts[t.folderPath])?.toUri()
                            }
                            val songLabel = if (artistTracks.size == 1) "1 song" else "${artistTracks.size} songs"
                            MediaItemMapper.browsableFolderItem(
                                mediaId = "${MediaItemMapper.ARTIST_PREFIX}$artistName",
                                title = artistName,
                                mediaType = MediaMetadata.MEDIA_TYPE_ARTIST,
                                subtitle = songLabel,
                                artworkUri = artUri,
                            )
                        }
                        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) {
                            it.mediaMetadata.title?.toString().orEmpty()
                        })
                }

                parentId == MediaItemMapper.PLAYLISTS_ID -> {
                    libraryRepository.playlists.first()
                        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
                        .map { playlist ->
                            val artUri = playlist.entries.firstNotNullOfOrNull { entry ->
                                val t = entry.track ?: return@firstNotNullOfOrNull null
                                MediaItemMapper.artworkUriString(t, folderArts[t.folderPath])?.toUri()
                            }
                            val songLabel = if (playlist.trackCount == 1) "1 song" else "${playlist.trackCount} songs"
                            MediaItemMapper.browsableFolderItem(
                                mediaId = "${MediaItemMapper.PLAYLIST_PREFIX}${playlist.id}",
                                title = playlist.name,
                                mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                                subtitle = songLabel,
                                artworkUri = artUri,
                            )
                        }
                }

                parentId.startsWith(MediaItemMapper.ALBUM_PREFIX) -> {
                    val albumKey = parentId.removePrefix(MediaItemMapper.ALBUM_PREFIX)
                    val albumTracks = libraryRepository.tracks.first()
                        .filter { it.albumKey == albumKey }
                        .sortedWith(
                            compareBy<Track> { it.discNumber }
                                .thenBy { it.trackNumber }
                                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
                        )
                    val albumSource = albumTracks.firstOrNull()?.let {
                        PlaybackQueueSource(PlaybackQueueSourceType.ALBUM, it.albumTitle)
                    }
                    albumTracks.map { track ->
                        MediaItemMapper.toMediaItem(
                            track = track,
                            folderArtUri = folderArts[track.folderPath],
                            queueSource = albumSource,
                        )
                    }
                }

                parentId.startsWith(MediaItemMapper.ARTIST_PREFIX) -> {
                    val artistName = parentId.removePrefix(MediaItemMapper.ARTIST_PREFIX)
                    val artistSource = PlaybackQueueSource(PlaybackQueueSourceType.ARTIST, artistName)
                    libraryRepository.tracks.first()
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
                        .map { track ->
                            MediaItemMapper.toMediaItem(
                                track = track,
                                folderArtUri = folderArts[track.folderPath],
                                queueSource = artistSource,
                            )
                        }
                }

                parentId.startsWith(MediaItemMapper.PLAYLIST_PREFIX) -> {
                    val playlistId = parentId.removePrefix(MediaItemMapper.PLAYLIST_PREFIX).toLongOrNull()
                    val playlist = playlistId?.let { id ->
                        libraryRepository.playlists.first().find { it.id == id }
                    }
                    playlist?.entries
                        ?.mapNotNull { it.track }
                        ?.map { track ->
                            MediaItemMapper.toMediaItem(
                                track = track,
                                folderArtUri = folderArts[track.folderPath],
                                playlistId = playlist.id,
                                playlistName = playlist.name,
                                queueSource = PlaybackQueueSource(PlaybackQueueSourceType.PLAYLIST, playlist.name),
                            )
                        }
                        ?: emptyList()
                }

                else -> return@future LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            }

            val paged = paginate(items, page, pageSize)
            LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future {
            val folderArts = libraryRepository.folderArtUris.value
            val item: MediaItem? = when {
                mediaId.startsWith(MediaItemMapper.ALBUM_PREFIX) -> {
                    val albumKey = mediaId.removePrefix(MediaItemMapper.ALBUM_PREFIX)
                    val albumTracks = libraryRepository.tracks.first().filter { it.albumKey == albumKey }
                    if (albumTracks.isEmpty()) {
                        null
                    } else {
                        val first = albumTracks.minWith(
                            compareBy<Track> { it.discNumber }
                                .thenBy { it.trackNumber }
                                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
                        )
                        val artUri = albumTracks.firstNotNullOfOrNull { t ->
                            MediaItemMapper.artworkUriString(t, folderArts[t.folderPath])?.toUri()
                        }
                        MediaItemMapper.browsableFolderItem(
                            mediaId = mediaId,
                            title = first.albumTitle,
                            mediaType = MediaMetadata.MEDIA_TYPE_ALBUM,
                            subtitle = first.albumArtist ?: first.artistsDisplay,
                            artworkUri = artUri,
                        )
                    }
                }

                mediaId.startsWith(MediaItemMapper.ARTIST_PREFIX) -> {
                    val artistName = mediaId.removePrefix(MediaItemMapper.ARTIST_PREFIX)
                    val artistTracks = libraryRepository.tracks.first().filter { track ->
                        if (track.artists.isNotEmpty()) {
                            track.artists.any { it.trim() == artistName }
                        } else {
                            track.artistsDisplay.trim() == artistName
                        }
                    }
                    if (artistTracks.isEmpty()) {
                        null
                    } else {
                        val artUri = artistTracks.firstNotNullOfOrNull { t ->
                            MediaItemMapper.artworkUriString(t, folderArts[t.folderPath])?.toUri()
                        }
                        val songLabel = if (artistTracks.size == 1) "1 song" else "${artistTracks.size} songs"
                        MediaItemMapper.browsableFolderItem(
                            mediaId = mediaId,
                            title = artistName,
                            mediaType = MediaMetadata.MEDIA_TYPE_ARTIST,
                            subtitle = songLabel,
                            artworkUri = artUri,
                        )
                    }
                }

                mediaId.startsWith(MediaItemMapper.PLAYLIST_PREFIX) -> {
                    val playlistId = mediaId.removePrefix(MediaItemMapper.PLAYLIST_PREFIX).toLongOrNull()
                    val playlist = playlistId?.let { id ->
                        libraryRepository.playlists.first().find { it.id == id }
                    }
                    playlist?.let {
                        val artUri = it.entries.firstNotNullOfOrNull { entry ->
                            val t = entry.track ?: return@firstNotNullOfOrNull null
                            MediaItemMapper.artworkUriString(t, folderArts[t.folderPath])?.toUri()
                        }
                        val songLabel = if (it.trackCount == 1) "1 song" else "${it.trackCount} songs"
                        MediaItemMapper.browsableFolderItem(
                            mediaId = mediaId,
                            title = it.name,
                            mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST,
                            subtitle = songLabel,
                            artworkUri = artUri,
                        )
                    }
                }

                else -> {
                    val id = mediaId.toLongOrNull()
                    val track = id?.let { targetId ->
                        libraryRepository.getTrackById(targetId)
                    }
                    track?.let { MediaItemMapper.toMediaItem(it, folderArts[it.folderPath]) }
                }
            }

            if (item != null) {
                LibraryResult.ofItem(item, null)
            } else {
                LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            }
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = serviceScope.future {
            val matches = searchTracks(query)
            session.notifySearchResultChanged(browser, query, matches.size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future {
            val folderArts = libraryRepository.folderArtUris.value
            val items = searchTracks(query).map { track ->
                MediaItemMapper.toMediaItem(track, folderArts[track.folderPath])
            }
            val paged = paginate(items, page, pageSize)
            LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = serviceScope.future {
            val allTracks = libraryRepository.tracks.first()
            val tracksById = allTracks.associateBy { it.id.toString() }
            val folderArts = libraryRepository.folderArtUris.value
            val resolved = mediaItems.flatMap { item ->
                val searchQuery = item.requestMetadata.searchQuery?.trim()
                when {
                    !searchQuery.isNullOrEmpty() -> {
                        searchTracks(searchQuery).map { track ->
                            MediaItemMapper.toMediaItem(track, folderArts[track.folderPath])
                        }
                    }

                    item.mediaId.startsWith(MediaItemMapper.ALBUM_PREFIX) -> {
                        val albumKey = item.mediaId.removePrefix(MediaItemMapper.ALBUM_PREFIX)
                        val albumTracks = allTracks
                            .filter { it.albumKey == albumKey }
                            .sortedWith(
                                compareBy<Track> { it.discNumber }
                                    .thenBy { it.trackNumber }
                                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
                            )
                        val albumSource = albumTracks.firstOrNull()?.let {
                            PlaybackQueueSource(PlaybackQueueSourceType.ALBUM, it.albumTitle)
                        }
                        albumTracks.map { track ->
                            MediaItemMapper.toMediaItem(
                                track = track,
                                folderArtUri = folderArts[track.folderPath],
                                queueSource = albumSource,
                            )
                        }
                    }

                    item.mediaId.startsWith(MediaItemMapper.ARTIST_PREFIX) -> {
                        val artistName = item.mediaId.removePrefix(MediaItemMapper.ARTIST_PREFIX)
                        val artistSource = PlaybackQueueSource(PlaybackQueueSourceType.ARTIST, artistName)
                        allTracks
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
                            .map { track ->
                                MediaItemMapper.toMediaItem(
                                    track = track,
                                    folderArtUri = folderArts[track.folderPath],
                                    queueSource = artistSource,
                                )
                            }
                    }

                    item.mediaId.startsWith(MediaItemMapper.PLAYLIST_PREFIX) -> {
                        val playlistId = item.mediaId.removePrefix(MediaItemMapper.PLAYLIST_PREFIX).toLongOrNull()
                        val playlist = playlistId?.let { id ->
                            libraryRepository.playlists.first().find { it.id == id }
                        }
                        playlist?.entries
                            ?.mapNotNull { it.track }
                            ?.map { track ->
                                MediaItemMapper.toMediaItem(
                                    track = track,
                                    folderArtUri = folderArts[track.folderPath],
                                    playlistId = playlist.id,
                                    playlistName = playlist.name,
                                    queueSource = PlaybackQueueSource(PlaybackQueueSourceType.PLAYLIST, playlist.name),
                                )
                            }
                            ?: emptyList()
                    }

                    else -> {
                        val track = tracksById[item.mediaId]
                        if (track != null) {
                            castManager.cacheTrackForCast(track)
                            listOf(
                                MediaItemMapper.toMediaItem(
                                    track = track,
                                    folderArtUri = folderArts[track.folderPath],
                                    playlistId = MediaItemMapper.playlistIdFrom(item),
                                    playlistName = MediaItemMapper.playlistNameFrom(item),
                                    queueSource = MediaItemMapper.queueSourceFrom(item),
                                ),
                            )
                        } else {
                            listOf(item)
                        }
                    }
                }
            }.toMutableList()
            resolved
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = serviceScope.future {
            playbackResumptionInProgress = true
            try {
                val saved = userPreferencesRepository.persistedPlaybackState.first()
                if (saved.queueTrackIds.isEmpty()) {
                    return@future MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
                }
                val tracksById = libraryRepository.tracks.first().associateBy { it.id }
                val folderArts = libraryRepository.folderArtUris.value
                val restoredTracks = saved.queueTrackIds.mapNotNull { tracksById[it] }
                if (restoredTracks.isEmpty()) {
                    return@future MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
                }
                val restoredSource = restoredQueueSource(saved)
                val items = restoredTracks.map { track ->
                    MediaItemMapper.toMediaItem(
                        track = track,
                        folderArtUri = folderArts[track.folderPath],
                        queueSource = restoredSource,
                    )
                }
                val targetIndex = saved.currentTrackId?.let { id ->
                    restoredTracks.indexOfFirst { it.id == id }.takeIf { it >= 0 }
                } ?: 0
                MediaSession.MediaItemsWithStartPosition(
                    items,
                    targetIndex,
                    saved.positionMs.coerceAtLeast(0L),
                )
            } finally {
                playbackResumptionInProgress = false
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        val extractorsFactory = DefaultExtractorsFactory()
            .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val baseOutputProvider = AudioTrackAudioOutputProvider.Builder(this).build()
        val bitPerfectProvider = BitPerfectUsbAudioOutputProvider(this, baseOutputProvider)
        bitPerfectAudioOutputProvider = bitPerfectProvider

        val initialAudioPrefs = runCatching {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(200L) {
                    userPreferencesRepository.audioPreferences.first()
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed to read initial audio preferences; using defaults", e)
        }.getOrNull()
        val enableFloatOutput = !(initialAudioPrefs?.bitPerfectUsbAudio ?: false)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParameters: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParameters)
                .setAudioOutputProvider(bitPerfectProvider)
                .build()
        }.setEnableAudioFloatOutput(enableFloatOutput)

        val player = ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, extractorsFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSkipSilenceEnabled(false)
            .build()

        player.addListener(playerListener)
        localExoPlayer = player
        updateAudioEffectSession(player.audioSessionId)

        val sessionBuilder = MediaLibrarySession.Builder(this, player, librarySessionCallback)
            .setBitmapLoader(CacheBitmapLoader(sonoBitmapLoader))

        createLaunchPendingIntent()?.let { sessionBuilder.setSessionActivity(it) }

        mediaLibrarySession = sessionBuilder.build()

        serviceScope.launch {
            userPreferencesRepository.audioPreferences
                .distinctUntilChanged()
                .collect { prefs ->
                    applyAudioPreferences(player, prefs)
                }
        }

        serviceScope.launch {
            bitPerfectProvider.statusFlow.collect { status ->
                lastBitPerfectStatus = status
                publishSessionExtras()
            }
        }

        castManager.attachServiceBridge(castServiceBridge)
        restorePlaybackIfEmpty(player)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        persistCurrentState(includeQueue = true)
        val player = mediaLibrarySession?.player
        if (!isUsingRemoteCastPlayer &&
            player != null &&
            (!player.playWhenReady ||
                player.playbackState == Player.STATE_ENDED ||
                player.playbackState == Player.STATE_IDLE)
        ) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        castHandoffJob?.cancel()
        castHandoffJob = null
        finalizeListeningSession()
        persistenceTickerJob?.cancel()
        if (isUsingRemoteCastPlayer) {
            captureCastPosition(activeRemotePlayer)
        }
        notifyWidgetFromPlayer(forceIsPlaying = false)
        closeAudioEffectSession()
        val snapshot = capturePlaybackStateSnapshot(includeQueue = true)
        if (snapshot != null) {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(1_500L) {
                    runCatching {
                        userPreferencesRepository.savePlaybackState(snapshot)
                    }.onFailure { e ->
                        Log.w(TAG, "Failed to persist playback state in onDestroy", e)
                    }
                }
            }
        }
        activeRemotePlayer?.removeListener(playerListener)
        activeRemotePlayer = null
        val local = localExoPlayer
        local?.removeListener(playerListener)
        isUsingRemoteCastPlayer = false
        castManager.detachServiceBridge(castServiceBridge)
        castManager.onServiceDestroy()
        mediaLibrarySession?.release()
        local?.release()
        localExoPlayer = null
        bitPerfectAudioOutputProvider = null
        mediaLibrarySession = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun applyAudioPreferences(
        player: Player,
        prefs: AudioPreferences,
    ) {
        bitPerfectAudioOutputProvider?.setBitPerfectUsbEnabled(prefs.bitPerfectUsbAudio)

        val offloadMode = if (prefs.audioOffloadEnabled) {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        }
        val offloadPrefs = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(offloadMode)
            .setIsGaplessSupportRequired(true)
            .setIsSpeedChangeSupportRequired(false)
            .build()

        val currentParams = player.trackSelectionParameters
        if (currentParams.audioOffloadPreferences != offloadPrefs) {
            player.trackSelectionParameters = currentParams.buildUpon()
                .setAudioOffloadPreferences(offloadPrefs)
                .build()
        }
    }

    private suspend fun searchTracks(query: String): List<Track> {
        val trimmed = query.trim()
        val tracks = libraryRepository.tracks.first()
        if (trimmed.isEmpty()) return tracks
        return tracks.filter { track ->
            track.title.contains(trimmed, ignoreCase = true) ||
                track.artistsDisplay.contains(trimmed, ignoreCase = true) ||
                track.albumTitle.contains(trimmed, ignoreCase = true)
        }
    }

    private fun restorePlaybackIfEmpty(player: Player) {
        serviceScope.launch {
            runCatching {
                if (isUsingRemoteCastPlayer || player.mediaItemCount > 0 || player.playWhenReady || player.isPlaying || playbackResumptionInProgress) {
                    return@launch
                }
                val saved = userPreferencesRepository.persistedPlaybackState.first()
                if (saved.queueTrackIds.isEmpty()) return@launch

                val tracksById = libraryRepository.tracks.first().associateBy { it.id }
                val folderArts = libraryRepository.folderArtUris.value
                val restoredTracks = saved.queueTrackIds.mapNotNull { tracksById[it] }
                if (restoredTracks.isEmpty()) return@launch

                val restoredSource = restoredQueueSource(saved)
                val items = restoredTracks.map { track ->
                    MediaItemMapper.toMediaItem(
                        track = track,
                        folderArtUri = folderArts[track.folderPath],
                        queueSource = restoredSource,
                    )
                }
                val targetIndex = saved.currentTrackId?.let { id ->
                    restoredTracks.indexOfFirst { it.id == id }.takeIf { it >= 0 }
                } ?: 0

                val audioPrefs = userPreferencesRepository.audioPreferences.first()
                if (isUsingRemoteCastPlayer || player.mediaItemCount > 0 || player.playWhenReady || player.isPlaying || playbackResumptionInProgress) {
                    return@launch
                }

                applyAudioPreferences(player, audioPrefs)
                player.setMediaItems(items, targetIndex, saved.positionMs.coerceAtLeast(0L))
                player.shuffleModeEnabled = saved.shuffleEnabled
                player.repeatMode = saved.repeatMode
                player.playWhenReady = false
                player.prepare()
                lastPersistedState = saved
                notifyWidgetFromPlayer()
            }.onFailure { e ->
                Log.w(TAG, "Failed to restore persisted playback state", e)
            }
        }
    }

    private fun notifyWidgetFromPlayer(forceIsPlaying: Boolean? = null) {
        val notifier = widgetNotifier.orElse(null) ?: return
        val player = mediaLibrarySession?.player ?: return
        val current = player.currentMediaItem
        val meta = current?.mediaMetadata
        notifier.notifyPlaybackChanged(
            trackId = current?.mediaId?.toLongOrNull(),
            title = meta?.title?.toString(),
            artist = meta?.artist?.toString(),
            isPlaying = forceIsPlaying ?: player.isPlaying,
        )
    }

    private fun startPersistenceTicker() {
        persistenceTickerJob?.cancel()
        persistenceTickerJob = serviceScope.launch {
            while (true) {
                delay(5.seconds)
                persistCurrentState(includeQueue = false)
            }
        }
    }

    private fun capturePlaybackStateSnapshot(includeQueue: Boolean): PersistedPlaybackState? {
        val player = mediaLibrarySession?.player ?: return null
        val count = player.mediaItemCount
        if (count == 0) {
            lastPersistedState = null
            return PersistedPlaybackState()
        }

        val currentId = player.currentMediaItem?.mediaId?.toLongOrNull()
        val queueSource = MediaItemMapper.queueSourceFrom(player.currentMediaItem)
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val shuffleEnabled = player.shuffleModeEnabled
        val repeatMode = player.repeatMode
        if (isUsingRemoteCastPlayer) {
            if (currentId != null) {
                lastKnownCastTrackId = currentId
            }
            lastKnownCastPositionMs = positionMs
            lastKnownCastRepeatMode = repeatMode
            lastKnownCastShuffleEnabled = shuffleEnabled
        }

        val cached = lastPersistedState
        val state = if (!includeQueue && cached != null && cached.queueTrackIds.size == count) {
            cached.copy(
                currentTrackId = currentId,
                positionMs = positionMs,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                queueSourceType = queueSource?.type?.name,
                queueSourceName = queueSource?.name,
            )
        } else {
            val queueIds = buildList(count) {
                for (i in 0 until count) {
                    player.getMediaItemAt(i).mediaId.toLongOrNull()?.let(::add)
                }
            }
            PersistedPlaybackState(
                queueTrackIds = queueIds,
                currentTrackId = currentId,
                positionMs = positionMs,
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode,
                queueSourceType = queueSource?.type?.name,
                queueSourceName = queueSource?.name,
            )
        }
        lastPersistedState = state
        return state
    }

    private fun restoredQueueSource(saved: PersistedPlaybackState): PlaybackQueueSource? {
        val type = saved.queueSourceType?.let { raw ->
            PlaybackQueueSourceType.entries.find { it.name == raw }
        } ?: return null
        val name = saved.queueSourceName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return PlaybackQueueSource(type = type, name = name)
    }

    private fun persistCurrentState(includeQueue: Boolean = true) {
        val state = capturePlaybackStateSnapshot(includeQueue) ?: return
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                userPreferencesRepository.savePlaybackState(state)
            }.onFailure { e ->
                Log.w(TAG, "Failed to persist playback state", e)
            }
        }
    }

    private fun createLaunchPendingIntent(): PendingIntent? {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return null
        launchIntent.putExtra(SonoIntents.EXTRA_OPEN_NOW_PLAYING, true)
        return PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun <T> paginate(
        list: List<T>,
        page: Int,
        pageSize: Int,
    ): List<T> {
        if (page < 0 || pageSize <= 0) return emptyList()
        val fromIndexLong = page.toLong() * pageSize.toLong()
        if (fromIndexLong >= list.size.toLong()) return emptyList()
        val fromIndex = fromIndexLong.toInt()
        val toIndex = (fromIndexLong + pageSize.toLong()).coerceAtMost(list.size.toLong()).toInt()
        return list.subList(fromIndex, toIndex)
    }

    private fun publishSessionExtras() {
        val effectiveBitPerfect = if (isUsingRemoteCastPlayer) {
            BitPerfectAudioStatus.Inactive
        } else {
            lastBitPerfectStatus
        }
        mediaLibrarySession?.setSessionExtras(
            SonoSessionExtras.build(
                playbackError = lastPlaybackError,
                bitPerfectStatus = effectiveBitPerfect,
            ),
        )
    }

    private fun handoffLocalToCast(remotePlayer: Player, deviceName: String?) {
        val local = localExoPlayer ?: return
        val session = mediaLibrarySession ?: return
        if (isUsingRemoteCastPlayer && activeRemotePlayer === remotePlayer) return

        castHandoffJob?.cancel()
        val queueCount = local.mediaItemCount
        val queueIds = buildList(queueCount) {
            for (i in 0 until queueCount) {
                local.getMediaItemAt(i).mediaId.toLongOrNull()?.let(::add)
            }
        }
        val currentItem = local.currentMediaItem
        val currentIndex = local.currentMediaItemIndex.coerceAtLeast(0)
        val currentTrackId = currentItem?.mediaId?.toLongOrNull()
        val positionMs = local.currentPosition.coerceAtLeast(0L)
        val shouldAutoPlay = local.playWhenReady || local.isPlaying
        val repeatMode = local.repeatMode
        val shuffleEnabled = local.shuffleModeEnabled
        val playlistId = MediaItemMapper.playlistIdFrom(currentItem)
        val playlistName = MediaItemMapper.playlistNameFrom(currentItem)
        val queueSource = MediaItemMapper.queueSourceFrom(currentItem)

        Log.i(TAG, "Transferring playback to Cast device=${deviceName ?: "unknown"} items=${queueIds.size} index=$currentIndex posMs=$positionMs play=$shouldAutoPlay")

        // Stop local audio immediately so phone speakers and USB DAC go quiet during handoff.
        local.playWhenReady = false
        local.pause()
        local.removeListener(playerListener)

        activeRemotePlayer?.removeListener(playerListener)
        activeRemotePlayer = remotePlayer
        isUsingRemoteCastPlayer = true
        lastKnownCastTrackId = currentTrackId
        lastKnownCastPositionMs = positionMs
        lastKnownCastRepeatMode = repeatMode
        lastKnownCastShuffleEnabled = shuffleEnabled

        remotePlayer.addListener(playerListener)
        session.setPlayer(remotePlayer)
        publishSessionExtras()
        notifyWidgetFromPlayer(forceIsPlaying = false)

        if (queueIds.isEmpty()) return

        castHandoffJob = serviceScope.launch {
            val tracksById = runCatching {
                libraryRepository.tracks.first().associateBy { it.id }
            }.getOrNull() ?: return@launch

            if (!isUsingRemoteCastPlayer || activeRemotePlayer !== remotePlayer) return@launch

            val tracks = queueIds.mapNotNull { tracksById[it] }
            if (tracks.isEmpty()) return@launch

            val targetIndex = currentTrackId?.let { id ->
                tracks.indexOfFirst { it.id == id }.takeIf { it >= 0 }
            } ?: currentIndex.coerceIn(0, tracks.lastIndex)

            castManager.playTracksOnCast(
                tracks = tracks,
                startIndex = targetIndex,
                startPositionMs = positionMs,
                autoPlay = shouldAutoPlay,
                repeatMode = repeatMode,
                shuffleEnabled = shuffleEnabled,
                playlistId = playlistId,
                playlistName = playlistName,
                queueSource = queueSource,
            )
        }
    }

    private fun captureCastPosition(remotePlayer: Player?) {
        if (remotePlayer == null) return
        val trackId = remotePlayer.currentMediaItem?.mediaId?.toLongOrNull()
        val positionMs = remotePlayer.currentPosition.coerceAtLeast(0L)
        if (trackId != null) {
            lastKnownCastTrackId = trackId
        }
        if (positionMs > 0L || trackId != null) {
            lastKnownCastPositionMs = positionMs
        }
        lastKnownCastRepeatMode = remotePlayer.repeatMode
        lastKnownCastShuffleEnabled = remotePlayer.shuffleModeEnabled
    }

    private fun handoffCastToLocal(remotePlayer: Player?) {
        val local = localExoPlayer ?: return
        val session = mediaLibrarySession ?: return
        if (!isUsingRemoteCastPlayer) return

        castHandoffJob?.cancel()
        castHandoffJob = null

        val capturedTrackId = remotePlayer?.currentMediaItem?.mediaId?.toLongOrNull() ?: lastKnownCastTrackId
        val capturedPositionMs = remotePlayer?.currentPosition?.takeIf { it > 0L } ?: lastKnownCastPositionMs.coerceAtLeast(0L)
        val capturedRepeatMode = remotePlayer?.repeatMode ?: lastKnownCastRepeatMode
        val capturedShuffleEnabled = remotePlayer?.shuffleModeEnabled ?: lastKnownCastShuffleEnabled
        val fullCastQueue = castManager.consumeActiveFullQueue()

        Log.i(TAG, "Transferring playback from Cast back to local paused: trackId=$capturedTrackId posMs=$capturedPositionMs fullQueue=${fullCastQueue.size}")

        isUsingRemoteCastPlayer = false
        activeRemotePlayer?.removeListener(playerListener)
        remotePlayer?.removeListener(playerListener)
        activeRemotePlayer = null

        castManager.stopMediaServer()

        local.addListener(playerListener)
        session.setPlayer(local)

        val localQueueIds = buildList(local.mediaItemCount) {
            for (i in 0 until local.mediaItemCount) {
                local.getMediaItemAt(i).mediaId.toLongOrNull()?.let(::add)
            }
        }
        val castQueueIds = fullCastQueue.map { it.id }

        if (fullCastQueue.isNotEmpty() && castQueueIds != localQueueIds) {
            val folderArts = libraryRepository.folderArtUris.value
            val restoredItems = fullCastQueue.map { track ->
                MediaItemMapper.toMediaItem(
                    track = track,
                    folderArtUri = folderArts[track.folderPath],
                )
            }
            val targetIndex = capturedTrackId?.let { id ->
                fullCastQueue.indexOfFirst { it.id == id }.takeIf { it >= 0 }
            } ?: 0
            local.setMediaItems(restoredItems, targetIndex, capturedPositionMs)
        } else if (capturedTrackId != null) {
            val localIndex = localQueueIds.indexOfFirst { it == capturedTrackId }
            if (localIndex >= 0) {
                local.seekTo(localIndex, capturedPositionMs)
            }
        }

        local.repeatMode = capturedRepeatMode
        local.shuffleModeEnabled = capturedShuffleEnabled
        // Never resume over phone speakers unexpectedly after Cast disconnects.
        local.playWhenReady = false
        local.pause()
        local.prepare()

        updateAudioEffectSession(local.audioSessionId)
        publishSessionExtras()
        persistCurrentState(includeQueue = true)
        notifyWidgetFromPlayer(forceIsPlaying = false)
    }

    private fun updateAudioEffectSession(audioSessionId: Int) {
        if (audioSessionId == openedAudioSessionId) return
        closeAudioEffectSession()
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET) return
        val openIntent = Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        }
        runCatching {
            sendBroadcast(openIntent)
            openedAudioSessionId = audioSessionId
        }.onFailure { e ->
            Log.w(TAG, "Failed to broadcast ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION", e)
        }
    }

    private fun closeAudioEffectSession() {
        val sessionId = openedAudioSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET) return
        openedAudioSessionId = C.AUDIO_SESSION_ID_UNSET
        val closeIntent = Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
        }
        runCatching {
            sendBroadcast(closeIntent)
        }.onFailure { e ->
            Log.w(TAG, "Failed to broadcast ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION", e)
        }
    }

    private fun pauseListeningAccumulator() {
        val startedAt = listeningStartedAtElapsedMs ?: return
        val delta = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(0L)
        accumulatedListeningMs += delta
        listeningStartedAtElapsedMs = null
    }

    private fun finalizeListeningSession() {
        pauseListeningAccumulator()
        val trackId = activeListeningTrackId
        val playlistId = activeListeningPlaylistId
        val playlistName = activeListeningPlaylistName
        val listenedMs = accumulatedListeningMs
        activeListeningTrackId = null
        activeListeningPlaylistId = null
        activeListeningPlaylistName = null
        accumulatedListeningMs = 0L
        listeningStartedAtElapsedMs = null

        if (trackId == null || listenedMs < MIN_RECORDABLE_LISTEN_MS) return

        val playedAtMs = System.currentTimeMillis()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching {
                val track = libraryRepository.getTrackById(trackId) ?: return@runCatching
                val clampedMs = if (track.durationMs > 0L) {
                    listenedMs.coerceAtMost(track.durationMs + 5_000L)
                } else {
                    listenedMs
                }
                val completionThreshold = if (track.durationMs > 0L) {
                    minOf(COMPLETED_PLAY_THRESHOLD_MS, track.durationMs / 2L).coerceAtLeast(MIN_RECORDABLE_LISTEN_MS)
                } else {
                    COMPLETED_PLAY_THRESHOLD_MS
                }
                libraryRepository.recordListeningEvent(
                    track = track,
                    durationListenedMs = clampedMs,
                    playedAtMs = playedAtMs,
                    completed = clampedMs >= completionThreshold,
                    playlistId = playlistId,
                    playlistName = playlistName,
                )
            }.onFailure { e ->
                Log.w(TAG, "Failed to record listening event for trackId=$trackId", e)
            }
        }
    }

    private companion object {
        const val TAG = "SonoMediaLibrarySvc"
        const val MAX_CONSECUTIVE_ERRORS = 3
        const val MIN_RECORDABLE_LISTEN_MS = 5_000L
        const val COMPLETED_PLAY_THRESHOLD_MS = 30_000L
    }
}
