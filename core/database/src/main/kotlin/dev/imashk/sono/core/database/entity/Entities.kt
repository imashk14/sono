package dev.imashk.sono.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["relative_path"], unique = true),
        Index(value = ["folder_path"]),
        Index(value = ["album_key"]),
    ],
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "relative_path")
    val relativePath: String,
    @ColumnInfo(name = "document_uri")
    val documentUri: String,
    @ColumnInfo(name = "folder_path")
    val folderPath: String,
    @ColumnInfo(name = "last_modified")
    val lastModified: Long,
    @ColumnInfo(name = "file_size")
    val fileSize: Long,
    val title: String,
    @ColumnInfo(name = "album_title")
    val albumTitle: String,
    @ColumnInfo(name = "album_artist")
    val albumArtist: String?,
    @ColumnInfo(name = "album_key")
    val albumKey: String,
    @ColumnInfo(name = "artists_display")
    val artistsDisplay: String,
    @ColumnInfo(name = "track_number")
    val trackNumber: Int,
    @ColumnInfo(name = "disc_number")
    val discNumber: Int,
    @ColumnInfo(name = "release_year")
    val releaseYear: Int,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "bitrate_kbps", defaultValue = "0")
    val bitrateKbps: Int = 0,
    @ColumnInfo(name = "sample_rate_hz", defaultValue = "0")
    val sampleRateHz: Int = 0,
    @ColumnInfo(name = "has_embedded_art")
    val hasEmbeddedArt: Boolean,
)

@Entity(
    tableName = "artists",
    indices = [Index(value = ["name"], unique = true)],
)
data class ArtistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
)

enum class ArtistRole {
    TRACK_ARTIST,
    ALBUM_ARTIST,
}

@Entity(
    tableName = "track_artist_cross_ref",
    primaryKeys = ["track_id", "artist_id", "role"],
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ArtistEntity::class,
            parentColumns = ["id"],
            childColumns = ["artist_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["track_id"]),
        Index(value = ["artist_id"]),
    ],
)
data class TrackArtistCrossRef(
    @ColumnInfo(name = "track_id")
    val trackId: Long,
    @ColumnInfo(name = "artist_id")
    val artistId: Long,
    val role: ArtistRole,
    val position: Int,
)

@Entity(
    tableName = "genres",
    indices = [Index(value = ["name"], unique = true)],
)
data class GenreEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "track_genre_cross_ref",
    primaryKeys = ["track_id", "genre_id"],
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = GenreEntity::class,
            parentColumns = ["id"],
            childColumns = ["genre_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["track_id"]),
        Index(value = ["genre_id"]),
    ],
)
data class TrackGenreCrossRef(
    @ColumnInfo(name = "track_id")
    val trackId: Long,
    @ColumnInfo(name = "genre_id")
    val genreId: Long,
)

@Entity(
    tableName = "playlists",
    indices = [Index(value = ["relative_path"], unique = true)],
)
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "relative_path")
    val relativePath: String,
    @ColumnInfo(name = "document_uri")
    val documentUri: String,
    val name: String,
    @ColumnInfo(name = "last_modified")
    val lastModified: Long,
    @ColumnInfo(name = "file_size")
    val fileSize: Long,
    @ColumnInfo(name = "content_hash")
    val contentHash: String,
)

@Entity(
    tableName = "playlist_entries",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlist_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["playlist_id", "position"]),
        Index(value = ["normalized_path"]),
        Index(value = ["track_id"]),
    ],
)
data class PlaylistEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "playlist_id")
    val playlistId: Long,
    val position: Int,
    @ColumnInfo(name = "raw_relative_path")
    val rawRelativePath: String,
    @ColumnInfo(name = "normalized_path")
    val normalizedPath: String,
    @ColumnInfo(name = "track_id")
    val trackId: Long?,
    @ColumnInfo(name = "extinf_duration_sec")
    val extinfDurationSec: Int,
    @ColumnInfo(name = "extinf_title")
    val extinfTitle: String?,
)

@Entity(
    tableName = "listening_events",
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlist_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["played_at_ms"]),
        Index(value = ["track_id"]),
        Index(value = ["playlist_id"]),
    ],
)
data class ListeningEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "track_id")
    val trackId: Long?,
    @ColumnInfo(name = "track_title")
    val trackTitle: String,
    @ColumnInfo(name = "artist_name")
    val artistName: String,
    @ColumnInfo(name = "album_key")
    val albumKey: String,
    @ColumnInfo(name = "album_title")
    val albumTitle: String,
    @ColumnInfo(name = "played_at_ms")
    val playedAtMs: Long,
    @ColumnInfo(name = "duration_listened_ms")
    val durationListenedMs: Long,
    val completed: Boolean,
    @ColumnInfo(name = "genre_names")
    val genreNames: String = "",
    @ColumnInfo(name = "playlist_id")
    val playlistId: Long? = null,
    @ColumnInfo(name = "playlist_name")
    val playlistName: String? = null,
)

@Entity(tableName = "artist_metadata")
data class ArtistMetadataEntity(
    @PrimaryKey
    @ColumnInfo(name = "artist_name")
    val artistName: String,
    val mbid: String? = null,
    @ColumnInfo(name = "image_file_path")
    val imageFilePath: String? = null,
    val bio: String? = null,
    @ColumnInfo(name = "artist_type")
    val artistType: String? = null,
    val origin: String? = null,
    @ColumnInfo(name = "active_years")
    val activeYears: String? = null,
    val genres: String = "",
    @ColumnInfo(name = "wikipedia_url")
    val wikipediaUrl: String? = null,
    val status: String,
    @ColumnInfo(name = "fetched_at_ms")
    val fetchedAtMs: Long,
)


