package dev.imashk.sono.core.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sono_preferences",
)

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

enum class SongSortOrder(val label: String) {
    TITLE_ASC("Title (A–Z)"),
    ARTIST_ASC("Artist (A–Z)"),
    ALBUM_ASC("Album (A–Z)"),
    YEAR_DESC("Year (Newest)"),
    RECENTLY_MODIFIED("Recently Modified"),
}

data class ThemePreferences(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val albumDynamicColor: Boolean = true,
    val amoledBlack: Boolean = false,
)

data class AudioPreferences(
    val bitPerfectUsbAudio: Boolean = false,
    val audioOffloadEnabled: Boolean = true,
)

data class LyricsPreferences(
    val autoFetchLyrics: Boolean = true,
)

data class ListeningPreferences(
    val trackListeningStats: Boolean = true,
    val autoMixesEnabled: Boolean = true,
)

data class BackupPreferences(
    val autoBackupEnabled: Boolean = true,
    val lastBackupTimestampMs: Long? = null,
    val lastBackupEventCount: Int = 0,
)

data class PersistedPlaybackState(
    val queueTrackIds: List<Long> = emptyList(),
    val currentTrackId: Long? = null,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
)

internal object TrackIdListCodec {
    fun encode(ids: List<Long>): String = ids.joinToString(",")

    fun decode(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',')
            .mapNotNull { token -> token.trim().toLongOrNull() }
    }
}

@Singleton
class UserPreferencesRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private object Keys {
        val MUSIC_TREE_URI = stringPreferencesKey("music_tree_uri")
        val LAST_SCAN_TIMESTAMP_MS = longPreferencesKey("last_scan_timestamp_ms")
        val QUEUE_TRACK_IDS = stringPreferencesKey("queue_track_ids")
        val CURRENT_TRACK_ID = longPreferencesKey("current_track_id")
        val PLAYBACK_POSITION_MS = longPreferencesKey("playback_position_ms")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
        val RECENT_TRACK_IDS = stringPreferencesKey("recent_track_ids")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ALBUM_DYNAMIC_COLOR = booleanPreferencesKey("album_dynamic_color")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val SONG_SORT_ORDER = stringPreferencesKey("song_sort_order")
        val BIT_PERFECT_USB_AUDIO = booleanPreferencesKey("bit_perfect_usb_audio")
        val AUDIO_OFFLOAD_ENABLED = booleanPreferencesKey("audio_offload_enabled")
        val AUTO_FETCH_LYRICS = booleanPreferencesKey("auto_fetch_lyrics")
        val TRACK_LISTENING_STATS = booleanPreferencesKey("track_listening_stats")
        val AUTO_MIXES_ENABLED = booleanPreferencesKey("auto_mixes_enabled")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val LAST_BACKUP_TIMESTAMP_MS = longPreferencesKey("last_backup_timestamp_ms")
        val LAST_BACKUP_EVENT_COUNT = intPreferencesKey("last_backup_event_count")
        val LAST_SYNCED_BACKUP_MODIFIED_MS = longPreferencesKey("last_synced_backup_modified_ms")
        val PLAYLIST_COVERS_JSON = stringPreferencesKey("playlist_covers_json")
    }

    val musicTreeUri: Flow<String?> = context.userPreferencesDataStore.data.map { prefs ->
        prefs[Keys.MUSIC_TREE_URI]
    }

    val lastScanTimestampMs: Flow<Long?> = context.userPreferencesDataStore.data.map { prefs ->
        prefs[Keys.LAST_SCAN_TIMESTAMP_MS]
    }

    val recentTrackIds: Flow<List<Long>> = context.userPreferencesDataStore.data.map { prefs ->
        TrackIdListCodec.decode(prefs[Keys.RECENT_TRACK_IDS])
    }

    val persistedPlaybackState: Flow<PersistedPlaybackState> = context.userPreferencesDataStore.data.map { prefs ->
        PersistedPlaybackState(
            queueTrackIds = TrackIdListCodec.decode(prefs[Keys.QUEUE_TRACK_IDS]),
            currentTrackId = prefs[Keys.CURRENT_TRACK_ID],
            positionMs = prefs[Keys.PLAYBACK_POSITION_MS] ?: 0L,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            repeatMode = prefs[Keys.REPEAT_MODE] ?: 0,
        )
    }

    val themePreferences: Flow<ThemePreferences> = context.userPreferencesDataStore.data.map { prefs ->
        val mode = prefs[Keys.THEME_MODE]?.let { raw ->
            AppThemeMode.entries.find { it.name == raw }
        } ?: AppThemeMode.SYSTEM
        ThemePreferences(
            themeMode = mode,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            albumDynamicColor = prefs[Keys.ALBUM_DYNAMIC_COLOR] ?: true,
            amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
        )
    }

    val audioPreferences: Flow<AudioPreferences> = context.userPreferencesDataStore.data.map { prefs ->
        AudioPreferences(
            bitPerfectUsbAudio = prefs[Keys.BIT_PERFECT_USB_AUDIO] ?: false,
            audioOffloadEnabled = prefs[Keys.AUDIO_OFFLOAD_ENABLED] ?: true,
        )
    }

    val lyricsPreferences: Flow<LyricsPreferences> = context.userPreferencesDataStore.data.map { prefs ->
        LyricsPreferences(
            autoFetchLyrics = prefs[Keys.AUTO_FETCH_LYRICS] ?: true,
        )
    }

    val listeningPreferences: Flow<ListeningPreferences> = context.userPreferencesDataStore.data.map { prefs ->
        ListeningPreferences(
            trackListeningStats = prefs[Keys.TRACK_LISTENING_STATS] ?: true,
            autoMixesEnabled = prefs[Keys.AUTO_MIXES_ENABLED] ?: true,
        )
    }

    val backupPreferences: Flow<BackupPreferences> = context.userPreferencesDataStore.data.map { prefs ->
        BackupPreferences(
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: true,
            lastBackupTimestampMs = prefs[Keys.LAST_BACKUP_TIMESTAMP_MS],
            lastBackupEventCount = prefs[Keys.LAST_BACKUP_EVENT_COUNT] ?: 0,
        )
    }

    val lastSyncedBackupModifiedMs: Flow<Long?> = context.userPreferencesDataStore.data.map { prefs ->
        prefs[Keys.LAST_SYNCED_BACKUP_MODIFIED_MS]
    }

    val songSortOrder: Flow<SongSortOrder> = context.userPreferencesDataStore.data.map { prefs ->
        prefs[Keys.SONG_SORT_ORDER]?.let { raw ->
            SongSortOrder.entries.find { it.name == raw }
        } ?: SongSortOrder.TITLE_ASC
    }

    val playlistCoversJson: Flow<String?> = context.userPreferencesDataStore.data.map { prefs ->
        prefs[Keys.PLAYLIST_COVERS_JSON]
    }

    suspend fun setMusicTreeUri(uri: String?) {
        context.userPreferencesDataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(Keys.MUSIC_TREE_URI)
            } else {
                prefs[Keys.MUSIC_TREE_URI] = uri
            }
        }
    }

    suspend fun setLastScanTimestampMs(timestampMs: Long) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.LAST_SCAN_TIMESTAMP_MS] = timestampMs
        }
    }

    suspend fun saveRecentTrackIds(ids: List<Long>) {
        context.userPreferencesDataStore.edit { prefs ->
            if (ids.isEmpty()) {
                prefs.remove(Keys.RECENT_TRACK_IDS)
            } else {
                prefs[Keys.RECENT_TRACK_IDS] = TrackIdListCodec.encode(ids)
            }
        }
    }

    suspend fun savePlaybackState(state: PersistedPlaybackState) {
        context.userPreferencesDataStore.edit { prefs ->
            if (state.queueTrackIds.isEmpty()) {
                prefs.remove(Keys.QUEUE_TRACK_IDS)
            } else {
                prefs[Keys.QUEUE_TRACK_IDS] = TrackIdListCodec.encode(state.queueTrackIds)
            }
            val currentId = state.currentTrackId
            if (currentId == null) {
                prefs.remove(Keys.CURRENT_TRACK_ID)
            } else {
                prefs[Keys.CURRENT_TRACK_ID] = currentId
            }
            prefs[Keys.PLAYBACK_POSITION_MS] = state.positionMs.coerceAtLeast(0L)
            prefs[Keys.SHUFFLE_ENABLED] = state.shuffleEnabled
            prefs[Keys.REPEAT_MODE] = state.repeatMode
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun setAlbumDynamicColor(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.ALBUM_DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.AMOLED_BLACK] = enabled
        }
    }

    suspend fun setBitPerfectUsbAudio(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.BIT_PERFECT_USB_AUDIO] = enabled
        }
    }

    suspend fun setAudioOffloadEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.AUDIO_OFFLOAD_ENABLED] = enabled
        }
    }

    suspend fun setAutoFetchLyrics(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.AUTO_FETCH_LYRICS] = enabled
        }
    }

    suspend fun setTrackListeningStats(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.TRACK_LISTENING_STATS] = enabled
        }
    }

    suspend fun setAutoMixesEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.AUTO_MIXES_ENABLED] = enabled
        }
    }

    suspend fun setSongSortOrder(order: SongSortOrder) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.SONG_SORT_ORDER] = order.name
        }
    }

    suspend fun setAutoBackupEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.AUTO_BACKUP_ENABLED] = enabled
        }
    }

    suspend fun recordBackupMetadata(
        timestampMs: Long,
        eventCount: Int,
        syncedDiskModifiedMs: Long? = null,
    ) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.LAST_BACKUP_TIMESTAMP_MS] = timestampMs
            prefs[Keys.LAST_BACKUP_EVENT_COUNT] = eventCount.coerceAtLeast(0)
            if (syncedDiskModifiedMs != null) {
                prefs[Keys.LAST_SYNCED_BACKUP_MODIFIED_MS] = syncedDiskModifiedMs
            }
        }
    }

    suspend fun setLastSyncedBackupModifiedMs(modifiedMs: Long) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNCED_BACKUP_MODIFIED_MS] = modifiedMs
        }
    }

    suspend fun updatePlaylistCoversJson(transform: (String?) -> String?) {
        context.userPreferencesDataStore.edit { prefs ->
            val updated = transform(prefs[Keys.PLAYLIST_COVERS_JSON])
            if (updated.isNullOrBlank()) {
                prefs.remove(Keys.PLAYLIST_COVERS_JSON)
            } else {
                prefs[Keys.PLAYLIST_COVERS_JSON] = updated
            }
        }
    }
}
