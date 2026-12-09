package dev.imashk.sono.core.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import dev.imashk.sono.core.ui.components.SonoFloatingBottomBar
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import dev.imashk.sono.core.ui.model.SonoSampleData
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.screens.HomeScreen
import dev.imashk.sono.core.ui.screens.NowPlayingScreen
import dev.imashk.sono.core.ui.screens.OnboardingScreen
import dev.imashk.sono.core.ui.screens.PlaylistDetailScreen
import dev.imashk.sono.core.ui.screens.PlaylistsScreen
import dev.imashk.sono.core.ui.screens.SongsScreen
import dev.imashk.sono.core.ui.theme.SonoTheme
import kotlinx.serialization.Serializable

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
    is SonoRoute.PlaylistDetail, SonoRoute.NowPlaying -> null
}

private class SonoNavigationState(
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

    fun selectTab(tab: SonoTopLevelTab) {
        val targetRoute = tab.toRoute()
        topLevelStacks.values.forEach { stack ->
            stack.removeAll { it == SonoRoute.NowPlaying }
        }
        val existing = topLevelStacks.remove(targetRoute)
        if (existing != null) {
            topLevelStacks[targetRoute] = existing
        } else {
            topLevelStacks[targetRoute] = mutableStateListOf(targetRoute)
        }
        currentTopLevelRoute = targetRoute
        updateBackStack()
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
                modifier = modifier,
            )
        }

        else -> {
            SonoAppContent(
                uiState = uiState,
                onSearchQueryChange = viewModel::onSearchQueryChange,
                onTrackClick = { trackId ->
                    ensureNotificationPermissionIfNeeded()
                    viewModel.selectTrack(trackId)
                },
                onPlayPlaylist = { playlistId ->
                    ensureNotificationPermissionIfNeeded()
                    viewModel.playPlaylist(playlistId)
                },
                onTogglePlayPause = {
                    ensureNotificationPermissionIfNeeded()
                    viewModel.togglePlayPause()
                },
                onSeekTo = viewModel::seekTo,
                onSkipPrevious = viewModel::skipPrevious,
                onSkipNext = viewModel::skipNext,
                onToggleFavorite = {
                    val currentId = uiState.playback.currentTrack?.id ?: return@SonoAppContent
                    viewModel.toggleFavorite(currentId)
                },
                onRescanClick = viewModel::rescanLibrary,
                onChangeFolderClick = { folderPickerLauncher.launch(null) },
                modifier = modifier,
            )
        }
    }
}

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
) {
    val navState = remember { SonoNavigationState(SonoRoute.Home) }

    Box(modifier = modifier.fillMaxSize()) {
        NavDisplay(
            backStack = navState.backStack,
            onBack = { navState.navigateBack() },
            transitionSpec = {
                ContentTransform(
                    targetContentEnter = fadeIn(animationSpec = tween(220)),
                    initialContentExit = fadeOut(animationSpec = tween(180)),
                )
            },
            popTransitionSpec = {
                ContentTransform(
                    targetContentEnter = fadeIn(animationSpec = tween(220)),
                    initialContentExit = fadeOut(animationSpec = tween(180)),
                )
            },
            entryProvider = entryProvider {
                entry<SonoRoute.Home> {
                    HomeScreen(
                        uiState = uiState,
                        onSearchQueryChange = onSearchQueryChange,
                        onContinueCardClick = { navState.navigate(SonoRoute.NowPlaying) },
                        onTogglePlayPause = onTogglePlayPause,
                        onTrackClick = onTrackClick,
                        onRescanClick = onRescanClick,
                        onChangeFolderClick = onChangeFolderClick,
                    )
                }

                entry<SonoRoute.Songs> {
                    SongsScreen(
                        uiState = uiState,
                        onSearchQueryChange = onSearchQueryChange,
                        onTrackClick = onTrackClick,
                    )
                }

                entry<SonoRoute.Playlists> {
                    PlaylistsScreen(
                        uiState = uiState,
                        onSearchQueryChange = onSearchQueryChange,
                        onPlaylistClick = { playlistId ->
                            navState.navigate(SonoRoute.PlaylistDetail(playlistId))
                        },
                    )
                }

                entry<SonoRoute.PlaylistDetail> { route ->
                    uiState.playlists.find { it.id == route.playlistId }?.let { playlist ->
                        PlaylistDetailScreen(
                            playlist = playlist,
                            tracks = uiState.tracksForPlaylist(playlist.id),
                            currentTrackId = uiState.playback.currentTrack?.id,
                            onBackClick = { navState.navigateBack() },
                            onPlayAllClick = {
                                onPlayPlaylist(playlist.id)
                                navState.navigate(SonoRoute.NowPlaying)
                            },
                            onTrackClick = onTrackClick,
                        )
                    }
                }

                entry<SonoRoute.NowPlaying>(
                    metadata = NavDisplay.transitionSpec {
                        slideInVertically(
                            animationSpec = tween(320),
                        ) { it } + fadeIn(tween(240)) togetherWith fadeOut(tween(200))
                    } + NavDisplay.popTransitionSpec {
                        fadeIn(tween(200)) togetherWith slideOutVertically(
                            animationSpec = tween(280),
                        ) { it } + fadeOut(tween(200))
                    },
                ) {
                    NowPlayingScreen(
                        playback = uiState.playback,
                        isFavorite = uiState.isCurrentTrackFavorite,
                        onBackClick = { navState.navigateBack() },
                        onToggleFavorite = onToggleFavorite,
                        onSeekTo = onSeekTo,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipPrevious = onSkipPrevious,
                        onSkipNext = onSkipNext,
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        )

        AnimatedVisibility(
            visible = navState.showBottomBar,
            enter = fadeIn(tween(200)) + slideInVertically(tween(240)) { it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            SonoFloatingBottomBar(
                selectedTab = navState.currentTab,
                isPlaying = uiState.playback.isPlaying,
                onTabSelected = { tab -> navState.selectTab(tab) },
                onNowPlayingClick = { navState.navigate(SonoRoute.NowPlaying) },
            )
        }
    }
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
