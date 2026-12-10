package dev.imashk.sono.core.ui.screens

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import dev.imashk.sono.core.ui.model.UiLyricLine

internal data class TimedWordSpan(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

internal object LyricsWordSync {

    fun activeLineIndex(
        lines: List<UiLyricLine>,
        isSynced: Boolean,
        positionMs: Long,
    ): Int {
        if (!isSynced || lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            val ts = lines[i].timestampMs ?: continue
            if (ts <= positionMs) active = i else break
        }
        return active
    }

    fun resolveTimedWords(
        line: UiLyricLine,
        nextLineTimestampMs: Long?,
        trackDurationMs: Long,
    ): List<TimedWordSpan> {
        val lineStartMs = line.timestampMs ?: return emptyList()
        if (line.words.isNotEmpty()) {
            return line.words.mapIndexed { index, word ->
                val inferredEnd = word.endMs
                    ?: line.words.getOrNull(index + 1)?.startMs
                    ?: nextLineTimestampMs?.takeIf { it > word.startMs }
                    ?: (word.startMs + 600L)
                TimedWordSpan(
                    text = word.text,
                    startMs = word.startMs,
                    endMs = inferredEnd.coerceAtLeast(word.startMs + 1L),
                )
            }
        }

        val tokens = tokenizePreservingSpaces(line.text)
        if (tokens.isEmpty()) return emptyList()

        val rawEndMs = nextLineTimestampMs?.takeIf { it > lineStartMs }
            ?: trackDurationMs.takeIf { it > lineStartMs }
            ?: (lineStartMs + 4_000L)
        val rawDurationMs = rawEndMs - lineStartMs
        val charCount = line.text.count { !it.isWhitespace() }.coerceAtLeast(1)
        val maxReasonableDurationMs = (charCount * 220L).coerceIn(3_500L, 10_000L)
        val effectiveDurationMs = rawDurationMs.coerceIn(400L, maxReasonableDurationMs)

        val weights = tokens.map { token ->
            token.trim().length.coerceAtLeast(2).toDouble()
        }
        val totalWeight = weights.sum().coerceAtLeast(1.0)

        var accumulatedWeight = 0.0
        return tokens.mapIndexed { index, token ->
            val startOffset = ((accumulatedWeight / totalWeight) * effectiveDurationMs).toLong()
            accumulatedWeight += weights[index]
            val endOffset = if (index == tokens.lastIndex) {
                effectiveDurationMs
            } else {
                ((accumulatedWeight / totalWeight) * effectiveDurationMs).toLong()
            }
            val startMs = lineStartMs + startOffset
            val endMs = (lineStartMs + endOffset).coerceAtLeast(startMs + 1L)
            TimedWordSpan(
                text = token,
                startMs = startMs,
                endMs = endMs,
            )
        }
    }

    fun wordProgress(
        span: TimedWordSpan,
        positionMs: Long,
    ): Float = when {
        positionMs < span.startMs -> 0f
        positionMs >= span.endMs -> 1f
        else -> (
            (positionMs - span.startMs).toFloat() /
                (span.endMs - span.startMs).coerceAtLeast(1L).toFloat()
            ).coerceIn(0f, 1f)
    }

    private fun tokenizePreservingSpaces(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val result = ArrayList<String>()
        var i = 0
        while (i < text.length) {
            val start = i
            while (i < text.length && !text[i].isWhitespace()) i++
            while (i < text.length && text[i].isWhitespace()) i++
            if (i > start) {
                result.add(text.substring(start, i))
            }
        }
        return result
    }
}

internal fun buildWordSyncedAnnotatedString(
    spans: List<TimedWordSpan>,
    fallbackText: String,
    positionMs: Long,
    highlightedColor: Color,
    upcomingColor: Color,
): AnnotatedString {
    if (spans.isEmpty()) {
        return AnnotatedString(fallbackText)
    }
    return buildAnnotatedString {
        for (span in spans) {
            val progress = LyricsWordSync.wordProgress(span, positionMs)
            val color = when {
                progress <= 0f -> upcomingColor
                progress >= 1f -> highlightedColor
                else -> lerp(upcomingColor, highlightedColor, 0.35f + 0.65f * progress)
            }
            withStyle(SpanStyle(color = color)) {
                append(span.text)
            }
        }
    }
}
