package dev.imashk.sono.core.media

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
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

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var persistenceTickerJob: Job? = null
    private var bitPerfectAudioOutputProvider: BitPerfectUsbAudioOutputProvider? = null
    private var activeListeningTrackId: Long? = null
    private var activeListeningPlaylistId: Long? = null
    private var activeListeningPlaylistName: String? = null
    private var accumulatedListeningMs: Long = 0L
    private var listeningStartedAtElapsedMs: Long? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val currentItem = mediaLibrarySession?.player?.currentMediaItem
            val currentTrackId = currentItem?.mediaId?.toLongOrNull()
            if (isPlaying) {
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
                persistCurrentState()
            }
            notifyWidgetFromPlayer()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            finalizeListeningSession()
            val newTrackId = mediaItem?.mediaId?.toLongOrNull()
            activeListeningTrackId = newTrackId
            activeListeningPlaylistId = MediaItemMapper.playlistIdFrom(mediaItem)
            activeListeningPlaylistName = MediaItemMapper.playlistNameFrom(mediaItem)
            accumulatedListeningMs = 0L
            listeningStartedAtElapsedMs = if (mediaLibrarySession?.player?.isPlaying == true && newTrackId != null) {
                SystemClock.elapsedRealtime()
            } else {
                null
            }
            persistCurrentState()
            notifyWidgetFromPlayer()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                finalizeListeningSession()
            }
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
            persistCurrentState()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            persistCurrentState()
        }
    }

    private val librarySessionCallback = object : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future {
            val root = MediaItemMapper.browsableFolderItem(
                mediaId = MediaItemMapper.ROOT_ID,
                title = "Sono",
            )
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

                parentId == MediaItemMapper.SONGS_ID -> {
                    libraryRepository.tracks.first()
                        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                        .map { track ->
                            MediaItemMapper.toMediaItem(track, folderArts[track.folderPath])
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
                    libraryRepository.tracks.first()
                        .filter { it.albumKey == albumKey }
                        .sortedWith(
                            compareBy<Track> { it.discNumber }
                                .thenBy { it.trackNumber }
                                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
                        )
                        .map { track ->
                            MediaItemMapper.toMediaItem(track, folderArts[track.folderPath])
                        }
                }

                parentId.startsWith(MediaItemMapper.ARTIST_PREFIX) -> {
                    val artistName = parentId.removePrefix(MediaItemMapper.ARTIST_PREFIX)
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
                            MediaItemMapper.toMediaItem(track, folderArts[track.folderPath])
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
            val id = mediaId.toLongOrNull()
                ?: return@future LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            val track = libraryRepository.tracks.first().find { it.id == id }
                ?: return@future LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            val folderArtUri = libraryRepository.folderArtUris.value[track.folderPath]
            LibraryResult.ofItem(MediaItemMapper.toMediaItem(track, folderArtUri), null)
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
            val tracksById = libraryRepository.tracks.first().associateBy { it.id.toString() }
            val folderArts = libraryRepository.folderArtUris.value
            val resolved = mediaItems.map { item ->
                val track = tracksById[item.mediaId]
                if (track != null) {
                    MediaItemMapper.toMediaItem(
                        track = track,
                        folderArtUri = folderArts[track.folderPath],
                        playlistId = MediaItemMapper.playlistIdFrom(item),
                        playlistName = MediaItemMapper.playlistNameFrom(item),
                    )
                } else {
                    item
                }
            }.toMutableList()
            resolved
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
        }.setEnableAudioFloatOutput(true)

        val player = ExoPlayer.Builder(this)
            .setRenderersFactory(renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this, extractorsFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSkipSilenceEnabled(false)
            .build()

        player.addListener(playerListener)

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

        restorePlaybackIfEmpty(player)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        persistCurrentState()
        val player = mediaLibrarySession?.player
        if (player != null && !player.playWhenReady) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        finalizeListeningSession()
        persistenceTickerJob?.cancel()
        persistCurrentState()
        mediaLibrarySession?.run {
            player.removeListener(playerListener)
            player.release()
            release()
        }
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
            if (player.mediaItemCount > 0) return@launch
            val saved = userPreferencesRepository.persistedPlaybackState.first()
            if (saved.queueTrackIds.isEmpty()) return@launch

            val tracksById = libraryRepository.tracks.first().associateBy { it.id }
            val folderArts = libraryRepository.folderArtUris.value
            val restoredTracks = saved.queueTrackIds.mapNotNull { tracksById[it] }
            if (restoredTracks.isEmpty()) return@launch

            val items = restoredTracks.map { track ->
                MediaItemMapper.toMediaItem(track, folderArts[track.folderPath])
            }
            val targetIndex = saved.currentTrackId?.let { id ->
                restoredTracks.indexOfFirst { it.id == id }.takeIf { it >= 0 }
            } ?: 0

            val audioPrefs = userPreferencesRepository.audioPreferences.first()
            if (player.mediaItemCount > 0) return@launch

            applyAudioPreferences(player, audioPrefs)
            player.setMediaItems(items, targetIndex, saved.positionMs.coerceAtLeast(0L))
            player.shuffleModeEnabled = saved.shuffleEnabled
            player.repeatMode = saved.repeatMode
            player.playWhenReady = false
            player.prepare()
            notifyWidgetFromPlayer()
        }
    }

    private fun notifyWidgetFromPlayer() {
        val notifier = widgetNotifier.orElse(null) ?: return
        val player = mediaLibrarySession?.player ?: return
        val current = player.currentMediaItem
        val meta = current?.mediaMetadata
        notifier.notifyPlaybackChanged(
            trackId = current?.mediaId?.toLongOrNull(),
            title = meta?.title?.toString(),
            artist = meta?.artist?.toString(),
            isPlaying = player.isPlaying,
        )
    }

    private fun startPersistenceTicker() {
        persistenceTickerJob?.cancel()
        persistenceTickerJob = serviceScope.launch {
            while (true) {
                delay(5.seconds)
                persistCurrentState()
            }
        }
    }

    private fun persistCurrentState() {
        val player = mediaLibrarySession?.player ?: return
        val count = player.mediaItemCount
        if (count == 0) return

        val queueIds = buildList(count) {
            for (i in 0 until count) {
                player.getMediaItemAt(i).mediaId.toLongOrNull()?.let(::add)
            }
        }
        val currentId = player.currentMediaItem?.mediaId?.toLongOrNull()
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val shuffleEnabled = player.shuffleModeEnabled
        val repeatMode = player.repeatMode

        serviceScope.launch(Dispatchers.IO) {
            userPreferencesRepository.savePlaybackState(
                PersistedPlaybackState(
                    queueTrackIds = queueIds,
                    currentTrackId = currentId,
                    positionMs = positionMs,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                ),
            )
        }
    }

    private fun createLaunchPendingIntent(): PendingIntent? {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return null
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
        val fromIndex = page * pageSize
        if (fromIndex >= list.size) return emptyList()
        val toIndex = (fromIndex + pageSize).coerceAtMost(list.size)
        return list.subList(fromIndex, toIndex)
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
                val track = libraryRepository.tracks.first().firstOrNull { it.id == trackId } ?: return@runCatching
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
            }
        }
    }

    private companion object {
        const val MIN_RECORDABLE_LISTEN_MS = 5_000L
        const val COMPLETED_PLAY_THRESHOLD_MS = 30_000L
    }
}
