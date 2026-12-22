package dev.imashk.sono.core.media.cast

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.cast.RemoteCastPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.Cast
import com.google.android.gms.cast.CastDevice
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.repository.LibraryRepository
import dev.imashk.sono.core.media.MediaItemMapper
import dev.imashk.sono.core.model.PlaybackQueueSource
import dev.imashk.sono.core.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Callback bridge implemented by [dev.imashk.sono.core.media.SonoMediaLibraryService]
 * to swap `MediaLibrarySession`'s active [Player] between local `ExoPlayer` and
 * [RemoteCastPlayer] and handle Local ↔ Cast handoffs cleanly.
 */
interface CastServiceBridge {
    fun onCastSessionStarted(remotePlayer: Player, deviceName: String?)
    fun onCastSessionEnding(remotePlayer: Player?)
    fun onCastSessionEnded()
}

/**
 * Coordinates Google Cast availability checks, MediaRouter route discovery,
 * Cast session lifecycle, [LocalCastMediaServer] startup/teardown, and queue
 * windowing across Sono's UI ([dev.imashk.sono.core.media.PlayerConnection]) and
 * playback service ([dev.imashk.sono.core.media.SonoMediaLibraryService]).
 *
 * All Google Play Services / Cast SDK / MediaRouter calls are guarded so devices
 * without Play Services never crash.
 */
@OptIn(UnstableApi::class)
@Singleton
class SonoCastManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val localCastMediaServer: LocalCastMediaServer,
    private val libraryRepository: LibraryRepository,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _castState = MutableStateFlow(CastState())
    val castState: StateFlow<CastState> = _castState.asStateFlow()

    val isCastingActive: Boolean
        get() = _castState.value.isCasting

    private var initialized = false
    private var initAttempted = false
    private var isDiscoveryRegistered = false
    private var isSessionListenerRegistered = false

    private var castContext: CastContext? = null
    private var mediaRouter: MediaRouter? = null
    private var routeSelector: MediaRouteSelector? = null
    private var activeCastSession: CastSession? = null
    private var activeRemoteMediaClient: RemoteMediaClient? = null
    private var remoteCastPlayer: RemoteCastPlayer? = null
    private var serviceBridge: CastServiceBridge? = null
    private var pendingRouteId: String? = null
    private var endingReportedForSession = false
    private var lastVolumeDispatchMs = 0L
    private var pendingVolumeTarget: Float? = null
    private var volumeDispatchRunnable: Runnable? = null
    private var ignoreRemoteVolumeSyncUntilMs = 0L

    private val cachedTracksById = ConcurrentHashMap<Long, Track>()
    @Volatile
    private var activeFullQueue: List<Track> = emptyList()
    @Volatile
    private var activeQueueWindow: CastQueueWindow<Track>? = null

    private val mediaItemConverter = SonoCastMediaItemConverter(
        endpointProvider = { localCastMediaServer.endpoint },
        trackLookup = { trackId -> cachedTracksById[trackId] },
        folderArtLookup = { folderPath -> libraryRepository.folderArtUris.value[folderPath] },
    )

    private val castVolumeListener = object : Cast.Listener() {
        override fun onVolumeChanged() {
            val session = activeCastSession ?: return
            syncVolumeFromSession(session)
        }
    }

    private val remoteMediaClientCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() {
            val session = activeCastSession ?: return
            if (isSelectedRouteFixedVolume(session)) {
                syncVolumeFromSession(session)
            }
        }
    }

    private val routerCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) {
            refreshRoutes(router)
        }

        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) {
            refreshRoutes(router)
        }

        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) {
            refreshRoutes(router)
        }

        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            refreshRoutes(router)
        }

        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) {
            refreshRoutes(router)
        }
    }

    private val sessionManagerListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {
            endingReportedForSession = false
            val deviceName = session.castDevice?.friendlyName ?: _castState.value.connectedDeviceName
            _castState.update { state ->
                state.copy(
                    isConnecting = true,
                    connectedDeviceName = deviceName,
                    errorMessage = null,
                )
            }
            mediaRouter?.let(::refreshRoutes)
        }

        override fun onSessionStarted(session: CastSession, sessionId: String) {
            handleSessionConnected(session)
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            Log.w(TAG, "Cast session start failed (error=$error)")
            pendingRouteId = null
            detachActiveSessionListener()
            localCastMediaServer.stop()
            _castState.update { state ->
                state.copy(
                    isConnecting = false,
                    isCasting = false,
                    connectedDeviceName = null,
                    errorMessage = "Could not connect to Cast device (code $error)",
                )
            }
            mediaRouter?.let(::refreshRoutes)
            serviceBridge?.onCastSessionEnded()
        }

        override fun onSessionEnding(session: CastSession) {
            endingReportedForSession = true
            serviceBridge?.onCastSessionEnding(remoteCastPlayer)
            localCastMediaServer.stop()
        }

        override fun onSessionEnded(session: CastSession, error: Int) {
            if (!endingReportedForSession) {
                serviceBridge?.onCastSessionEnding(remoteCastPlayer)
            }
            endingReportedForSession = false
            pendingRouteId = null
            detachActiveSessionListener()
            localCastMediaServer.stop()
            _castState.update { state ->
                state.copy(
                    isConnecting = false,
                    isCasting = false,
                    connectedDeviceName = null,
                    isMuted = false,
                    isStreamVolumeOnly = false,
                    errorMessage = if (error != 0) "Cast session ended (code $error)" else state.errorMessage,
                )
            }
            mediaRouter?.let(::refreshRoutes)
            serviceBridge?.onCastSessionEnded()
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) {
            endingReportedForSession = false
            _castState.update { state ->
                state.copy(
                    isConnecting = true,
                    connectedDeviceName = session.castDevice?.friendlyName ?: state.connectedDeviceName,
                    errorMessage = null,
                )
            }
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            handleSessionConnected(session)
        }

        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            Log.w(TAG, "Cast session resume failed (error=$error)")
            detachActiveSessionListener()
            localCastMediaServer.stop()
            _castState.update { state ->
                state.copy(
                    isConnecting = false,
                    isCasting = false,
                    connectedDeviceName = null,
                    errorMessage = "Lost connection to Cast device",
                )
            }
            serviceBridge?.onCastSessionEnded()
        }

        override fun onSessionSuspended(session: CastSession, reason: Int) {
            _castState.update { state ->
                state.copy(
                    isConnecting = true,
                )
            }
        }
    }

    private fun handleSessionConnected(session: CastSession) {
        pendingRouteId = null
        detachActiveSessionListener()
        activeCastSession = session
        runCatching {
            session.addCastListener(castVolumeListener)
        }.onFailure { e ->
            Log.w(TAG, "Failed to add Cast volume listener", e)
        }
        runCatching {
            session.remoteMediaClient?.let { client ->
                client.registerCallback(remoteMediaClientCallback)
                activeRemoteMediaClient = client
            }
        }.onFailure { e ->
            Log.w(TAG, "Failed to register RemoteMediaClient callback", e)
        }

        val endpoint = localCastMediaServer.start()
        if (endpoint == null) {
            Log.w(TAG, "Failed to start LocalCastMediaServer; no LAN IPv4 address available")
            _castState.update { state ->
                state.copy(
                    isConnecting = false,
                    isCasting = false,
                    connectedDeviceName = null,
                    errorMessage = ERROR_NO_LAN_NETWORK,
                )
            }
            runCatching { castContext?.sessionManager?.endCurrentSession(true) }
            return
        }

        val player = getOrCreateRemoteCastPlayer()
        if (player == null) {
            localCastMediaServer.stop()
            _castState.update { state ->
                state.copy(
                    isConnecting = false,
                    isCasting = false,
                    connectedDeviceName = null,
                    errorMessage = "Google Cast player is unavailable on this device",
                )
            }
            runCatching { castContext?.sessionManager?.endCurrentSession(true) }
            return
        }

        val deviceName = session.castDevice?.friendlyName
            ?: _castState.value.connectedDeviceName
            ?: "Cast device"
        syncVolumeFromSession(session, force = true)
        _castState.update { state ->
            state.copy(
                isConnecting = false,
                isCasting = true,
                connectedDeviceName = deviceName,
                errorMessage = null,
            )
        }
        mediaRouter?.let(::refreshRoutes)
        serviceBridge?.onCastSessionStarted(player, deviceName)
    }

    fun attachServiceBridge(bridge: CastServiceBridge) {
        runOnMain {
            serviceBridge = bridge
            if (ensureInitialized() && !isSessionListenerRegistered) {
                runCatching {
                    castContext?.sessionManager?.addSessionManagerListener(
                        sessionManagerListener,
                        CastSession::class.java,
                    )
                    isSessionListenerRegistered = true
                }.onFailure { e ->
                    Log.w(TAG, "Failed to re-register Cast session listener", e)
                }
            }
            val existingSession = activeCastSession ?: runCatching {
                castContext?.sessionManager?.currentCastSession
            }.getOrNull()
            if (existingSession != null && existingSession.isConnected) {
                handleSessionConnected(existingSession)
            }
        }
    }

    fun detachServiceBridge(bridge: CastServiceBridge) {
        runOnMain {
            if (serviceBridge === bridge) {
                serviceBridge = null
            }
        }
    }

    fun startCastDiscovery() {
        runOnMain {
            if (!ensureInitialized()) return@runOnMain
            val router = mediaRouter ?: return@runOnMain
            val selector = routeSelector ?: return@runOnMain
            if (isDiscoveryRegistered) {
                runCatching {
                    router.removeCallback(routerCallback)
                }.onFailure { e ->
                    Log.w(TAG, "Failed to remove MediaRouter callback before restart", e)
                }
                isDiscoveryRegistered = false
            }
            runCatching {
                router.addCallback(
                    selector,
                    routerCallback,
                    MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN,
                )
                isDiscoveryRegistered = true
                Log.d(TAG, "Started active MediaRouter Cast discovery (categories=${selector.controlCategories})")
            }.onFailure { e ->
                Log.w(TAG, "Failed to start MediaRouter Cast discovery", e)
                _castState.update { it.copy(isDiscovering = false, errorMessage = "Unable to scan for Cast devices") }
                return@runOnMain
            }
            _castState.update { it.copy(isDiscovering = true) }
            refreshRoutes(router)
        }
    }

    fun stopCastDiscovery() {
        runOnMain {
            if (isDiscoveryRegistered) {
                runCatching {
                    mediaRouter?.removeCallback(routerCallback)
                }.onFailure { e ->
                    Log.w(TAG, "Failed to remove MediaRouter callback", e)
                }
                isDiscoveryRegistered = false
            }
            _castState.update { it.copy(isDiscovering = false) }
        }
    }

    fun connectToCastDevice(routeId: String) {
        runOnMain {
            if (!ensureInitialized()) return@runOnMain
            val router = mediaRouter ?: return@runOnMain
            val targetRoute = router.routes.firstOrNull { it.id == routeId }
            if (targetRoute == null || !targetRoute.isEnabled) {
                _castState.update { it.copy(errorMessage = "Selected Cast device is no longer available") }
                refreshRoutes(router)
                return@runOnMain
            }
            if ((targetRoute.isSelected && activeCastSession?.isConnected == true) || pendingRouteId == routeId) {
                refreshRoutes(router)
                return@runOnMain
            }

            // Pre-start the LAN HTTP server so we fail fast if there is no Wi-Fi/LAN IPv4 address.
            val endpoint = localCastMediaServer.start()
            if (endpoint == null) {
                _castState.update { state ->
                    state.copy(
                        isConnecting = false,
                        errorMessage = ERROR_NO_LAN_NETWORK,
                    )
                }
                return@runOnMain
            }

            pendingRouteId = targetRoute.id
            _castState.update { state ->
                state.copy(
                    isConnecting = true,
                    connectedDeviceName = targetRoute.name,
                    errorMessage = null,
                    availableDevices = state.availableDevices.map { route ->
                        route.copy(isConnecting = route.id == targetRoute.id)
                    },
                )
            }

            runCatching {
                router.selectRoute(targetRoute)
            }.onFailure { e ->
                Log.w(TAG, "Failed to select Cast route: ${targetRoute.name}", e)
                pendingRouteId = null
                localCastMediaServer.stop()
                _castState.update { state ->
                    state.copy(
                        isConnecting = false,
                        connectedDeviceName = null,
                        errorMessage = "Could not connect to ${targetRoute.name}",
                    )
                }
                refreshRoutes(router)
            }
        }
    }

    fun disconnectCast() {
        runOnMain {
            pendingRouteId = null
            val sessionManager = runCatching { castContext?.sessionManager }.getOrNull()
            val hasSession = runCatching { sessionManager?.currentCastSession != null }.getOrDefault(false)
            if (hasSession) {
                runCatching {
                    sessionManager?.endCurrentSession(true)
                }.onFailure { e ->
                    Log.w(TAG, "Failed to end Cast session cleanly", e)
                    serviceBridge?.onCastSessionEnding(remoteCastPlayer)
                    localCastMediaServer.stop()
                    serviceBridge?.onCastSessionEnded()
                }
            } else {
                // Cancel an in-flight route connection or stale local server.
                runCatching {
                    mediaRouter?.let { router ->
                        if (!router.selectedRoute.isDefault) {
                            router.selectRoute(router.defaultRoute)
                        }
                    }
                }
                localCastMediaServer.stop()
                _castState.update { state ->
                    state.copy(
                        isConnecting = false,
                        isCasting = false,
                        connectedDeviceName = null,
                    )
                }
                mediaRouter?.let(::refreshRoutes)
            }
        }
    }

    fun setCastVolume(volume: Float, immediate: Boolean = false) {
        val clamped = volume.coerceIn(0f, 1f)
        _castState.update { state ->
            state.copy(
                volume = clamped,
                isMuted = clamped <= 0.001f,
            )
        }
        runOnMain {
            val now = SystemClock.elapsedRealtime()
            ignoreRemoteVolumeSyncUntilMs = now + VOLUME_SYNC_SUPPRESS_MS
            val elapsed = now - lastVolumeDispatchMs
            if (immediate || elapsed >= VOLUME_THROTTLE_MS) {
                volumeDispatchRunnable?.let(mainHandler::removeCallbacks)
                volumeDispatchRunnable = null
                pendingVolumeTarget = null
                dispatchVolumeToSession(clamped)
            } else {
                pendingVolumeTarget = clamped
                if (volumeDispatchRunnable == null) {
                    val delayMs = (VOLUME_THROTTLE_MS - elapsed).coerceAtLeast(1L)
                    val runnable = Runnable {
                        volumeDispatchRunnable = null
                        val target = pendingVolumeTarget ?: return@Runnable
                        pendingVolumeTarget = null
                        dispatchVolumeToSession(target)
                    }
                    volumeDispatchRunnable = runnable
                    mainHandler.postDelayed(runnable, delayMs)
                }
            }
        }
    }

    fun adjustCastVolumeByStep(delta: Float): Boolean {
        if (!isCastingActive) return false
        val next = (_castState.value.volume + delta).coerceIn(0f, 1f)
        setCastVolume(next, immediate = true)
        return true
    }

    private fun dispatchVolumeToSession(clamped: Float) {
        lastVolumeDispatchMs = SystemClock.elapsedRealtime()
        val session = activeCastSession ?: return
        val fixedVolume = isSelectedRouteFixedVolume(session)
        if (fixedVolume) {
            runCatching {
                session.remoteMediaClient?.let { client ->
                    client.setStreamVolume(clamped.toDouble())
                    if (clamped > 0.001f && client.mediaStatus?.isMute == true) {
                        client.setStreamMute(false)
                    }
                }
            }.onFailure { e ->
                Log.w(TAG, "Failed to set Cast stream volume to $clamped", e)
            }
        } else {
            runCatching {
                session.setVolume(clamped.toDouble())
                if (clamped > 0.001f && session.isMute) {
                    session.setMute(false)
                }
            }.onFailure { e ->
                Log.w(TAG, "Failed to set Cast volume to $clamped", e)
            }
        }
    }

    fun clearCastError() {
        _castState.update { it.copy(errorMessage = null) }
    }

    fun cacheTrackForCast(track: Track) {
        cachedTracksById[track.id] = track
    }

    fun stopMediaServer() {
        localCastMediaServer.stop()
    }

    fun activeFullQueue(): List<Track> = activeFullQueue

    fun consumeActiveFullQueue(): List<Track> {
        val queue = activeFullQueue
        activeFullQueue = emptyList()
        activeQueueWindow = null
        return queue
    }

    /**
     * Loads a track queue onto the active [RemoteCastPlayer] using LAN HTTP URLs
     * and [CastQueueBuilder] windowing so `QUEUE_LOAD` never exceeds Cast's ~64 KB limit.
     *
     * Returns `true` if the load was dispatched to Cast.
     */
    fun playTracksOnCast(
        tracks: List<Track>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L,
        autoPlay: Boolean = true,
        repeatMode: Int? = null,
        shuffleEnabled: Boolean? = null,
        playlistId: Long? = null,
        playlistName: String? = null,
        queueSource: PlaybackQueueSource? = null,
    ): Boolean {
        if (tracks.isEmpty()) return false
        val player = remoteCastPlayer ?: return false
        val endpoint = localCastMediaServer.start() ?: run {
            _castState.update { it.copy(errorMessage = ERROR_NO_LAN_NETWORK) }
            return false
        }

        for (track in tracks) {
            cachedTracksById[track.id] = track
        }
        val folderArts = libraryRepository.folderArtUris.value
        val window = CastQueueBuilder.buildWindow(
            items = tracks,
            currentIndex = startIndex,
            estimateItemBytes = { track ->
                val mimeType = CastMimeTypes.resolveAudioMimeType(track.fileExtension)
                val hasArt = track.hasEmbeddedArt || !folderArts[track.folderPath].isNullOrBlank()
                CastQueueBuilder.estimateItemPayloadBytes(
                    title = CastQueueBuilder.truncateMetadataField(track.title),
                    artist = CastQueueBuilder.truncateMetadataField(track.artistsDisplay),
                    album = CastQueueBuilder.truncateMetadataField(track.albumTitle),
                    contentUrl = endpoint.mediaUrl(track.id, fileExtension = track.fileExtension, mimeType = mimeType),
                    artworkUrl = if (hasArt) endpoint.artworkUrl(track.id, revision = track.lastModified) else null,
                    mimeType = mimeType,
                    mediaId = track.id.toString(),
                )
            },
        )

        activeFullQueue = tracks
        activeQueueWindow = window

        val castItems = window.items.map { track ->
            toCastMediaItem(
                track = track,
                endpoint = endpoint,
                folderArtUri = folderArts[track.folderPath],
                playlistId = playlistId,
                playlistName = playlistName,
                queueSource = queueSource,
            )
        }

        runOnMain {
            runCatching {
                if (repeatMode != null) {
                    player.repeatMode = repeatMode
                }
                if (shuffleEnabled != null) {
                    player.shuffleModeEnabled = shuffleEnabled
                }
                player.setMediaItems(castItems, window.localStartIndex, startPositionMs.coerceAtLeast(0L))
                player.prepare()
                if (autoPlay) {
                    player.play()
                } else {
                    player.pause()
                }
            }.onFailure { e ->
                Log.e(TAG, "Failed to load windowed queue onto RemoteCastPlayer", e)
                _castState.update { it.copy(errorMessage = "Could not start playback on Cast device") }
            }
        }
        return true
    }

    /**
     * Releases discovery callbacks, session listeners, the remote player, and stops
     * [LocalCastMediaServer] when [dev.imashk.sono.core.media.SonoMediaLibraryService] is destroyed.
     */
    fun onServiceDestroy() {
        runOnMain {
            stopCastDiscovery()
            if (isSessionListenerRegistered) {
                runCatching {
                    castContext?.sessionManager?.removeSessionManagerListener(
                        sessionManagerListener,
                        CastSession::class.java,
                    )
                }.onFailure { e ->
                    Log.w(TAG, "Failed to remove Cast session listener", e)
                }
                isSessionListenerRegistered = false
            }
            detachActiveSessionListener()
            remoteCastPlayer?.let { player ->
                runCatching { player.release() }
                    .onFailure { e -> Log.w(TAG, "Failed to release RemoteCastPlayer", e) }
            }
            remoteCastPlayer = null
            localCastMediaServer.stop()
            pendingRouteId = null
            endingReportedForSession = false
            serviceBridge = null
            activeFullQueue = emptyList()
            activeQueueWindow = null
            cachedTracksById.clear()
            _castState.update { state ->
                state.copy(
                    isDiscovering = false,
                    isConnecting = false,
                    isCasting = false,
                    connectedDeviceName = null,
                    isMuted = false,
                    isStreamVolumeOnly = false,
                    availableDevices = state.availableDevices.map { it.copy(isSelected = false, isConnecting = false) },
                )
            }
        }
    }

    internal fun toCastMediaItem(
        track: Track,
        endpoint: CastServerEndpoint,
        folderArtUri: String?,
        playlistId: Long? = null,
        playlistName: String? = null,
        queueSource: PlaybackQueueSource? = null,
    ): MediaItem {
        val mimeType = CastMimeTypes.resolveAudioMimeType(track.fileExtension)
        val hasArt = track.hasEmbeddedArt || !folderArtUri.isNullOrBlank()
        val artUri = if (hasArt) {
            endpoint.artworkUrl(track.id, revision = track.lastModified.takeIf { it > 0L }).toUri()
        } else {
            null
        }
        val metadata = MediaItemMapper.buildTrackMetadata(
            track = track.copy(
                title = CastQueueBuilder.truncateMetadataField(track.title) ?: track.title,
                artistsDisplay = CastQueueBuilder.truncateMetadataField(track.artistsDisplay) ?: track.artistsDisplay,
                albumTitle = CastQueueBuilder.truncateMetadataField(track.albumTitle) ?: track.albumTitle,
            ),
            artworkUri = artUri,
            playlistId = playlistId,
            playlistName = playlistName,
            queueSource = queueSource,
        )
        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(endpoint.mediaUrl(track.id, fileExtension = track.fileExtension, mimeType = mimeType).toUri())
            .setMimeType(mimeType)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun ensureInitialized(): Boolean {
        if (initialized) return true
        if (initAttempted) return false
        initAttempted = true

        val playServicesAvailable = runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        }.onFailure { e ->
            Log.i(TAG, "Google Play Services unavailable; disabling Cast support (${e.javaClass.simpleName})")
        }.getOrDefault(false)

        if (!playServicesAvailable) {
            Log.i(TAG, "Google Play Services not available on this device; Cast disabled")
            _castState.value = CastState(isSupported = false)
            return false
        }

        return runCatching {
            val ctx = CastContext.getSharedInstance(context)
            val selector = ctx.mergedSelector?.takeIf { !it.isEmpty }
                ?: MediaRouteSelector.Builder()
                    .addControlCategory(
                        CastMediaControlIntent.categoryForCast(
                            CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID,
                        ),
                    )
                    .build()
            val router = MediaRouter.getInstance(context)

            castContext = ctx
            routeSelector = selector
            mediaRouter = router

            if (!isSessionListenerRegistered) {
                ctx.sessionManager.addSessionManagerListener(
                    sessionManagerListener,
                    CastSession::class.java,
                )
                isSessionListenerRegistered = true
            }

            initialized = true
            _castState.update { it.copy(isSupported = true) }
            refreshRoutes(router)
            true
        }.onFailure { t ->
            Log.i(TAG, "Cast initialization unavailable; continuing without Cast (${t.javaClass.simpleName}: ${t.message})")
            castContext = null
            routeSelector = null
            mediaRouter = null
            _castState.value = CastState(isSupported = false)
        }.getOrDefault(false)
    }

    private fun getOrCreateRemoteCastPlayer(): RemoteCastPlayer? {
        remoteCastPlayer?.let { return it }
        return runCatching {
            RemoteCastPlayer.Builder(context)
                .setMediaItemConverter(mediaItemConverter)
                .build()
                .also { remoteCastPlayer = it }
        }.onFailure { t ->
            Log.w(TAG, "Failed to create RemoteCastPlayer", t)
        }.getOrNull()
    }

    private fun detachActiveSessionListener() {
        volumeDispatchRunnable?.let(mainHandler::removeCallbacks)
        volumeDispatchRunnable = null
        pendingVolumeTarget = null
        activeRemoteMediaClient?.let { client ->
            runCatching { client.unregisterCallback(remoteMediaClientCallback) }
        }
        activeRemoteMediaClient = null
        val previous = activeCastSession ?: return
        activeCastSession = null
        runCatching { previous.removeCastListener(castVolumeListener) }
    }

    private fun isSelectedRouteFixedVolume(session: CastSession): Boolean {
        val router = mediaRouter ?: return false
        val selected = runCatching { router.selectedRoute }.getOrNull()
        if (selected != null && !selected.isDefault) {
            return selected.volumeHandling == MediaRouter.RouteInfo.PLAYBACK_VOLUME_FIXED
        }
        val sessionDeviceId = session.castDevice?.deviceId
        if (!sessionDeviceId.isNullOrBlank()) {
            val matching = runCatching {
                router.routes.firstOrNull { route ->
                    runCatching { CastDevice.getFromBundle(route.extras)?.deviceId }.getOrNull() == sessionDeviceId
                }
            }.getOrNull()
            if (matching != null) {
                return matching.volumeHandling == MediaRouter.RouteInfo.PLAYBACK_VOLUME_FIXED
            }
        }
        return false
    }

    private fun syncVolumeFromSession(session: CastSession, force: Boolean = false) {
        if (!force && SystemClock.elapsedRealtime() < ignoreRemoteVolumeSyncUntilMs) {
            return
        }
        val fixedVolume = isSelectedRouteFixedVolume(session)
        runCatching {
            if (fixedVolume) {
                val status = session.remoteMediaClient?.mediaStatus
                val volume = (status?.streamVolume?.toFloat() ?: _castState.value.volume).coerceIn(0f, 1f)
                val isMuted = status?.isMute ?: (volume <= 0.001f)
                _castState.update { state ->
                    state.copy(
                        volume = volume,
                        isMuted = isMuted,
                        isStreamVolumeOnly = true,
                    )
                }
            } else {
                val volume = session.volume.toFloat().coerceIn(0f, 1f)
                val isMuted = session.isMute
                _castState.update { state ->
                    state.copy(
                        volume = volume,
                        isMuted = isMuted,
                        isStreamVolumeOnly = false,
                    )
                }
            }
        }
    }

    private fun refreshRoutes(router: MediaRouter) {
        val selector = routeSelector ?: return
        val devices = runCatching {
            val candidates = router.routes
                .asSequence()
                .filter { route ->
                    !route.isDefault &&
                        route.isEnabled &&
                        !route.id.endsWith("-member") &&
                        route.matchesSelector(selector)
                }
                .map { route ->
                    val deviceId = runCatching { CastDevice.getFromBundle(route.extras)?.deviceId }
                        .getOrNull()
                        ?.takeIf { it.isNotBlank() }
                    val mapped = CastDeviceRoute(
                        id = route.id,
                        name = route.name,
                        description = route.description?.takeIf { it.isNotBlank() },
                        isSelected = route.isSelected,
                        isConnecting = route.id == pendingRouteId ||
                            route.connectionState == MediaRouter.RouteInfo.CONNECTION_STATE_CONNECTING,
                        deviceType = resolveDeviceType(route),
                    )
                    (deviceId ?: route.id) to mapped
                }
                .toList()

            val deduped = LinkedHashMap<String, CastDeviceRoute>(candidates.size)
            for ((key, route) in candidates) {
                val existing = deduped[key]
                if (existing == null) {
                    deduped[key] = route
                } else if (
                    (route.isSelected && !existing.isSelected) ||
                    (!existing.isSelected && route.isConnecting && !existing.isConnecting)
                ) {
                    deduped[key] = route
                }
            }

            deduped.values.sortedWith(
                compareByDescending<CastDeviceRoute> { it.isSelected }
                    .thenByDescending { it.isConnecting }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
            )
        }.getOrElse { emptyList() }

        _castState.update { it.copy(availableDevices = devices) }
        Log.d(TAG, "Cast routes refreshed: matched=${devices.size} total=${runCatching { router.routes.size }.getOrDefault(-1)}")
    }

    private fun resolveDeviceType(route: MediaRouter.RouteInfo): CastDeviceType {
        val castDevice = runCatching { CastDevice.getFromBundle(route.extras) }.getOrNull()
        val hasVideo = castDevice?.hasCapability(CastDevice.CAPABILITY_VIDEO_OUT) == true
        val hasMultizone = castDevice?.hasCapability(CastDevice.CAPABILITY_MULTIZONE_GROUP) == true
        return when {
            hasMultizone || route.name.contains("group", ignoreCase = true) -> CastDeviceType.GROUP
            route.deviceType == MediaRouter.RouteInfo.DEVICE_TYPE_TV || hasVideo -> CastDeviceType.TV
            route.deviceType == MediaRouter.RouteInfo.DEVICE_TYPE_REMOTE_SPEAKER ||
                route.deviceType == MediaRouter.RouteInfo.DEVICE_TYPE_BLUETOOTH_A2DP -> CastDeviceType.SPEAKER
            else -> CastDeviceType.UNKNOWN
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private companion object {
        const val TAG = "SonoCastManager"
        const val ERROR_NO_LAN_NETWORK = "Connect to a Wi-Fi network to cast audio"
        const val VOLUME_THROTTLE_MS = 80L
        const val VOLUME_SYNC_SUPPRESS_MS = 450L
    }
}
