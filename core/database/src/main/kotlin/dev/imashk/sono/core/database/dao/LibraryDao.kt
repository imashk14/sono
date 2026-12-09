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
import dev.imashk.sono.core.database.entity.PlaylistEntity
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

data class TrackUpsertPayload(
    val entity: TrackEntity,
    val trackArtists: List<String>,
    val albumArtists: List<String>,
    val genres: List<String>,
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

    @Query("SELECT COUNT(*) FROM tracks")
    fun observeTrackCount(): Flow<Int>

    @Query("SELECT id, relative_path, document_uri, last_modified, file_size FROM tracks")
    suspend fun getAllTrackCacheKeys(): List<TrackCacheKey>

    @Query("UPDATE tracks SET document_uri = :documentUri WHERE id = :id")
    suspend fun updateTrackDocumentUri(id: Long, documentUri: String)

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
}
