package dev.imashk.sono.core.data.metadata

data class LyricWord(
    val startMs: Long,
    val endMs: Long?,
    val text: String,
)

data class LyricLine(
    val timestampMs: Long?,
    val text: String,
    val words: List<LyricWord> = emptyList(),
)

data class ParsedLyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
)

object LrcParser {

    private val bracketTimestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val angleTimestampRegex = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")
    private val metadataTagRegex = Regex("""^\[(ti|ar|al|au|by|length|re|ve|la):.*]$""", RegexOption.IGNORE_CASE)
    private val offsetRegex = Regex("""^\[offset:([+-]?\d+)]$""", RegexOption.IGNORE_CASE)

    fun parse(rawText: String): ParsedLyrics? {
        val cleaned = rawText.removePrefix("\uFEFF")
        val rawLines = cleaned.lines()
        if (rawLines.all { it.isBlank() }) return null

        var offsetMs = 0L
        for (line in rawLines) {
            val trimmed = line.trim()
            val match = offsetRegex.matchEntire(trimmed)
            if (match != null) {
                offsetMs = match.groupValues[1].toLongOrNull() ?: 0L
            }
        }

        val syncedLines = ArrayList<LyricLine>()
        val plainLines = ArrayList<LyricLine>()

        for (rawLine in rawLines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (metadataTagRegex.matches(trimmed) || offsetRegex.matches(trimmed)) continue

            val (leadingTimestamps, remainder) = extractLeadingTimestamps(trimmed, offsetMs)
            if (leadingTimestamps.isNotEmpty()) {
                val baseTimestamp = leadingTimestamps.first()
                val (cleanText, baseWords) = parseInlineWords(
                    content = remainder,
                    lineStartMs = baseTimestamp,
                    offsetMs = offsetMs,
                )
                if (cleanText.isEmpty()) continue

                for (lineTs in leadingTimestamps) {
                    val deltaMs = lineTs - baseTimestamp
                    val shiftedWords = if (deltaMs == 0L || baseWords.isEmpty()) {
                        baseWords
                    } else {
                        baseWords.map { word ->
                            word.copy(
                                startMs = (word.startMs + deltaMs).coerceAtLeast(0L),
                                endMs = word.endMs?.let { (it + deltaMs).coerceAtLeast(0L) },
                            )
                        }
                    }
                    syncedLines.add(
                        LyricLine(
                            timestampMs = lineTs,
                            text = cleanText,
                            words = shiftedWords,
                        ),
                    )
                }
            } else {
                val plainText = angleTimestampRegex.replace(trimmed, "").trim()
                if (plainText.isNotEmpty()) {
                    plainLines.add(LyricLine(timestampMs = null, text = plainText))
                }
            }
        }

        return when {
            syncedLines.isNotEmpty() -> ParsedLyrics(
                lines = syncedLines.sortedBy { it.timestampMs ?: 0L },
                isSynced = true,
            )

            plainLines.isNotEmpty() -> ParsedLyrics(
                lines = plainLines,
                isSynced = false,
            )

            else -> null
        }
    }

    fun activeLineIndex(
        lines: List<LyricLine>,
        positionMs: Long,
    ): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            val ts = lines[i].timestampMs ?: continue
            if (ts <= positionMs) {
                active = i
            } else {
                break
            }
        }
        return active
    }

    private fun extractLeadingTimestamps(
        line: String,
        offsetMs: Long,
    ): Pair<List<Long>, String> {
        val timestamps = ArrayList<Long>()
        var cursor = 0
        while (cursor < line.length) {
            while (cursor < line.length && line[cursor].isWhitespace()) {
                cursor++
            }
            val match = bracketTimestampRegex.matchAt(line, cursor) ?: break
            parseTimestampMatch(match, offsetMs)?.let(timestamps::add)
            cursor = match.range.last + 1
        }
        return timestamps to line.substring(cursor)
    }

    private fun parseInlineWords(
        content: String,
        lineStartMs: Long,
        offsetMs: Long,
    ): Pair<String, List<LyricWord>> {
        val angleMatches = angleTimestampRegex.findAll(content).toList()
        if (angleMatches.isNotEmpty()) {
            return buildWordsFromMatches(content, angleMatches, lineStartMs, offsetMs)
        }
        val inlineBracketMatches = bracketTimestampRegex.findAll(content).toList()
        if (inlineBracketMatches.isNotEmpty()) {
            return buildWordsFromMatches(content, inlineBracketMatches, lineStartMs, offsetMs)
        }
        return content.trim() to emptyList()
    }

    private fun buildWordsFromMatches(
        content: String,
        matches: List<MatchResult>,
        lineStartMs: Long,
        offsetMs: Long,
    ): Pair<String, List<LyricWord>> {
        val rawSegments = ArrayList<Pair<Long, String>>()
        var trailingEndMs: Long? = null

        val leadingText = content.substring(0, matches.first().range.first)
        if (leadingText.isNotBlank()) {
            rawSegments.add(lineStartMs to leadingText.trimStart())
        }

        for (i in matches.indices) {
            val match = matches[i]
            val ts = parseTimestampMatch(match, offsetMs) ?: lineStartMs
            val segStart = match.range.last + 1
            val segEnd = if (i + 1 < matches.size) matches[i + 1].range.first else content.length
            val segmentText = content.substring(segStart, segEnd)
            if (segmentText.isNotEmpty()) {
                rawSegments.add(ts to segmentText)
            } else if (i == matches.lastIndex) {
                trailingEndMs = ts
            }
        }

        if (rawSegments.isEmpty()) return "" to emptyList()

        // Trim leading whitespace on first segment and trailing whitespace on last segment
        val normalized = rawSegments.mapIndexed { idx, (ts, seg) ->
            var text = seg
            if (idx == 0) text = text.trimStart()
            if (idx == rawSegments.lastIndex) text = text.trimEnd()
            ts to text
        }.filter { it.second.isNotEmpty() }

        if (normalized.isEmpty()) return "" to emptyList()

        val words = normalized.mapIndexed { idx, (startMs, text) ->
            val endMs = if (idx + 1 < normalized.size) {
                normalized[idx + 1].first
            } else {
                trailingEndMs
            }
            LyricWord(startMs = startMs, endMs = endMs, text = text)
        }
        val cleanText = words.joinToString(separator = "") { it.text }.trim()
        return cleanText to words
    }

    private fun parseTimestampMatch(
        match: MatchResult,
        offsetMs: Long,
    ): Long? {
        val minutes = match.groupValues[1].toLongOrNull() ?: return null
        val seconds = match.groupValues[2].toLongOrNull() ?: return null
        val fracStr = match.groupValues[3]
        val fractionMs = when (fracStr.length) {
            0 -> 0L
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            else -> fracStr.take(3).toLongOrNull() ?: 0L
        }
        return ((minutes * 60L + seconds) * 1000L + fractionMs + offsetMs).coerceAtLeast(0L)
    }
}
