package dev.imashk.sono.core.media.cast

import android.content.Context
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaOptions

/**
 * Cast framework configuration registered via AndroidManifest meta-data.
 *
 * Uses Google's Default Media Receiver (`CC1AD845`) and disables the Cast SDK's
 * built-in media notification and MediaSessionCompat so [dev.imashk.sono.core.media.SonoMediaLibraryService]
 * remains the sole owner of system playback notifications and controls.
 */
class SonoCastOptionsProvider : OptionsProvider {

    override fun getCastOptions(context: Context): CastOptions {
        val castMediaOptions = CastMediaOptions.Builder()
            .setNotificationOptions(null)
            .setMediaSessionEnabled(false)
            .build()

        return CastOptions.Builder()
            .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            .setCastMediaOptions(castMediaOptions)
            .setStopReceiverApplicationWhenEndingSession(true)
            .setResumeSavedSession(false)
            .build()
    }

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}
