package dev.imashk.sono.core.media

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.repository.LibraryRepository
import dev.imashk.sono.core.media.cast.CastState
import dev.imashk.sono.core.media.cast.SonoCastManager
import dev.imashk.sono.core.model.PlaybackQueueSource
import dev.imashk.sono.core.model.PlaybackQueueSourceType
import dev.imashk.sono.core.model.Track
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
    val playbackError: String? = null,
    val bitPerfectStatus: BitPerfectAudioStatus = BitPerfectAudioStatus.Inactive,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val queueSource: PlaybackQueueSource? = null,
)

internal object QueueNavigationHelper {
    fun resolveAdjacentTrackIds(
        queueIds: List<Long>,
        previousIndex: Int,
        nextIndex: Int,
        repeatMode: Int,
        shuffleEnabled: Boolean,
    ): Pair<Long?, Long?> {
        val previousTrackId = when {
            previousIndex != C.INDEX_UNSET && previousIndex in queueIds.indices -> queueIds[previousIndex]
            repeatMode == Player.REPEAT_MODE_ALL && !shuffleEnabled && queueIds.size > 1 -> queueIds.last()
            else -> null
        }
        val nextTrackId = when {
            nextIndex != C.INDEX_UNSET && nextIndex in queueIds.indices -> queueIds[nextIndex]
            repeatMode == Player.REPEAT_MODE_ALL && !shuffleEnabled && queueIds.size > 1 -> queueIds.first()
            else -> null
        }
        return previousTrackId to nextTrackId
    }
}

@Singleton
class PlayerConnection @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val castManager: SonoCastManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playerState = MutableStateFlow(SonoPlayerState())
    val playerState: StateFlow<SonoPlayerState> = _playerState.asStateFlow()

    val castState: StateFlow<CastState> = castManager.castState

    fun startCastDiscovery() = castManager.startCastDiscovery()

    fun stopCastDiscovery() = castManager.stopCastDiscovery()

    fun connectToCastDevice(routeId: String) = castManager.connectToCastDevice(routeId)

    fun disconnectCast() = castManager.disconnectCast()

    fun setCastVolume(volume: Float, immediate: Boolean = false) = castManager.setCastVolume(volume, immediate)

    fun adjustCastVolumeByStep(delta: Float): Boolean = castManager.adjustCastVolumeByStep(delta)

    fun clearCastError() = castManager.clearCastError()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var pendingAction: ((MediaController) -> Unit)? = null
    private val connectionWaiters = mutableListOf<CompletableDeferred<MediaController?>>()

    private val controllerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            updatePositionTicker(isPlaying)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (_playerState.value.sleepTimer.stopAtEndOfTrack &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            ) {
                mediaController?.pause()
                cancelSleepTimer()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && _playerState.value.sleepTimer.stopAtEndOfTrack) {
                cancelSleepTimer()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "Controller observed playback error (${error.errorCodeName})", error)
            val message = error.cause?.localizedMessage
                ?: error.localizedMessage
                ?: "Playback error (${error.errorCodeName})"
            _playerState.update { it.copy(playbackError = message) }
        }
    }

    private val mediaControllerListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            Log.w(TAG, "MediaController disconnected")
            controller.removeListener(controllerListener)
            if (mediaController === controller) {
                mediaController = null
            }
            controllerFuture = null
            positionTickerJob?.cancel()
            _playerState.update { it.copy(isConnected = false, isPlaying = false) }
        }

        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            val error = SonoSessionExtras.parsePlaybackError(extras)
            val bitPerfect = SonoSessionExtras.parseBitPerfectStatus(extras)
            _playerState.update { state ->
                state.copy(
                    playbackError = error ?: state.playbackError,
                    bitPerfectStatus = bitPerfect,
                )
            }
        }
    }

    init {
        scope.launch {
            _playerState.subscriptionCount
                .map { it > 0 }
                .distinctUntilChanged()
                .collect { hasSubscribers ->
                    if (hasSubscribers) {
                        val controller = mediaController
                        if (controller != null) {
                            _playerState.update {
                                it.copy(positionMs = controller.currentPosition.coerceAtLeast(0L))
                            }
                            updatePositionTicker(controller.isPlaying)
                        }
                    } else {
                        positionTickerJob?.cancel()
                    }
                }
        }
        connect()
    }

    private fun connect() {
        if (mediaController != null || controllerFuture != null) return
        val sessionToken = SessionToken(
            context,
            ComponentName(context, SonoMediaLibraryService::class.java),
        )
        val future = MediaController.Builder(context, sessionToken)
            .setListener(mediaControllerListener)
            .buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val controller = future.get()
                    mediaController = controller
                    controllerFuture = null
                    controller.addListener(controllerListener)
                    applySessionExtras(controller.sessionExtras)
                    completeConnectionWaiters(controller)
                    val action = pendingAction
                    pendingAction = null
                    if (action != null) {
                        action(controller)
                    } else {
                        syncFromPlayer(controller)
                    }
                    updatePositionTicker(controller.isPlaying)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to connect MediaController", e)
                    controllerFuture = null
                    mediaController = null
                    completeConnectionWaiters(null)
                    _playerState.update { it.copy(isConnected = false) }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun applySessionExtras(extras: Bundle) {
        val error = SonoSessionExtras.parsePlaybackError(extras)
        val bitPerfect = SonoSessionExtras.parseBitPerfectStatus(extras)
        _playerState.update { state ->
            state.copy(
                playbackError = error ?: state.playbackError,
                bitPerfectStatus = bitPerfect,
            )
        }
    }

    private fun completeConnectionWaiters(controller: MediaController?) {
        if (connectionWaiters.isEmpty()) return
        val waiters = connectionWaiters.toList()
        connectionWaiters.clear()
        for (waiter in waiters) {
            waiter.complete(controller)
        }
    }

    private suspend fun awaitController(timeoutMs: Long): MediaController? {
        mediaController?.let { return it }
        val deferred = CompletableDeferred<MediaController?>()
        connectionWaiters.add(deferred)
        if (controllerFuture == null) {
            connect()
        }
        val result = withTimeoutOrNull(timeoutMs) { deferred.await() }
        if (result == null) {
            connectionWaiters.remove(deferred)
        }
        return result ?: mediaController
    }

    private inline fun withController(crossinline block: (MediaController) -> Unit) {
        val controller = mediaController
        if (controller != null) {
            block(controller)
        } else {
            val previous = pendingAction
            pendingAction = { readyController ->
                previous?.invoke(readyController)
                block(readyController)
            }
            if (controllerFuture == null) {
                connect()
            }
        }
    }

    fun playTrack(
        track: Track,
        queue: List<Track>,
        playlistId: Long? = null,
        playlistName: String? = null,
        queueSource: PlaybackQueueSource? = null,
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
            queueSource = queueSource,
        )
    }

    fun playTracks(
        tracks: List<Track>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
        playlistId: Long? = null,
        playlistName: String? = null,
        queueSource: PlaybackQueueSource? = null,
    ) {
        if (tracks.isEmpty()) return
        if (castManager.isCastingActive) {
            val dispatched = castManager.playTracksOnCast(
                tracks = tracks,
                startIndex = startIndex.coerceIn(0, tracks.lastIndex),
                startPositionMs = startPositionMs,
                autoPlay = autoPlay,
                playlistId = playlistId,
                playlistName = playlistName,
                queueSource = queueSource,
            )
            if (dispatched) {
                mediaController?.let(::syncFromPlayer)
                return
            }
        }
        withController { controller ->
            val folderArts = libraryRepository.folderArtUris.value
            val items = tracks.map { track ->
                MediaItemMapper.toMediaItem(
                    track = track,
                    folderArtUri = folderArts[track.folderPath],
                    playlistId = playlistId,
                    playlistName = playlistName,
                    queueSource = queueSource,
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

    suspend fun togglePlayPauseAndAwait(timeoutMs: Long = 4_000L): Boolean {
        val controller = awaitController(timeoutMs) ?: return false
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_IDLE && controller.mediaItemCount > 0) {
                controller.prepare()
            }
            controller.play()
        }
        syncFromPlayer(controller)
        return true
    }

    suspend fun skipToNextAndAwait(timeoutMs: Long = 4_000L): Boolean {
        val controller = awaitController(timeoutMs) ?: return false
        performSkipToNext(controller)
        syncFromPlayer(controller)
        return true
    }

    suspend fun skipToPreviousAndAwait(
        forcePrevious: Boolean = false,
        timeoutMs: Long = 4_000L,
    ): Boolean {
        val controller = awaitController(timeoutMs) ?: return false
        performSkipToPrevious(controller, forcePrevious)
        syncFromPlayer(controller)
        return true
    }

    fun clearPlaybackError() {
        _playerState.update { it.copy(playbackError = null) }
    }

    fun clearQueue() {
        withController { controller ->
            controller.clearMediaItems()
            controller.stop()
            syncFromPlayer(controller)
        }
    }

    fun setSleepTimer(durationMs: Long) {
        if (durationMs <= 0L) {
            cancelSleepTimer()
            return
        }
        sleepTimerJob?.cancel()
        _playerState.update {
            it.copy(
                sleepTimer = SleepTimerState(
                    isActive = true,
                    remainingMs = durationMs,
                    stopAtEndOfTrack = false,
                ),
            )
        }
        sleepTimerJob = scope.launch {
            var remaining = durationMs
            while (remaining > 0L) {
                val step = minOf(1_000L, remaining)
                delay(step.milliseconds)
                remaining -= step
                _playerState.update { state ->
                    state.copy(
                        sleepTimer = SleepTimerState(
                            isActive = remaining > 0L,
                            remainingMs = remaining.coerceAtLeast(0L),
                            stopAtEndOfTrack = false,
                        ),
                    )
                }
            }
            mediaController?.pause()
            _playerState.update { it.copy(sleepTimer = SleepTimerState()) }
        }
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _playerState.update {
            it.copy(
                sleepTimer = SleepTimerState(
                    isActive = true,
                    remainingMs = 0L,
                    stopAtEndOfTrack = true,
                ),
            )
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _playerState.update { it.copy(sleepTimer = SleepTimerState()) }
    }

    fun playExternalUri(
        uri: Uri,
        title: String? = null,
    ) {
        withController { controller ->
            val resolvedTitle = title?.trim()?.takeIf { it.isNotEmpty() }
                ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                ?: "Audio"
            val extras = Bundle().apply {
                putString(MediaItemMapper.EXTRA_QUEUE_SOURCE_TYPE, PlaybackQueueSourceType.EXTERNAL.name)
                putString(MediaItemMapper.EXTRA_QUEUE_SOURCE_NAME, resolvedTitle)
            }
            val metadata = MediaMetadata.Builder()
                .setTitle(resolvedTitle)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .setExtras(extras)
                .build()
            val item = MediaItem.Builder()
                .setMediaId(uri.toString())
                .setUri(uri)
                .setMediaMetadata(metadata)
                .build()
            controller.setMediaItems(listOf(item), 0, 0L)
            controller.prepare()
            controller.play()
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
            performSkipToNext(controller)
            syncFromPlayer(controller)
        }
    }

    fun skipToPrevious(forcePrevious: Boolean = false) {
        withController { controller ->
            performSkipToPrevious(controller, forcePrevious)
            syncFromPlayer(controller)
        }
    }

    private fun performSkipToNext(controller: MediaController) {
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (controller.repeatMode == Player.REPEAT_MODE_ALL && controller.mediaItemCount > 0) {
            controller.seekTo(0, 0L)
        }
    }

    private fun performSkipToPrevious(
        controller: MediaController,
        forcePrevious: Boolean,
    ) {
        if (!forcePrevious && controller.currentPosition > 3_000L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else if (forcePrevious &&
            controller.repeatMode == Player.REPEAT_MODE_ALL &&
            controller.mediaItemCount > 1
        ) {
            controller.seekTo(controller.mediaItemCount - 1, 0L)
        } else {
            controller.seekTo(0L)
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
        queueSource: PlaybackQueueSource? = null,
    ) {
        if (tracks.isEmpty()) return
        if (castManager.isCastingActive) {
            val dispatched = castManager.playTracksOnCast(
                tracks = tracks,
                startIndex = (0 until tracks.size).random(),
                startPositionMs = 0L,
                autoPlay = true,
                shuffleEnabled = true,
                playlistId = playlistId,
                playlistName = playlistName,
                queueSource = queueSource,
            )
            if (dispatched) {
                mediaController?.let(::syncFromPlayer)
                return
            }
        }
        withController { controller ->
            val folderArts = libraryRepository.folderArtUris.value
            val items = tracks.map { track ->
                MediaItemMapper.toMediaItem(
                    track = track,
                    folderArtUri = folderArts[track.folderPath],
                    playlistId = playlistId,
                    playlistName = playlistName,
                    queueSource = queueSource,
                )
            }
            controller.setMediaItems(items, (0 until items.size).random(), 0L)
            controller.shuffleModeEnabled = true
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
        castManager.cacheTrackForCast(track)
        withController { controller ->
            val folderArt = libraryRepository.folderArtUris.value[track.folderPath]
            val currentSource = MediaItemMapper.queueSourceFrom(controller.currentMediaItem)
                ?: PlaybackQueueSource(PlaybackQueueSourceType.LIBRARY, "All songs")
            val item = MediaItemMapper.toMediaItem(
                track = track,
                folderArtUri = folderArt,
                queueSource = currentSource,
            )
            if (controller.mediaItemCount == 0) {
                controller.setMediaItems(listOf(item), 0, 0L)
                controller.prepare()
                controller.play()
            } else {
                val insertIndex = if (controller.shuffleModeEnabled &&
                    controller.nextMediaItemIndex != C.INDEX_UNSET &&
                    controller.nextMediaItemIndex in 0..controller.mediaItemCount
                ) {
                    controller.nextMediaItemIndex
                } else {
                    (controller.currentMediaItemIndex + 1).coerceIn(0, controller.mediaItemCount)
                }
                controller.addMediaItem(insertIndex, item)
            }
            syncFromPlayer(controller)
        }
    }

    fun addToQueue(track: Track) {
        castManager.cacheTrackForCast(track)
        withController { controller ->
            val folderArt = libraryRepository.folderArtUris.value[track.folderPath]
            val currentSource = MediaItemMapper.queueSourceFrom(controller.currentMediaItem)
                ?: PlaybackQueueSource(PlaybackQueueSourceType.LIBRARY, "All songs")
            val item = MediaItemMapper.toMediaItem(
                track = track,
                folderArtUri = folderArt,
                queueSource = currentSource,
            )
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
                        queueSource = MediaItemMapper.queueSourceFrom(existing),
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
        val queueSource = MediaItemMapper.queueSourceFrom(player.currentMediaItem)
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

        val (previousTrackId, nextTrackId) = QueueNavigationHelper.resolveAdjacentTrackIds(
            queueIds = queueIds,
            previousIndex = player.previousMediaItemIndex,
            nextIndex = player.nextMediaItemIndex,
            repeatMode = player.repeatMode,
            shuffleEnabled = player.shuffleModeEnabled,
        )

        _playerState.update { current ->
            current.copy(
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
                queueSource = queueSource,
            )
        }
    }

    private fun updatePositionTicker(isPlaying: Boolean) {
        positionTickerJob?.cancel()
        if (!isPlaying || _playerState.subscriptionCount.value == 0) return
        positionTickerJob = scope.launch {
            while (true) {
                delay(250.milliseconds)
                if (_playerState.subscriptionCount.value == 0) break
                val controller = mediaController ?: break
                if (controller.isPlaying) {
                    _playerState.update { state ->
                        state.copy(positionMs = controller.currentPosition.coerceAtLeast(0L))
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "PlayerConnection"
    }
}
