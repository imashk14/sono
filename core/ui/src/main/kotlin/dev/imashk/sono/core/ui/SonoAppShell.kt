package dev.imashk.sono.core.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEvent
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.data.preferences.AppThemeMode
import dev.imashk.sono.core.data.preferences.SongSortOrder
import dev.imashk.sono.core.model.PlaybackQueueSourceType
import dev.imashk.sono.core.model.TrackMetadataEdit
import dev.imashk.sono.core.ui.components.CastSheet
import dev.imashk.sono.core.ui.components.PlaylistIconCoverArt
import dev.imashk.sono.core.ui.components.QueueBottomSheet
import dev.imashk.sono.core.ui.components.SettingsBottomSheet
import dev.imashk.sono.core.ui.components.SonoFloatingBottomBar
import dev.imashk.sono.core.ui.components.SonoNavigationDrawerContent
import dev.imashk.sono.core.ui.components.SonoNavigationRail
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.TrackInfoBottomSheet
import dev.imashk.sono.core.ui.components.segmentedListItemShape
import dev.imashk.sono.core.ui.model.LibrarySection
import dev.imashk.sono.core.ui.model.SonoArtworkPalettes
import dev.imashk.sono.core.ui.model.SonoSampleData
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.model.UiArtist
import dev.imashk.sono.core.ui.model.UiPlaylist
import dev.imashk.sono.core.ui.model.UiPlaylistCover
import dev.imashk.sono.core.ui.screens.AlbumDetailScreen
import dev.imashk.sono.core.ui.screens.ArtistDetailScreen
import dev.imashk.sono.core.ui.screens.AutoPlaylistDetailScreen
import dev.imashk.sono.core.ui.screens.HomeScreen
import dev.imashk.sono.core.ui.screens.ListeningStatsScreen
import dev.imashk.sono.core.ui.screens.NowPlayingScreen
import dev.imashk.sono.core.ui.screens.OnboardingScreen
import dev.imashk.sono.core.ui.screens.PlaylistDetailScreen
import dev.imashk.sono.core.ui.screens.PlaylistNameDialog
import dev.imashk.sono.core.ui.screens.PlaylistsScreen
import dev.imashk.sono.core.ui.screens.SongsScreen
import dev.imashk.sono.core.ui.theme.LocalSonoBottomPadding
import dev.imashk.sono.core.ui.theme.SonoMotion
import dev.imashk.sono.core.ui.theme.SonoSpacing
import dev.imashk.sono.core.ui.theme.SonoTheme
import java.io.File
import java.time.LocalDate

@Composable
fun SonoAppShell(
    appVersionName: String = "",
    openNowPlayingRequestId: Int = 0,
    externalAudioUri: Uri? = null,
    onExternalAudioHandled: () -> Unit = {},
    onPreferencesLoaded: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SonoUiViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current

    var notifiedPreferencesLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.isPreferencesLoaded) {
        if (uiState.isPreferencesLoaded && !notifiedPreferencesLoaded) {
            notifiedPreferencesLoaded = true
            onPreferencesLoaded()
        }
    }

    LaunchedEffect(externalAudioUri, uiState.isPreferencesLoaded) {
        if (externalAudioUri != null && uiState.isPreferencesLoaded) {
            viewModel.playExternalUri(externalAudioUri)
            onExternalAudioHandled()
        }
    }

    val darkTheme = when (uiState.themePreferences.themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    var hasRequestedNotificationPermission by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    val ensureNotificationPermissionIfNeeded = remember(context) {
        {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasRequestedNotificationPermission) {
                hasRequestedNotificationPermission = true
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val persisted = try {
                context.contentResolver.takePersistableUriPermission(uri, flags)
                true
            } catch (_: SecurityException) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                    true
                } catch (_: SecurityException) {
                    viewModel.showStatus("Could not persist folder permission")
                    false
                }
            }
            if (persisted) {
                viewModel.onMusicFolderSelected(uri.toString())
            }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importBackup(uri)
        }
    }

    var pendingCoverPlaylistId by rememberSaveable { mutableStateOf<Long?>(null) }
    val playlistCoverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val targetPlaylistId = pendingCoverPlaylistId
        pendingCoverPlaylistId = null
        if (uri != null && targetPlaylistId != null) {
            viewModel.setPlaylistImageCover(
                playlistId = targetPlaylistId,
                imageUri = uri,
            )
        }
    }

    SonoTheme(
        darkTheme = darkTheme,
        dynamicColor = uiState.themePreferences.dynamicColor,
        amoledBlack = uiState.themePreferences.amoledBlack,
        albumDynamicColor = uiState.themePreferences.albumDynamicColor,
    ) {
        when {
            !uiState.isPreferencesLoaded -> {
                Box(
                    modifier = modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface),
                )
            }

            !uiState.hasMusicFolder -> {
                OnboardingScreen(
                    onPickFolderClick = { folderPickerLauncher.launch(null) },
                    lyricsPreferences = uiState.lyricsPreferences,
                    artistInfoPreferences = uiState.artistInfoPreferences,
                    listeningPreferences = uiState.listeningPreferences,
                    backupPreferences = uiState.backupPreferences,
                    onAutoFetchLyricsChange = viewModel::setAutoFetchLyrics,
                    onAutoFetchArtistInfoChange = viewModel::setAutoFetchArtistInfo,
                    onTrackListeningStatsChange = viewModel::setTrackListeningStats,
                    onAutoMixesEnabledChange = viewModel::setAutoMixesEnabled,
                    onAutoBackupChange = viewModel::setAutoBackupEnabled,
                    modifier = modifier,
                )
            }

            else -> {
                val snackbarHostState = remember { SnackbarHostState() }
                LaunchedEffect(viewModel) {
                    viewModel.statusEvents.collect { event ->
                        snackbarHostState.showSnackbar(event.message)
                    }
                }
                LaunchedEffect(uiState.playback.playbackError) {
                    val error = uiState.playback.playbackError ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(error)
                    viewModel.clearPlaybackError()
                }

                SonoAppContent(
                    uiState = uiState,
                    appVersionName = appVersionName,
                    openNowPlayingRequestId = openNowPlayingRequestId,
                    snackbarHostState = snackbarHostState,
                    onSearchQueryChange = viewModel::onSearchQueryChange,
                    onTrackClick = { trackId ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.selectTrack(trackId)
                    },
                    onPlayPlaylist = { playlistId, shuffle ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.playPlaylist(playlistId = playlistId, shuffle = shuffle)
                    },
                    onPlayPlaylistTrack = { playlistId, trackId ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.playPlaylist(playlistId = playlistId, startTrackId = trackId)
                    },
                    onPlayAlbum = { albumKey, shuffle, startTrackId ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.playAlbum(
                            albumKey = albumKey,
                            shuffle = shuffle,
                            startTrackId = startTrackId,
                        )
                    },
                    onPlayArtist = { artistName, shuffle, startTrackId ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.playArtist(
                            artistName = artistName,
                            shuffle = shuffle,
                            startTrackId = startTrackId,
                        )
                    },
                    onPlayFolder = { trackIds, shuffled ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.playFolder(trackIds = trackIds, shuffled = shuffled)
                    },
                    onFolderTrackClick = { trackIds, startTrackId ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.playFolderTracks(trackIds = trackIds, startTrackId = startTrackId)
                    },
                    onTogglePlayPause = {
                        ensureNotificationPermissionIfNeeded()
                        viewModel.togglePlayPause()
                    },
                    onSeekTo = viewModel::seekTo,
                    onSkipPrevious = viewModel::skipPrevious,
                    onSwipePrevious = viewModel::skipPreviousTrack,
                    onSkipNext = viewModel::skipNext,
                    onShuffleAll = {
                        ensureNotificationPermissionIfNeeded()
                        viewModel.shuffleAll()
                    },
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                    onMoveQueueItem = viewModel::moveQueueItem,
                    onRemoveQueueItem = viewModel::removeQueueItem,
                    onClearQueue = viewModel::clearQueue,
                    onSaveQueueAsPlaylist = viewModel::saveQueueAsPlaylist,
                    onSetSleepTimer = viewModel::setSleepTimer,
                    onSetSleepTimerEndOfTrack = viewModel::setSleepTimerEndOfTrack,
                    onCancelSleepTimer = viewModel::cancelSleepTimer,
                    onPlayNext = { trackId ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.playNext(trackId)
                    },
                    onAddToQueue = { trackId ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.addToQueue(trackId)
                    },
                    onRescanClick = viewModel::rescanLibrary,
                    onForceRescanClick = viewModel::forceRescanLibrary,
                    onChangeFolderClick = { folderPickerLauncher.launch(null) },
                    onRefreshPlaylists = viewModel::refreshPlaylists,
                    onDismissConflict = viewModel::dismissConflictFile,
                    onKeepConflict = viewModel::keepConflictPlaylist,
                    onRequestLyrics = viewModel::loadLyricsForTrack,
                    onFetchLyrics = viewModel::fetchLyricsForTrack,
                    onLoadTrackInfo = viewModel::loadTrackInfo,
                    onSaveTrackMetadata = viewModel::saveTrackMetadata,
                    onClearTrackInfoError = viewModel::clearTrackInfoError,
                    onCreatePlaylist = { name, initialTrackId ->
                        viewModel.createPlaylist(name = name, initialTrackId = initialTrackId)
                    },
                    onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                    onRemovePlaylistEntry = viewModel::removePlaylistEntry,
                    onMovePlaylistEntry = viewModel::movePlaylistEntry,
                    onRenamePlaylist = viewModel::renamePlaylist,
                    onDeletePlaylist = viewModel::deletePlaylist,
                    onPickPlaylistImageCover = { playlistId ->
                        pendingCoverPlaylistId = playlistId
                        playlistCoverPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onSetPlaylistIconCover = viewModel::setPlaylistIconCover,
                    onResetPlaylistCover = viewModel::clearPlaylistCover,
                    onPlayAutoPlaylist = { slotKey, shuffle, startTrackId ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.playAutoPlaylist(
                            slotKey = slotKey,
                            shuffle = shuffle,
                            startTrackId = startTrackId,
                        )
                    },
                    onSaveAutoPlaylistAsM3u = viewModel::saveAutoPlaylistAsM3u,
                    onThemeModeChange = viewModel::setThemeMode,
                    onDynamicColorChange = viewModel::setDynamicColor,
                    onAmoledBlackChange = viewModel::setAmoledBlack,
                    onAlbumDynamicColorChange = viewModel::setAlbumDynamicColor,
                    onBitPerfectUsbAudioChange = viewModel::setBitPerfectUsbAudio,
                    onAudioOffloadChange = viewModel::setAudioOffloadEnabled,
                    onAutoFetchLyricsChange = viewModel::setAutoFetchLyrics,
                    onAutoFetchArtistInfoChange = viewModel::setAutoFetchArtistInfo,
                    onRequestArtistInfo = viewModel::requestArtistInfoIfNeeded,
                    onFetchArtistInfo = viewModel::fetchArtistInfo,
                    onTrackListeningStatsChange = viewModel::setTrackListeningStats,
                    onAutoMixesEnabledChange = viewModel::setAutoMixesEnabled,
                    onAutoBackupChange = viewModel::setAutoBackupEnabled,
                    onExportBackupClick = {
                        exportBackupLauncher.launch("sono-backup-${LocalDate.now()}.json")
                    },
                    onImportBackupClick = {
                        importBackupLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
                    },
                    onClearListeningHistory = viewModel::clearListeningHistory,
                    onClearCaches = viewModel::clearCaches,
                    onSortOrderChange = viewModel::setSongSortOrder,
                    onOpenCastSheet = viewModel::openCastSheet,
                    onDismissCastSheet = viewModel::dismissCastSheet,
                    onStartCastDiscovery = viewModel::startCastDiscovery,
                    onStopCastDiscovery = viewModel::stopCastDiscovery,
                    onConnectToCastDevice = viewModel::connectToCastDevice,
                    onDisconnectCast = viewModel::disconnectCast,
                    onSetCastVolume = viewModel::setCastVolume,
                    onClearCastError = viewModel::clearCastError,
                    modifier = modifier,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SonoAppContent(
    uiState: SonoUiState,
    onSearchQueryChange: (SonoTopLevelTab, String) -> Unit,
    onTrackClick: (Long) -> Unit,
    onPlayPlaylist: (Long, Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onRescanClick: () -> Unit,
    onChangeFolderClick: () -> Unit,
    modifier: Modifier = Modifier,
    appVersionName: String = "",
    openNowPlayingRequestId: Int = 0,
    onSwipePrevious: () -> Unit = onSkipPrevious,
    onShuffleAll: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onPlayPlaylistTrack: (Long, Long) -> Unit = { _, trackId -> onTrackClick(trackId) },
    onPlayAlbum: (String, Boolean, Long?) -> Unit = { _, _, trackId -> trackId?.let(onTrackClick) },
    onPlayArtist: (String, Boolean, Long?) -> Unit = { _, _, trackId -> trackId?.let(onTrackClick) },
    onPlayFolder: (List<Long>, Boolean) -> Unit = { _, _ -> },
    onFolderTrackClick: (List<Long>, Long) -> Unit = { _, trackId -> onTrackClick(trackId) },
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onJumpToQueueIndex: (Int) -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onRemoveQueueItem: (Int) -> Unit = {},
    onClearQueue: () -> Unit = {},
    onSaveQueueAsPlaylist: (String) -> Unit = {},
    onSetSleepTimer: (Long) -> Unit = {},
    onSetSleepTimerEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onPlayNext: (Long) -> Unit = {},
    onAddToQueue: (Long) -> Unit = {},
    onForceRescanClick: () -> Unit = onRescanClick,
    onRefreshPlaylists: () -> Unit = {},
    onDismissConflict: (String) -> Unit = {},
    onKeepConflict: (String) -> Unit = {},
    onRequestLyrics: (Long) -> Unit = {},
    onFetchLyrics: (Long) -> Unit = {},
    onLoadTrackInfo: (Long) -> Unit = {},
    onSaveTrackMetadata: (Long, TrackMetadataEdit, () -> Unit) -> Unit = { _, _, _ -> },
    onClearTrackInfoError: () -> Unit = {},
    onCreatePlaylist: (String, Long?) -> Unit = { _, _ -> },
    onAddTrackToPlaylist: (Long, Long) -> Unit = { _, _ -> },
    onRemovePlaylistEntry: (Long, Long, Int) -> Unit = { _, _, _ -> },
    onMovePlaylistEntry: (Long, Int, Int) -> Unit = { _, _, _ -> },
    onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (Long) -> Unit = {},
    onPickPlaylistImageCover: (Long) -> Unit = {},
    onSetPlaylistIconCover: (Long, String, String) -> Unit = { _, _, _ -> },
    onResetPlaylistCover: (Long) -> Unit = {},
    onPlayAutoPlaylist: (String, Boolean, Long?) -> Unit = { _, _, trackId -> trackId?.let(onTrackClick) },
    onSaveAutoPlaylistAsM3u: (String) -> Unit = {},
    onThemeModeChange: (AppThemeMode) -> Unit = {},
    onDynamicColorChange: (Boolean) -> Unit = {},
    onAmoledBlackChange: (Boolean) -> Unit = {},
    onAlbumDynamicColorChange: (Boolean) -> Unit = {},
    onBitPerfectUsbAudioChange: (Boolean) -> Unit = {},
    onAudioOffloadChange: (Boolean) -> Unit = {},
    onAutoFetchLyricsChange: (Boolean) -> Unit = {},
    onAutoFetchArtistInfoChange: (Boolean) -> Unit = {},
    onRequestArtistInfo: (String) -> Unit = {},
    onFetchArtistInfo: (String, Boolean) -> Unit = { _, _ -> },
    onTrackListeningStatsChange: (Boolean) -> Unit = {},
    onAutoMixesEnabledChange: (Boolean) -> Unit = {},
    onAutoBackupChange: (Boolean) -> Unit = {},
    onExportBackupClick: () -> Unit = {},
    onImportBackupClick: () -> Unit = {},
    onClearListeningHistory: () -> Unit = {},
    onClearCaches: () -> Unit = {},
    onSortOrderChange: (SongSortOrder) -> Unit = {},
    onOpenCastSheet: () -> Unit = {},
    onDismissCastSheet: () -> Unit = {},
    onStartCastDiscovery: () -> Unit = {},
    onStopCastDiscovery: () -> Unit = {},
    onConnectToCastDevice: (String) -> Unit = {},
    onDisconnectCast: () -> Unit = {},
    onSetCastVolume: (Float) -> Unit = {},
    onClearCastError: () -> Unit = {},
) {
    val navState = rememberSonoNavigationState(SonoRoute.Home)
    var lastHandledOpenNowPlayingRequestId by remember { mutableIntStateOf(0) }
    LaunchedEffect(openNowPlayingRequestId) {
        if (openNowPlayingRequestId > lastHandledOpenNowPlayingRequestId) {
            lastHandledOpenNowPlayingRequestId = openNowPlayingRequestId
            navState.navigate(SonoRoute.NowPlaying)
        }
    }

    var searchFocusRequestCounter by remember { mutableIntStateOf(0) }
    var pendingSearchFocusRequestId by remember { mutableIntStateOf(0) }
    var pendingSongsSection by remember { mutableStateOf<LibrarySection?>(null) }
    val selectTab: (SonoTopLevelTab) -> Unit = { tab ->
        pendingSearchFocusRequestId = 0
        navState.selectTab(tab)
    }
    var pendingTrackActionId by remember { mutableStateOf<Long?>(null) }
    var pendingPlaylistTrackId by remember { mutableStateOf<Long?>(null) }
    var pendingArtistPickerNames by remember { mutableStateOf<List<String>?>(null) }
    var createPlaylistInitialTrackId by remember { mutableStateOf<Long?>(null) }
    var showCreatePlaylistForTrackDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var trackInfoSheetTrackId by remember { mutableStateOf<Long?>(null) }

    val openArtists: (List<String>) -> Unit = { artistNames ->
        val unique = artistNames.distinct()
        when {
            unique.size == 1 -> navState.navigate(SonoRoute.ArtistDetail(unique.first()))
            unique.size > 1 -> pendingArtistPickerNames = unique
        }
    }

    val adaptiveInfo = currentWindowAdaptiveInfoV2()
    val useExpandedDrawer = adaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND,
    )
    val useNavigationRail = !useExpandedDrawer &&
        adaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
            WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
        )
    val useBottomBar = !useExpandedDrawer && !useNavigationRail
    val screenBottomPadding = if (useBottomBar && navState.showBottomBar) 88.dp else 16.dp

    val anyModalSheetOpen = pendingTrackActionId != null ||
        pendingPlaylistTrackId != null ||
        pendingArtistPickerNames != null ||
        showQueueSheet ||
        showSettingsSheet ||
        trackInfoSheetTrackId != null ||
        uiState.showCastSheet

    CompositionLocalProvider(LocalSonoBottomPadding provides screenBottomPadding) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = useExpandedDrawer && navState.showBottomBar,
                enter = expandHorizontally(
                    animationSpec = SonoMotion.spatialDefault(),
                    expandFrom = Alignment.Start,
                ) + fadeIn(tween(220, easing = SonoMotion.EmphasizedDecelerateEasing)),
                exit = shrinkHorizontally(
                    animationSpec = SonoMotion.spatialDefault(),
                    shrinkTowards = Alignment.Start,
                ) + fadeOut(tween(150, easing = SonoMotion.EmphasizedAccelerateEasing)),
            ) {
                SonoNavigationDrawerContent(
                    selectedTab = navState.currentTab,
                    isPlaying = uiState.playback.isPlaying,
                    onTabSelected = selectTab,
                    onNowPlayingClick = { navState.navigate(SonoRoute.NowPlaying) },
                )
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = !useExpandedDrawer && useNavigationRail && navState.showBottomBar,
                enter = expandHorizontally(
                    animationSpec = SonoMotion.spatialDefault(),
                    expandFrom = Alignment.Start,
                ) + fadeIn(tween(220, easing = SonoMotion.EmphasizedDecelerateEasing)),
                exit = shrinkHorizontally(
                    animationSpec = SonoMotion.spatialDefault(),
                    shrinkTowards = Alignment.Start,
                ) + fadeOut(tween(150, easing = SonoMotion.EmphasizedAccelerateEasing)),
            ) {
                SonoNavigationRail(
                    selectedTab = navState.currentTab,
                    isPlaying = uiState.playback.isPlaying,
                    currentTrack = uiState.playback.currentTrack,
                    onTabSelected = selectTab,
                    onNowPlayingClick = { navState.navigate(SonoRoute.NowPlaying) },
                    onTogglePlayPause = onTogglePlayPause,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
            ) {
                NavDisplay(
                    backStack = navState.backStack,
                    onBack = { navState.navigateBack() },
                    transitionSpec = {
                        ContentTransform(
                            targetContentEnter = fadeIn(
                                animationSpec = tween(
                                    durationMillis = 210,
                                    delayMillis = 60,
                                    easing = SonoMotion.EmphasizedDecelerateEasing,
                                ),
                            ) + scaleIn(
                                initialScale = 0.98f,
                                animationSpec = tween(
                                    durationMillis = 260,
                                    easing = SonoMotion.EmphasizedDecelerateEasing,
                                ),
                            ),
                            initialContentExit = fadeOut(
                                animationSpec = tween(90, easing = SonoMotion.EmphasizedAccelerateEasing),
                            ),
                        )
                    },
                    popTransitionSpec = {
                        ContentTransform(
                            targetContentEnter = fadeIn(
                                animationSpec = tween(
                                    durationMillis = 210,
                                    delayMillis = 60,
                                    easing = SonoMotion.EmphasizedDecelerateEasing,
                                ),
                            ) + scaleIn(
                                initialScale = 0.98f,
                                animationSpec = tween(
                                    durationMillis = 260,
                                    easing = SonoMotion.EmphasizedDecelerateEasing,
                                ),
                            ),
                            initialContentExit = fadeOut(
                                animationSpec = tween(90, easing = SonoMotion.EmphasizedAccelerateEasing),
                            ),
                        )
                    },
                    predictivePopTransitionSpec = { swipeEdge ->
                        val slideSign = if (swipeEdge == NavigationEvent.EDGE_RIGHT) -1f else 1f
                        ContentTransform(
                            targetContentEnter = fadeIn(
                                animationSpec = tween(220, easing = LinearEasing),
                            ) + scaleIn(
                                initialScale = 0.97f,
                                animationSpec = tween(280, easing = LinearEasing),
                            ),
                            initialContentExit = slideOutHorizontally(
                                animationSpec = tween(280, easing = LinearEasing),
                            ) { fullWidth -> (fullWidth * 0.12f * slideSign).toInt() } + scaleOut(
                                targetScale = 0.94f,
                                animationSpec = tween(280, easing = LinearEasing),
                            ) + fadeOut(
                                animationSpec = tween(240, delayMillis = 40, easing = LinearEasing),
                            ),
                        )
                    },
                    entryProvider = entryProvider {
                        entry<SonoRoute.Home> {
                            HomeScreen(
                                uiState = uiState,
                                onSearchClick = {
                                    searchFocusRequestCounter += 1
                                    pendingSearchFocusRequestId = searchFocusRequestCounter
                                    navState.openSongsForSearch()
                                },
                                onClearSearch = { onSearchQueryChange(SonoTopLevelTab.Home, "") },
                                onContinueCardClick = { navState.navigate(SonoRoute.NowPlaying) },
                                onTogglePlayPause = onTogglePlayPause,
                                onSkipPrevious = onSwipePrevious,
                                onSkipNext = onSkipNext,
                                onShuffleAll = onShuffleAll,
                                onSeeAllAlbums = {
                                    pendingSongsSection = LibrarySection.ALBUMS
                                    selectTab(SonoTopLevelTab.Songs)
                                },
                                onOpenPlaylists = { selectTab(SonoTopLevelTab.Playlists) },
                                onOpenListeningStats = { navState.navigate(SonoRoute.ListeningStats) },
                                onOpenAutoPlaylist = { slotKey ->
                                    navState.navigate(SonoRoute.AutoPlaylistDetail(slotKey))
                                },
                                onPlayAutoPlaylist = { slotKey ->
                                    onPlayAutoPlaylist(slotKey, false, null)
                                },
                                onTrackClick = onTrackClick,
                                onAlbumClick = { albumKey ->
                                    navState.navigate(SonoRoute.AlbumDetail(albumKey))
                                },
                                onRescanClick = onRescanClick,
                                onChangeFolderClick = onChangeFolderClick,
                                onTrackLongClick = { trackId -> pendingTrackActionId = trackId },
                                onOpenSettingsClick = { showSettingsSheet = true },
                                castState = uiState.castState,
                                onOpenCastClick = onOpenCastSheet,
                            )
                        }

                        entry<SonoRoute.ListeningStats>(
                            metadata = detailRouteTransitions(),
                        ) {
                            ListeningStatsScreen(
                                uiState = uiState,
                                onBackClick = { navState.navigateBack() },
                                onTrackClick = onTrackClick,
                                onTrackLongClick = { trackId -> pendingTrackActionId = trackId },
                                onAlbumClick = { albumKey ->
                                    navState.navigate(SonoRoute.AlbumDetail(albumKey))
                                },
                                onArtistClick = { artistName ->
                                    navState.navigate(SonoRoute.ArtistDetail(artistName))
                                },
                                onPlaylistClick = { playlistId ->
                                    navState.navigate(SonoRoute.PlaylistDetail(playlistId))
                                },
                                onAutoPlaylistClick = { slotKey ->
                                    navState.navigate(SonoRoute.AutoPlaylistDetail(slotKey))
                                },
                                onPlayAutoPlaylist = { slotKey ->
                                    onPlayAutoPlaylist(slotKey, false, null)
                                },
                                onGenreClick = { genreName ->
                                    onSearchQueryChange(SonoTopLevelTab.Songs, genreName)
                                    pendingSongsSection = LibrarySection.SONGS
                                    navState.selectTab(SonoTopLevelTab.Songs, popToRoot = true)
                                },
                            )
                        }

                        entry<SonoRoute.Songs> {
                            SongsScreen(
                                uiState = uiState,
                                onSearchQueryChange = { query ->
                                    onSearchQueryChange(SonoTopLevelTab.Songs, query)
                                },
                                onTrackClick = onTrackClick,
                                searchFocusRequestId = pendingSearchFocusRequestId,
                                onSearchFocusRequestHandled = { handledId ->
                                    if (pendingSearchFocusRequestId == handledId) {
                                        pendingSearchFocusRequestId = 0
                                    }
                                },
                                requestedSection = pendingSongsSection,
                                onSectionRequestHandled = { pendingSongsSection = null },
                                onTrackLongClick = { trackId -> pendingTrackActionId = trackId },
                                onAlbumClick = { albumKey ->
                                    navState.navigate(SonoRoute.AlbumDetail(albumKey))
                                },
                                onArtistClick = { artistName ->
                                    navState.navigate(SonoRoute.ArtistDetail(artistName))
                                },
                                onRequestArtistInfo = onRequestArtistInfo,
                                onSortOrderChange = onSortOrderChange,
                                onPlayFolder = onPlayFolder,
                                onFolderTrackClick = onFolderTrackClick,
                            )
                        }

                        entry<SonoRoute.AlbumDetail>(
                            metadata = detailRouteTransitions(),
                        ) { route ->
                            val liveAlbum = uiState.albums.find { it.albumKey == route.albumKey }
                            var lastAlbum by remember(route.albumKey) { mutableStateOf(liveAlbum) }
                            if (liveAlbum != null) {
                                lastAlbum = liveAlbum
                            }
                            val album = lastAlbum
                            if (album != null) {
                                val albumTracks = uiState.tracksForAlbum(album.albumKey)
                                val albumArtistNames = remember(album, uiState.artists, uiState.tracks) {
                                    uiState.resolveArtistNamesForAlbum(album)
                                }
                                AlbumDetailScreen(
                                    album = album,
                                    tracks = albumTracks,
                                    currentTrackId = uiState.playback.currentTrack?.id,
                                    isPlaying = uiState.playback.isPlaying,
                                    onBackClick = { navState.navigateBack() },
                                    onPlayAllClick = {
                                        onPlayAlbum(album.albumKey, false, null)
                                        navState.navigate(SonoRoute.NowPlaying)
                                    },
                                    onShuffleClick = {
                                        onPlayAlbum(album.albumKey, true, null)
                                        navState.navigate(SonoRoute.NowPlaying)
                                    },
                                    onTrackClick = { trackId ->
                                        onPlayAlbum(album.albumKey, false, trackId)
                                    },
                                    onTrackLongClick = { trackId -> pendingTrackActionId = trackId },
                                    onArtistClick = albumArtistNames.takeIf { it.isNotEmpty() }?.let { names ->
                                        { openArtists(names) }
                                    },
                                )
                            } else {
                                DetailNotFoundFallback(
                                    title = stringResource(R.string.sono_detail_album_unavailable),
                                    onBackClick = { navState.navigateBack() },
                                )
                            }
                        }

                        entry<SonoRoute.ArtistDetail>(
                            metadata = detailRouteTransitions(),
                        ) { route ->
                            val liveArtist = uiState.artists.find { it.name == route.artistName }
                                ?: uiState.artists.find { it.name.equals(route.artistName, ignoreCase = true) }
                            var lastArtist by remember(route.artistName) { mutableStateOf(liveArtist) }
                            if (liveArtist != null) {
                                lastArtist = liveArtist
                            }
                            val artist = lastArtist
                            if (artist != null) {
                                val artistTracks = uiState.tracksForArtist(artist.name)
                                val artistTrackIdSet = remember(artist.trackIds) { artist.trackIds.toSet() }
                                val artistAlbums = remember(uiState.albums, artistTrackIdSet) {
                                    uiState.albums.filter { album ->
                                        album.trackIds.any { it in artistTrackIdSet }
                                    }
                                }
                                val localPlayCount = remember(
                                    uiState.listeningPreferences.trackListeningStats,
                                    uiState.listeningEvents,
                                    artistTrackIdSet,
                                    artist.name,
                                ) {
                                    if (!uiState.listeningPreferences.trackListeningStats) {
                                        null
                                    } else {
                                        uiState.listeningEvents.count { event ->
                                            (event.trackId != null && event.trackId in artistTrackIdSet) ||
                                                event.artistName.equals(artist.name, ignoreCase = true)
                                        }.takeIf { it > 0 }
                                    }
                                }
                                ArtistDetailScreen(
                                    artist = artist,
                                    albums = artistAlbums,
                                    tracks = artistTracks,
                                    currentTrackId = uiState.playback.currentTrack?.id,
                                    isPlaying = uiState.playback.isPlaying,
                                    onBackClick = { navState.navigateBack() },
                                    onPlayAllClick = {
                                        onPlayArtist(artist.name, false, null)
                                        navState.navigate(SonoRoute.NowPlaying)
                                    },
                                    onShuffleClick = {
                                        onPlayArtist(artist.name, true, null)
                                        navState.navigate(SonoRoute.NowPlaying)
                                    },
                                    onAlbumClick = { albumKey ->
                                        navState.navigate(SonoRoute.AlbumDetail(albumKey))
                                    },
                                    onTrackClick = { trackId ->
                                        onPlayArtist(artist.name, false, trackId)
                                    },
                                    onTrackLongClick = { trackId -> pendingTrackActionId = trackId },
                                    artistInfo = uiState.artistInfoFor(artist.name),
                                    isArtistInfoLoading = uiState.isArtistInfoLoading(artist.name),
                                    autoFetchArtistInfo = uiState.artistInfoPreferences.autoFetchArtistInfo,
                                    localPlayCount = localPlayCount,
                                    onRequestArtistInfoIfNeeded = { onRequestArtistInfo(artist.name) },
                                    onFetchArtistInfo = { forceRefresh ->
                                        onFetchArtistInfo(artist.name, forceRefresh)
                                    },
                                )
                            } else {
                                DetailNotFoundFallback(
                                    title = stringResource(R.string.sono_detail_artist_unavailable),
                                    onBackClick = { navState.navigateBack() },
                                )
                            }
                        }

                        entry<SonoRoute.Playlists> {
                            PlaylistsScreen(
                                uiState = uiState,
                                onSearchQueryChange = { query ->
                                    onSearchQueryChange(SonoTopLevelTab.Playlists, query)
                                },
                                onPlaylistClick = { playlistId ->
                                    navState.navigate(SonoRoute.PlaylistDetail(playlistId))
                                },
                                onPlayPlaylist = { playlistId -> onPlayPlaylist(playlistId, false) },
                                onCreatePlaylist = { name -> onCreatePlaylist(name, null) },
                                onRefreshPlaylists = onRefreshPlaylists,
                                onDismissConflict = onDismissConflict,
                                onKeepConflict = onKeepConflict,
                                onAutoPlaylistClick = { slotKey ->
                                    navState.navigate(SonoRoute.AutoPlaylistDetail(slotKey))
                                },
                                onPlayAutoPlaylist = { slotKey ->
                                    onPlayAutoPlaylist(slotKey, false, null)
                                },
                            )
                        }

                        entry<SonoRoute.AutoPlaylistDetail>(
                            metadata = detailRouteTransitions(),
                        ) { route ->
                            val liveMix = uiState.autoTimePlaylists.find { it.slotKey == route.slotKey }
                            var lastMix by remember(route.slotKey) { mutableStateOf(liveMix) }
                            if (liveMix != null) {
                                lastMix = liveMix
                            }
                            val mix = lastMix
                            if (mix != null) {
                                AutoPlaylistDetailScreen(
                                    mix = mix,
                                    currentTrackId = uiState.playback.currentTrack?.id,
                                    isPlaying = uiState.playback.isPlaying,
                                    onBackClick = { navState.navigateBack() },
                                    onPlayAllClick = {
                                        onPlayAutoPlaylist(mix.slotKey, false, null)
                                        navState.navigate(SonoRoute.NowPlaying)
                                    },
                                    onShuffleClick = {
                                        onPlayAutoPlaylist(mix.slotKey, true, null)
                                        navState.navigate(SonoRoute.NowPlaying)
                                    },
                                    onSaveAsM3uClick = {
                                        onSaveAutoPlaylistAsM3u(mix.slotKey)
                                    },
                                    onTrackClick = { trackId ->
                                        onPlayAutoPlaylist(mix.slotKey, false, trackId)
                                    },
                                    onTrackLongClick = { trackId -> pendingTrackActionId = trackId },
                                )
                            } else {
                                DetailNotFoundFallback(
                                    title = stringResource(R.string.sono_detail_mix_unavailable),
                                    onBackClick = { navState.navigateBack() },
                                )
                            }
                        }

                        entry<SonoRoute.PlaylistDetail>(
                            metadata = detailRouteTransitions(),
                        ) { route ->
                            val livePlaylist = uiState.playlists.find { it.id == route.playlistId }
                            var lastPlaylist by remember(route.playlistId) { mutableStateOf(livePlaylist) }
                            if (livePlaylist != null) {
                                lastPlaylist = livePlaylist
                            }
                            val playlist = lastPlaylist
                            if (playlist != null) {
                                PlaylistDetailScreen(
                                    playlist = playlist,
                                    availableTracks = uiState.tracks,
                                    currentTrackId = uiState.playback.currentTrack?.id,
                                    isPlaying = uiState.playback.isPlaying,
                                    snackbarHostState = snackbarHostState,
                                    onBackClick = { navState.navigateBack() },
                                    onPlayAllClick = {
                                        onPlayPlaylist(playlist.id, false)
                                        navState.navigate(SonoRoute.NowPlaying)
                                    },
                                    onShuffleClick = {
                                        onPlayPlaylist(playlist.id, true)
                                        navState.navigate(SonoRoute.NowPlaying)
                                    },
                                    onTrackClick = { trackId ->
                                        onPlayPlaylistTrack(playlist.id, trackId)
                                    },
                                    onTrackLongClick = { trackId -> pendingTrackActionId = trackId },
                                    onAddTrack = { trackId ->
                                        onAddTrackToPlaylist(playlist.id, trackId)
                                    },
                                    onRemoveEntry = { entryId, position ->
                                        onRemovePlaylistEntry(playlist.id, entryId, position)
                                    },
                                    onMoveEntry = { fromPos, toPos ->
                                        onMovePlaylistEntry(playlist.id, fromPos, toPos)
                                    },
                                    onRenamePlaylist = { newName ->
                                        onRenamePlaylist(playlist.id, newName)
                                    },
                                    onDeletePlaylist = {
                                        onDeletePlaylist(playlist.id)
                                        navState.navigateBack()
                                    },
                                    onPickImageCover = {
                                        onPickPlaylistImageCover(playlist.id)
                                    },
                                    onSelectIconCover = { iconKey, colorKey ->
                                        onSetPlaylistIconCover(playlist.id, iconKey, colorKey)
                                    },
                                    onResetCover = {
                                        onResetPlaylistCover(playlist.id)
                                    },
                                )
                            } else {
                                DetailNotFoundFallback(
                                    title = stringResource(R.string.sono_detail_playlist_unavailable),
                                    onBackClick = { navState.navigateBack() },
                                )
                            }
                        }

                        entry<SonoRoute.NowPlaying>(
                            metadata = NavDisplay.transitionSpec {
                                (
                                    slideInVertically(
                                        animationSpec = tween(360, easing = SonoMotion.EmphasizedDecelerateEasing),
                                    ) { it } + fadeIn(
                                        tween(220, easing = SonoMotion.EmphasizedDecelerateEasing),
                                    )
                                ) togetherWith (
                                    scaleOut(
                                        targetScale = 0.96f,
                                        animationSpec = tween(320, easing = SonoMotion.EmphasizedAccelerateEasing),
                                    ) + fadeOut(
                                        tween(260, easing = SonoMotion.EmphasizedAccelerateEasing),
                                    )
                                )
                            } + NavDisplay.popTransitionSpec {
                                (
                                    scaleIn(
                                        initialScale = 0.96f,
                                        animationSpec = tween(280, easing = SonoMotion.EmphasizedDecelerateEasing),
                                    ) + fadeIn(
                                        tween(220, easing = SonoMotion.EmphasizedDecelerateEasing),
                                    )
                                ) togetherWith slideOutVertically(
                                    animationSpec = tween(300, easing = SonoMotion.EmphasizedAccelerateEasing),
                                ) { it }
                            } + NavDisplay.predictivePopTransitionSpec {
                                (
                                    scaleIn(
                                        initialScale = 0.96f,
                                        animationSpec = tween(280, easing = LinearEasing),
                                    ) + fadeIn(
                                        tween(220, easing = LinearEasing),
                                    )
                                ) togetherWith (
                                    slideOutVertically(
                                        animationSpec = tween(280, easing = LinearEasing),
                                    ) { (it * 0.32f).toInt() } + scaleOut(
                                        targetScale = 0.92f,
                                        animationSpec = tween(280, easing = LinearEasing),
                                    ) + fadeOut(
                                        tween(240, delayMillis = 40, easing = LinearEasing),
                                    )
                                )
                            },
                        ) {
                            val currentTrack = uiState.playback.currentTrack
                            val currentArtistNames = remember(currentTrack, uiState.artists) {
                                currentTrack?.let(uiState::resolveArtistNamesForTrack).orEmpty()
                            }
                            val currentAlbumKey = remember(currentTrack, uiState.albums) {
                                currentTrack?.let(uiState::resolveAlbumKeyForTrack)
                            }
                            val queueSource = uiState.playback.queueSource
                            val sourceClick: (() -> Unit)? = remember(
                                queueSource,
                                currentAlbumKey,
                                uiState.albums,
                                uiState.artists,
                                uiState.playlists,
                                uiState.autoTimePlaylists,
                            ) {
                                when (queueSource?.type) {
                                    PlaybackQueueSourceType.ALBUM -> {
                                        val key = currentAlbumKey
                                            ?: uiState.albums.find { it.title.equals(queueSource.name, ignoreCase = true) }?.albumKey
                                        key?.let { targetKey -> { navState.navigate(SonoRoute.AlbumDetail(targetKey)) } }
                                    }
                                    PlaybackQueueSourceType.ARTIST -> {
                                        val name = uiState.resolveArtistName(queueSource.name)
                                        name?.let { targetName -> { navState.navigate(SonoRoute.ArtistDetail(targetName)) } }
                                    }
                                    PlaybackQueueSourceType.PLAYLIST -> {
                                        val id = uiState.playlists.find { it.name.equals(queueSource.name, ignoreCase = true) }?.id
                                        id?.let { targetId -> { navState.navigate(SonoRoute.PlaylistDetail(targetId)) } }
                                    }
                                    PlaybackQueueSourceType.MIX -> {
                                        val slotKey = uiState.autoTimePlaylists.find { it.title.equals(queueSource.name, ignoreCase = true) }?.slotKey
                                        slotKey?.let { targetSlot -> { navState.navigate(SonoRoute.AutoPlaylistDetail(targetSlot)) } }
                                    }
                                    PlaybackQueueSourceType.LIBRARY -> {
                                        { navState.selectTab(SonoTopLevelTab.Songs, popToRoot = true) }
                                    }
                                    PlaybackQueueSourceType.FOLDER -> {
                                        {
                                            pendingSongsSection = LibrarySection.FOLDERS
                                            navState.selectTab(SonoTopLevelTab.Songs, popToRoot = true)
                                        }
                                    }
                                    PlaybackQueueSourceType.EXTERNAL, null -> null
                                }
                            }
                            NowPlayingScreen(
                                playback = uiState.playback,
                                onBackClick = { navState.navigateBack() },
                                onOpenTrackInfo = {
                                    val trackId = currentTrack?.id ?: return@NowPlayingScreen
                                    onLoadTrackInfo(trackId)
                                    trackInfoSheetTrackId = trackId
                                },
                                onSeekTo = onSeekTo,
                                onTogglePlayPause = onTogglePlayPause,
                                onSkipPrevious = onSkipPrevious,
                                onSwipePrevious = onSwipePrevious,
                                onSkipNext = onSkipNext,
                                lyrics = uiState.lyrics,
                                onRequestLyrics = onRequestLyrics,
                                onFetchLyrics = onFetchLyrics,
                                onToggleShuffle = onToggleShuffle,
                                onCycleRepeat = onCycleRepeat,
                                onOpenQueue = { showQueueSheet = true },
                                onAddToPlaylist = {
                                    currentTrack?.id?.let { trackId ->
                                        pendingPlaylistTrackId = trackId
                                    }
                                },
                                onSetSleepTimer = onSetSleepTimer,
                                onSetSleepTimerEndOfTrack = onSetSleepTimerEndOfTrack,
                                onCancelSleepTimer = onCancelSleepTimer,
                                onArtistClick = currentArtistNames.takeIf { it.isNotEmpty() }?.let { names ->
                                    { openArtists(names) }
                                },
                                onAlbumClick = currentAlbumKey?.let { key ->
                                    { navState.navigate(SonoRoute.AlbumDetail(key)) }
                                },
                                onSourceClick = sourceClick,
                                castState = uiState.castState,
                                onOpenCastClick = onOpenCastSheet,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                if (!anyModalSheetOpen) {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(
                                bottom = screenBottomPadding,
                                start = SonoSpacing.lg,
                                end = SonoSpacing.lg,
                            ),
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = useBottomBar && navState.showBottomBar,
                    enter = fadeIn(tween(220, easing = SonoMotion.EmphasizedDecelerateEasing)) +
                        slideInVertically(
                            tween(280, easing = SonoMotion.EmphasizedDecelerateEasing),
                        ) { it / 2 },
                    exit = fadeOut(tween(150, easing = SonoMotion.EmphasizedAccelerateEasing)) +
                        slideOutVertically(
                            tween(200, easing = SonoMotion.EmphasizedAccelerateEasing),
                        ) { it / 2 },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    SonoFloatingBottomBar(
                        selectedTab = navState.currentTab,
                        isPlaying = uiState.playback.isPlaying,
                        currentTrack = uiState.playback.currentTrack,
                        onTabSelected = selectTab,
                        onNowPlayingClick = { navState.navigate(SonoRoute.NowPlaying) },
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipPrevious = onSwipePrevious,
                        onSkipNext = onSkipNext,
                    )
                }
            }
        }
    }

    val actionTrackId = pendingTrackActionId
    if (actionTrackId != null) {
        val track = uiState.tracksById[actionTrackId] ?: uiState.tracks.find { it.id == actionTrackId }
        if (track != null) {
            val albumKey = remember(track, uiState.albums) {
                uiState.resolveAlbumKeyForTrack(track)
            }
            val trackArtistNames = remember(track, uiState.artists) {
                uiState.resolveArtistNamesForTrack(track)
            }
            ModalBottomSheet(
                onDismissRequest = { pendingTrackActionId = null },
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    TrackActionsSheet(
                        title = track.title,
                        subtitle = track.artist,
                        onPlayNext = {
                            pendingTrackActionId = null
                            onPlayNext(actionTrackId)
                        },
                        onAddToQueue = {
                            pendingTrackActionId = null
                            onAddToQueue(actionTrackId)
                        },
                        onAddToPlaylist = {
                            pendingTrackActionId = null
                            pendingPlaylistTrackId = actionTrackId
                        },
                        onGoToAlbum = albumKey?.let { key ->
                            {
                                pendingTrackActionId = null
                                navState.navigate(SonoRoute.AlbumDetail(key))
                            }
                        },
                        onGoToArtist = trackArtistNames.takeIf { it.isNotEmpty() }?.let { names ->
                            {
                                pendingTrackActionId = null
                                openArtists(names)
                            }
                        },
                        onOpenTrackInfo = {
                            pendingTrackActionId = null
                            onLoadTrackInfo(actionTrackId)
                            trackInfoSheetTrackId = actionTrackId
                        },
                    )
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md),
                    )
                }
            }
        } else {
            pendingTrackActionId = null
        }
    }

    val targetTrackId = pendingPlaylistTrackId
    if (targetTrackId != null) {
        val trackTitle = (uiState.tracksById[targetTrackId] ?: uiState.tracks.find { it.id == targetTrackId })?.title
            ?: stringResource(R.string.sono_fallback_song_title)
        ModalBottomSheet(
            onDismissRequest = { pendingPlaylistTrackId = null },
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                AddToPlaylistPickerSheet(
                    trackTitle = trackTitle,
                    playlists = uiState.playlists,
                    onSelectPlaylist = { playlistId ->
                        onAddTrackToPlaylist(playlistId, targetTrackId)
                        pendingPlaylistTrackId = null
                    },
                    onCreateNewPlaylist = {
                        createPlaylistInitialTrackId = targetTrackId
                        pendingPlaylistTrackId = null
                        showCreatePlaylistForTrackDialog = true
                    },
                )
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md),
                )
            }
        }
    }

    if (showCreatePlaylistForTrackDialog) {
        PlaylistNameDialog(
            title = stringResource(R.string.sono_new_playlist),
            confirmLabel = stringResource(R.string.sono_action_create),
            initialValue = "",
            onDismiss = {
                showCreatePlaylistForTrackDialog = false
                createPlaylistInitialTrackId = null
            },
            onConfirm = { name ->
                val initialId = createPlaylistInitialTrackId
                showCreatePlaylistForTrackDialog = false
                createPlaylistInitialTrackId = null
                onCreatePlaylist(name, initialId)
            },
        )
    }

    if (showQueueSheet) {
        val tracksById = uiState.tracksById.ifEmpty {
            remember(uiState.tracks) { uiState.tracks.associateBy { it.id } }
        }
        val queueTracks = remember(uiState.playback.queueTrackIds, tracksById, uiState.playback.currentTrack) {
            val resolved = uiState.playback.queueTrackIds.mapNotNull { tracksById[it] }
            if (resolved.isNotEmpty()) {
                resolved
            } else {
                listOfNotNull(uiState.playback.currentTrack)
            }
        }
        QueueBottomSheet(
            queueTracks = queueTracks,
            currentIndex = uiState.playback.currentQueueIndex,
            shuffleEnabled = uiState.playback.shuffleEnabled,
            repeatMode = uiState.playback.repeatMode,
            snackbarHostState = snackbarHostState,
            onDismiss = { showQueueSheet = false },
            onJumpToIndex = onJumpToQueueIndex,
            onMoveItem = onMoveQueueItem,
            onRemoveItem = onRemoveQueueItem,
            onClearQueue = onClearQueue,
            onSaveQueueAsPlaylist = onSaveQueueAsPlaylist,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
            onTrackLongClick = { trackId ->
                showQueueSheet = false
                pendingTrackActionId = trackId
            },
        )
    }

    if (showSettingsSheet) {
        SettingsBottomSheet(
            themePreferences = uiState.themePreferences,
            audioPreferences = uiState.audioPreferences,
            lyricsPreferences = uiState.lyricsPreferences,
            artistInfoPreferences = uiState.artistInfoPreferences,
            listeningPreferences = uiState.listeningPreferences,
            backupPreferences = uiState.backupPreferences,
            isScanning = uiState.scanState.isScanning,
            musicTreeUri = uiState.musicTreeUri,
            bitPerfectStatus = uiState.playback.bitPerfectStatus,
            appVersionName = appVersionName,
            snackbarHostState = snackbarHostState,
            onDismiss = { showSettingsSheet = false },
            onThemeModeChange = onThemeModeChange,
            onDynamicColorChange = onDynamicColorChange,
            onAmoledBlackChange = onAmoledBlackChange,
            onAlbumDynamicColorChange = onAlbumDynamicColorChange,
            onBitPerfectUsbAudioChange = onBitPerfectUsbAudioChange,
            onAudioOffloadChange = onAudioOffloadChange,
            onAutoFetchLyricsChange = onAutoFetchLyricsChange,
            onAutoFetchArtistInfoChange = onAutoFetchArtistInfoChange,
            onTrackListeningStatsChange = onTrackListeningStatsChange,
            onAutoMixesEnabledChange = onAutoMixesEnabledChange,
            onAutoBackupChange = onAutoBackupChange,
            onExportBackupClick = onExportBackupClick,
            onImportBackupClick = onImportBackupClick,
            onForceRescanClick = onForceRescanClick,
            onChangeFolderClick = onChangeFolderClick,
            onClearListeningHistory = onClearListeningHistory,
            onClearCaches = onClearCaches,
        )
    }

    val infoTrackId = trackInfoSheetTrackId
    if (infoTrackId != null) {
        val track = uiState.tracksById[infoTrackId] ?: uiState.tracks.find { it.id == infoTrackId }
        if (track != null) {
            val infoArtistNames = remember(track, uiState.artists) {
                uiState.resolveArtistNamesForTrack(track)
            }
            val infoAlbumKey = remember(track, uiState.albums) {
                uiState.resolveAlbumKeyForTrack(track)
            }
            TrackInfoBottomSheet(
                track = track,
                trackInfo = uiState.trackInfo,
                snackbarHostState = snackbarHostState,
                onDismiss = {
                    onClearTrackInfoError()
                    trackInfoSheetTrackId = null
                },
                onRetryLoad = { onLoadTrackInfo(track.id) },
                onSaveMetadata = { edit, onSaved ->
                    onSaveTrackMetadata(track.id, edit, onSaved)
                },
                onClearError = onClearTrackInfoError,
                onGoToArtist = infoArtistNames.takeIf { it.isNotEmpty() }?.let { names ->
                    {
                        onClearTrackInfoError()
                        trackInfoSheetTrackId = null
                        openArtists(names)
                    }
                },
                onGoToAlbum = infoAlbumKey?.let { key ->
                    {
                        onClearTrackInfoError()
                        trackInfoSheetTrackId = null
                        navState.navigate(SonoRoute.AlbumDetail(key))
                    }
                },
            )
        } else {
            trackInfoSheetTrackId = null
        }
    }

    val pickerArtistNames = pendingArtistPickerNames
    if (!pickerArtistNames.isNullOrEmpty()) {
        val resolvedArtists = remember(pickerArtistNames, uiState.artists) {
            pickerArtistNames.mapNotNull { name ->
                uiState.artists.find { it.name.equals(name, ignoreCase = true) }
            }
        }
        ModalBottomSheet(
            onDismissRequest = { pendingArtistPickerNames = null },
        ) {
            ArtistPickerSheet(
                artists = resolvedArtists,
                onSelectArtist = { artistName ->
                    pendingArtistPickerNames = null
                    navState.navigate(SonoRoute.ArtistDetail(artistName))
                },
            )
        }
    }

    if (uiState.showCastSheet) {
        CastSheet(
            castState = uiState.castState,
            onDismiss = onDismissCastSheet,
            onStartDiscovery = onStartCastDiscovery,
            onStopDiscovery = onStopCastDiscovery,
            onConnectDevice = onConnectToCastDevice,
            onDisconnect = onDisconnectCast,
            onSetVolume = onSetCastVolume,
            onClearError = onClearCastError,
        )
    }
}

@Composable
private fun DetailNotFoundFallback(
    title: String,
    onBackClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(SonoSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.sono_cd_back),
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(SonoSpacing.md))
        Button(onClick = onBackClick) {
            Text(text = stringResource(R.string.sono_action_go_back))
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ArtistPickerSheet(
    artists: List<UiArtist>,
    onSelectArtist: (String) -> Unit,
) {
    val transparentListColors = ListItemDefaults.colors(containerColor = Color.Transparent)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonoSpacing.lg)
            .padding(bottom = SonoSpacing.xl),
    ) {
        Text(
            text = stringResource(R.string.sono_choose_artist),
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = SonoSpacing.sm),
        )
        Spacer(modifier = Modifier.height(SonoSpacing.md))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(
                items = artists,
                key = { _, it -> it.name },
            ) { index, artist ->
                val shape = segmentedListItemShape(index = index, count = artists.size)
                val portraitModel = remember(artist.imageFilePath, artist.artworkModel) {
                    artist.imageFilePath?.let(::File) ?: artist.artworkModel
                }
                val songCount = artist.trackIds.size
                Surface(
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .clickable { onSelectArtist(artist.name) },
                ) {
                    ListItem(
                        headlineContent = {
                            Text(
                                text = artist.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        supportingContent = {
                            Text(
                                text = if (songCount == 1) "1 song" else "$songCount songs",
                                maxLines = 1,
                            )
                        },
                        leadingContent = {
                            TrackArtwork(
                                palette = artist.artworkPalette,
                                artworkModel = portraitModel,
                                contentDescription = null,
                                cornerRadius = 999.dp,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape),
                            )
                        },
                        colors = transparentListColors,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TrackActionsSheet(
    title: String,
    subtitle: String,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onGoToAlbum: (() -> Unit)? = null,
    onGoToArtist: (() -> Unit)? = null,
    onOpenTrackInfo: (() -> Unit)? = null,
) {
    val transparentListColors = ListItemDefaults.colors(containerColor = Color.Transparent)
    val actions = buildList {
        add(Triple(stringResource(R.string.sono_action_play_next), Icons.Rounded.SkipNext, onPlayNext))
        add(Triple(stringResource(R.string.sono_action_add_to_queue), Icons.AutoMirrored.Rounded.QueueMusic, onAddToQueue))
        add(Triple(stringResource(R.string.sono_action_add_to_playlist), Icons.AutoMirrored.Rounded.PlaylistAdd, onAddToPlaylist))
        if (onGoToAlbum != null) {
            add(Triple(stringResource(R.string.sono_action_go_to_album), Icons.Rounded.Album, onGoToAlbum))
        }
        if (onGoToArtist != null) {
            add(Triple(stringResource(R.string.sono_action_go_to_artist), Icons.Rounded.Person, onGoToArtist))
        }
        if (onOpenTrackInfo != null) {
            add(Triple(stringResource(R.string.sono_action_track_info_edit), Icons.Rounded.Info, onOpenTrackInfo))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonoSpacing.lg)
            .padding(bottom = SonoSpacing.xl),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.sm),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(SonoSpacing.md))

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            actions.forEachIndexed { index, (label, icon, onClick) ->
                val shape = segmentedListItemShape(index = index, count = actions.size)
                Surface(
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .clickable(onClick = onClick),
                ) {
                    ListItem(
                        headlineContent = { Text(label) },
                        leadingContent = {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        colors = transparentListColors,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AddToPlaylistPickerSheet(
    trackTitle: String,
    playlists: List<UiPlaylist>,
    onSelectPlaylist: (Long) -> Unit,
    onCreateNewPlaylist: () -> Unit,
) {
    val transparentListColors = ListItemDefaults.colors(containerColor = Color.Transparent)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonoSpacing.lg)
            .padding(bottom = SonoSpacing.xl),
    ) {
        Text(
            text = stringResource(R.string.sono_add_track_to_playlist_title, trackTitle),
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = SonoSpacing.sm),
        )
        Spacer(modifier = Modifier.height(SonoSpacing.md))
        Surface(
            shape = MaterialTheme.shapes.largeIncreased,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.largeIncreased)
                .clickable(onClick = onCreateNewPlaylist),
        ) {
            ListItem(
                headlineContent = {
                    Text(
                        text = stringResource(R.string.sono_create_new_playlist),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                },
                leadingContent = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                },
                colors = transparentListColors,
            )
        }
        Spacer(modifier = Modifier.height(SonoSpacing.sm))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(
                items = playlists,
                key = { _, it -> it.id },
            ) { index, playlist ->
                val shape = segmentedListItemShape(index = index, count = playlists.size)
                Surface(
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .clickable { onSelectPlaylist(playlist.id) },
                ) {
                    ListItem(
                        headlineContent = {
                            Text(
                                text = playlist.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingContent = {
                            when (val customCover = playlist.customCover) {
                                is UiPlaylistCover.Image -> {
                                    TrackArtwork(
                                        palette = playlist.entries.firstNotNullOfOrNull { it.track?.artworkPalette }
                                            ?: SonoArtworkPalettes.MidnightSignal,
                                        artworkModel = File(customCover.filePath),
                                        contentDescription = null,
                                        cornerRadius = 10.dp,
                                        modifier = Modifier.size(40.dp),
                                    )
                                }

                                is UiPlaylistCover.Icon -> {
                                    PlaylistIconCoverArt(
                                        iconKey = customCover.iconKey,
                                        colorKey = customCover.colorKey,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp)),
                                    )
                                }

                                null -> {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        trailingContent = {
                            Text(
                                text = "${playlist.trackIds.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        colors = transparentListColors,
                    )
                }
            }
        }
    }
}

private fun detailRouteTransitions(): Map<String, Any> =
    NavDisplay.transitionSpec {
        (
            slideInHorizontally(
                animationSpec = tween(320, easing = SonoMotion.EmphasizedDecelerateEasing),
            ) { fullWidth -> (fullWidth * 0.14f).toInt() } + fadeIn(
                animationSpec = tween(
                    durationMillis = 220,
                    delayMillis = 40,
                    easing = SonoMotion.EmphasizedDecelerateEasing,
                ),
            )
        ) togetherWith (
            slideOutHorizontally(
                animationSpec = tween(320, easing = SonoMotion.EmphasizedAccelerateEasing),
            ) { fullWidth -> -(fullWidth * 0.06f).toInt() } + fadeOut(
                animationSpec = tween(140, easing = SonoMotion.EmphasizedAccelerateEasing),
            )
        )
    } + NavDisplay.popTransitionSpec {
        (
            slideInHorizontally(
                animationSpec = tween(300, easing = SonoMotion.EmphasizedDecelerateEasing),
            ) { fullWidth -> -(fullWidth * 0.06f).toInt() } + fadeIn(
                animationSpec = tween(160, easing = LinearEasing),
            )
        ) togetherWith (
            slideOutHorizontally(
                animationSpec = tween(280, easing = SonoMotion.EmphasizedAccelerateEasing),
            ) { fullWidth -> (fullWidth * 0.18f).toInt() } + fadeOut(
                animationSpec = tween(
                    durationMillis = 220,
                    delayMillis = 30,
                    easing = SonoMotion.EmphasizedAccelerateEasing,
                ),
            )
        )
    } + NavDisplay.predictivePopTransitionSpec { swipeEdge ->
        val slideSign = if (swipeEdge == NavigationEvent.EDGE_RIGHT) -1f else 1f
        (
            slideInHorizontally(
                animationSpec = tween(300, easing = LinearEasing),
            ) { fullWidth -> -(fullWidth * 0.05f * slideSign).toInt() } + scaleIn(
                initialScale = 0.97f,
                animationSpec = tween(300, easing = LinearEasing),
            ) + fadeIn(
                animationSpec = tween(180, easing = LinearEasing),
            )
        ) togetherWith (
            slideOutHorizontally(
                animationSpec = tween(300, easing = LinearEasing),
            ) { fullWidth -> (fullWidth * 0.18f * slideSign).toInt() } + scaleOut(
                targetScale = 0.92f,
                animationSpec = tween(300, easing = LinearEasing),
            ) + fadeOut(
                animationSpec = tween(
                    durationMillis = 260,
                    delayMillis = 40,
                    easing = LinearEasing,
                ),
            )
        )
    }

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SonoAppShellPreview() {
    SonoTheme {
        SonoAppContent(
            uiState = SonoSampleData.initialState,
            onSearchQueryChange = { _, _ -> },
            onTrackClick = {},
            onPlayPlaylist = { _, _ -> },
            onTogglePlayPause = {},
            onSeekTo = {},
            onSkipPrevious = {},
            onSkipNext = {},
            onRescanClick = {},
            onChangeFolderClick = {},
        )
    }
}
