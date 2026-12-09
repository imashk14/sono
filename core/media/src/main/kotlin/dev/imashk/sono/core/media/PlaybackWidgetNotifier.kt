package dev.imashk.sono.core.media

interface PlaybackWidgetNotifier {
    fun notifyPlaybackChanged(
        trackId: Long?,
        title: String?,
        artist: String?,
        isPlaying: Boolean,
    )
}
