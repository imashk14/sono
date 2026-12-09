package dev.imashk.sono.core.ui.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import dev.imashk.sono.core.model.LibraryScanState

@Immutable
data class OrbitalArtworkPalette(
    val background: Color,
    val planet: Color,
    val planetShadow: Color,
    val orbitPrimary: Color,
    val orbitSecondary: Color,
    val accent: Color,
    val ambientGlow: Color,
)

object SonoArtworkPalettes {
    val MidnightSignal = OrbitalArtworkPalette(
        background = Color(0xFF1F132E),
        planet = Color(0xFFF39378),
        planetShadow = Color(0xFFA76667),
        orbitPrimary = Color(0xFFBA9C77),
        orbitSecondary = Color(0xFF83508A),
        accent = Color(0xFFEEC596),
        ambientGlow = Color(0xFFD5B5B8),
    )

    val SoftStatic = OrbitalArtworkPalette(
        background = Color(0xFF103234),
        planet = Color(0xFF72D6C8),
        planetShadow = Color(0xFF42918B),
        orbitPrimary = Color(0xFF5FA6A3),
        orbitSecondary = Color(0xFF2E6B6B),
        accent = Color(0xFFA9EFE4),
        ambientGlow = Color(0xFF9AC5C2),
    )

    val LowTide = OrbitalArtworkPalette(
        background = Color(0xFF431E21),
        planet = Color(0xFFF1A864),
        planetShadow = Color(0xFFB36D47),
        orbitPrimary = Color(0xFFB27B5E),
        orbitSecondary = Color(0xFF7A4443),
        accent = Color(0xFFF7CFA0),
        ambientGlow = Color(0xFFCFA79B),
    )

    val PassingLights = OrbitalArtworkPalette(
        background = Color(0xFF252D55),
        planet = Color(0xFFA1A2F2),
        planetShadow = Color(0xFF6B6EB3),
        orbitPrimary = Color(0xFF848CC2),
        orbitSecondary = Color(0xFF505991),
        accent = Color(0xFFC9CCFA),
        ambientGlow = Color(0xFFB3B5DC),
    )

    val NightBloom = OrbitalArtworkPalette(
        background = Color(0xFF2D2138),
        planet = Color(0xFFD59DE0),
        planetShadow = Color(0xFF9464A1),
        orbitPrimary = Color(0xFFA585B5),
        orbitSecondary = Color(0xFF6A4E7A),
        accent = Color(0xFFEBCAFA),
        ambientGlow = Color(0xFFC7B2D1),
    )

    val all: List<OrbitalArtworkPalette> = listOf(
        MidnightSignal,
        SoftStatic,
        LowTide,
        PassingLights,
        NightBloom,
    )

    fun forKey(seed: String): OrbitalArtworkPalette {
        val index = (seed.hashCode() and Int.MAX_VALUE) % all.size
        return all[index]
    }
}

@Immutable
data class UiTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkPalette: OrbitalArtworkPalette,
    val artworkModel: Any? = null,
)

@Immutable
data class UiPlaylist(
    val id: Long,
    val name: String,
    val trackIds: List<Long>,
    val artworkUri: String? = null,
)

@Immutable
data class PlaybackUiState(
    val currentTrack: UiTrack? = null,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
) {
    val progress: Float
        get() {
            val duration = currentTrack?.durationMs ?: 0L
            return if (duration > 0L) {
                (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
}

@Immutable
data class SonoUiState(
    val isPreferencesLoaded: Boolean = false,
    val musicTreeUri: String? = null,
    val tracks: List<UiTrack> = emptyList(),
    val recentTrackIds: List<Long> = emptyList(),
    val playlists: List<UiPlaylist> = emptyList(),
    val playback: PlaybackUiState = PlaybackUiState(),
    val favoriteTrackIds: Set<Long> = emptySet(),
    val searchQuery: String = "",
    val scanState: LibraryScanState = LibraryScanState(),
) {
    val hasMusicFolder: Boolean
        get() = !musicTreeUri.isNullOrBlank()

    val recentTracks: List<UiTrack>
        get() = if (recentTrackIds.isNotEmpty()) {
            recentTrackIds.mapNotNull { id -> tracks.find { it.id == id } }
        } else {
            val currentId = playback.currentTrack?.id
            tracks.filter { it.id != currentId }.take(12)
        }

    val isCurrentTrackFavorite: Boolean
        get() = playback.currentTrack?.id in favoriteTrackIds

    fun tracksForPlaylist(playlistId: Long): List<UiTrack> {
        val playlist = playlists.find { it.id == playlistId } ?: return emptyList()
        return playlist.trackIds.mapNotNull { id -> tracks.find { it.id == id } }
    }
}

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}

object SonoSampleData {
    val tracks: List<UiTrack> = listOf(
        UiTrack(
            id = 1L,
            title = "Midnight Signal",
            artist = "Nova Lines",
            album = "Orbital",
            durationMs = 222_000L, // 3:42
            artworkPalette = SonoArtworkPalettes.MidnightSignal,
        ),
        UiTrack(
            id = 2L,
            title = "Soft Static",
            artist = "Nova Lines",
            album = "Orbital",
            durationMs = 198_000L, // 3:18
            artworkPalette = SonoArtworkPalettes.SoftStatic,
        ),
        UiTrack(
            id = 3L,
            title = "Low Tide",
            artist = "Marin Vale",
            album = "Harbor",
            durationMs = 248_000L, // 4:08
            artworkPalette = SonoArtworkPalettes.LowTide,
        ),
        UiTrack(
            id = 4L,
            title = "Passing Lights",
            artist = "June Arcade",
            album = "Afterglow",
            durationMs = 216_000L, // 3:36
            artworkPalette = SonoArtworkPalettes.PassingLights,
        ),
        UiTrack(
            id = 5L,
            title = "Night Bloom",
            artist = "Sable Hours",
            album = "Nocturne",
            durationMs = 252_000L, // 4:12
            artworkPalette = SonoArtworkPalettes.NightBloom,
        ),
    )

    val recentTrackIds: List<Long> = listOf(2L, 3L, 4L, 5L)

    val playlists: List<UiPlaylist> = listOf(
        UiPlaylist(id = 1L, name = "Late Night", trackIds = listOf(1L, 2L, 5L)),
        UiPlaylist(id = 2L, name = "Deep Focus", trackIds = listOf(2L, 3L, 4L)),
        UiPlaylist(id = 3L, name = "Coastal Drive", trackIds = listOf(3L, 4L, 1L)),
        UiPlaylist(id = 4L, name = "After Hours", trackIds = listOf(5L, 1L, 4L)),
        UiPlaylist(id = 5L, name = "Ambient Flow", trackIds = listOf(2L, 5L, 3L)),
        UiPlaylist(id = 6L, name = "Favorites", trackIds = listOf(1L, 3L, 5L)),
    )

    val initialState: SonoUiState = SonoUiState(
        isPreferencesLoaded = true,
        musicTreeUri = "content://sample/music",
        tracks = tracks,
        recentTrackIds = recentTrackIds,
        playlists = playlists,
        playback = PlaybackUiState(
            currentTrack = tracks.first(),
            positionMs = 84_000L, // 1:24
            isPlaying = false,
        ),
    )
}
