package dev.imashk.sono.core.media.cast

/**
 * Windows playback queues before sending `QUEUE_LOAD` to a Chromecast receiver.
 *
 * The Google Cast WebSocket protocol enforces a ~64 KB message size limit.
 * This builder caps both the item count and the estimated serialized JSON
 * payload size while keeping exact index mappings back to Sono's full queue.
 */
data class CastQueueWindow<T>(
    val items: List<T>,
    val windowStartIndex: Int,
    val windowEndIndexExclusive: Int,
    val localStartIndex: Int,
    val originalStartIndex: Int,
    val originalQueueSize: Int,
    val estimatedPayloadBytes: Int,
) {
    fun toOriginalIndex(windowIndex: Int): Int? {
        if (windowIndex !in items.indices) return null
        return windowStartIndex + windowIndex
    }

    fun toWindowIndex(originalIndex: Int): Int? {
        if (originalIndex !in windowStartIndex until windowEndIndexExclusive) return null
        return originalIndex - windowStartIndex
    }
}

object CastQueueBuilder {
    const val DEFAULT_MAX_WINDOW_SIZE: Int = 40

    /**
     * Conservative ceiling below Cast's 64 KB WebSocket limit to leave room
     * for JSON envelope fields, custom data, and receiver framing.
     */
    const val DEFAULT_MAX_PAYLOAD_BYTES: Int = 48_000

    const val MAX_METADATA_FIELD_CHARS: Int = 128

    private const val ENVELOPE_OVERHEAD_BYTES: Int = 512
    private const val ITEM_FRAMING_OVERHEAD_BYTES: Int = 420

    fun truncateMetadataField(
        value: String?,
        maxChars: Int = MAX_METADATA_FIELD_CHARS,
    ): String? {
        val trimmed = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (maxChars <= 0) return ""
        return if (trimmed.length <= maxChars) trimmed else trimmed.take(maxChars)
    }

    /**
     * Estimates the worst-case UTF-8 byte footprint of a Cast `QueueItem` JSON object.
     */
    fun estimateItemPayloadBytes(
        title: String?,
        artist: String?,
        album: String?,
        contentUrl: String,
        artworkUrl: String?,
        mimeType: String?,
        mediaId: String? = null,
    ): Int {
        var bytes = ITEM_FRAMING_OVERHEAD_BYTES
        bytes += jsonEscapedUtf8Length(title)
        bytes += jsonEscapedUtf8Length(artist)
        bytes += jsonEscapedUtf8Length(album)
        bytes += jsonEscapedUtf8Length(contentUrl)
        bytes += jsonEscapedUtf8Length(artworkUrl)
        bytes += jsonEscapedUtf8Length(mimeType)
        bytes += jsonEscapedUtf8Length(mediaId)
        return bytes
    }

    /**
     * Selects a contiguous sub-list of [items] containing [currentIndex] whose
     * item count does not exceed [maxWindowSize] and whose estimated payload
     * does not exceed [maxPayloadBytes] (the current item is always included).
     *
     * Expansion favors upcoming tracks slightly (roughly 2 ahead per 1 behind)
     * so users always have plenty of look-ahead while still being able to skip back.
     */
    fun <T> buildWindow(
        items: List<T>,
        currentIndex: Int,
        maxWindowSize: Int = DEFAULT_MAX_WINDOW_SIZE,
        maxPayloadBytes: Int = DEFAULT_MAX_PAYLOAD_BYTES,
        estimateItemBytes: (T) -> Int,
    ): CastQueueWindow<T> {
        if (items.isEmpty()) {
            return CastQueueWindow(
                items = emptyList(),
                windowStartIndex = 0,
                windowEndIndexExclusive = 0,
                localStartIndex = 0,
                originalStartIndex = 0,
                originalQueueSize = 0,
                estimatedPayloadBytes = ENVELOPE_OVERHEAD_BYTES,
            )
        }

        val effectiveMaxItems = maxWindowSize.coerceAtLeast(1)
        val clampedCurrent = currentIndex.coerceIn(0, items.lastIndex)

        var start = clampedCurrent
        var endExclusive = clampedCurrent + 1
        var payloadBytes = ENVELOPE_OVERHEAD_BYTES + estimateItemBytes(items[clampedCurrent]).coerceAtLeast(0)

        var forwardTurnsSinceBackward = 0

        while (endExclusive - start < effectiveMaxItems) {
            val canExtendBackward = start > 0
            val canExtendForward = endExclusive < items.size
            if (!canExtendBackward && !canExtendForward) break

            val tryForwardFirst = canExtendForward && (!canExtendBackward || forwardTurnsSinceBackward < 2)

            if (tryForwardFirst) {
                val nextBytes = estimateItemBytes(items[endExclusive]).coerceAtLeast(0)
                if (payloadBytes + nextBytes <= maxPayloadBytes) {
                    payloadBytes += nextBytes
                    endExclusive++
                    forwardTurnsSinceBackward++
                    continue
                }
                if (canExtendBackward) {
                    val prevBytes = estimateItemBytes(items[start - 1]).coerceAtLeast(0)
                    if (payloadBytes + prevBytes <= maxPayloadBytes) {
                        payloadBytes += prevBytes
                        start--
                        forwardTurnsSinceBackward = 0
                        continue
                    }
                }
                break
            } else {
                val prevBytes = estimateItemBytes(items[start - 1]).coerceAtLeast(0)
                if (payloadBytes + prevBytes <= maxPayloadBytes) {
                    payloadBytes += prevBytes
                    start--
                    forwardTurnsSinceBackward = 0
                    continue
                }
                if (canExtendForward) {
                    val nextBytes = estimateItemBytes(items[endExclusive]).coerceAtLeast(0)
                    if (payloadBytes + nextBytes <= maxPayloadBytes) {
                        payloadBytes += nextBytes
                        endExclusive++
                        forwardTurnsSinceBackward++
                        continue
                    }
                }
                break
            }
        }

        return CastQueueWindow(
            items = items.subList(start, endExclusive),
            windowStartIndex = start,
            windowEndIndexExclusive = endExclusive,
            localStartIndex = clampedCurrent - start,
            originalStartIndex = clampedCurrent,
            originalQueueSize = items.size,
            estimatedPayloadBytes = payloadBytes,
        )
    }

    private fun jsonEscapedUtf8Length(value: String?): Int {
        if (value.isNullOrEmpty()) return 0
        var total = 0
        for (ch in value) {
            total += when {
                ch == '"' || ch == '\\' || ch == '\n' || ch == '\r' || ch == '\t' -> 2
                ch.code < 0x20 -> 6 // \u00XX
                ch.code < 0x80 -> 1
                ch.code < 0x800 -> 2
                Character.isHighSurrogate(ch) || Character.isLowSurrogate(ch) -> 2
                else -> 3
            }
        }
        return total
    }
}
