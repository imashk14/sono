package dev.imashk.sono.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.Log
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.imashk.sono.MainActivity
import dev.imashk.sono.R
import dev.imashk.sono.core.data.preferences.UserPreferencesRepository
import dev.imashk.sono.core.data.repository.LibraryRepository
import dev.imashk.sono.core.media.PlayerConnection
import dev.imashk.sono.core.media.SonoIntents
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

private const val TAG = "SonoPlayerWidget"

object SonoWidgetStateKeys {
    val TRACK_ID = longPreferencesKey("widget_track_id")
    val TITLE = stringPreferencesKey("widget_title")
    val ARTIST = stringPreferencesKey("widget_artist")
    val IS_PLAYING = booleanPreferencesKey("widget_is_playing")
    val REVISION = longPreferencesKey("widget_revision")
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SonoWidgetEntryPoint {
    fun artworkCache(): WidgetArtworkCache
    fun libraryRepository(): LibraryRepository
    fun playerConnection(): PlayerConnection
    fun userPreferencesRepository(): UserPreferencesRepository
}

private data class InitialWidgetSnapshot(
    val trackId: Long? = null,
    val lastModified: Long? = null,
    val title: String? = null,
    val artist: String? = null,
    val bitmap: Bitmap? = null,
)

class SonoPlayerWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(180.dp, 72.dp),
            DpSize(260.dp, 88.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SonoWidgetEntryPoint::class.java,
        )
        val initialSnapshot = withContext(Dispatchers.IO) {
            try {
                val savedPlayback = entryPoint.userPreferencesRepository().persistedPlaybackState.first()
                val trackId = savedPlayback.currentTrackId
                val track = trackId?.let { targetId ->
                    entryPoint.libraryRepository().getTrackById(targetId)
                }
                val bitmap = entryPoint.artworkCache().getOrLoad(trackId)
                InitialWidgetSnapshot(
                    trackId = trackId,
                    lastModified = track?.lastModified,
                    title = track?.title,
                    artist = track?.artistsDisplay,
                    bitmap = bitmap,
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to load initial widget snapshot", t)
                InitialWidgetSnapshot()
            }
        }

        provideContent {
            val appContext = LocalContext.current
            val prefs = currentState<Preferences>()
            val trackId = prefs[SonoWidgetStateKeys.TRACK_ID] ?: initialSnapshot.trackId
            val title = prefs[SonoWidgetStateKeys.TITLE]
                ?: initialSnapshot.title
                ?: appContext.getString(R.string.app_name)
            val artist = prefs[SonoWidgetStateKeys.ARTIST]
                ?: initialSnapshot.artist
                ?: appContext.getString(R.string.widget_default_subtitle)
            val isPlaying = prefs[SonoWidgetStateKeys.IS_PLAYING] ?: false

            val expectedLastModified = if (trackId == initialSnapshot.trackId) {
                initialSnapshot.lastModified
            } else {
                null
            }
            val cachedBitmap = entryPoint.artworkCache().getCachedIfReady(trackId, expectedLastModified)
                ?: initialSnapshot.bitmap.takeIf { trackId != null && trackId == initialSnapshot.trackId }

            GlanceTheme {
                SonoPlayerWidgetContent(
                    title = title,
                    artist = artist,
                    isPlaying = isPlaying,
                    artworkBitmap = cachedBitmap,
                )
            }
        }
    }

    override fun onCompositionError(
        context: Context,
        glanceId: GlanceId,
        appWidgetId: Int,
        throwable: Throwable,
    ) {
        Log.e(TAG, "Widget composition error for appWidgetId=$appWidgetId", throwable)
        val fallback = RemoteViews(context.packageName, R.layout.widget_error_fallback)
        val launchIntent = createOpenNowPlayingIntent(context)
        val pendingIntent = PendingIntent.getActivity(
            context,
            appWidgetId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fallback.setOnClickPendingIntent(R.id.widget_error_root, pendingIntent)
        AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
    }
}

private fun createOpenNowPlayingIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java).apply {
        putExtra(SonoIntents.EXTRA_OPEN_NOW_PLAYING, true)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

@Composable
private fun SonoPlayerWidgetContent(
    title: String,
    artist: String,
    isPlaying: Boolean,
    artworkBitmap: Bitmap?,
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val showPrevious = size.width >= 240.dp
    val artSize = if (size.height >= 84.dp) 58.dp else 48.dp

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(24.dp)
            .background(GlanceTheme.colors.widgetBackground)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionStartActivity(createOpenNowPlayingIntent(context))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (artworkBitmap != null) {
                Image(
                    provider = ImageProvider(artworkBitmap),
                    contentDescription = context.getString(
                        R.string.widget_artwork_content_description,
                        title,
                    ),
                    contentScale = ContentScale.Crop,
                    modifier = GlanceModifier
                        .size(artSize)
                        .cornerRadius(14.dp),
                )
            } else {
                Box(
                    modifier = GlanceModifier
                        .size(artSize)
                        .cornerRadius(14.dp)
                        .background(GlanceTheme.colors.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_music_note),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.onSecondaryContainer),
                        modifier = GlanceModifier.size(24.dp),
                    )
                }
            }

            Spacer(modifier = GlanceModifier.width(12.dp))

            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = title,
                    maxLines = 1,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    text = artist,
                    maxLines = 1,
                    style = TextStyle(
                        color = GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp,
                    ),
                )
            }
        }

        Spacer(modifier = GlanceModifier.width(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showPrevious) {
                Box(
                    modifier = GlanceModifier
                        .size(48.dp)
                        .cornerRadius(24.dp)
                        .clickable(actionRunCallback<SkipPreviousWidgetAction>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_widget_skip_previous),
                        contentDescription = context.getString(R.string.widget_previous_track),
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
                        modifier = GlanceModifier.size(22.dp),
                    )
                }
                Spacer(modifier = GlanceModifier.width(4.dp))
            }

            Box(
                modifier = GlanceModifier
                    .size(48.dp)
                    .cornerRadius(16.dp)
                    .background(GlanceTheme.colors.primaryContainer)
                    .clickable(actionRunCallback<TogglePlayPauseWidgetAction>()),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(
                        if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                    ),
                    contentDescription = context.getString(
                        if (isPlaying) R.string.widget_pause else R.string.widget_play,
                    ),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer),
                    modifier = GlanceModifier.size(22.dp),
                )
            }

            Spacer(modifier = GlanceModifier.width(4.dp))

            Box(
                modifier = GlanceModifier
                    .size(48.dp)
                    .cornerRadius(24.dp)
                    .clickable(actionRunCallback<SkipNextWidgetAction>()),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(R.drawable.ic_widget_skip_next),
                    contentDescription = context.getString(R.string.widget_next_track),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
                    modifier = GlanceModifier.size(22.dp),
                )
            }
        }
    }
}

class SonoPlayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SonoPlayerWidget()
}

class TogglePlayPauseWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SonoWidgetEntryPoint::class.java,
        )
        try {
            val handled = withContext(Dispatchers.Main.immediate) {
                entryPoint.playerConnection().togglePlayPauseAndAwait()
            }
            if (!handled) {
                Log.w(TAG, "togglePlayPauseAndAwait timed out waiting for MediaController")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "TogglePlayPauseWidgetAction failed", t)
        }
    }
}

class SkipNextWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SonoWidgetEntryPoint::class.java,
        )
        try {
            val handled = withContext(Dispatchers.Main.immediate) {
                entryPoint.playerConnection().skipToNextAndAwait()
            }
            if (!handled) {
                Log.w(TAG, "skipToNextAndAwait timed out waiting for MediaController")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "SkipNextWidgetAction failed", t)
        }
    }
}

class SkipPreviousWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            SonoWidgetEntryPoint::class.java,
        )
        try {
            val handled = withContext(Dispatchers.Main.immediate) {
                entryPoint.playerConnection().skipToPreviousAndAwait()
            }
            if (!handled) {
                Log.w(TAG, "skipToPreviousAndAwait timed out waiting for MediaController")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.e(TAG, "SkipPreviousWidgetAction failed", t)
        }
    }
}
