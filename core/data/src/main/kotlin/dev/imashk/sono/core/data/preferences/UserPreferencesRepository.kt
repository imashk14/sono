package dev.imashk.sono.core.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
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

@Singleton
class UserPreferencesRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private object Keys {
        val MUSIC_TREE_URI = stringPreferencesKey("music_tree_uri")
        val LAST_SCAN_TIMESTAMP_MS = longPreferencesKey("last_scan_timestamp_ms")
    }

    val musicTreeUri: Flow<String?> = context.userPreferencesDataStore.data.map { prefs ->
        prefs[Keys.MUSIC_TREE_URI]
    }

    val lastScanTimestampMs: Flow<Long?> = context.userPreferencesDataStore.data.map { prefs ->
        prefs[Keys.LAST_SCAN_TIMESTAMP_MS]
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
}
