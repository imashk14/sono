package dev.imashk.sono

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import dev.imashk.sono.core.data.metadata.CoverArtLoader
import dev.imashk.sono.core.data.playlist.M3uSyncEngine
import dev.imashk.sono.core.ui.coil.SonoCoilInitializer
import javax.inject.Inject

@HiltAndroidApp
class SonoApplication : Application() {

    @Inject
    lateinit var coverArtLoader: CoverArtLoader

    @Inject
    lateinit var m3uSyncEngine: M3uSyncEngine

    override fun onCreate() {
        super.onCreate()
        SonoCoilInitializer.install(
            context = this,
            coverArtLoader = coverArtLoader,
        )
        m3uSyncEngine.startForegroundObservation()
    }
}
