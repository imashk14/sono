package dev.imashk.sono

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dagger.hilt.android.AndroidEntryPoint
import dev.imashk.sono.core.media.SonoIntents
import dev.imashk.sono.core.ui.SonoAppShell
import dev.imashk.sono.core.ui.SonoUiViewModel

internal data class ParsedMainIntent(
    val openNowPlaying: Boolean = false,
    val externalAudioUri: Uri? = null,
)

internal data class ParsedMainIntentFields(
    val openNowPlaying: Boolean = false,
    val externalAudioUriString: String? = null,
)

internal object MainIntentParser {
    fun parseFields(
        action: String?,
        dataString: String?,
        openNowPlayingExtra: Boolean,
    ): ParsedMainIntentFields = ParsedMainIntentFields(
        openNowPlaying = openNowPlayingExtra,
        externalAudioUriString = if (action == Intent.ACTION_VIEW && !dataString.isNullOrBlank()) {
            dataString
        } else {
            null
        },
    )

    fun parse(intent: Intent?): ParsedMainIntent {
        if (intent == null) return ParsedMainIntent()
        val fields = parseFields(
            action = intent.action,
            dataString = intent.dataString,
            openNowPlayingExtra = intent.getBooleanExtra(SonoIntents.EXTRA_OPEN_NOW_PLAYING, false),
        )
        return ParsedMainIntent(
            openNowPlaying = fields.openNowPlaying,
            externalAudioUri = fields.externalAudioUriString?.let(Uri::parse),
        )
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: SonoUiViewModel by viewModels()
    private var openNowPlayingRequestId by mutableIntStateOf(0)
    private var externalAudioUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { !viewModel.isInitialLoadComplete.value }
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false

        if (savedInstanceState == null) {
            handleIntent(intent)
        }

        setContent {
            SonoAppShell(
                appVersionName = BuildConfig.VERSION_NAME,
                openNowPlayingRequestId = openNowPlayingRequestId,
                externalAudioUri = externalAudioUri,
                onExternalAudioHandled = { externalAudioUri = null },
                viewModel = viewModel,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (isCastingVolumeKey(keyCode)) {
            val delta = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) 0.05f else -0.05f
            viewModel.adjustCastVolumeByStep(delta)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        if (isCastingVolumeKey(keyCode)) true else super.onKeyUp(keyCode, event)

    private fun isCastingVolumeKey(keyCode: Int): Boolean =
        (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            viewModel.isCastingActive

    private fun handleIntent(intent: Intent?) {
        val parsed = MainIntentParser.parse(intent)
        if (parsed.openNowPlaying) {
            openNowPlayingRequestId += 1
            intent?.removeExtra(SonoIntents.EXTRA_OPEN_NOW_PLAYING)
        }
        if (parsed.externalAudioUri != null) {
            externalAudioUri = parsed.externalAudioUri
        }
    }
}
