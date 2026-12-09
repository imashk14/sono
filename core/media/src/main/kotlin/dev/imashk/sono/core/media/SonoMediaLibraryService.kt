package dev.imashk.sono.core.media

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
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
import dev.imashk.sono.core.data.preferences.PersistedPlaybackState
import dev.imashk.sono.core.data.preferences.UserPreferencesRepository
import dev.imashk.sono.core.data.repository.LibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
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

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var persistenceTickerJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                startPersistenceTicker()
            } else {
                persistenceTickerJob?.cancel()
                persistCurrentState()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            persistCurrentState()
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
            when (parentId) {
                MediaItemMapper.ROOT_ID -> {
                    val items = listOf(
                        MediaItemMapper.browsableFolderItem(
                            mediaId = MediaItemMapper.SONGS_ID,
                            title = "Songs",
                            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS,
                        ),
                    )
                    val paged = paginate(items, page, pageSize)
                    LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
                }

                MediaItemMapper.SONGS_ID -> {
                    val folderArts = libraryRepository.folderArtUris.value
                    val items = libraryRepository.tracks.first().map { track ->
                        MediaItemMapper.toMediaItem(
                            track = track,
                            folderArtUri = folderArts[track.folderPath],
                        )
                    }
                    val paged = paginate(items, page, pageSize)
                    LibraryResult.ofItemList(ImmutableList.copyOf(paged), params)
                }

                else -> LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            }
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
                    MediaItemMapper.toMediaItem(track, folderArts[track.folderPath])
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

        val player = ExoPlayer.Builder(this)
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
        persistenceTickerJob?.cancel()
        persistCurrentState()
        mediaLibrarySession?.run {
            player.removeListener(playerListener)
            player.release()
            release()
        }
        mediaLibrarySession = null
        serviceScope.cancel()
        super.onDestroy()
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

            if (player.mediaItemCount > 0) return@launch

            player.setMediaItems(items, targetIndex, saved.positionMs.coerceAtLeast(0L))
            player.shuffleModeEnabled = saved.shuffleEnabled
            player.repeatMode = saved.repeatMode
            player.playWhenReady = false
            player.prepare()
        }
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
}
