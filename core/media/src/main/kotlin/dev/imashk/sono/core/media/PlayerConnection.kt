package dev.imashk.sono.core.media

import android.content.ComponentName
import android.content.Context
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.repository.LibraryRepository
import dev.imashk.sono.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

data class SonoPlayerState(
    val isConnected: Boolean = false,
    val currentTrackId: Long? = null,
    val previousTrackId: Long? = null,
    val nextTrackId: Long? = null,
    val currentIndex: Int = 0,
    val queueTrackIds: List<Long> = emptyList(),
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val audioMimeType: String? = null,
    val audioBitrateKbps: Int = 0,
    val audioSampleRateHz: Int = 0,
)

@Singleton
class PlayerConnection @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playerState = MutableStateFlow(SonoPlayerState())
    val playerState: StateFlow<SonoPlayerState> = _playerState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionTickerJob: Job? = null
    private var pendingAction: ((MediaController) -> Unit)? = null

    private val controllerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updatePositionTicker(isPlaying)
        }
    }

    init {
        connect()
    }

    private fun connect() {
        val sessionToken = SessionToken(
            context,
            ComponentName(context, SonoMediaLibraryService::class.java),
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(controllerListener)
                    val action = pendingAction
                    pendingAction = null
                    if (action != null) {
                        action(controller)
                    } else {
                        syncFromPlayer(controller)
                    }
                    updatePositionTicker(controller.isPlaying)
                } catch (_: Exception) {
                    _playerState.update { it.copy(isConnected = false) }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private inline fun withController(crossinline block: (MediaController) -> Unit) {
        val controller = mediaController
        if (controller != null) {
            block(controller)
        } else {
            pendingAction = { readyController -> block(readyController) }
        }
    }

    fun playTrack(
        track: Track,
        queue: List<Track>,
        playlistId: Long? = null,
        playlistName: String? = null,
    ) {
        val targetQueue = queue.ifEmpty { listOf(track) }
        val startIndex = targetQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playTracks(
            tracks = targetQueue,
            startIndex = startIndex,
            startPositionMs = 0L,
            autoPlay = true,
            playlistId = playlistId,
            playlistName = playlistName,
        )
    }

    fun playTracks(
        tracks: List<Track>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
        playlistId: Long? = null,
        playlistName: String? = null,
    ) {
        if (tracks.isEmpty()) return
        withController { controller ->
            val folderArts = libraryRepository.folderArtUris.value
            val items = tracks.map { track ->
                MediaItemMapper.toMediaItem(
                    track = track,
                    folderArtUri = folderArts[track.folderPath],
                    playlistId = playlistId,
                    playlistName = playlistName,
                )
            }
            val clampedIndex = startIndex.coerceIn(0, items.lastIndex)

            controller.setMediaItems(items, clampedIndex, startPositionMs.coerceAtLeast(0L))
            controller.prepare()
            if (autoPlay) {
                controller.play()
            } else {
                controller.pause()
            }
            syncFromPlayer(controller)
        }
    }

    fun togglePlayPause() {
        withController { controller ->
            if (controller.isPlaying) {
                controller.pause()
            } else {
                if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                    controller.prepare()
                }
                controller.play()
            }
            syncFromPlayer(controller)
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        controller.seekTo(clamped)
        _playerState.update { it.copy(positionMs = clamped) }
    }

    fun skipToNext() {
        withController { controller ->
            if (controller.hasNextMediaItem()) {
                controller.seekToNextMediaItem()
            } else if (controller.mediaItemCount > 0) {
                controller.seekTo(0, 0L)
            }
            syncFromPlayer(controller)
        }
    }

    fun skipToPrevious(forcePrevious: Boolean = false) {
        withController { controller ->
            if (!forcePrevious && controller.currentPosition > 3_000L) {
                controller.seekTo(0L)
            } else if (controller.hasPreviousMediaItem()) {
                controller.seekToPreviousMediaItem()
            } else if (forcePrevious && controller.mediaItemCount > 1) {
                controller.seekTo(controller.mediaItemCount - 1, 0L)
            } else {
                controller.seekTo(0L)
            }
            syncFromPlayer(controller)
        }
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
        syncFromPlayer(controller)
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncFromPlayer(controller)
    }

    fun shuffleAndPlay(
        tracks: List<Track>,
        playlistId: Long? = null,
        playlistName: String? = null,
    ) {
        if (tracks.isEmpty()) return
        withController { controller ->
            val folderArts = libraryRepository.folderArtUris.value
            val items = tracks.map { track ->
                MediaItemMapper.toMediaItem(
                    track = track,
                    folderArtUri = folderArts[track.folderPath],
                    playlistId = playlistId,
                    playlistName = playlistName,
                )
            }
            controller.shuffleModeEnabled = true
            controller.setMediaItems(items, (0 until items.size).random(), 0L)
            controller.prepare()
            controller.play()
            syncFromPlayer(controller)
        }
    }

    fun jumpToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index !in 0 until controller.mediaItemCount) return
        controller.seekTo(index, 0L)
        if (controller.playbackState == Player.STATE_IDLE) {
            controller.prepare()
        }
        controller.play()
        syncFromPlayer(controller)
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val controller = mediaController ?: return
        val count = controller.mediaItemCount
        if (fromIndex !in 0 until count || toIndex !in 0 until count || fromIndex == toIndex) return
        controller.moveMediaItem(fromIndex, toIndex)
        syncFromPlayer(controller)
    }

    fun removeQueueItem(index: Int) {
        val controller = mediaController ?: return
        if (index !in 0 until controller.mediaItemCount) return
        controller.removeMediaItem(index)
        syncFromPlayer(controller)
    }

    fun playNext(track: Track) {
        withController { controller ->
            val folderArt = libraryRepository.folderArtUris.value[track.folderPath]
            val item = MediaItemMapper.toMediaItem(track, folderArt)
            if (controller.mediaItemCount == 0) {
                controller.setMediaItems(listOf(item), 0, 0L)
                controller.prepare()
                controller.play()
            } else {
                val insertIndex = (controller.currentMediaItemIndex + 1)
                    .coerceIn(0, controller.mediaItemCount)
                controller.addMediaItem(insertIndex, item)
            }
            syncFromPlayer(controller)
        }
    }

    fun addToQueue(track: Track) {
        withController { controller ->
            val folderArt = libraryRepository.folderArtUris.value[track.folderPath]
            val item = MediaItemMapper.toMediaItem(track, folderArt)
            if (controller.mediaItemCount == 0) {
                controller.setMediaItems(listOf(item), 0, 0L)
                controller.prepare()
                controller.play()
            } else {
                controller.addMediaItem(item)
            }
            syncFromPlayer(controller)
        }
    }

    fun updateQueuedTrackMetadata(updatedTrack: Track) {
        withController { controller ->
            val folderArt = libraryRepository.folderArtUris.value[updatedTrack.folderPath]
            val targetId = updatedTrack.id
            var replacedAny = false
            for (index in 0 until controller.mediaItemCount) {
                val existing = controller.getMediaItemAt(index)
                if (existing.mediaId.toLongOrNull() == targetId) {
                    val updatedItem = MediaItemMapper.toMediaItem(
                        track = updatedTrack,
                        folderArtUri = folderArt,
                        playlistId = MediaItemMapper.playlistIdFrom(existing),
                        playlistName = MediaItemMapper.playlistNameFrom(existing),
                    )
                    controller.replaceMediaItem(index, updatedItem)
                    replacedAny = true
                }
            }
            if (replacedAny) {
                syncFromPlayer(controller)
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun syncFromPlayer(player: Player) {
        val count = player.mediaItemCount
        val queueIds = buildList(count) {
            for (i in 0 until count) {
                player.getMediaItemAt(i).mediaId.toLongOrNull()?.let(::add)
            }
        }
        val currentId = player.currentMediaItem?.mediaId?.toLongOrNull()
        val duration = player.duration.takeIf { it > 0L } ?: 0L

        var audioMimeType: String? = null
        var audioBitrateKbps = 0
        var audioSampleRateHz = 0
        for (group in player.currentTracks.groups) {
            if (group.type == C.TRACK_TYPE_AUDIO && group.isSelected) {
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) {
                        val format = group.getTrackFormat(i)
                        audioMimeType = format.sampleMimeType ?: format.containerMimeType
                        if (format.sampleRate != Format.NO_VALUE && format.sampleRate > 0) {
                            audioSampleRateHz = format.sampleRate
                        }
                        val bps = when {
                            format.bitrate != Format.NO_VALUE && format.bitrate > 0 -> format.bitrate
                            format.averageBitrate != Format.NO_VALUE && format.averageBitrate > 0 -> {
                                format.averageBitrate
                            }
                            else -> 0
                        }
                        if (bps > 0) {
                            audioBitrateKbps = (bps + 500) / 1000
                        }
                        break
                    }
                }
                break
            }
        }

        val previousIndex = player.previousMediaItemIndex
        val nextIndex = player.nextMediaItemIndex
        val previousTrackId = when {
            previousIndex != C.INDEX_UNSET && previousIndex in queueIds.indices -> queueIds[previousIndex]
            queueIds.size > 1 -> queueIds.last()
            else -> null
        }
        val nextTrackId = when {
            nextIndex != C.INDEX_UNSET && nextIndex in queueIds.indices -> queueIds[nextIndex]
            queueIds.size > 1 -> queueIds.first()
            else -> null
        }

        _playerState.value = SonoPlayerState(
            isConnected = true,
            currentTrackId = currentId,
            previousTrackId = previousTrackId,
            nextTrackId = nextTrackId,
            currentIndex = player.currentMediaItemIndex.coerceAtLeast(0),
            queueTrackIds = queueIds,
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = duration,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            audioMimeType = audioMimeType,
            audioBitrateKbps = audioBitrateKbps,
            audioSampleRateHz = audioSampleRateHz,
        )
    }

    private fun updatePositionTicker(isPlaying: Boolean) {
        positionTickerJob?.cancel()
        if (!isPlaying) return
        positionTickerJob = scope.launch {
            while (true) {
                delay(250.milliseconds)
                val controller = mediaController ?: break
                if (controller.isPlaying) {
                    _playerState.update { state ->
                        state.copy(positionMs = controller.currentPosition.coerceAtLeast(0L))
                    }
                }
            }
        }
    }
}
