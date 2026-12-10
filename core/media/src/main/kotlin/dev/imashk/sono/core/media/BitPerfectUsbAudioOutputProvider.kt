package dev.imashk.sono.core.media

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.AudioAttributes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.ForwardingAudioOutput
import androidx.media3.exoplayer.audio.ForwardingAudioOutputProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList

internal data class BitPerfectTarget(
    val deviceId: Int,
    val encoding: Int,
    val sampleRate: Int,
    val channelMask: Int,
)

@OptIn(UnstableApi::class)
internal class BitPerfectAudioOutput(
    delegate: AudioOutput,
    private val inputEncoding: Int,
    private val targetEncoding: Int,
    private val channelCount: Int,
    private val activeTarget: BitPerfectTarget?,
    private val resolveCurrentTarget: (AudioOutputProvider.OutputConfig) -> BitPerfectTarget?,
) : ForwardingAudioOutput(delegate) {

    private val inputFrameSize = BitPerfectPcmConverter.byteDepth(inputEncoding) * channelCount
    private val outputFrameSize = BitPerfectPcmConverter.byteDepth(targetEncoding) * channelCount

    private var convertedBuffer: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.LITTLE_ENDIAN)
    private var pendingInputBuffer: ByteBuffer? = null
    private var convertedStartInputPosition: Int = 0

    override fun write(
        buffer: ByteBuffer,
        encodedAccessUnitCount: Int,
        presentationTimeUs: Long,
    ): Boolean {
        if (inputEncoding == targetEncoding || inputFrameSize <= 0 || outputFrameSize <= 0) {
            return super.write(buffer, encodedAccessUnitCount, presentationTimeUs)
        }

        if (pendingInputBuffer !== buffer) {
            convertedBuffer.clear()
            convertedBuffer.limit(0)
            pendingInputBuffer = buffer
        }

        while (convertedBuffer.hasRemaining() || buffer.hasRemaining()) {
            if (!convertedBuffer.hasRemaining()) {
                val framesAvailable = buffer.remaining() / inputFrameSize
                if (framesAvailable <= 0) {
                    break
                }
                val framesToConvert = minOf(framesAvailable, MAX_CONVERSION_CHUNK_FRAMES)
                val requiredBytes = framesToConvert * outputFrameSize
                if (convertedBuffer.capacity() < requiredBytes) {
                    convertedBuffer = ByteBuffer.allocateDirect(requiredBytes)
                        .order(ByteOrder.LITTLE_ENDIAN)
                }
                convertedStartInputPosition = buffer.position()
                BitPerfectPcmConverter.convertSamples(
                    input = buffer,
                    inputStartOffset = convertedStartInputPosition,
                    sampleCount = framesToConvert * channelCount,
                    inputEncoding = inputEncoding,
                    output = convertedBuffer,
                    outputEncoding = targetEncoding,
                )
            }

            val beforeOutPos = convertedBuffer.position()
            val fullyWritten = super.write(convertedBuffer, encodedAccessUnitCount, presentationTimeUs)
            val afterOutPos = convertedBuffer.position()
            val framesConsumedFromStart = afterOutPos / outputFrameSize
            buffer.position(convertedStartInputPosition + framesConsumedFromStart * inputFrameSize)

            if (!fullyWritten || afterOutPos == beforeOutPos) {
                break
            }
        }

        if (!convertedBuffer.hasRemaining()) {
            pendingInputBuffer = null
        }

        return !buffer.hasRemaining() && !convertedBuffer.hasRemaining()
    }

    override fun flush() {
        resetConversionState()
        super.flush()
    }

    override fun stop() {
        resetConversionState()
        super.stop()
    }

    override fun release() {
        resetConversionState()
        super.release()
    }

    override fun canReuseAudioOutput(
        currentConfig: AudioOutputProvider.OutputConfig,
        nextFormatConfig: AudioOutputProvider.FormatConfig,
        nextOutputConfig: AudioOutputProvider.OutputConfig,
    ): Boolean {
        if (resolveCurrentTarget(nextOutputConfig) != activeTarget) {
            return false
        }
        return super.canReuseAudioOutput(currentConfig, nextFormatConfig, nextOutputConfig)
    }

    override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
        if (activeTarget != null) {
            return
        }
        super.setPlaybackParameters(playbackParameters)
    }

    override fun getPlaybackParameters(): PlaybackParameters =
        if (activeTarget != null) {
            PlaybackParameters.DEFAULT
        } else {
            super.getPlaybackParameters()
        }

    private fun resetConversionState() {
        convertedBuffer.clear()
        convertedBuffer.limit(0)
        pendingInputBuffer = null
        convertedStartInputPosition = 0
    }

    private companion object {
        const val MAX_CONVERSION_CHUNK_FRAMES = 8192
    }
}

@OptIn(UnstableApi::class)
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private class Api34BitPerfectController(
    private val audioManager: AudioManager,
) {
    private var activePlatformAttributes: android.media.AudioAttributes? = null
    private var activeDevice: AudioDeviceInfo? = null

    fun findRoutedUsbDevice(audioAttributes: AudioAttributes): AudioDeviceInfo? {
        val platformAttributes = audioAttributes.platformAudioAttributes
        return runCatching {
            audioManager.getAudioDevicesForAttributes(platformAttributes)
                .firstOrNull { device ->
                    device.isSink &&
                        (device.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                            device.type == AudioDeviceInfo.TYPE_USB_HEADSET)
                }
        }.getOrNull()
    }

    fun hasBitPerfectSupportForRouting(audioAttributes: AudioAttributes): Boolean {
        val device = findRoutedUsbDevice(audioAttributes) ?: return false
        return runCatching {
            audioManager.getSupportedMixerAttributes(device)
                .any { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
        }.getOrDefault(false)
    }

    fun resolveTarget(
        audioAttributes: AudioAttributes,
        inputEncoding: Int,
        sampleRate: Int,
        channelMask: Int,
    ): BitPerfectTarget? {
        val device = findRoutedUsbDevice(audioAttributes) ?: return null
        val supported = runCatching {
            audioManager.getSupportedMixerAttributes(device)
        }.getOrNull() ?: return null

        val candidates = supported.map { attrs ->
            val format = attrs.format
            BitPerfectMixerCandidate(
                encoding = format.encoding,
                sampleRate = format.sampleRate,
                channelMask = format.channelMask,
                isBitPerfect = attrs.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT,
            )
        }
        val best = BitPerfectMixerMatcher.findBestCandidate(
            candidates = candidates,
            inputEncoding = inputEncoding,
            sampleRate = sampleRate,
            channelMask = channelMask,
        ) ?: return null

        return BitPerfectTarget(
            deviceId = device.id,
            encoding = best.encoding,
            sampleRate = best.sampleRate,
            channelMask = best.channelMask,
        )
    }

    @Synchronized
    fun applyPreferredMixerAttributes(
        audioAttributes: AudioAttributes,
        target: BitPerfectTarget,
    ): Boolean {
        val device = findRoutedUsbDevice(audioAttributes)?.takeIf { it.id == target.deviceId }
            ?: run {
                clearPreferredMixerAttributes()
                return false
            }
        val platformAttributes = audioAttributes.platformAudioAttributes
        val previousAttributes = activePlatformAttributes
        val previousDevice = activeDevice
        if (previousAttributes != null &&
            previousDevice != null &&
            (previousAttributes != platformAttributes || previousDevice.id != device.id)
        ) {
            runCatching {
                audioManager.clearPreferredMixerAttributes(previousAttributes, previousDevice)
            }
            activePlatformAttributes = null
            activeDevice = null
        }

        val format = AudioFormat.Builder()
            .setEncoding(target.encoding)
            .setSampleRate(target.sampleRate)
            .setChannelMask(target.channelMask)
            .build()
        val mixerAttributes = AudioMixerAttributes.Builder(format)
            .setMixerBehavior(AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT)
            .build()

        val applied = runCatching {
            audioManager.setPreferredMixerAttributes(platformAttributes, device, mixerAttributes)
        }.getOrDefault(false)

        if (applied) {
            activePlatformAttributes = platformAttributes
            activeDevice = device
        } else {
            runCatching {
                audioManager.clearPreferredMixerAttributes(platformAttributes, device)
            }
            activePlatformAttributes = null
            activeDevice = null
        }
        return applied
    }

    @Synchronized
    fun clearPreferredMixerAttributes() {
        val attributes = activePlatformAttributes
        val device = activeDevice
        activePlatformAttributes = null
        activeDevice = null
        if (attributes != null && device != null) {
            runCatching {
                audioManager.clearPreferredMixerAttributes(attributes, device)
            }
        }
    }
}

@OptIn(UnstableApi::class)
class BitPerfectUsbAudioOutputProvider(
    context: Context,
    delegate: AudioOutputProvider,
) : ForwardingAudioOutputProvider(delegate) {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val api34Controller: Api34BitPerfectController? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && audioManager != null) {
            Api34BitPerfectController(audioManager)
        } else {
            null
        }

    private val listeners = CopyOnWriteArrayList<AudioOutputProvider.Listener>()

    @Volatile
    private var bitPerfectUsbEnabled: Boolean = false

    @Volatile
    private var playbackHandler: Handler? = null

    private var deviceCallbackRegistered: Boolean = false

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (addedDevices.any { it.isSink }) {
                notifyFormatSupportChanged()
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (removedDevices.any { it.isSink }) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val anyUsbRemaining = audioManager
                        ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                        ?.any {
                            it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                        } == true
                    if (!anyUsbRemaining) {
                        api34Controller?.clearPreferredMixerAttributes()
                    }
                }
                notifyFormatSupportChanged()
            }
        }
    }

    fun setBitPerfectUsbEnabled(enabled: Boolean) {
        if (bitPerfectUsbEnabled == enabled) return
        bitPerfectUsbEnabled = enabled
        if (!enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            api34Controller?.clearPreferredMixerAttributes()
        }
        val handler = playbackHandler
        if (handler != null) {
            if (Looper.myLooper() == handler.looper) {
                notifyFormatSupportChanged()
            } else {
                handler.post { notifyFormatSupportChanged() }
            }
        } else {
            notifyFormatSupportChanged()
        }
    }

    override fun addListener(listener: AudioOutputProvider.Listener) {
        super.addListener(listener)
        listeners.addIfAbsent(listener)
        val looper = Looper.myLooper() ?: Looper.getMainLooper()
        val handler = playbackHandler ?: Handler(looper).also { playbackHandler = it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            !deviceCallbackRegistered &&
            audioManager != null
        ) {
            audioManager.registerAudioDeviceCallback(audioDeviceCallback, handler)
            deviceCallbackRegistered = true
        }
    }

    override fun removeListener(listener: AudioOutputProvider.Listener) {
        super.removeListener(listener)
        listeners.remove(listener)
    }

    override fun getFormatSupport(
        formatConfig: AudioOutputProvider.FormatConfig,
    ): AudioOutputProvider.FormatSupport {
        val support = super.getFormatSupport(formatConfig)
        if (isBitPerfectUsbActiveForRouting(formatConfig.audioAttributes)) {
            return support.buildUpon()
                .setIsFormatSupportedForOffload(false)
                .setIsGaplessSupportedForOffload(false)
                .setIsSpeedChangeSupportedForOffload(false)
                .build()
        }
        return support
    }

    override fun getOutputConfig(
        formatConfig: AudioOutputProvider.FormatConfig,
    ): AudioOutputProvider.OutputConfig {
        val effectiveConfig = if (
            formatConfig.enableOffload &&
            isBitPerfectUsbActiveForRouting(formatConfig.audioAttributes)
        ) {
            formatConfig.buildUpon()
                .setEnableOffload(false)
                .build()
        } else {
            formatConfig
        }
        return super.getOutputConfig(effectiveConfig)
    }

    override fun getAudioOutput(
        config: AudioOutputProvider.OutputConfig,
    ): AudioOutput {
        val channelCount = Integer.bitCount(config.channelMask)
        val target = resolveTargetIfEnabled(config)
        if (target != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            api34Controller?.applyPreferredMixerAttributes(config.audioAttributes, target) == true
        ) {
            val alignedBufferSize = computeAlignedBufferSize(
                config = config,
                target = target,
                channelCount = channelCount,
            )
            val usbConfig = config.buildUpon()
                .setEncoding(target.encoding)
                .setBufferSize(alignedBufferSize)
                .setUsePlaybackParameters(false)
                .setIsOffload(false)
                .build()
            try {
                val delegateOutput = super.getAudioOutput(usbConfig)
                return BitPerfectAudioOutput(
                    delegate = delegateOutput,
                    inputEncoding = config.encoding,
                    targetEncoding = target.encoding,
                    channelCount = channelCount,
                    activeTarget = target,
                    resolveCurrentTarget = ::resolveTargetIfEnabled,
                )
            } catch (_: AudioOutputProvider.InitializationException) {
                api34Controller.clearPreferredMixerAttributes()
            } catch (_: RuntimeException) {
                api34Controller.clearPreferredMixerAttributes()
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            api34Controller?.clearPreferredMixerAttributes()
        }

        return BitPerfectAudioOutput(
            delegate = super.getAudioOutput(config),
            inputEncoding = config.encoding,
            targetEncoding = config.encoding,
            channelCount = channelCount,
            activeTarget = null,
            resolveCurrentTarget = ::resolveTargetIfEnabled,
        )
    }

    override fun release() {
        if (deviceCallbackRegistered && audioManager != null) {
            audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
            deviceCallbackRegistered = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            api34Controller?.clearPreferredMixerAttributes()
        }
        listeners.clear()
        playbackHandler = null
        super.release()
    }

    private fun isBitPerfectUsbActiveForRouting(audioAttributes: AudioAttributes): Boolean {
        if (!bitPerfectUsbEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return false
        }
        return api34Controller?.hasBitPerfectSupportForRouting(audioAttributes) == true
    }

    private fun resolveTargetIfEnabled(
        config: AudioOutputProvider.OutputConfig,
    ): BitPerfectTarget? {
        if (!bitPerfectUsbEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return null
        }
        if (config.isOffload ||
            config.isTunneling ||
            !Util.isEncodingLinearPcm(config.encoding) ||
            BitPerfectPcmConverter.byteDepth(config.encoding) <= 0 ||
            Integer.bitCount(config.channelMask) <= 0
        ) {
            return null
        }
        return api34Controller?.resolveTarget(
            audioAttributes = config.audioAttributes,
            inputEncoding = config.encoding,
            sampleRate = config.sampleRate,
            channelMask = config.channelMask,
        )
    }

    private fun computeAlignedBufferSize(
        config: AudioOutputProvider.OutputConfig,
        target: BitPerfectTarget,
        channelCount: Int,
    ): Int {
        val safeChannelCount = channelCount.coerceAtLeast(1)
        val inputFrameSize = (BitPerfectPcmConverter.byteDepth(config.encoding) * safeChannelCount)
            .coerceAtLeast(1)
        val outputFrameSize = (BitPerfectPcmConverter.byteDepth(target.encoding) * safeChannelCount)
            .coerceAtLeast(1)
        val framesInConfig = (config.bufferSize / inputFrameSize).coerceAtLeast(1)
        val scaledBufferSize = framesInConfig * outputFrameSize
        val minTrackBufferSize = AudioTrack.getMinBufferSize(
            target.sampleRate,
            target.channelMask,
            target.encoding,
        )
        val minAligned = if (minTrackBufferSize > 0) {
            ((minTrackBufferSize + outputFrameSize - 1) / outputFrameSize) * outputFrameSize
        } else {
            outputFrameSize
        }
        return maxOf(scaledBufferSize, minAligned)
    }

    private fun notifyFormatSupportChanged() {
        for (listener in listeners) {
            listener.onFormatSupportChanged()
        }
    }
}
