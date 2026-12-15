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
import android.util.Log
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.ForwardingAudioOutput
import androidx.media3.exoplayer.audio.ForwardingAudioOutputProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
            return try {
                super.write(buffer, encodedAccessUnitCount, presentationTimeUs)
            } catch (e: AudioOutput.WriteException) {
                resetConversionState()
                throw e
            }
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
                    if (buffer.hasRemaining()) {
                        try {
                            Log.w(
                                TAG,
                                "Discarding ${buffer.remaining()} trailing sub-frame bytes (< inputFrameSize=$inputFrameSize)",
                            )
                        } catch (_: RuntimeException) {
                            // android.util.Log is not mocked in plain JVM unit tests
                        }
                        buffer.position(buffer.limit())
                    }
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
            val fullyWritten = try {
                super.write(convertedBuffer, encodedAccessUnitCount, presentationTimeUs)
            } catch (e: AudioOutput.WriteException) {
                resetConversionState()
                throw e
            }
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
        const val TAG = "BitPerfectAudioOutput"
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

    @Synchronized
    fun isActiveDevice(deviceId: Int): Boolean = activeDevice?.id == deviceId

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
            }.onFailure { e ->
                Log.w(TAG, "Failed to clear previous preferred mixer attributes", e)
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
        }.onFailure { e ->
            Log.w(TAG, "setPreferredMixerAttributes threw for device=${device.id}", e)
        }.getOrDefault(false)

        if (applied) {
            activePlatformAttributes = platformAttributes
            activeDevice = device
        } else {
            runCatching {
                audioManager.clearPreferredMixerAttributes(platformAttributes, device)
            }.onFailure { e ->
                Log.w(TAG, "Failed to clear preferred mixer attributes after apply failure", e)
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
            }.onFailure { e ->
                Log.w(TAG, "Failed to clear preferred mixer attributes", e)
            }
        }
    }

    private companion object {
        const val TAG = "Api34BitPerfectCtrl"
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
    private val deviceCallbackLock = Any()

    private val _statusFlow = MutableStateFlow<BitPerfectAudioStatus>(BitPerfectAudioStatus.Inactive)
    val statusFlow: StateFlow<BitPerfectAudioStatus> = _statusFlow.asStateFlow()

    @Volatile
    private var bitPerfectUsbEnabled: Boolean = false

    val isBitPerfectUsbEnabled: Boolean
        get() = bitPerfectUsbEnabled

    @Volatile
    private var playbackHandler: Handler? = null

    @Volatile
    private var deviceCallbackRegistered: Boolean = false

    private val notifyFormatSupportRunnable = Runnable {
        notifyFormatSupportChanged()
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            if (addedDevices.any { it.isSink }) {
                postCoalescedFormatSupportChanged()
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (removedDevices.any { it.isSink }) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val activeDeviceRemoved = removedDevices.any { device ->
                        api34Controller?.isActiveDevice(device.id) == true
                    }
                    val anyUsbRemaining = audioManager
                        ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                        ?.any {
                            it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                        } == true
                    if (activeDeviceRemoved || !anyUsbRemaining) {
                        api34Controller?.clearPreferredMixerAttributes()
                        if (bitPerfectUsbEnabled) {
                            _statusFlow.value = BitPerfectAudioStatus.Fallback("USB audio device disconnected")
                        }
                    }
                }
                postCoalescedFormatSupportChanged()
            }
        }
    }

    fun setBitPerfectUsbEnabled(enabled: Boolean) {
        if (bitPerfectUsbEnabled == enabled) return
        bitPerfectUsbEnabled = enabled
        if (!enabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                api34Controller?.clearPreferredMixerAttributes()
            }
            _statusFlow.value = BitPerfectAudioStatus.Inactive
        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            _statusFlow.value = BitPerfectAudioStatus.UnsupportedAndroidVersion
        }
        postCoalescedFormatSupportChanged()
    }

    override fun addListener(listener: AudioOutputProvider.Listener) {
        super.addListener(listener)
        listeners.addIfAbsent(listener)
        val looper = Looper.myLooper() ?: Looper.getMainLooper()
        val handler = playbackHandler ?: Handler(looper).also { playbackHandler = it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && audioManager != null) {
            synchronized(deviceCallbackLock) {
                if (!deviceCallbackRegistered) {
                    audioManager.registerAudioDeviceCallback(audioDeviceCallback, handler)
                    deviceCallbackRegistered = true
                }
            }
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
        val routedDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            api34Controller?.findRoutedUsbDevice(config.audioAttributes)
        } else {
            null
        }
        val decision = evaluateBitPerfectDecision(
            inputEncoding = config.encoding,
            target = target,
            deviceName = routedDevice?.productName?.toString(),
            bitPerfectEnabled = bitPerfectUsbEnabled,
            sdkInt = Build.VERSION.SDK_INT,
        )

        if (target != null &&
            decision is BitPerfectAudioStatus.Active &&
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
                val pinnedDevice = routedDevice?.takeIf { it.id == target.deviceId }
                    ?: api34Controller.findRoutedUsbDevice(config.audioAttributes)?.takeIf { it.id == target.deviceId }
                if (pinnedDevice != null) {
                    delegateOutput.setPreferredDevice(pinnedDevice)
                }
                _statusFlow.value = decision
                return BitPerfectAudioOutput(
                    delegate = delegateOutput,
                    inputEncoding = config.encoding,
                    targetEncoding = target.encoding,
                    channelCount = channelCount,
                    activeTarget = target,
                    resolveCurrentTarget = ::resolveTargetIfEnabled,
                )
            } catch (e: AudioOutputProvider.InitializationException) {
                Log.e(TAG, "Failed to initialize bit-perfect USB AudioOutput; falling back", e)
                api34Controller.clearPreferredMixerAttributes()
                _statusFlow.value = BitPerfectAudioStatus.Fallback("USB DAC output initialization failed")
            } catch (e: RuntimeException) {
                Log.e(TAG, "Unexpected error creating bit-perfect USB AudioOutput; falling back", e)
                api34Controller.clearPreferredMixerAttributes()
                _statusFlow.value = BitPerfectAudioStatus.Fallback("USB DAC output error")
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                api34Controller?.clearPreferredMixerAttributes()
            }
            _statusFlow.value = if (target != null && decision is BitPerfectAudioStatus.Active) {
                BitPerfectAudioStatus.Fallback("USB DAC rejected bit-perfect mixer attributes")
            } else {
                decision
            }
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
        synchronized(deviceCallbackLock) {
            if (deviceCallbackRegistered && audioManager != null) {
                audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
                deviceCallbackRegistered = false
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            api34Controller?.clearPreferredMixerAttributes()
        }
        playbackHandler?.removeCallbacks(notifyFormatSupportRunnable)
        listeners.clear()
        playbackHandler = null
        _statusFlow.value = BitPerfectAudioStatus.Inactive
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

    private fun postCoalescedFormatSupportChanged() {
        val handler = playbackHandler
        if (handler != null) {
            handler.removeCallbacks(notifyFormatSupportRunnable)
            if (Looper.myLooper() == handler.looper) {
                notifyFormatSupportChanged()
            } else {
                handler.post(notifyFormatSupportRunnable)
            }
        } else {
            notifyFormatSupportChanged()
        }
    }

    private fun notifyFormatSupportChanged() {
        for (listener in listeners) {
            listener.onFormatSupportChanged()
        }
    }

    internal companion object {
        private const val TAG = "BitPerfectUsbProvider"

        fun isLossy16BitTruncation(
            inputEncoding: Int,
            targetEncoding: Int,
        ): Boolean = targetEncoding == C.ENCODING_PCM_16BIT &&
            inputEncoding != C.ENCODING_PCM_16BIT &&
            BitPerfectPcmConverter.byteDepth(inputEncoding) > 2

        fun evaluateBitPerfectDecision(
            inputEncoding: Int,
            target: BitPerfectTarget?,
            deviceName: String?,
            bitPerfectEnabled: Boolean,
            sdkInt: Int,
        ): BitPerfectAudioStatus {
            if (!bitPerfectEnabled) {
                return BitPerfectAudioStatus.Inactive
            }
            if (sdkInt < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                return BitPerfectAudioStatus.UnsupportedAndroidVersion
            }
            if (target == null) {
                return BitPerfectAudioStatus.Fallback("No compatible bit-perfect USB DAC output")
            }
            if (isLossy16BitTruncation(inputEncoding, target.encoding)) {
                return BitPerfectAudioStatus.Fallback(
                    "USB DAC only supports 16-bit bit-perfect output; avoiding lossy truncation",
                )
            }
            return BitPerfectAudioStatus.Active(
                deviceName = deviceName?.trim()?.takeIf { it.isNotEmpty() } ?: "USB Audio",
                sampleRateHz = target.sampleRate,
                bitDepth = BitPerfectPcmConverter.byteDepth(target.encoding) * 8,
            )
        }
    }
}
