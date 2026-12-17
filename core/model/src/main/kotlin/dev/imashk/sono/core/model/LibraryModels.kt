package dev.imashk.sono.core.model

data class Track(
    val id: Long,
    val relativePath: String,
    val documentUri: String,
    val folderPath: String,
    val title: String,
    val albumTitle: String,
    val albumArtist: String?,
    val albumKey: String,
    val artistsDisplay: String,
    val artists: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val trackNumber: Int,
    val discNumber: Int,
    val releaseYear: Int,
    val durationMs: Long,
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val hasEmbeddedArt: Boolean,
    val lastModified: Long,
    val fileSize: Long,
) {
    val fileExtension: String
        get() = relativePath.substringAfterLast('.', "").lowercase()

    val isLossless: Boolean
        get() = fileExtension in LOSSLESS_EXTENSIONS

    companion object {
        val LOSSLESS_EXTENSIONS: Set<String> = setOf(
            "flac",
            "wav",
            "alac",
            "aiff",
            "aif",
            "ape",
            "wv",
            "pcm",
            "dsf",
            "dff",
        )
    }
}

data class Album(
    val albumKey: String,
    val title: String,
    val albumArtist: String,
    val releaseYear: Int,
    val trackCount: Int,
    val artworkTrackUri: String?,
)

data class Artist(
    val id: Long,
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
)

data class Playlist(
    val id: Long,
    val relativePath: String,
    val documentUri: String,
    val name: String,
    val trackIds: List<Long> = emptyList(),
    val entries: List<PlaylistEntry> = emptyList(),
    val trackCount: Int,
    val unresolvedCount: Int,
    val lastModified: Long,
)

data class PlaylistEntry(
    val id: Long,
    val playlistId: Long,
    val position: Int,
    val rawRelativePath: String,
    val normalizedPath: String,
    val track: Track?,
    val extinfDurationSec: Int,
    val extinfTitle: String?,
)

data class AppBuildInfo(
    val versionName: String = "0.1.0",
)

enum class PlaybackQueueSourceType {
    LIBRARY,
    PLAYLIST,
    ALBUM,
    ARTIST,
    MIX,
    FOLDER,
    EXTERNAL,
}

data class PlaybackQueueSource(
    val type: PlaybackQueueSourceType,
    val name: String,
)

data class LibraryScanState(
    val isScanning: Boolean = false,
    val isAutomatic: Boolean = false,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val lastScanTimestampMs: Long? = null,
    val conflictFiles: List<String> = emptyList(),
    val errorMessage: String? = null,
    val requiresPermissionRegrant: Boolean = false,
)

data class ListeningEvent(
    val id: Long = 0,
    val trackId: Long?,
    val trackTitle: String,
    val artistName: String,
    val albumKey: String,
    val albumTitle: String,
    val playedAtMs: Long,
    val durationListenedMs: Long,
    val completed: Boolean,
    val genres: List<String> = emptyList(),
    val playlistId: Long? = null,
    val playlistName: String? = null,
)

data class TrackFileDetails(
    val trackId: Long,
    val relativePath: String,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val formatLabel: String,
    val isLossless: Boolean,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val channels: Int,
    val title: String,
    val artists: String,
    val album: String,
    val albumArtist: String,
    val genres: String,
    val year: String,
    val trackNumber: String,
    val discNumber: String,
    val comment: String,
)

data class TrackMetadataEdit(
    val title: String,
    val artists: String,
    val album: String,
    val albumArtist: String,
    val genres: String,
    val year: String,
    val trackNumber: String,
    val discNumber: String,
    val comment: String,
)

enum class ArtistInfoStatus {
    NOT_FETCHED,
    LOADING,
    FOUND,
    NOT_FOUND,
    ERROR,
}

data class ArtistInfo(
    val artistName: String,
    val mbid: String? = null,
    val imageFilePath: String? = null,
    val bio: String? = null,
    val artistType: String? = null,
    val origin: String? = null,
    val activeYears: String? = null,
    val genres: List<String> = emptyList(),
    val wikipediaUrl: String? = null,
    val status: ArtistInfoStatus = ArtistInfoStatus.NOT_FETCHED,
    val fetchedAtMs: Long = 0L,
)


