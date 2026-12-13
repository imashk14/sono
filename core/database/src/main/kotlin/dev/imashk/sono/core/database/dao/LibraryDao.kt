package dev.imashk.sono.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Junction
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import dev.imashk.sono.core.database.entity.ArtistEntity
import dev.imashk.sono.core.database.entity.ArtistRole
import dev.imashk.sono.core.database.entity.GenreEntity
import dev.imashk.sono.core.database.entity.ListeningEventEntity
import dev.imashk.sono.core.database.entity.PlaylistEntity
import dev.imashk.sono.core.database.entity.PlaylistEntryEntity
import dev.imashk.sono.core.database.entity.TrackArtistCrossRef
import dev.imashk.sono.core.database.entity.TrackEntity
import dev.imashk.sono.core.database.entity.TrackGenreCrossRef
import kotlinx.coroutines.flow.Flow

data class TrackCacheKey(
    val id: Long,
    @ColumnInfo(name = "relative_path")
    val relativePath: String,
    @ColumnInfo(name = "document_uri")
    val documentUri: String,
    @ColumnInfo(name = "last_modified")
    val lastModified: Long,
    @ColumnInfo(name = "file_size")
    val fileSize: Long,
)

data class TrackPathLookup(
    val id: Long,
    @ColumnInfo(name = "relative_path")
    val relativePath: String,
)

data class TrackBackupLookup(
    val id: Long,
    @ColumnInfo(name = "relative_path")
    val relativePath: String,
    val title: String,
    @ColumnInfo(name = "album_title")
    val albumTitle: String,
    @ColumnInfo(name = "album_key")
    val albumKey: String,
    @ColumnInfo(name = "artists_display")
    val artistsDisplay: String,
    @ColumnInfo(name = "track_number")
    val trackNumber: Int = 0,
    @ColumnInfo(name = "disc_number")
    val discNumber: Int = 0,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long = 0L,
    @ColumnInfo(name = "file_size")
    val fileSize: Long = 0L,
)

data class PlaylistBackupLookup(
    val id: Long,
    @ColumnInfo(name = "relative_path")
    val relativePath: String,
    val name: String,
)

data class PlaylistCacheKey(
    val id: Long,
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

data class TrackWithRelations(
    @Embedded
    val track: TrackEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = TrackArtistCrossRef::class,
            parentColumn = "track_id",
            entityColumn = "artist_id",
        ),
    )
    val artists: List<ArtistEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = TrackGenreCrossRef::class,
            parentColumn = "track_id",
            entityColumn = "genre_id",
        ),
    )
    val genres: List<GenreEntity>,
)

data class PlaylistWithEntries(
    @Embedded
    val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "playlist_id",
    )
    val entries: List<PlaylistEntryEntity>,
)

data class TrackUpsertPayload(
    val entity: TrackEntity,
    val trackArtists: List<String>,
    val albumArtists: List<String>,
    val genres: List<String>,
)

data class PlaylistUpsertPayload(
    val entity: PlaylistEntity,
    val entries: List<PlaylistEntryEntity>,
)

data class PlaylistMetadataUpdate(
    val id: Long,
    val documentUri: String,
    val name: String,
    val lastModified: Long,
    val fileSize: Long,
)

@Dao
interface LibraryDao {

    @Transaction
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracksWithRelations(): Flow<List<TrackWithRelations>>

    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE ASC")
    fun observeAllPlaylists(): Flow<List<PlaylistEntity>>

    @Transaction
    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE ASC")
    fun observeAllPlaylistsWithEntries(): Flow<List<PlaylistWithEntries>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Query("SELECT * FROM playlist_entries WHERE playlist_id = :playlistId ORDER BY position ASC")
    suspend fun getPlaylistEntries(playlistId: Long): List<PlaylistEntryEntity>

    @Query("SELECT * FROM playlist_entries")
    suspend fun getAllPlaylistEntries(): List<PlaylistEntryEntity>

    @Query("SELECT id, relative_path, document_uri, name, last_modified, file_size, content_hash FROM playlists")
    suspend fun getAllPlaylistCacheKeys(): List<PlaylistCacheKey>

    @Query("SELECT id, relative_path FROM tracks")
    suspend fun getAllTrackPathLookups(): List<TrackPathLookup>

    @Query("SELECT COUNT(*) FROM tracks")
    fun observeTrackCount(): Flow<Int>

    @Query("SELECT id, relative_path, document_uri, last_modified, file_size FROM tracks")
    suspend fun getAllTrackCacheKeys(): List<TrackCacheKey>

    @Query("UPDATE tracks SET document_uri = :documentUri WHERE id = :id")
    suspend fun updateTrackDocumentUri(id: Long, documentUri: String)

    @Query("UPDATE tracks SET bitrate_kbps = :bitrateKbps, sample_rate_hz = :sampleRateHz WHERE id = :id")
    suspend fun updateTrackAudioProperties(id: Long, bitrateKbps: Int, sampleRateHz: Int)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTrack(track: TrackEntity): Long

    @Update
    suspend fun updateTrack(track: TrackEntity)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteTracksByIds(ids: List<Long>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArtistIgnore(artist: ArtistEntity): Long

    @Query("SELECT id FROM artists WHERE name = :name LIMIT 1")
    suspend fun findArtistIdByName(name: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackArtistCrossRefs(refs: List<TrackArtistCrossRef>)

    @Query("DELETE FROM track_artist_cross_ref WHERE track_id = :trackId")
    suspend fun deleteArtistRefsForTrack(trackId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGenreIgnore(genre: GenreEntity): Long

    @Query("SELECT id FROM genres WHERE name = :name LIMIT 1")
    suspend fun findGenreIdByName(name: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackGenreCrossRefs(refs: List<TrackGenreCrossRef>)

    @Query("DELETE FROM track_genre_cross_ref WHERE track_id = :trackId")
    suspend fun deleteGenreRefsForTrack(trackId: Long)

    @Query("DELETE FROM artists WHERE id NOT IN (SELECT DISTINCT artist_id FROM track_artist_cross_ref)")
    suspend fun pruneOrphanArtists()

    @Query("DELETE FROM genres WHERE id NOT IN (SELECT DISTINCT genre_id FROM track_genre_cross_ref)")
    suspend fun pruneOrphanGenres()

    @Transaction
    suspend fun applyTrackSync(
        upserts: List<TrackUpsertPayload>,
        uriUpdates: Map<Long, String>,
        deleteIds: List<Long>,
    ) {
        for ((id, uri) in uriUpdates) {
            updateTrackDocumentUri(id = id, documentUri = uri)
        }

        for (payload in upserts) {
            val trackId = if (payload.entity.id == 0L) {
                insertTrack(payload.entity)
            } else {
                updateTrack(payload.entity)
                deleteArtistRefsForTrack(payload.entity.id)
                deleteGenreRefsForTrack(payload.entity.id)
                payload.entity.id
            }

            val artistRefs = buildList {
                payload.trackArtists.distinct().forEachIndexed { index, name ->
                    val artistId = resolveArtistId(name)
                    add(
                        TrackArtistCrossRef(
                            trackId = trackId,
                            artistId = artistId,
                            role = ArtistRole.TRACK_ARTIST,
                            position = index,
                        ),
                    )
                }
                payload.albumArtists.distinct().forEachIndexed { index, name ->
                    val artistId = resolveArtistId(name)
                    add(
                        TrackArtistCrossRef(
                            trackId = trackId,
                            artistId = artistId,
                            role = ArtistRole.ALBUM_ARTIST,
                            position = index,
                        ),
                    )
                }
            }
            if (artistRefs.isNotEmpty()) {
                insertTrackArtistCrossRefs(artistRefs)
            }

            val genreRefs = payload.genres.distinct().map { name ->
                val genreId = resolveGenreId(name)
                TrackGenreCrossRef(
                    trackId = trackId,
                    genreId = genreId,
                )
            }
            if (genreRefs.isNotEmpty()) {
                insertTrackGenreCrossRefs(genreRefs)
            }
        }

        if (deleteIds.isNotEmpty()) {
            deleteIds.chunked(500).forEach { batch ->
                deleteTracksByIds(batch)
            }
        }

        if (upserts.isNotEmpty() || deleteIds.isNotEmpty()) {
            pruneOrphanArtists()
            pruneOrphanGenres()
        }
    }

    private suspend fun resolveArtistId(name: String): Long {
        val insertedId = insertArtistIgnore(ArtistEntity(name = name))
        return if (insertedId != -1L) insertedId else checkNotNull(findArtistIdByName(name))
    }

    private suspend fun resolveGenreId(name: String): Long {
        val insertedId = insertGenreIgnore(GenreEntity(name = name))
        return if (insertedId != -1L) insertedId else checkNotNull(findGenreIdByName(name))
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Update
    suspend fun updatePlaylist(playlist: PlaylistEntity)

    @Query("UPDATE playlists SET document_uri = :documentUri, name = :name, last_modified = :lastModified, file_size = :fileSize WHERE id = :id")
    suspend fun updatePlaylistMetadata(
        id: Long,
        documentUri: String,
        name: String,
        lastModified: Long,
        fileSize: Long,
    )

    @Query("DELETE FROM playlists WHERE id IN (:ids)")
    suspend fun deletePlaylistsByIds(ids: List<Long>)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistEntries(entries: List<PlaylistEntryEntity>)

    @Query("DELETE FROM playlist_entries WHERE playlist_id = :playlistId")
    suspend fun deleteEntriesForPlaylist(playlistId: Long)

    @Query("UPDATE playlist_entries SET track_id = :trackId WHERE id = :entryId")
    suspend fun updatePlaylistEntryTrackId(entryId: Long, trackId: Long?)

    @Transaction
    suspend fun applyPlaylistSync(
        upserts: List<PlaylistUpsertPayload>,
        metadataUpdates: List<PlaylistMetadataUpdate>,
        deleteIds: List<Long>,
    ) {
        for (update in metadataUpdates) {
            updatePlaylistMetadata(
                id = update.id,
                documentUri = update.documentUri,
                name = update.name,
                lastModified = update.lastModified,
                fileSize = update.fileSize,
            )
        }

        for (payload in upserts) {
            replacePlaylistState(
                playlist = payload.entity,
                entries = payload.entries,
            )
        }

        if (deleteIds.isNotEmpty()) {
            deleteIds.chunked(500).forEach { batch ->
                deletePlaylistsByIds(batch)
            }
        }
    }

    @Transaction
    suspend fun replacePlaylistState(
        playlist: PlaylistEntity,
        entries: List<PlaylistEntryEntity>,
    ): Long {
        val playlistId = if (playlist.id == 0L) {
            insertPlaylist(playlist)
        } else {
            updatePlaylist(playlist)
            deleteEntriesForPlaylist(playlist.id)
            playlist.id
        }

        if (entries.isNotEmpty()) {
            insertPlaylistEntries(
                entries.mapIndexed { index, entry ->
                    entry.copy(
                        id = 0L,
                        playlistId = playlistId,
                        position = index,
                    )
                },
            )
        }
        return playlistId
    }

    @Transaction
    suspend fun applyEntryTrackRelinks(relinks: Map<Long, Long?>) {
        for ((entryId, trackId) in relinks) {
            updatePlaylistEntryTrackId(entryId = entryId, trackId = trackId)
        }
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertListeningEvent(event: ListeningEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertListeningEvents(events: List<ListeningEventEntity>)

    @Query("SELECT * FROM listening_events ORDER BY played_at_ms DESC")
    fun observeAllListeningEvents(): Flow<List<ListeningEventEntity>>

    @Query("SELECT * FROM listening_events ORDER BY played_at_ms DESC")
    suspend fun getAllListeningEvents(): List<ListeningEventEntity>

    @Query("SELECT COUNT(*) FROM listening_events")
    suspend fun getListeningEventCount(): Int

    @Query("UPDATE listening_events SET track_id = :trackId WHERE id = :eventId")
    suspend fun updateListeningEventTrackId(eventId: Long, trackId: Long)

    @Query("UPDATE listening_events SET playlist_id = :playlistId WHERE id = :eventId")
    suspend fun updateListeningEventPlaylistId(eventId: Long, playlistId: Long)

    @Query("SELECT id, relative_path, title, album_title, album_key, artists_display, track_number, disc_number, duration_ms, file_size FROM tracks")
    suspend fun getAllTrackBackupLookups(): List<TrackBackupLookup>

    @Query("SELECT id, relative_path, name FROM playlists")
    suspend fun getAllPlaylistBackupLookups(): List<PlaylistBackupLookup>

    @Transaction
    suspend fun applyListeningBackupImport(
        newEvents: List<ListeningEventEntity>,
        trackRelinks: Map<Long, Long>,
        playlistRelinks: Map<Long, Long>,
    ) {
        val validTrackIds = getAllTrackPathLookups().mapTo(HashSet()) { it.id }
        val validPlaylistIds = getAllPlaylistCacheKeys().mapTo(HashSet()) { it.id }

        if (newEvents.isNotEmpty()) {
            val sanitized = newEvents.map { event ->
                event.copy(
                    id = 0L,
                    trackId = event.trackId?.takeIf { it in validTrackIds },
                    playlistId = event.playlistId?.takeIf { it in validPlaylistIds },
                )
            }
            sanitized.chunked(500).forEach { batch ->
                insertListeningEvents(batch)
            }
        }

        for ((eventId, trackId) in trackRelinks) {
            if (trackId in validTrackIds) {
                updateListeningEventTrackId(eventId = eventId, trackId = trackId)
            }
        }
        for ((eventId, playlistId) in playlistRelinks) {
            if (playlistId in validPlaylistIds) {
                updateListeningEventPlaylistId(eventId = eventId, playlistId = playlistId)
            }
        }
    }

    @Query("DELETE FROM listening_events")
    suspend fun clearListeningEvents()
}
