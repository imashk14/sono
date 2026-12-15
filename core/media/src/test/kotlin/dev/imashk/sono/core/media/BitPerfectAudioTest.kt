package dev.imashk.sono.core.media

import android.media.AudioDeviceInfo
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioOutputProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

@OptIn(UnstableApi::class)
class BitPerfectAudioTest {

    private val stereoMask = 0xC // AudioFormat.CHANNEL_OUT_STEREO

    @Test
    fun `matcher prefers exact float then 32-bit then 24-bit then 16-bit for float input`() {
        val candidates = listOf(
            BitPerfectMixerCandidate(C.ENCODING_PCM_FLOAT, 96_000, stereoMask, isBitPerfect = false),
            BitPerfectMixerCandidate(C.ENCODING_PCM_32BIT, 48_000, stereoMask, isBitPerfect = true),
            BitPerfectMixerCandidate(C.ENCODING_PCM_16BIT, 96_000, stereoMask, isBitPerfect = true),
            BitPerfectMixerCandidate(C.ENCODING_PCM_24BIT, 96_000, stereoMask, isBitPerfect = true),
            BitPerfectMixerCandidate(C.ENCODING_PCM_32BIT, 96_000, stereoMask, isBitPerfect = true),
            BitPerfectMixerCandidate(C.ENCODING_PCM_FLOAT, 96_000, stereoMask, isBitPerfect = true),
        )

        assertEquals(
            C.ENCODING_PCM_FLOAT,
            BitPerfectMixerMatcher.findBestCandidate(candidates, C.ENCODING_PCM_FLOAT, 96_000, stereoMask)?.encoding,
        )
        assertEquals(
            C.ENCODING_PCM_32BIT,
            BitPerfectMixerMatcher.findBestCandidate(
                candidates.filterNot { it.encoding == C.ENCODING_PCM_FLOAT },
                C.ENCODING_PCM_FLOAT,
                96_000,
                stereoMask,
            )?.encoding,
        )
        assertEquals(
            C.ENCODING_PCM_24BIT,
            BitPerfectMixerMatcher.findBestCandidate(
                candidates.filterNot { it.encoding == C.ENCODING_PCM_FLOAT || it.encoding == C.ENCODING_PCM_32BIT },
                C.ENCODING_PCM_FLOAT,
                96_000,
                stereoMask,
            )?.encoding,
        )
        assertEquals(
            C.ENCODING_PCM_16BIT,
            BitPerfectMixerMatcher.findBestCandidate(
                listOf(BitPerfectMixerCandidate(C.ENCODING_PCM_16BIT, 96_000, stereoMask, isBitPerfect = true)),
                C.ENCODING_PCM_FLOAT,
                96_000,
                stereoMask,
            )?.encoding,
        )
    }

    @Test
    fun `matcher prefers 16-bit then 32-bit then 24-bit then float for 16-bit input`() {
        val allCandidates = listOf(
            BitPerfectMixerCandidate(C.ENCODING_PCM_FLOAT, 44_100, stereoMask, isBitPerfect = true),
            BitPerfectMixerCandidate(C.ENCODING_PCM_24BIT, 44_100, stereoMask, isBitPerfect = true),
            BitPerfectMixerCandidate(C.ENCODING_PCM_32BIT, 44_100, stereoMask, isBitPerfect = true),
            BitPerfectMixerCandidate(C.ENCODING_PCM_16BIT, 44_100, stereoMask, isBitPerfect = true),
        )

        assertEquals(
            C.ENCODING_PCM_16BIT,
            BitPerfectMixerMatcher.findBestCandidate(allCandidates, C.ENCODING_PCM_16BIT, 44_100, stereoMask)?.encoding,
        )
        assertEquals(
            C.ENCODING_PCM_32BIT,
            BitPerfectMixerMatcher.findBestCandidate(
                allCandidates.filterNot { it.encoding == C.ENCODING_PCM_16BIT },
                C.ENCODING_PCM_16BIT,
                44_100,
                stereoMask,
            )?.encoding,
        )
        assertEquals(
            C.ENCODING_PCM_24BIT,
            BitPerfectMixerMatcher.findBestCandidate(
                allCandidates.filterNot { it.encoding == C.ENCODING_PCM_16BIT || it.encoding == C.ENCODING_PCM_32BIT },
                C.ENCODING_PCM_16BIT,
                44_100,
                stereoMask,
            )?.encoding,
        )
        assertEquals(
            C.ENCODING_PCM_FLOAT,
            BitPerfectMixerMatcher.findBestCandidate(
                listOf(BitPerfectMixerCandidate(C.ENCODING_PCM_FLOAT, 44_100, stereoMask, isBitPerfect = true)),
                C.ENCODING_PCM_16BIT,
                44_100,
                stereoMask,
            )?.encoding,
        )
    }

    @Test
    fun `matcher returns null when no bit-perfect candidate matches`() {
        val candidates = listOf(
            BitPerfectMixerCandidate(C.ENCODING_PCM_24BIT, 96_000, stereoMask, isBitPerfect = false),
            BitPerfectMixerCandidate(C.ENCODING_PCM_24BIT, 48_000, stereoMask, isBitPerfect = true),
            BitPerfectMixerCandidate(C.ENCODING_PCM_24BIT, 96_000, 0x4, isBitPerfect = true),
        )
        assertNull(BitPerfectMixerMatcher.findBestCandidate(candidates, C.ENCODING_PCM_FLOAT, 96_000, stereoMask))
    }

    @Test
    fun `converter round-trips 24-bit signed integers through float to 24-bit and 32-bit bit-exactly`() {
        val samples24 = intArrayOf(-8388608, -654321, -1, 0, 1, 123456, 8388607)
        val input24 = ByteBuffer.allocate(samples24.size * 3).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples24) {
            input24.put((s and 0xFF).toByte())
            input24.put(((s ushr 8) and 0xFF).toByte())
            input24.put(((s ushr 16) and 0xFF).toByte())
        }
        input24.flip()

        val floatBuf = ByteBuffer.allocate(samples24.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = input24,
            inputStartOffset = 0,
            sampleCount = samples24.size,
            inputEncoding = C.ENCODING_PCM_24BIT,
            output = floatBuf,
            outputEncoding = C.ENCODING_PCM_FLOAT,
        )
        assertEquals(0, input24.position())

        val out24 = ByteBuffer.allocate(samples24.size * 3).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = floatBuf,
            inputStartOffset = 0,
            sampleCount = samples24.size,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            output = out24,
            outputEncoding = C.ENCODING_PCM_24BIT,
        )
        assertArrayEquals(input24.array(), out24.array())

        val out32 = ByteBuffer.allocate(samples24.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = floatBuf,
            inputStartOffset = 0,
            sampleCount = samples24.size,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            output = out32,
            outputEncoding = C.ENCODING_PCM_32BIT,
        )
        for ((index, expected24) in samples24.withIndex()) {
            assertEquals(expected24 shl 8, out32.getInt(index * 4))
        }
    }

    @Test
    fun `converter handles 16-bit integer samples bit-exactly across 16, 24, 32, and float`() {
        val samples16 = shortArrayOf(-32768, -1, 0, 1, 32767)
        val input16 = ByteBuffer.allocate(samples16.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples16.forEach { input16.putShort(it) }
        input16.flip()

        val floatBuf = ByteBuffer.allocate(samples16.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = input16,
            inputStartOffset = 0,
            sampleCount = samples16.size,
            inputEncoding = C.ENCODING_PCM_16BIT,
            output = floatBuf,
            outputEncoding = C.ENCODING_PCM_FLOAT,
        )

        val roundTrip16 = ByteBuffer.allocate(samples16.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = floatBuf,
            inputStartOffset = 0,
            sampleCount = samples16.size,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            output = roundTrip16,
            outputEncoding = C.ENCODING_PCM_16BIT,
        )
        assertArrayEquals(input16.array(), roundTrip16.array())

        val out24 = ByteBuffer.allocate(samples16.size * 3).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = input16,
            inputStartOffset = 0,
            sampleCount = samples16.size,
            inputEncoding = C.ENCODING_PCM_16BIT,
            output = out24,
            outputEncoding = C.ENCODING_PCM_24BIT,
        )
        for ((index, expected16) in samples16.withIndex()) {
            val b0 = out24.get(index * 3).toInt() and 0xFF
            val b1 = out24.get(index * 3 + 1).toInt() and 0xFF
            val b2 = out24.get(index * 3 + 2).toInt()
            val sample24 = b0 or (b1 shl 8) or (b2 shl 16)
            assertEquals(expected16.toInt() shl 8, sample24)
        }

        val out32 = ByteBuffer.allocate(samples16.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = input16,
            inputStartOffset = 0,
            sampleCount = samples16.size,
            inputEncoding = C.ENCODING_PCM_16BIT,
            output = out32,
            outputEncoding = C.ENCODING_PCM_32BIT,
        )
        for ((index, expected16) in samples16.withIndex()) {
            assertEquals(expected16.toInt() shl 16, out32.getInt(index * 4))
        }
    }

    @Test
    fun `converter clamps out-of-range floats and NaN without wraparound`() {
        val floats = floatArrayOf(1.0f, 1.5f, -1.5f, Float.NaN)
        val input = ByteBuffer.allocate(floats.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        floats.forEach { input.putFloat(it) }
        input.flip()

        val out16 = ByteBuffer.allocate(floats.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = input,
            inputStartOffset = 0,
            sampleCount = floats.size,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            output = out16,
            outputEncoding = C.ENCODING_PCM_16BIT,
        )
        assertEquals(Short.MAX_VALUE, out16.getShort(0))
        assertEquals(Short.MAX_VALUE, out16.getShort(2))
        assertEquals(Short.MIN_VALUE, out16.getShort(4))
        assertEquals(0.toShort(), out16.getShort(6))

        val out24 = ByteBuffer.allocate(floats.size * 3).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = input,
            inputStartOffset = 0,
            sampleCount = floats.size,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            output = out24,
            outputEncoding = C.ENCODING_PCM_24BIT,
        )
        assertEquals(8388607, readInt24Le(out24, 0))
        assertEquals(8388607, readInt24Le(out24, 3))
        assertEquals(-8388608, readInt24Le(out24, 6))
        assertEquals(0, readInt24Le(out24, 9))

        val out32 = ByteBuffer.allocate(floats.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = input,
            inputStartOffset = 0,
            sampleCount = floats.size,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            output = out32,
            outputEncoding = C.ENCODING_PCM_32BIT,
        )
        assertEquals(Int.MAX_VALUE, out32.getInt(0))
        assertEquals(Int.MAX_VALUE, out32.getInt(4))
        assertEquals(Int.MIN_VALUE, out32.getInt(8))
        assertEquals(0, out32.getInt(12))
    }

    @Test
    fun `audio output handles partial and zero-byte writes while preserving input position`() {
        val fakeDelegate = FakeAudioOutput()
        val target = BitPerfectTarget(
            deviceId = 7,
            encoding = C.ENCODING_PCM_24BIT,
            sampleRate = 96_000,
            channelMask = stereoMask,
        )
        val audioOutput = BitPerfectAudioOutput(
            delegate = fakeDelegate,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            targetEncoding = C.ENCODING_PCM_24BIT,
            channelCount = 2,
            activeTarget = target,
            resolveCurrentTarget = { target },
        )

        val floats = floatArrayOf(0.5f, -0.5f, 0.25f, -0.25f, 1.0f, -1.0f) // 3 stereo frames
        val input = ByteBuffer.allocateDirect(floats.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        floats.forEach { input.putFloat(it) }
        input.flip()

        // 0-byte write should keep position at 0 and return false
        fakeDelegate.nextWriteCaps = ArrayDeque(listOf(0))
        assertFalse(audioOutput.write(input, 0, 100L))
        assertEquals(0, input.position())

        // Write 1 frame (6 bytes out of 18) -> consumes 1 input frame (8 bytes) and yields
        fakeDelegate.nextWriteCaps = ArrayDeque(listOf(6))
        assertFalse(audioOutput.write(input, 0, 100L))
        assertEquals(8, input.position())

        // Write 3 bytes (half of frame 2) -> convertedBuffer has 9 bytes left, input stays at 8 until frame completes
        fakeDelegate.nextWriteCaps = ArrayDeque(listOf(3))
        assertFalse(audioOutput.write(input, 0, 100L))
        assertEquals(8, input.position())

        // Write remaining 9 bytes -> completes frame 2 and frame 3, advancing input to 24
        fakeDelegate.nextWriteCaps = ArrayDeque(listOf(9))
        assertTrue(audioOutput.write(input, 0, 100L))
        assertEquals(24, input.position())

        val expected = ByteBuffer.allocate(floats.size * 3).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = input.duplicate().apply { clear() },
            inputStartOffset = 0,
            sampleCount = floats.size,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            output = expected,
            outputEncoding = C.ENCODING_PCM_24BIT,
        )
        assertArrayEquals(expected.array(), fakeDelegate.writtenBytes())
    }

    @Test
    fun `flush clears pending partial conversion buffer for subsequent writes`() {
        val fakeDelegate = FakeAudioOutput()
        val target = BitPerfectTarget(
            deviceId = 7,
            encoding = C.ENCODING_PCM_24BIT,
            sampleRate = 48_000,
            channelMask = stereoMask,
        )
        val audioOutput = BitPerfectAudioOutput(
            delegate = fakeDelegate,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            targetEncoding = C.ENCODING_PCM_24BIT,
            channelCount = 2,
            activeTarget = target,
            resolveCurrentTarget = { target },
        )

        val first = ByteBuffer.allocateDirect(16).order(ByteOrder.LITTLE_ENDIAN).apply {
            putFloat(0.5f)
            putFloat(-0.5f)
            putFloat(0.25f)
            putFloat(-0.25f)
            flip()
        }
        fakeDelegate.nextWriteCaps = ArrayDeque(listOf(6, 0))
        assertFalse(audioOutput.write(first, 0, 10L))
        assertEquals(1, fakeDelegate.writtenBytes().size / 6)

        audioOutput.flush()
        assertEquals(1, fakeDelegate.flushCount)
        fakeDelegate.clearRecordedBytes()

        val second = ByteBuffer.allocateDirect(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putFloat(0.0f)
            putFloat(0.125f)
            flip()
        }
        fakeDelegate.nextWriteCaps = ArrayDeque() // unlimited
        assertTrue(audioOutput.write(second, 0, 20L))

        val expectedSecond = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN)
        BitPerfectPcmConverter.convertSamples(
            input = second.duplicate().apply { clear() },
            inputStartOffset = 0,
            sampleCount = 2,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            output = expectedSecond,
            outputEncoding = C.ENCODING_PCM_24BIT,
        )
        assertArrayEquals(expectedSecond.array(), fakeDelegate.writtenBytes())
    }

    @Test
    fun `canReuseAudioOutput checks activeTarget transitions and delegates when unchanged`() {
        val targetA = BitPerfectTarget(1, C.ENCODING_PCM_24BIT, 96_000, stereoMask)
        val targetB = BitPerfectTarget(1, C.ENCODING_PCM_32BIT, 96_000, stereoMask)
        var resolvedTarget: BitPerfectTarget? = targetA

        val output = BitPerfectAudioOutput(
            delegate = FakeAudioOutput(),
            inputEncoding = C.ENCODING_PCM_FLOAT,
            targetEncoding = C.ENCODING_PCM_24BIT,
            channelCount = 2,
            activeTarget = targetA,
            resolveCurrentTarget = { resolvedTarget },
        )

        val formatConfig = AudioOutputProvider.FormatConfig.Builder(
            Format.Builder()
                .setSampleMimeType(MimeTypes.AUDIO_RAW)
                .setSampleRate(96_000)
                .setChannelCount(2)
                .setPcmEncoding(C.ENCODING_PCM_FLOAT)
                .build(),
        ).build()

        val currentConfig = AudioOutputProvider.OutputConfig.Builder()
            .setEncoding(C.ENCODING_PCM_FLOAT)
            .setSampleRate(96_000)
            .setChannelMask(stereoMask)
            .setBufferSize(4096)
            .build()
        val sameConfig = currentConfig.buildUpon().build()
        val differentRateConfig = currentConfig.buildUpon().setSampleRate(48_000).build()

        assertTrue(output.canReuseAudioOutput(currentConfig, formatConfig, sameConfig))
        assertFalse(output.canReuseAudioOutput(currentConfig, formatConfig, differentRateConfig))

        resolvedTarget = targetB
        assertFalse(output.canReuseAudioOutput(currentConfig, formatConfig, sameConfig))

        resolvedTarget = null
        assertFalse(output.canReuseAudioOutput(currentConfig, formatConfig, sameConfig))
    }

    @Test
    fun `setPlaybackParameters is ignored in bit-perfect mode and forwarded otherwise`() {
        val customParams = PlaybackParameters(1.5f, 1.1f)

        val bitPerfectDelegate = FakeAudioOutput()
        val bitPerfectTarget = BitPerfectTarget(1, C.ENCODING_PCM_24BIT, 48_000, stereoMask)
        val bitPerfectOutput = BitPerfectAudioOutput(
            delegate = bitPerfectDelegate,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            targetEncoding = C.ENCODING_PCM_24BIT,
            channelCount = 2,
            activeTarget = bitPerfectTarget,
            resolveCurrentTarget = { bitPerfectTarget },
        )
        bitPerfectOutput.setPlaybackParameters(customParams)
        assertEquals(0, bitPerfectDelegate.setPlaybackParametersCalls)
        assertEquals(PlaybackParameters.DEFAULT, bitPerfectOutput.playbackParameters)

        val standardDelegate = FakeAudioOutput()
        val standardOutput = BitPerfectAudioOutput(
            delegate = standardDelegate,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            targetEncoding = C.ENCODING_PCM_FLOAT,
            channelCount = 2,
            activeTarget = null,
            resolveCurrentTarget = { null },
        )
        standardOutput.setPlaybackParameters(customParams)
        assertEquals(1, standardDelegate.setPlaybackParametersCalls)
        assertEquals(customParams, standardOutput.playbackParameters)
    }

    @Test
    fun `audio output consumes trailing sub-frame remainder without spinning`() {
        val fakeDelegate = FakeAudioOutput()
        val target = BitPerfectTarget(1, C.ENCODING_PCM_24BIT, 48_000, stereoMask)
        val output = BitPerfectAudioOutput(
            delegate = fakeDelegate,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            targetEncoding = C.ENCODING_PCM_24BIT,
            channelCount = 2,
            activeTarget = target,
            resolveCurrentTarget = { target },
        )

        // 1 stereo float frame (8 bytes) + 3 trailing sub-frame bytes (< inputFrameSize=8)
        val input = ByteBuffer.allocateDirect(11).order(ByteOrder.LITTLE_ENDIAN).apply {
            putFloat(0.25f)
            putFloat(-0.25f)
            put(1)
            put(2)
            put(3)
            flip()
        }

        assertTrue(output.write(input, 0, 100L))
        assertFalse(input.hasRemaining())
        assertEquals(6, fakeDelegate.writtenBytes().size)
    }

    @Test
    fun `write exception resets pending conversion state for clean retry`() {
        val fakeDelegate = FakeAudioOutput()
        val target = BitPerfectTarget(1, C.ENCODING_PCM_24BIT, 48_000, stereoMask)
        val output = BitPerfectAudioOutput(
            delegate = fakeDelegate,
            inputEncoding = C.ENCODING_PCM_FLOAT,
            targetEncoding = C.ENCODING_PCM_24BIT,
            channelCount = 2,
            activeTarget = target,
            resolveCurrentTarget = { target },
        )

        val buffer = ByteBuffer.allocateDirect(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putFloat(0.5f)
            putFloat(-0.5f)
            flip()
        }

        fakeDelegate.throwOnNextWrite = true
        var threw = false
        try {
            output.write(buffer, 0, 10L)
        } catch (_: AudioOutput.WriteException) {
            threw = true
        }
        assertTrue(threw)

        // Retrying with the same buffer should reconvert cleanly and succeed
        fakeDelegate.throwOnNextWrite = false
        assertTrue(output.write(buffer, 0, 10L))
        assertEquals(6, fakeDelegate.writtenBytes().size)
    }

    @Test
    fun `bit-perfect decision reports fallback on lossy 16-bit truncation and unsupported sdk`() {
        assertEquals(
            BitPerfectAudioStatus.Inactive,
            BitPerfectUsbAudioOutputProvider.evaluateBitPerfectDecision(
                inputEncoding = C.ENCODING_PCM_24BIT,
                target = BitPerfectTarget(1, C.ENCODING_PCM_24BIT, 96_000, stereoMask),
                deviceName = "DAC",
                bitPerfectEnabled = false,
                sdkInt = 34,
            ),
        )
        assertEquals(
            BitPerfectAudioStatus.UnsupportedAndroidVersion,
            BitPerfectUsbAudioOutputProvider.evaluateBitPerfectDecision(
                inputEncoding = C.ENCODING_PCM_24BIT,
                target = BitPerfectTarget(1, C.ENCODING_PCM_24BIT, 96_000, stereoMask),
                deviceName = "DAC",
                bitPerfectEnabled = true,
                sdkInt = 33,
            ),
        )
        val truncation = BitPerfectUsbAudioOutputProvider.evaluateBitPerfectDecision(
            inputEncoding = C.ENCODING_PCM_24BIT,
            target = BitPerfectTarget(1, C.ENCODING_PCM_16BIT, 96_000, stereoMask),
            deviceName = "DAC",
            bitPerfectEnabled = true,
            sdkInt = 34,
        )
        assertTrue(truncation is BitPerfectAudioStatus.Fallback)

        val active = BitPerfectUsbAudioOutputProvider.evaluateBitPerfectDecision(
            inputEncoding = C.ENCODING_PCM_FLOAT,
            target = BitPerfectTarget(1, C.ENCODING_PCM_24BIT, 96_000, stereoMask),
            deviceName = "FiiO KA13",
            bitPerfectEnabled = true,
            sdkInt = 34,
        )
        assertEquals(BitPerfectAudioStatus.Active("FiiO KA13", 96_000, 24), active)
    }

    private fun readInt24Le(
        buf: ByteBuffer,
        offset: Int,
    ): Int {
        val b0 = buf.get(offset).toInt() and 0xFF
        val b1 = buf.get(offset + 1).toInt() and 0xFF
        val b2 = buf.get(offset + 2).toInt()
        return b0 or (b1 shl 8) or (b2 shl 16)
    }

    private class FakeAudioOutput : AudioOutput {
        private val out = ByteArrayOutputStream()
        private var currentParams = PlaybackParameters.DEFAULT
        var nextWriteCaps: ArrayDeque<Int> = ArrayDeque()
        var flushCount: Int = 0
        var setPlaybackParametersCalls: Int = 0
        var throwOnNextWrite: Boolean = false

        fun writtenBytes(): ByteArray = out.toByteArray()

        fun clearRecordedBytes() {
            out.reset()
        }

        override fun write(
            buffer: ByteBuffer,
            encodedAccessUnitCount: Int,
            presentationTimeUs: Long,
        ): Boolean {
            if (throwOnNextWrite) {
                throwOnNextWrite = false
                throw AudioOutput.WriteException(1, false)
            }
            val remaining = buffer.remaining()
            val cap = if (nextWriteCaps.isEmpty()) remaining else minOf(remaining, nextWriteCaps.removeFirst())
            if (cap > 0) {
                val chunk = ByteArray(cap)
                buffer.get(chunk)
                out.write(chunk)
            }
            return !buffer.hasRemaining()
        }

        override fun play() = Unit
        override fun pause() = Unit
        override fun flush() {
            flushCount += 1
        }
        override fun stop() = Unit
        override fun release() = Unit
        override fun setVolume(volume: Float) = Unit
        override fun isOffloadedPlayback(): Boolean = false
        override fun getAudioSessionId(): Int = 0
        override fun getSampleRate(): Int = 48_000
        override fun getBufferSizeInFrames(): Long = 1024L
        override fun getPositionUs(): Long = 0L
        override fun getPlaybackParameters(): PlaybackParameters = currentParams
        override fun isStalled(): Boolean = false
        override fun addListener(listener: AudioOutput.Listener) = Unit
        override fun removeListener(listener: AudioOutput.Listener) = Unit
        override fun setPlaybackParameters(playbackParameters: PlaybackParameters) {
            setPlaybackParametersCalls += 1
            currentParams = playbackParameters
        }
        override fun setOffloadDelayPadding(delayInFrames: Int, paddingInFrames: Int) = Unit
        override fun setOffloadEndOfStream() = Unit
        override fun attachAuxEffect(effectId: Int) = Unit
        override fun setAuxEffectSendLevel(level: Float) = Unit
        override fun setPreferredDevice(audioDeviceInfo: AudioDeviceInfo?) = Unit
    }
}
