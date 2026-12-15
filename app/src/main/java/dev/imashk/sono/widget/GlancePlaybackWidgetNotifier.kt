package dev.imashk.sono.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.imashk.sono.R
import dev.imashk.sono.core.media.PlaybackWidgetNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "GlanceWidgetNotifier"

@Singleton
class GlancePlaybackWidgetNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val artworkCache: WidgetArtworkCache,
) : PlaybackWidgetNotifier {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var updateJob: Job? = null

    fun resetStalePlayingState() {
        if (updateJob != null) return
        updateJob = scope.launch {
            try {
                val glanceIds = GlanceAppWidgetManager(context)
                    .getGlanceIds(SonoPlayerWidget::class.java)
                if (glanceIds.isEmpty()) return@launch

                val revision = System.currentTimeMillis()
                var changed = false
                for (glanceId in glanceIds) {
                    updateAppWidgetState(context, glanceId) { prefs ->
                        if (prefs[SonoWidgetStateKeys.IS_PLAYING] == true) {
                            prefs[SonoWidgetStateKeys.IS_PLAYING] = false
                            prefs[SonoWidgetStateKeys.REVISION] = revision
                            changed = true
                        }
                    }
                }
                if (changed) {
                    SonoPlayerWidget().updateAll(context)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to reset stale widget playing state on cold start", t)
            }
        }
    }

    override fun notifyPlaybackChanged(
        trackId: Long?,
        title: String?,
        artist: String?,
        isPlaying: Boolean,
    ) {
        updateJob?.cancel()
        updateJob = scope.launch {
            try {
                val glanceIds = GlanceAppWidgetManager(context)
                    .getGlanceIds(SonoPlayerWidget::class.java)
                if (glanceIds.isEmpty()) return@launch

                artworkCache.getOrLoad(trackId)

                val revision = System.currentTimeMillis()
                val widget = SonoPlayerWidget()
                val resolvedTitle = title ?: context.getString(R.string.app_name)
                val resolvedArtist = artist ?: context.getString(R.string.widget_default_subtitle)
                for (glanceId in glanceIds) {
                    updateAppWidgetState(context, glanceId) { prefs ->
                        if (trackId != null) {
                            prefs[SonoWidgetStateKeys.TRACK_ID] = trackId
                        } else {
                            prefs.remove(SonoWidgetStateKeys.TRACK_ID)
                        }
                        prefs[SonoWidgetStateKeys.TITLE] = resolvedTitle
                        prefs[SonoWidgetStateKeys.ARTIST] = resolvedArtist
                        prefs[SonoWidgetStateKeys.IS_PLAYING] = isPlaying
                        prefs[SonoWidgetStateKeys.REVISION] = revision
                    }
                }
                widget.updateAll(context)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to update widget playback state for trackId=$trackId", t)
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class WidgetModule {

    @Binds
    @Singleton
    abstract fun bindPlaybackWidgetNotifier(
        impl: GlancePlaybackWidgetNotifier,
    ): PlaybackWidgetNotifier
}
