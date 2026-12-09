package dev.imashk.sono.core.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.imashk.sono.core.ui.components.SonoFloatingBottomBar
import dev.imashk.sono.core.ui.components.SonoSearchBar
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import dev.imashk.sono.core.ui.components.TrackListRow
import dev.imashk.sono.core.ui.model.SonoSampleData
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.theme.SonoTheme

@Composable
fun SongsScreen(
    uiState: SonoUiState,
    onSearchQueryChange: (String) -> Unit,
    onTrackClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val filteredTracks = remember(uiState.tracks, uiState.searchQuery) {
        val query = uiState.searchQuery.trim()
        if (query.isEmpty()) {
            uiState.tracks
        } else {
            uiState.tracks.filter { track ->
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    track.album.contains(query, ignoreCase = true)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .imePadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = statusBarTop + 12.dp,
            bottom = navBarBottom + 104.dp,
        ),
    ) {
        item(key = "search_bar") {
            SonoSearchBar(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
            )
            Spacer(modifier = Modifier.height(20.dp))
        }

        if (filteredTracks.isEmpty()) {
            item(key = "empty_songs") {
                val message = when {
                    uiState.scanState.isScanning -> "Scanning your music library…"
                    uiState.searchQuery.isNotBlank() -> "No matching songs found."
                    else -> "No songs found in the selected Music folder."
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        } else {
            items(
                items = filteredTracks,
                key = { it.id },
            ) { track ->
                TrackListRow(
                    track = track,
                    isCurrentTrack = track.id == uiState.playback.currentTrack?.id,
                    onClick = { onTrackClick(track.id) },
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SongsScreenPreview() {
    SonoTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            SongsScreen(
                uiState = SonoSampleData.initialState,
                onSearchQueryChange = {},
                onTrackClick = {},
            )
            SonoFloatingBottomBar(
                selectedTab = SonoTopLevelTab.Songs,
                isPlaying = false,
                onTabSelected = {},
                onNowPlayingClick = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
