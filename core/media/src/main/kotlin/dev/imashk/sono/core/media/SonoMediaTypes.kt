package dev.imashk.sono.core.media

import android.os.Bundle

object SonoIntents {
    const val EXTRA_OPEN_NOW_PLAYING = "dev.imashk.sono.extra.OPEN_NOW_PLAYING"
}

sealed interface BitPerfectAudioStatus {
    data object Inactive : BitPerfectAudioStatus

    data object UnsupportedAndroidVersion : BitPerfectAudioStatus

    data class Active(
        val deviceName: String,
        val sampleRateHz: Int,
        val bitDepth: Int,
    ) : BitPerfectAudioStatus

    data class Fallback(
        val reason: String,
    ) : BitPerfectAudioStatus
}

data class SleepTimerState(
    val isActive: Boolean = false,
    val remainingMs: Long = 0L,
    val stopAtEndOfTrack: Boolean = false,
)

internal object SonoSessionExtras {
    const val EXTRA_PLAYBACK_ERROR = "dev.imashk.sono.extra.PLAYBACK_ERROR"
    const val EXTRA_BIT_PERFECT_MODE = "dev.imashk.sono.extra.BIT_PERFECT_MODE"
    const val EXTRA_BIT_PERFECT_DEVICE = "dev.imashk.sono.extra.BIT_PERFECT_DEVICE"
    const val EXTRA_BIT_PERFECT_SAMPLE_RATE = "dev.imashk.sono.extra.BIT_PERFECT_SAMPLE_RATE"
    const val EXTRA_BIT_PERFECT_BIT_DEPTH = "dev.imashk.sono.extra.BIT_PERFECT_BIT_DEPTH"
    const val EXTRA_BIT_PERFECT_REASON = "dev.imashk.sono.extra.BIT_PERFECT_REASON"

    private const val MODE_INACTIVE = "inactive"
    private const val MODE_UNSUPPORTED = "unsupported"
    private const val MODE_ACTIVE = "active"
    private const val MODE_FALLBACK = "fallback"

    fun build(
        playbackError: String? = null,
        bitPerfectStatus: BitPerfectAudioStatus = BitPerfectAudioStatus.Inactive,
    ): Bundle = Bundle().apply {
        if (!playbackError.isNullOrBlank()) {
            putString(EXTRA_PLAYBACK_ERROR, playbackError)
        }
        when (bitPerfectStatus) {
            BitPerfectAudioStatus.Inactive -> {
                putString(EXTRA_BIT_PERFECT_MODE, MODE_INACTIVE)
            }
            BitPerfectAudioStatus.UnsupportedAndroidVersion -> {
                putString(EXTRA_BIT_PERFECT_MODE, MODE_UNSUPPORTED)
            }
            is BitPerfectAudioStatus.Active -> {
                putString(EXTRA_BIT_PERFECT_MODE, MODE_ACTIVE)
                putString(EXTRA_BIT_PERFECT_DEVICE, bitPerfectStatus.deviceName)
                putInt(EXTRA_BIT_PERFECT_SAMPLE_RATE, bitPerfectStatus.sampleRateHz)
                putInt(EXTRA_BIT_PERFECT_BIT_DEPTH, bitPerfectStatus.bitDepth)
            }
            is BitPerfectAudioStatus.Fallback -> {
                putString(EXTRA_BIT_PERFECT_MODE, MODE_FALLBACK)
                putString(EXTRA_BIT_PERFECT_REASON, bitPerfectStatus.reason)
            }
        }
    }

    fun parsePlaybackError(extras: Bundle?): String? =
        extras?.getString(EXTRA_PLAYBACK_ERROR)?.takeIf { it.isNotBlank() }

    fun parseBitPerfectStatus(extras: Bundle?): BitPerfectAudioStatus {
        val mode = extras?.getString(EXTRA_BIT_PERFECT_MODE) ?: return BitPerfectAudioStatus.Inactive
        return when (mode) {
            MODE_UNSUPPORTED -> BitPerfectAudioStatus.UnsupportedAndroidVersion
            MODE_ACTIVE -> BitPerfectAudioStatus.Active(
                deviceName = extras.getString(EXTRA_BIT_PERFECT_DEVICE).orEmpty().ifBlank { "USB Audio" },
                sampleRateHz = extras.getInt(EXTRA_BIT_PERFECT_SAMPLE_RATE, 0),
                bitDepth = extras.getInt(EXTRA_BIT_PERFECT_BIT_DEPTH, 0),
            )
            MODE_FALLBACK -> BitPerfectAudioStatus.Fallback(
                reason = extras.getString(EXTRA_BIT_PERFECT_REASON).orEmpty(),
            )
            else -> BitPerfectAudioStatus.Inactive
        }
    }
}
