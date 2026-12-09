package dev.imashk.sono.core.data.metadata

data class LyricLine(
    val timestampMs: Long?,
    val text: String,
)

data class ParsedLyrics(
    val lines: List<LyricLine>,
    val isSynced: Boolean,
)

object LrcParser {

    private val timestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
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

            val matches = timestampRegex.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val lastEnd = matches.last().range.last + 1
                val lyricText = trimmed.substring(lastEnd).trim()
                if (lyricText.isEmpty()) continue

                for (match in matches) {
                    val minutes = match.groupValues[1].toLongOrNull() ?: continue
                    val seconds = match.groupValues[2].toLongOrNull() ?: continue
                    val fracStr = match.groupValues[3]
                    val fractionMs = when (fracStr.length) {
                        0 -> 0L
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        else -> fracStr.take(3).toLongOrNull() ?: 0L
                    }
                    val totalMs = ((minutes * 60L + seconds) * 1000L + fractionMs + offsetMs)
                        .coerceAtLeast(0L)
                    syncedLines.add(LyricLine(timestampMs = totalMs, text = lyricText))
                }
            } else {
                plainLines.add(LyricLine(timestampMs = null, text = trimmed))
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
}
