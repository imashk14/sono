package dev.imashk.sono.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.imashk.sono.core.media.PlaybackWidgetNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GlancePlaybackWidgetNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val artworkCache: WidgetArtworkCache,
) : PlaybackWidgetNotifier {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var updateJob: Job? = null

    override fun notifyPlaybackChanged(
        trackId: Long?,
        title: String?,
        artist: String?,
        isPlaying: Boolean,
    ) {
        updateJob?.cancel()
        updateJob = scope.launch {
            runCatching {
                val glanceIds = GlanceAppWidgetManager(context)
                    .getGlanceIds(SonoPlayerWidget::class.java)
                if (glanceIds.isEmpty()) return@launch

                artworkCache.getOrLoad(trackId)

                val revision = System.currentTimeMillis()
                val widget = SonoPlayerWidget()
                for (glanceId in glanceIds) {
                    updateAppWidgetState(context, glanceId) { prefs ->
                        if (trackId != null) {
                            prefs[SonoWidgetStateKeys.TRACK_ID] = trackId
                        } else {
                            prefs.remove(SonoWidgetStateKeys.TRACK_ID)
                        }
                        prefs[SonoWidgetStateKeys.TITLE] = title ?: "Sono"
                        prefs[SonoWidgetStateKeys.ARTIST] = artist ?: "Tap to play your library"
                        prefs[SonoWidgetStateKeys.IS_PLAYING] = isPlaying
                        prefs[SonoWidgetStateKeys.REVISION] = revision
                    }
                }
                widget.updateAll(context)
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
