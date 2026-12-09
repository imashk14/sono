package dev.imashk.sono.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import dev.imashk.sono.core.database.entity.PlaylistEntity
import dev.imashk.sono.core.database.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE ASC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE ASC")
    fun observeAllPlaylists(): Flow<List<PlaylistEntity>>
}
