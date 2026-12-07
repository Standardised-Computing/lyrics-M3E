package io.github.standardisedcomputing.lyricsm3e.lyrics.parser

import io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricWord
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricsFormat

data class ParsedLyrics(val format: LyricsFormat, val lines: List<LyricLine>) {
    val isSynced: Boolean get() = format != LyricsFormat.PLAIN_TEXT
}

object LyricsParserFactory {
    fun parse(raw: String): ParsedLyrics {
        val format = detectFormat(raw)
        val lines = when (format) {
            LyricsFormat.PLAIN_TEXT -> PlainTextParser.parse(raw)
            LyricsFormat.LRC -> LrcParser.parse(raw)
            LyricsFormat.ENHANCED_LRC -> EnhancedLrcParser.parse(raw)
            LyricsFormat.TTML -> TtmlParser.parse(raw)
        }
        return ParsedLyrics(format, lines)
    }

    fun detectFormat(raw: String): LyricsFormat {
        val trimmed = raw.trim()
        if (trimmed.startsWith("<?xml", ignoreCase = true) || raw.contains("<tt", ignoreCase = true)) {
            return LyricsFormat.TTML
        }
        if (WORD_TAG_REGEX.containsMatchIn(raw)) return LyricsFormat.ENHANCED_LRC
        if (LRC_TIMESTAMP_REGEX.containsMatchIn(raw)) return LyricsFormat.LRC
        return LyricsFormat.PLAIN_TEXT
    }
}

object PlainTextParser {
    fun parse(raw: String): List<LyricLine> {
        if (raw.isBlank()) return emptyList()
        // trimEnd() also removes the \r of CRLF pairs; leading spaces are kept.
        val kept = raw.split('\n')
            .map { it.trimEnd() }
            .dropWhile { it.isEmpty() }
            .dropLastWhile { it.isEmpty() }
        return kept.mapIndexed { index, text ->
            LyricLine(startMs = index.toLong() * 1000L, text = text)
        }
    }
}

object LrcParser {
    fun parse(raw: String): List<LyricLine> {
        if (raw.isBlank()) return emptyList()
        val offsetMs = findOffsetMs(raw)
        val entries = mutableListOf<TimedText>()
        for (line in raw.split('\n')) {
            entries.addAll(parseBracketLine(line, offsetMs) ?: continue)
        }
        // End rule for synced lines: next line's start, null for the last line.
        val sorted = entries.sortedBy { it.startMs }
        return sorted.mapIndexed { index, entry ->
            LyricLine(
                startMs = entry.startMs,
                endMs = sorted.getOrNull(index + 1)?.startMs,
                text = entry.rawText.trim(),
            )
        }
    }
}

object EnhancedLrcParser {
    fun parse(raw: String): List<LyricLine> {
        if (raw.isBlank()) return emptyList()
        val offsetMs = findOffsetMs(raw)
        val entries = mutableListOf<TimedText>()
        for (line in raw.split('\n')) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val bracketed = parseBracketLine(trimmed, offsetMs)
            if (bracketed != null) {
                entries.addAll(bracketed)
                continue
            }
            // A line whose first word tag is also its timestamp has no [...] tag.
            if (trimmed.startsWith("<")) {
                val firstTag = WORD_TAG_REGEX.find(trimmed) ?: continue
                val startMs = adjusted(contentTimestampToMs(firstTag), offsetMs)
                entries.add(TimedText(startMs, trimmed))
            }
        }
        val sorted = entries.sortedBy { it.startMs }
        return sorted.mapIndexed { index, entry ->
            val lineEndMs = sorted.getOrNull(index + 1)?.startMs
            val drafts = extractWordDrafts(entry.rawText, offsetMs)
            val words = drafts.mapIndexed { wordIndex, draft ->
                val endMs = when {
                    wordIndex < drafts.lastIndex -> drafts[wordIndex + 1].startMs.coerceAtLeast(draft.startMs)
                    lineEndMs != null && lineEndMs >= draft.startMs -> lineEndMs
                    else -> draft.startMs + 1000L
                }
                LyricWord(text = draft.text, startMs = draft.startMs, endMs = endMs)
            }
            LyricLine(
                startMs = entry.startMs,
                endMs = lineEndMs,
                text = normalizeWhitespace(WORD_TAG_REGEX.replace(entry.rawText, " ")),
                words = words,
            )
        }
    }
}

object TtmlParser {
    fun parse(raw: String): List<LyricLine> {
        if (raw.isBlank()) return emptyList()
        val drafts = mutableListOf<TtmlLineDraft>()
        for (pMatch in TTML_P_REGEX.findAll(raw)) {
            val attributes = pMatch.groupValues[1]
            val inner = pMatch.groupValues[2]
            val pEndMs = parseTtmlTimeMs(ttmlAttribute(attributes, "end"))
            val segments = collectTtmlSegments(inner)
            val pBeginMs = parseTtmlTimeMs(ttmlAttribute(attributes, "begin"))
                ?: segments.firstOrNull { it.isSpan }?.beginMs
                ?: continue

            val words = mutableListOf<LyricWord>()
            var previousSpanEndMs: Long? = null
            segments.forEachIndexed { segmentIndex, segment ->
                if (segment.isSpan) {
                    val startMs = segment.beginMs ?: pBeginMs
                    val nextSpanBeginMs = segments.drop(segmentIndex + 1).firstOrNull { it.isSpan }?.beginMs
                    var endMs = segment.endMs ?: nextSpanBeginMs ?: pEndMs ?: (startMs + 1000L)
                    if (endMs < startMs) endMs = startMs
                    words.add(LyricWord(segment.text, startMs, endMs))
                    previousSpanEndMs = endMs
                } else {
                    val startMs = previousSpanEndMs ?: pBeginMs
                    val nextSpanBeginMs = segments.drop(segmentIndex + 1).firstOrNull { it.isSpan }?.beginMs
                    val candidateEndMs = nextSpanBeginMs ?: pEndMs ?: (startMs + 1000L)
                    val endMs = if (candidateEndMs >= startMs) {
                        candidateEndMs
                    } else {
                        pEndMs?.takeIf { it >= startMs } ?: startMs
                    }
                    segment.text.split(' ').filter { it.isNotEmpty() }.forEach { token ->
                        words.add(LyricWord(token, startMs, endMs))
                    }
                }
            }

            val text = normalizeWhitespace(segments.joinToString(" ") { it.text })
            val explicitEndMs = pEndMs?.let { if (it >= pBeginMs) it else pBeginMs }
            drafts.add(TtmlLineDraft(pBeginMs, explicitEndMs, text, words))
        }
        val sorted = drafts.sortedBy { it.startMs }
        return sorted.mapIndexed { index, draft ->
            LyricLine(
                startMs = draft.startMs,
                endMs = draft.explicitEndMs ?: sorted.getOrNull(index + 1)?.startMs,
                text = draft.text,
                words = draft.words,
            )
        }
    }
}

private data class TimedText(val startMs: Long, val rawText: String)

private data class WordDraft(val text: String, val startMs: Long)

private data class TtmlSegment(val text: String, val beginMs: Long?, val endMs: Long?, val isSpan: Boolean)

private data class TtmlLineDraft(
    val startMs: Long,
    val explicitEndMs: Long?,
    val text: String,
    val words: List<LyricWord>,
)

private val WHITESPACE_REGEX = Regex("""\s+""")
private val TIMESTAMP_CONTENT_REGEX = Regex("""^(\d+):([0-5]?\d)(?:\.(\d{1,3}))?$""")
private val WORD_TAG_REGEX = Regex("""<(\d+):([0-5]?\d)(?:\.(\d{1,3}))?>""")
private val LRC_TIMESTAMP_REGEX = Regex("""\[\d+:[0-5]?\d(?:\.\d{1,3})?]""")
private val OFFSET_CONTENT_REGEX = Regex("""^offset\s*:\s*[+-]?\d+\s*$""", RegexOption.IGNORE_CASE)
private val OFFSET_TAG_REGEX = Regex("""\[offset\s*:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
private val METADATA_CONTENT_REGEX = Regex("""^[A-Za-z][A-Za-z0-9_-]*\s*:.*$""")
private val TTML_P_REGEX =
    Regex("""<p\b([^>]*)>(.*?)</p\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val TTML_SPAN_REGEX =
    Regex("""<span\b([^>]*)>(.*?)</span\s*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val TTML_BR_REGEX = Regex("""<br\b[^>]*>""", RegexOption.IGNORE_CASE)
private val TTML_TAG_REGEX = Regex("""<[^>]*>""")
private val TTML_ENTITY_REGEX =
    Regex("""&(#x[0-9a-fA-F]+|#\d+|amp|lt|gt|quot|apos|nbsp);""", RegexOption.IGNORE_CASE)

private fun normalizeWhitespace(text: String): String = WHITESPACE_REGEX.replace(text, " ").trim()

private fun fractionToMs(fraction: String?): Long {
    if (fraction.isNullOrEmpty()) return 0L
    return fraction.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
}

private fun contentTimestampToMs(match: MatchResult): Long = timestampToMs(
    minutes = match.groups[1]?.value.orEmpty(),
    seconds = match.groups[2]?.value.orEmpty(),
    fraction = match.groups[3]?.value,
)

private fun timestampToMs(minutes: String, seconds: String, fraction: String?): Long {
    val minutesMs = (minutes.toLongOrNull() ?: 0L) * 60_000L
    val secondsMs = (seconds.toLongOrNull() ?: 0L) * 1000L
    return minutesMs + secondsMs + fractionToMs(fraction)
}

private fun adjusted(rawMs: Long, offsetMs: Long): Long = (rawMs - offsetMs).coerceAtLeast(0L)

private fun findOffsetMs(raw: String): Long =
    OFFSET_TAG_REGEX.find(raw)?.groups?.get(1)?.value?.toLongOrNull() ?: 0L

// Returns one entry per leading [...] timestamp, or null for metadata-only, untimed, or malformed lines.
private fun parseBracketLine(line: String, offsetMs: Long): List<TimedText>? {
    var rest = line.trim()
    val starts = mutableListOf<Long>()
    while (rest.startsWith("[")) {
        val closeIndex = rest.indexOf(']')
        if (closeIndex < 0) return null
        val content = rest.substring(1, closeIndex)
        val timestampMatch = TIMESTAMP_CONTENT_REGEX.matchEntire(content)
        when {
            timestampMatch != null -> starts.add(adjusted(contentTimestampToMs(timestampMatch), offsetMs))
            OFFSET_CONTENT_REGEX.matches(content) -> Unit
            METADATA_CONTENT_REGEX.matches(content) -> Unit
            else -> return null
        }
        rest = rest.substring(closeIndex + 1)
    }
    if (starts.isEmpty()) return null
    return starts.map { TimedText(it, rest) }
}

private fun extractWordDrafts(text: String, offsetMs: Long): List<WordDraft> {
    val matches = WORD_TAG_REGEX.findAll(text).toList()
    if (matches.isEmpty()) return emptyList()
    return matches.mapIndexedNotNull { index, match ->
        val segmentStart = match.range.last + 1
        val segmentEnd = if (index < matches.lastIndex) matches[index + 1].range.first else text.length
        val wordText = normalizeWhitespace(text.substring(segmentStart, segmentEnd))
        if (wordText.isEmpty()) {
            null
        } else {
            WordDraft(wordText, adjusted(contentTimestampToMs(match), offsetMs))
        }
    }
}

private fun ttmlAttribute(attributes: String, name: String): String? {
    val regex = Regex("""\b$name\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
    val match = regex.find(attributes) ?: return null
    return match.groups[1]?.value ?: match.groups[2]?.value
}

private fun parseTtmlTimeMs(rawValue: String?): Long? {
    val value = rawValue?.trim().orEmpty()
    if (value.isEmpty()) return null
    val parts = value.split(':')
    if (parts.size !in 1..3) return null
    val lastParts = parts.last().split('.')
    if (lastParts.size > 2) return null
    val secondsText = lastParts[0]
    val fractionText = lastParts.getOrNull(1)
    if (secondsText.isEmpty() || !secondsText.all { it.isDigit() }) return null
    if (!fractionText.isNullOrEmpty() && !fractionText.all { it.isDigit() }) return null
    val headParts = parts.dropLast(1)
    if (headParts.any { part -> part.isEmpty() || !part.all { it.isDigit() } }) return null
    val seconds = secondsText.toLongOrNull() ?: return null
    if (seconds >= 60L) return null
    val fractionMs = fractionToMs(fractionText)
    val headValues = headParts.map { it.toLongOrNull() ?: return null }
    return when (headValues.size) {
        0 -> seconds * 1000L + fractionMs
        1 -> headValues[0] * 60_000L + seconds * 1000L + fractionMs
        else -> {
            if (headValues[1] >= 60L) return null
            headValues[0] * 3_600_000L + headValues[1] * 60_000L + seconds * 1000L + fractionMs
        }
    }
}

private fun decodeTtmlEntities(text: String): String = TTML_ENTITY_REGEX.replace(text) { match ->
    val body = match.groupValues[1]
    when {
        body.equals("amp", ignoreCase = true) -> "&"
        body.equals("lt", ignoreCase = true) -> "<"
        body.equals("gt", ignoreCase = true) -> ">"
        body.equals("quot", ignoreCase = true) -> "\""
        body.equals("apos", ignoreCase = true) -> "'"
        body.equals("nbsp", ignoreCase = true) -> " "
        body.startsWith("#x", ignoreCase = true) -> decodeCodePoint(body.substring(2).toIntOrNull(16), match.value)
        body.startsWith("#") -> decodeCodePoint(body.substring(1).toIntOrNull(), match.value)
        else -> match.value
    }
}

private fun decodeCodePoint(codePoint: Int?, fallback: String): String {
    if (codePoint == null) return fallback
    return runCatching { Character.toChars(codePoint).concatToString() }.getOrDefault(fallback)
}

private fun cleanTtmlText(fragment: String): String {
    val withBreaksAsSpaces = TTML_BR_REGEX.replace(fragment, " ")
    val withoutTags = TTML_TAG_REGEX.replace(withBreaksAsSpaces, "")
    return normalizeWhitespace(decodeTtmlEntities(withoutTags))
}

private fun collectTtmlSegments(inner: String): List<TtmlSegment> {
    val segments = mutableListOf<TtmlSegment>()
    var cursor = 0
    for (match in TTML_SPAN_REGEX.findAll(inner)) {
        val beforeText = cleanTtmlText(inner.substring(cursor, match.range.first))
        if (beforeText.isNotEmpty()) segments.add(TtmlSegment(beforeText, null, null, isSpan = false))
        val spanText = cleanTtmlText(match.groupValues[2])
        if (spanText.isNotEmpty()) {
            val spanAttributes = match.groupValues[1]
            segments.add(
                TtmlSegment(
                    text = spanText,
                    beginMs = parseTtmlTimeMs(ttmlAttribute(spanAttributes, "begin")),
                    endMs = parseTtmlTimeMs(ttmlAttribute(spanAttributes, "end")),
                    isSpan = true,
                ),
            )
        }
        cursor = match.range.last + 1
    }
    val afterText = cleanTtmlText(inner.substring(cursor))
    if (afterText.isNotEmpty()) segments.add(TtmlSegment(afterText, null, null, isSpan = false))
    return segments
}
