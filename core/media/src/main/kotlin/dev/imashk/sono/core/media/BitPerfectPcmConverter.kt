package dev.imashk.sono.core.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToLong

internal data class BitPerfectMixerCandidate(
    val encoding: Int,
    val sampleRate: Int,
    val channelMask: Int,
    val isBitPerfect: Boolean,
)

@OptIn(UnstableApi::class)
internal object BitPerfectMixerMatcher {

    fun findBestCandidate(
        candidates: List<BitPerfectMixerCandidate>,
        inputEncoding: Int,
        sampleRate: Int,
        channelMask: Int,
    ): BitPerfectMixerCandidate? = candidates
        .asSequence()
        .filter { candidate ->
            candidate.isBitPerfect &&
                candidate.sampleRate == sampleRate &&
                candidate.channelMask == channelMask &&
                BitPerfectPcmConverter.canConvert(inputEncoding, candidate.encoding)
        }
        .minByOrNull { candidate ->
            preferenceRank(inputEncoding = inputEncoding, candidateEncoding = candidate.encoding)
        }

    private fun preferenceRank(
        inputEncoding: Int,
        candidateEncoding: Int,
    ): Int = if (inputEncoding == C.ENCODING_PCM_16BIT) {
        when (candidateEncoding) {
            C.ENCODING_PCM_16BIT -> 0
            C.ENCODING_PCM_32BIT -> 1
            C.ENCODING_PCM_24BIT -> 2
            C.ENCODING_PCM_FLOAT -> 3
            else -> 4
        }
    } else {
        if (candidateEncoding == inputEncoding) {
            0
        } else {
            when (candidateEncoding) {
                C.ENCODING_PCM_32BIT -> 1
                C.ENCODING_PCM_24BIT -> 2
                C.ENCODING_PCM_FLOAT -> 3
                C.ENCODING_PCM_16BIT -> 4
                else -> 5
            }
        }
    }
}

@OptIn(UnstableApi::class)
internal object BitPerfectPcmConverter {

    fun byteDepth(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_16BIT -> 2
        C.ENCODING_PCM_24BIT -> 3
        C.ENCODING_PCM_32BIT,
        C.ENCODING_PCM_FLOAT,
        -> 4
        else -> 0
    }

    fun canConvert(
        inputEncoding: Int,
        outputEncoding: Int,
    ): Boolean = byteDepth(inputEncoding) > 0 && byteDepth(outputEncoding) > 0

    fun convertSamples(
        input: ByteBuffer,
        inputStartOffset: Int,
        sampleCount: Int,
        inputEncoding: Int,
        output: ByteBuffer,
        outputEncoding: Int,
    ) {
        require(canConvert(inputEncoding, outputEncoding)) {
            "Unsupported PCM conversion: $inputEncoding -> $outputEncoding"
        }
        val src = input.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        output.order(ByteOrder.LITTLE_ENDIAN)
        output.clear()

        if (sampleCount <= 0) {
            output.flip()
            return
        }

        if (inputEncoding == outputEncoding) {
            val byteCount = sampleCount * byteDepth(inputEncoding)
            src.limit(inputStartOffset + byteCount)
            src.position(inputStartOffset)
            output.put(src)
            output.flip()
            return
        }

        when {
            inputEncoding == C.ENCODING_PCM_FLOAT && outputEncoding == C.ENCODING_PCM_32BIT -> {
                for (i in 0 until sampleCount) {
                    val f = src.getFloat(inputStartOffset + i * 4)
                    val v = if (f.isNaN()) {
                        0
                    } else {
                        (f.toDouble() * 2147483648.0)
                            .roundToLong()
                            .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
                            .toInt()
                    }
                    output.putInt(v)
                }
            }

            inputEncoding == C.ENCODING_PCM_FLOAT && outputEncoding == C.ENCODING_PCM_24BIT -> {
                for (i in 0 until sampleCount) {
                    val f = src.getFloat(inputStartOffset + i * 4)
                    val v = if (f.isNaN()) {
                        0
                    } else {
                        (f.toDouble() * 8388608.0)
                            .roundToLong()
                            .coerceIn(-8388608L, 8388607L)
                            .toInt()
                    }
                    putInt24Le(output, v)
                }
            }

            inputEncoding == C.ENCODING_PCM_FLOAT && outputEncoding == C.ENCODING_PCM_16BIT -> {
                for (i in 0 until sampleCount) {
                    val f = src.getFloat(inputStartOffset + i * 4)
                    val v = if (f.isNaN()) {
                        0
                    } else {
                        (f.toDouble() * 32768.0)
                            .roundToLong()
                            .coerceIn(Short.MIN_VALUE.toLong(), Short.MAX_VALUE.toLong())
                            .toInt()
                    }
                    output.putShort(v.toShort())
                }
            }

            inputEncoding == C.ENCODING_PCM_16BIT && outputEncoding == C.ENCODING_PCM_24BIT -> {
                for (i in 0 until sampleCount) {
                    val s = src.getShort(inputStartOffset + i * 2).toInt()
                    output.put(0)
                    output.put((s and 0xFF).toByte())
                    output.put(((s ushr 8) and 0xFF).toByte())
                }
            }

            inputEncoding == C.ENCODING_PCM_16BIT && outputEncoding == C.ENCODING_PCM_32BIT -> {
                for (i in 0 until sampleCount) {
                    output.putInt(src.getShort(inputStartOffset + i * 2).toInt() shl 16)
                }
            }

            inputEncoding == C.ENCODING_PCM_16BIT && outputEncoding == C.ENCODING_PCM_FLOAT -> {
                for (i in 0 until sampleCount) {
                    output.putFloat(src.getShort(inputStartOffset + i * 2).toFloat() / 32768.0f)
                }
            }

            inputEncoding == C.ENCODING_PCM_24BIT && outputEncoding == C.ENCODING_PCM_32BIT -> {
                for (i in 0 until sampleCount) {
                    val sample24 = getInt24Le(src, inputStartOffset + i * 3)
                    output.putInt(sample24 shl 8)
                }
            }

            inputEncoding == C.ENCODING_PCM_24BIT && outputEncoding == C.ENCODING_PCM_16BIT -> {
                for (i in 0 until sampleCount) {
                    val sample24 = getInt24Le(src, inputStartOffset + i * 3)
                    output.putShort((sample24 shr 8).toShort())
                }
            }

            inputEncoding == C.ENCODING_PCM_24BIT && outputEncoding == C.ENCODING_PCM_FLOAT -> {
                for (i in 0 until sampleCount) {
                    val sample24 = getInt24Le(src, inputStartOffset + i * 3)
                    output.putFloat(sample24.toFloat() / 8388608.0f)
                }
            }

            inputEncoding == C.ENCODING_PCM_32BIT && outputEncoding == C.ENCODING_PCM_24BIT -> {
                for (i in 0 until sampleCount) {
                    val sample24 = src.getInt(inputStartOffset + i * 4) shr 8
                    putInt24Le(output, sample24)
                }
            }

            inputEncoding == C.ENCODING_PCM_32BIT && outputEncoding == C.ENCODING_PCM_16BIT -> {
                for (i in 0 until sampleCount) {
                    output.putShort((src.getInt(inputStartOffset + i * 4) shr 16).toShort())
                }
            }

            inputEncoding == C.ENCODING_PCM_32BIT && outputEncoding == C.ENCODING_PCM_FLOAT -> {
                for (i in 0 until sampleCount) {
                    output.putFloat((src.getInt(inputStartOffset + i * 4).toDouble() / 2147483648.0).toFloat())
                }
            }

            else -> error("Unhandled PCM conversion: $inputEncoding -> $outputEncoding")
        }

        output.flip()
    }

    private fun getInt24Le(
        src: ByteBuffer,
        offset: Int,
    ): Int {
        val b0 = src.get(offset).toInt() and 0xFF
        val b1 = src.get(offset + 1).toInt() and 0xFF
        val b2 = src.get(offset + 2).toInt() // sign-extended MSB
        return b0 or (b1 shl 8) or (b2 shl 16)
    }

    private fun putInt24Le(
        output: ByteBuffer,
        value: Int,
    ) {
        output.put((value and 0xFF).toByte())
        output.put(((value ushr 8) and 0xFF).toByte())
        output.put(((value ushr 16) and 0xFF).toByte())
    }
}
