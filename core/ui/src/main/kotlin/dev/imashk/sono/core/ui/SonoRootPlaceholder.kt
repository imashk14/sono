package dev.imashk.sono.core.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEvent
import dev.imashk.sono.core.data.preferences.AppThemeMode
import dev.imashk.sono.core.data.preferences.SongSortOrder
import dev.imashk.sono.core.model.TrackMetadataEdit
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
import androidx.window.core.layout.WindowSizeClass
import kotlinx.serialization.Serializable
import java.io.File
import java.time.LocalDate

sealed interface SonoRoute : NavKey {
    @Serializable
    data object Home : SonoRoute

    @Serializable
    data object Songs : SonoRoute

    @Serializable
    data object Playlists : SonoRoute

    @Serializable
    data class PlaylistDetail(val playlistId: Long) : SonoRoute

    @Serializable
    data class AlbumDetail(val albumKey: String) : SonoRoute

    @Serializable
    data class ArtistDetail(val artistName: String) : SonoRoute

    @Serializable
    data class AutoPlaylistDetail(val slotKey: String) : SonoRoute

    @Serializable
    data object ListeningStats : SonoRoute

    @Serializable
    data object NowPlaying : SonoRoute
}

private fun SonoTopLevelTab.toRoute(): SonoRoute = when (this) {
    SonoTopLevelTab.Home -> SonoRoute.Home
    SonoTopLevelTab.Songs -> SonoRoute.Songs
    SonoTopLevelTab.Playlists -> SonoRoute.Playlists
}

private fun SonoRoute.toTopLevelTab(): SonoTopLevelTab? = when (this) {
    SonoRoute.Home -> SonoTopLevelTab.Home
    SonoRoute.Songs -> SonoTopLevelTab.Songs
    SonoRoute.Playlists -> SonoTopLevelTab.Playlists
    is SonoRoute.PlaylistDetail,
    is SonoRoute.AlbumDetail,
    is SonoRoute.ArtistDetail,
    is SonoRoute.AutoPlaylistDetail,
    SonoRoute.ListeningStats,
    SonoRoute.NowPlaying,
    -> null
}

internal class SonoNavigationState(
    startRoute: SonoRoute = SonoRoute.Home,
) {
    private val topLevelStacks: LinkedHashMap<SonoRoute, SnapshotStateList<SonoRoute>> =
        linkedMapOf(startRoute to mutableStateListOf(startRoute))

    var currentTopLevelRoute: SonoRoute by mutableStateOf(startRoute)
        private set

    val backStack: SnapshotStateList<SonoRoute> = mutableStateListOf(startRoute)

    val currentRoute: SonoRoute
        get() = backStack.lastOrNull() ?: currentTopLevelRoute

    val currentTab: SonoTopLevelTab
        get() = currentTopLevelRoute.toTopLevelTab() ?: SonoTopLevelTab.Home

    val showBottomBar: Boolean
        get() = currentRoute != SonoRoute.NowPlaying

    private fun updateBackStack() {
        backStack.apply {
            clear()
            addAll(topLevelStacks.values.flatten())
        }
    }

    fun selectTab(
        tab: SonoTopLevelTab,
        popToRoot: Boolean = false,
    ) {
        val targetRoute = tab.toRoute()
        topLevelStacks.values.forEach { stack ->
            stack.removeAll { it == SonoRoute.NowPlaying }
        }
        val existing = topLevelStacks.remove(targetRoute)
        if (existing != null) {
            if (popToRoot) {
                existing.clear()
                existing.add(targetRoute)
            }
            topLevelStacks[targetRoute] = existing
        } else {
            topLevelStacks[targetRoute] = mutableStateListOf(targetRoute)
        }
        currentTopLevelRoute = targetRoute
        updateBackStack()
    }

    fun openSongsForSearch() {
        selectTab(SonoTopLevelTab.Songs, popToRoot = true)
    }

    fun navigate(route: SonoRoute) {
        val activeStack = topLevelStacks[currentTopLevelRoute] ?: return
        if (activeStack.lastOrNull() == route) return
        activeStack.add(route)
        updateBackStack()
    }

    fun navigateBack() {
        val activeStack = topLevelStacks[currentTopLevelRoute] ?: return
        val removed = activeStack.removeLastOrNull()
        if ((removed == currentTopLevelRoute) && (topLevelStacks.size > 1)) {
            topLevelStacks.remove(removed)
            currentTopLevelRoute = topLevelStacks.keys.last()
        } else if (activeStack.isEmpty()) {
            activeStack.add(currentTopLevelRoute)
        }
        updateBackStack()
    }
}

@Composable
fun SonoAppShell(
    modifier: Modifier = Modifier,
    viewModel: SonoUiViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current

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
            try {
                context.contentResolver.takePersistableUriPermission(uri, flags)
            } catch (_: SecurityException) {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.onMusicFolderSelected(uri.toString())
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
                    listeningPreferences = uiState.listeningPreferences,
                    backupPreferences = uiState.backupPreferences,
                    onAutoFetchLyricsChange = viewModel::setAutoFetchLyrics,
                    onTrackListeningStatsChange = viewModel::setTrackListeningStats,
                    onAutoMixesEnabledChange = viewModel::setAutoMixesEnabled,
                    onAutoBackupChange = viewModel::setAutoBackupEnabled,
                    modifier = modifier,
                )
            }

            else -> {
                val snackbarHostState = remember { SnackbarHostState() }
                LaunchedEffect(uiState.statusMessage) {
                    val message = uiState.statusMessage ?: return@LaunchedEffect
                    snackbarHostState.showSnackbar(message)
                    viewModel.clearStatusMessage()
                }

                SonoAppContent(
                    uiState = uiState,
                    snackbarHostState = snackbarHostState,
                    onSearchQueryChange = viewModel::onSearchQueryChange,
                    onTrackClick = { trackId ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.selectTrack(trackId)
                    },
                    onPlayPlaylist = { playlistId ->
                        ensureNotificationPermissionIfNeeded()
                        viewModel.playPlaylist(playlistId)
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
                    onPlayFavorites = {
                        ensureNotificationPermissionIfNeeded()
                        viewModel.playFavorites()
                    },
                    onToggleFavorite = {
                        val currentId = uiState.playback.currentTrack?.id ?: return@SonoAppContent
                        viewModel.toggleFavorite(currentId)
                    },
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onJumpToQueueIndex = viewModel::jumpToQueueIndex,
                    onMoveQueueItem = viewModel::moveQueueItem,
                    onRemoveQueueItem = viewModel::removeQueueItem,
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
                    onTrackListeningStatsChange = viewModel::setTrackListeningStats,
                    onAutoMixesEnabledChange = viewModel::setAutoMixesEnabled,
                    onAutoBackupChange = viewModel::setAutoBackupEnabled,
                    onExportBackupClick = {
                        exportBackupLauncher.launch("sono-backup-${LocalDate.now()}.json")
                    },
                    onImportBackupClick = {
                        importBackupLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
                    },
                    onSortOrderChange = viewModel::setSongSortOrder,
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
    onSearchQueryChange: (String) -> Unit,
    onTrackClick: (Long) -> Unit,
    onPlayPlaylist: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRescanClick: () -> Unit,
    onChangeFolderClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSwipePrevious: () -> Unit = onSkipPrevious,
    onShuffleAll: () -> Unit = {},
    onPlayFavorites: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onPlayPlaylistTrack: (Long, Long) -> Unit = { _, trackId -> onTrackClick(trackId) },
    onPlayAlbum: (String, Boolean, Long?) -> Unit = { _, _, trackId -> trackId?.let(onTrackClick) },
    onPlayArtist: (String, Boolean, Long?) -> Unit = { _, _, trackId -> trackId?.let(onTrackClick) },
    onFolderTrackClick: (List<Long>, Long) -> Unit = { _, trackId -> onTrackClick(trackId) },
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onJumpToQueueIndex: (Int) -> Unit = {},
    onMoveQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onRemoveQueueItem: (Int) -> Unit = {},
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
    onTrackListeningStatsChange: (Boolean) -> Unit = {},
    onAutoMixesEnabledChange: (Boolean) -> Unit = {},
    onAutoBackupChange: (Boolean) -> Unit = {},
    onExportBackupClick: () -> Unit = {},
    onImportBackupClick: () -> Unit = {},
    onSortOrderChange: (SongSortOrder) -> Unit = {},
) {
    val navState = remember { SonoNavigationState(SonoRoute.Home) }
    var searchFocusRequestCounter by remember { mutableIntStateOf(0) }
    var pendingSearchFocusRequestId by remember { mutableIntStateOf(0) }
    var pendingSongsSection by remember { mutableStateOf<LibrarySection?>(null) }
    val selectTab: (SonoTopLevelTab) -> Unit = { tab ->
        pendingSearchFocusRequestId = 0
        navState.selectTab(tab)
    }
    var pendingTrackActionId by remember { mutableStateOf<Long?>(null) }
    var pendingPlaylistTrackId by remember { mutableStateOf<Long?>(null) }
    var createPlaylistInitialTrackId by remember { mutableStateOf<Long?>(null) }
    var showCreatePlaylistForTrackDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showTrackInfoSheet by remember { mutableStateOf(false) }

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
                                onClearSearch = { onSearchQueryChange("") },
                                onContinueCardClick = { navState.navigate(SonoRoute.NowPlaying) },
                                onTogglePlayPause = onTogglePlayPause,
                                onSkipPrevious = onSwipePrevious,
                                onSkipNext = onSkipNext,
                                onShuffleAll = onShuffleAll,
                                onPlayFavorites = onPlayFavorites,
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
                            )
                        }

                        entry<SonoRoute.ListeningStats>(
                            metadata = detailRouteTransitions(),
                        ) {
                            ListeningStatsScreen(
                                uiState = uiState,
                                onBackClick = { navState.navigateBack() },
                                onTrackClick = onTrackClick,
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
                            )
                        }

                        entry<SonoRoute.Songs> {
                            SongsScreen(
                                uiState = uiState,
                                onSearchQueryChange = onSearchQueryChange,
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
                                onSortOrderChange = onSortOrderChange,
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
                            lastAlbum?.let { album ->
                                val albumTracks = uiState.tracksForAlbum(album.albumKey)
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
                                )
                            }
                        }

                        entry<SonoRoute.ArtistDetail>(
                            metadata = detailRouteTransitions(),
                        ) { route ->
                            val liveArtist = uiState.artists.find { it.name == route.artistName }
                            var lastArtist by remember(route.artistName) { mutableStateOf(liveArtist) }
                            if (liveArtist != null) {
                                lastArtist = liveArtist
                            }
                            lastArtist?.let { artist ->
                                val artistTracks = uiState.tracksForArtist(artist.name)
                                val artistTrackIdSet = artist.trackIds.toSet()
                                val artistAlbums = uiState.albums.filter { album ->
                                    album.trackIds.any { it in artistTrackIdSet }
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
                                )
                            }
                        }

                        entry<SonoRoute.Playlists> {
                            PlaylistsScreen(
                                uiState = uiState,
                                onSearchQueryChange = onSearchQueryChange,
                                onPlaylistClick = { playlistId ->
                                    navState.navigate(SonoRoute.PlaylistDetail(playlistId))
                                },
                                onPlayPlaylist = onPlayPlaylist,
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
                            lastMix?.let { mix ->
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
                            lastPlaylist?.let { playlist ->
                                PlaylistDetailScreen(
                                    playlist = playlist,
                                    availableTracks = uiState.tracks,
                                    currentTrackId = uiState.playback.currentTrack?.id,
                                    isPlaying = uiState.playback.isPlaying,
                                    onBackClick = { navState.navigateBack() },
                                    onPlayAllClick = {
                                        onPlayPlaylist(playlist.id)
                                        navState.navigate(SonoRoute.NowPlaying)
                                    },
                                    onTrackClick = { trackId ->
                                        onPlayPlaylistTrack(playlist.id, trackId)
                                    },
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
                            NowPlayingScreen(
                                playback = uiState.playback,
                                isFavorite = uiState.isCurrentTrackFavorite,
                                onBackClick = { navState.navigateBack() },
                                onToggleFavorite = onToggleFavorite,
                                onOpenTrackInfo = {
                                    val trackId = uiState.playback.currentTrack?.id ?: return@NowPlayingScreen
                                    onLoadTrackInfo(trackId)
                                    showTrackInfoSheet = true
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
                                    uiState.playback.currentTrack?.id?.let { trackId ->
                                        pendingPlaylistTrackId = trackId
                                    }
                                },
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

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
        val track = uiState.tracks.find { it.id == actionTrackId }
        if (track != null) {
            ModalBottomSheet(
                onDismissRequest = { pendingTrackActionId = null },
            ) {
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
                )
            }
        } else {
            pendingTrackActionId = null
        }
    }

    val targetTrackId = pendingPlaylistTrackId
    if (targetTrackId != null) {
        val trackTitle = uiState.tracks.find { it.id == targetTrackId }?.title ?: "Song"
        ModalBottomSheet(
            onDismissRequest = { pendingPlaylistTrackId = null },
        ) {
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
        }
    }

    if (showCreatePlaylistForTrackDialog) {
        PlaylistNameDialog(
            title = "New playlist",
            confirmLabel = "Create",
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
        val tracksById = remember(uiState.tracks) { uiState.tracks.associateBy { it.id } }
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
            onDismiss = { showQueueSheet = false },
            onJumpToIndex = onJumpToQueueIndex,
            onMoveItem = onMoveQueueItem,
            onRemoveItem = onRemoveQueueItem,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeat = onCycleRepeat,
        )
    }

    if (showSettingsSheet) {
        SettingsBottomSheet(
            themePreferences = uiState.themePreferences,
            audioPreferences = uiState.audioPreferences,
            lyricsPreferences = uiState.lyricsPreferences,
            listeningPreferences = uiState.listeningPreferences,
            backupPreferences = uiState.backupPreferences,
            isScanning = uiState.scanState.isScanning,
            onDismiss = { showSettingsSheet = false },
            onThemeModeChange = onThemeModeChange,
            onDynamicColorChange = onDynamicColorChange,
            onAmoledBlackChange = onAmoledBlackChange,
            onAlbumDynamicColorChange = onAlbumDynamicColorChange,
            onBitPerfectUsbAudioChange = onBitPerfectUsbAudioChange,
            onAudioOffloadChange = onAudioOffloadChange,
            onAutoFetchLyricsChange = onAutoFetchLyricsChange,
            onTrackListeningStatsChange = onTrackListeningStatsChange,
            onAutoMixesEnabledChange = onAutoMixesEnabledChange,
            onAutoBackupChange = onAutoBackupChange,
            onExportBackupClick = onExportBackupClick,
            onImportBackupClick = onImportBackupClick,
            onForceRescanClick = onForceRescanClick,
            onChangeFolderClick = onChangeFolderClick,
        )
    }

    if (showTrackInfoSheet) {
        val track = uiState.playback.currentTrack
        if (track != null) {
            TrackInfoBottomSheet(
                track = track,
                trackInfo = uiState.trackInfo,
                onDismiss = {
                    onClearTrackInfoError()
                    showTrackInfoSheet = false
                },
                onSaveMetadata = { edit, onSaved ->
                    onSaveTrackMetadata(track.id, edit, onSaved)
                },
                onClearError = onClearTrackInfoError,
            )
        } else {
            showTrackInfoSheet = false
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
) {
    val transparentListColors = ListItemDefaults.colors(containerColor = Color.Transparent)
    val actions = listOf(
        Triple("Play next", Icons.Rounded.SkipNext, onPlayNext),
        Triple("Add to queue", Icons.AutoMirrored.Rounded.QueueMusic, onAddToQueue),
        Triple("Add to playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, onAddToPlaylist),
    )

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
            text = "Add \"$trackTitle\" to playlist",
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
                        text = "Create new playlist",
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
            onSearchQueryChange = {},
            onTrackClick = {},
            onPlayPlaylist = {},
            onTogglePlayPause = {},
            onSeekTo = {},
            onSkipPrevious = {},
            onSkipNext = {},
            onToggleFavorite = {},
            onRescanClick = {},
            onChangeFolderClick = {},
        )
    }
}
