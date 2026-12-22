package dev.imashk.sono.core.ui.model

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import dev.imashk.sono.core.data.preferences.ArtistInfoPreferences
import dev.imashk.sono.core.data.preferences.AudioPreferences
import dev.imashk.sono.core.data.preferences.BackupPreferences
import dev.imashk.sono.core.data.preferences.ListeningPreferences
import dev.imashk.sono.core.data.preferences.LyricsPreferences
import dev.imashk.sono.core.data.preferences.SongSortOrder
import dev.imashk.sono.core.data.preferences.ThemePreferences
import dev.imashk.sono.core.media.BitPerfectAudioStatus
import dev.imashk.sono.core.media.SleepTimerState
import dev.imashk.sono.core.media.cast.CastState
import dev.imashk.sono.core.model.ArtistInfo
import dev.imashk.sono.core.model.LibraryScanState
import dev.imashk.sono.core.model.ListeningEvent
import dev.imashk.sono.core.model.PlaybackQueueSource
import dev.imashk.sono.core.model.TrackFileDetails
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import java.util.Locale

enum class LibrarySection(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FOLDERS("Folders"),
}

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
    val folderPath: String = "",
    val trackNumber: Int = 0,
    val discNumber: Int = 1,
    val releaseYear: Int = 0,
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val isLossless: Boolean = false,
    val formatLabel: String? = null,
    val genres: List<String> = emptyList(),
    val artists: List<String> = emptyList(),
    val albumKey: String = "",
)

@Immutable
data class AudioQualityUi(
    val isLossless: Boolean,
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val formatLabel: String? = null,
) {
    val hasDetails: Boolean
        get() = isLossless || bitrateKbps > 0 || sampleRateHz > 0 || !formatLabel.isNullOrBlank()
}

@Immutable
data class UiAlbum(
    val albumKey: String,
    val title: String,
    val artist: String,
    val releaseYear: Int,
    val trackIds: List<Long>,
    val artworkPalette: OrbitalArtworkPalette,
    val artworkModel: Any? = null,
)

@Immutable
data class UiArtist(
    val name: String,
    val albumCount: Int,
    val trackIds: List<Long>,
    val artworkPalette: OrbitalArtworkPalette,
    val artworkModel: Any? = null,
    val imageFilePath: String? = null,
)

@Immutable
data class UiFolder(
    val path: String,
    val name: String,
    val trackCount: Int,
    val subfolderCount: Int,
)

@Immutable
data class UiPlaylistEntry(
    val entryId: Long,
    val position: Int,
    val title: String,
    val relativePath: String,
    val track: UiTrack?,
)

@Immutable
sealed interface UiPlaylistCover {
    data class Image(val filePath: String) : UiPlaylistCover
    data class Icon(val iconKey: String, val colorKey: String) : UiPlaylistCover
}

@Immutable
data class UiPlaylist(
    val id: Long,
    val name: String,
    val trackIds: List<Long>,
    val entries: List<UiPlaylistEntry> = emptyList(),
    val unresolvedCount: Int = 0,
    val artworkModel: Any? = null,
    val customCover: UiPlaylistCover? = null,
)

@Immutable
data class PlaybackUiState(
    val currentTrack: UiTrack? = null,
    val previousTrack: UiTrack? = null,
    val nextTrack: UiTrack? = null,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val queueTrackIds: List<Long> = emptyList(),
    val currentQueueIndex: Int = 0,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val audioQuality: AudioQualityUi? = null,
    val playbackError: String? = null,
    val bitPerfectStatus: BitPerfectAudioStatus = BitPerfectAudioStatus.Inactive,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val queueSource: PlaybackQueueSource? = null,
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
data class UiLyricWord(
    val startMs: Long,
    val endMs: Long?,
    val text: String,
)

@Immutable
data class UiLyricLine(
    val timestampMs: Long?,
    val text: String,
    val words: List<UiLyricWord> = emptyList(),
)

@Immutable
data class LyricsUiState(
    val trackId: Long? = null,
    val lines: List<UiLyricLine> = emptyList(),
    val isSynced: Boolean = false,
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
)

@Immutable
data class TrackInfoUiState(
    val trackId: Long? = null,
    val details: TrackFileDetails? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

@Immutable
data class UiStatusEvent(
    val id: Long,
    val message: String,
)

@Immutable
data class SonoUiState(
    val isPreferencesLoaded: Boolean = false,
    val musicTreeUri: String? = null,
    val tracks: List<UiTrack> = emptyList(),
    val tracksById: Map<Long, UiTrack> = emptyMap(),
    val tracksByAlbumKey: Map<String, List<UiTrack>> = emptyMap(),
    val tracksByArtistName: Map<String, List<UiTrack>> = emptyMap(),
    val albums: List<UiAlbum> = emptyList(),
    val artists: List<UiArtist> = emptyList(),
    val recentTrackIds: List<Long> = emptyList(),
    val recentTracks: List<UiTrack> = emptyList(),
    val playlists: List<UiPlaylist> = emptyList(),
    val playback: PlaybackUiState = PlaybackUiState(),
    val searchQueries: Map<SonoTopLevelTab, String> = emptyMap(),
    val songSortOrder: SongSortOrder = SongSortOrder.TITLE_ASC,
    val themePreferences: ThemePreferences = ThemePreferences(),
    val audioPreferences: AudioPreferences = AudioPreferences(),
    val lyricsPreferences: LyricsPreferences = LyricsPreferences(),
    val artistInfoPreferences: ArtistInfoPreferences = ArtistInfoPreferences(),
    val listeningPreferences: ListeningPreferences = ListeningPreferences(),
    val backupPreferences: BackupPreferences = BackupPreferences(),
    val artistInfoByName: Map<String, ArtistInfo> = emptyMap(),
    val loadingArtistNames: Set<String> = emptySet(),
    val lyrics: LyricsUiState = LyricsUiState(),
    val trackInfo: TrackInfoUiState = TrackInfoUiState(),
    val scanState: LibraryScanState = LibraryScanState(),
    val isRefreshingPlaylists: Boolean = false,
    val listeningEvents: List<ListeningEvent> = emptyList(),
    val homeListeningSummary: HomeListeningSummary = HomeListeningSummary(),
    val autoTimePlaylists: List<AutoTimePlaylist> = emptyList(),
    val castState: CastState = CastState(),
    val showCastSheet: Boolean = false,
) {
    val hasMusicFolder: Boolean
        get() = !musicTreeUri.isNullOrBlank()

    fun searchQueryFor(tab: SonoTopLevelTab): String = searchQueries[tab].orEmpty()

    fun tracksForAlbum(albumKey: String): List<UiTrack> {
        tracksByAlbumKey[albumKey]?.let { return it }
        val album = albums.find { it.albumKey == albumKey } ?: return emptyList()
        val byId = tracksById.ifEmpty { tracks.associateBy { it.id } }
        return album.trackIds.mapNotNull { byId[it] }
    }

    fun tracksForArtist(artistName: String): List<UiTrack> {
        tracksByArtistName[artistName]?.let { return it }
        val artist = artists.find { it.name == artistName } ?: return emptyList()
        val byId = tracksById.ifEmpty { tracks.associateBy { it.id } }
        return artist.trackIds.mapNotNull { byId[it] }
    }

    fun artistInfoFor(artistName: String): ArtistInfo? =
        artistInfoByName[artistName.trim().lowercase(Locale.ROOT)]

    fun isArtistInfoLoading(artistName: String): Boolean =
        artistName.trim().lowercase(Locale.ROOT) in loadingArtistNames

    fun resolveArtistName(name: String): String? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        return artists.find { it.name == clean }?.name
            ?: artists.find { it.name.equals(clean, ignoreCase = true) }?.name
    }

    fun resolveArtistNamesForTrack(track: UiTrack): List<String> {
        val fromTrackArtists = track.artists
            .mapNotNull(::resolveArtistName)
            .distinct()
        if (fromTrackArtists.isNotEmpty()) return fromTrackArtists

        val fromTrackIds = artists
            .filter { track.id in it.trackIds }
            .map { it.name }
            .distinct()
        if (fromTrackIds.isNotEmpty()) return fromTrackIds

        resolveArtistName(track.artist)?.let { return listOf(it) }

        return track.artist
            .split(',', ';')
            .mapNotNull(::resolveArtistName)
            .distinct()
    }

    fun resolveArtistNamesForAlbum(album: UiAlbum): List<String> {
        resolveArtistName(album.artist)?.let { return listOf(it) }
        return tracksForAlbum(album.albumKey)
            .flatMap(::resolveArtistNamesForTrack)
            .distinct()
    }

    fun resolveAlbumKeyForTrack(track: UiTrack): String? {
        if (track.albumKey.isNotBlank() && albums.any { it.albumKey == track.albumKey }) {
            return track.albumKey
        }
        return albums.find { track.id in it.trackIds }?.albumKey
    }
}

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    } else {
        "$minutes:${seconds.toString().padStart(2, '0')}"
    }
}

fun formatBitrateKbps(bitrateKbps: Int): String? =
    if (bitrateKbps > 0) "$bitrateKbps kb/s" else null

fun formatSampleRateKhz(sampleRateHz: Int): String? {
    if (sampleRateHz <= 0) return null
    return if (sampleRateHz % 1000 == 0) {
        "${sampleRateHz / 1000} kHz"
    } else {
        val roundedTenths = (sampleRateHz + 50) / 100
        val whole = roundedTenths / 10
        val tenth = roundedTenths % 10
        if (tenth == 0) "$whole kHz" else "$whole.$tenth kHz"
    }
}

fun AudioQualityUi.formattedDetails(): String {
    val parts = buildList {
        if (isLossless) {
            add("Lossless")
        } else if (!formatLabel.isNullOrBlank()) {
            add(formatLabel)
        }
        formatBitrateKbps(bitrateKbps)?.let(::add)
        formatSampleRateKhz(sampleRateHz)?.let(::add)
    }
    return parts.joinToString(separator = " · ")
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
            folderPath = "Electronic",
            trackNumber = 1,
            releaseYear = 2025,
            bitrateKbps = 980,
            sampleRateHz = 44_100,
            isLossless = true,
            formatLabel = "FLAC",
        ),
        UiTrack(
            id = 2L,
            title = "Soft Static",
            artist = "Nova Lines",
            album = "Orbital",
            durationMs = 198_000L, // 3:18
            artworkPalette = SonoArtworkPalettes.SoftStatic,
            folderPath = "Electronic",
            trackNumber = 2,
            releaseYear = 2025,
            bitrateKbps = 320,
            sampleRateHz = 44_100,
            isLossless = false,
            formatLabel = "MP3",
        ),
        UiTrack(
            id = 3L,
            title = "Low Tide",
            artist = "Marin Vale",
            album = "Harbor",
            durationMs = 248_000L, // 4:08
            artworkPalette = SonoArtworkPalettes.LowTide,
            folderPath = "Ambient",
            trackNumber = 1,
            releaseYear = 2024,
        ),
        UiTrack(
            id = 4L,
            title = "Passing Lights",
            artist = "June Arcade",
            album = "Afterglow",
            durationMs = 216_000L, // 3:36
            artworkPalette = SonoArtworkPalettes.PassingLights,
            folderPath = "Electronic",
            trackNumber = 1,
            releaseYear = 2023,
        ),
        UiTrack(
            id = 5L,
            title = "Night Bloom",
            artist = "Sable Hours",
            album = "Nocturne",
            durationMs = 252_000L, // 4:12
            artworkPalette = SonoArtworkPalettes.NightBloom,
            folderPath = "Nocturne",
            trackNumber = 1,
            releaseYear = 2025,
        ),
    )

    val albums: List<UiAlbum> = listOf(
        UiAlbum(
            albumKey = "orbital::nova lines",
            title = "Orbital",
            artist = "Nova Lines",
            releaseYear = 2025,
            trackIds = listOf(1L, 2L),
            artworkPalette = SonoArtworkPalettes.MidnightSignal,
        ),
        UiAlbum(
            albumKey = "harbor::marin vale",
            title = "Harbor",
            artist = "Marin Vale",
            releaseYear = 2024,
            trackIds = listOf(3L),
            artworkPalette = SonoArtworkPalettes.LowTide,
        ),
    )

    val artists: List<UiArtist> = listOf(
        UiArtist(
            name = "Nova Lines",
            albumCount = 1,
            trackIds = listOf(1L, 2L),
            artworkPalette = SonoArtworkPalettes.MidnightSignal,
        ),
        UiArtist(
            name = "Marin Vale",
            albumCount = 1,
            trackIds = listOf(3L),
            artworkPalette = SonoArtworkPalettes.LowTide,
        ),
    )

    val recentTrackIds: List<Long> = listOf(2L, 3L, 4L, 5L)

    private fun samplePlaylist(
        id: Long,
        name: String,
        trackIds: List<Long>,
        customCover: UiPlaylistCover? = null,
    ): UiPlaylist {
        val entries = trackIds.mapIndexedNotNull { index, trackId ->
            val track = tracks.find { it.id == trackId } ?: return@mapIndexedNotNull null
            UiPlaylistEntry(
                entryId = id * 100L + index,
                position = index,
                title = track.title,
                relativePath = "${track.artist} - ${track.title}.flac",
                track = track,
            )
        }
        return UiPlaylist(
            id = id,
            name = name,
            trackIds = trackIds,
            entries = entries,
            customCover = customCover,
        )
    }

    val playlists: List<UiPlaylist> = listOf(
        samplePlaylist(
            id = 1L,
            name = "Late Night",
            trackIds = listOf(1L, 2L, 5L),
            customCover = UiPlaylistCover.Icon("nightlight", "midnight"),
        ),
        samplePlaylist(
            id = 2L,
            name = "Deep Focus",
            trackIds = listOf(2L, 3L, 4L),
            customCover = UiPlaylistCover.Icon("headphones", "teal"),
        ),
        samplePlaylist(
            id = 3L,
            name = "Coastal Drive",
            trackIds = listOf(3L, 4L, 1L),
            customCover = UiPlaylistCover.Icon("directions_car", "warm"),
        ),
        samplePlaylist(
            id = 4L,
            name = "After Hours",
            trackIds = listOf(5L, 1L, 4L),
            customCover = UiPlaylistCover.Icon("local_cafe", "indigo"),
        ),
        samplePlaylist(
            id = 5L,
            name = "Ambient Flow",
            trackIds = listOf(2L, 5L, 3L),
            customCover = UiPlaylistCover.Icon("auto_awesome", "primary"),
        ),
        samplePlaylist(
            id = 6L,
            name = "Favorites",
            trackIds = listOf(1L, 3L, 5L),
            customCover = UiPlaylistCover.Icon("favorite", "error"),
        ),
    )

    val sampleSyncedLyrics: LyricsUiState = LyricsUiState(
        trackId = 1L,
        isSynced = true,
        isLoading = false,
        lines = listOf(
            UiLyricLine(
                timestampMs = 78_000L,
                text = "Signals fading out across the bay",
            ),
            UiLyricLine(
                timestampMs = 82_500L,
                text = "Hold the frequency until the dawn",
                words = listOf(
                    UiLyricWord(82_500L, 83_000L, "Hold "),
                    UiLyricWord(83_000L, 83_300L, "the "),
                    UiLyricWord(83_300L, 84_200L, "frequency "),
                    UiLyricWord(84_200L, 84_800L, "until "),
                    UiLyricWord(84_800L, 85_100L, "the "),
                    UiLyricWord(85_100L, 86_000L, "dawn"),
                ),
            ),
            UiLyricLine(
                timestampMs = 86_500L,
                text = "Every quiet echo pulls us home",
            ),
            UiLyricLine(
                timestampMs = 91_000L,
                text = "Drifting through the amber city glow",
            ),
        ),
    )

    val initialState: SonoUiState = SonoUiState(
        isPreferencesLoaded = true,
        musicTreeUri = "content://sample/music",
        tracks = tracks,
        albums = albums,
        artists = artists,
        recentTrackIds = recentTrackIds,
        playlists = playlists,
        playback = PlaybackUiState(
            currentTrack = tracks.first(),
            positionMs = 84_000L, // 1:24
            isPlaying = false,
            queueTrackIds = tracks.map { it.id },
            audioQuality = AudioQualityUi(
                isLossless = true,
                bitrateKbps = 980,
                sampleRateHz = 44_100,
                formatLabel = "FLAC",
            ),
        ),
    )
}
