package io.github.standardisedcomputing.lyricsm3e.data.database

import io.github.standardisedcomputing.lyricsm3e.core.model.LyricLine
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricWord
import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.LyricsFormat
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.model.trackKey

fun Track.toEntity(
    key: String = trackKey(this),
    lastSeenAtEpochMs: Long,
) = TrackEntity(
    trackKey = key,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    lastSeenAtEpochMs = lastSeenAtEpochMs,
)

fun Lyrics.toEntity(
    fetchedAtEpochMs: Long,
    rawContent: String = lines.joinToString(separator = "\n") { it.text },
) = LyricsEntity(
    id = id,
    trackKey = trackKey,
    providerId = source,
    providerLyricsId = providerLyricsId,
    format = format.name,
    isSynced = isSynced,
    rawContent = rawContent,
    fetchedAtEpochMs = fetchedAtEpochMs,
)

fun Lyrics.toLineEntities(): List<LyricsLineEntity> =
    lines.mapIndexed { index, line ->
        LyricsLineEntity(
            lyricsId = id,
            lineIndex = index,
            startMs = line.startMs,
            endMs = line.endMs,
            text = line.text,
        )
    }

fun Lyrics.toWordEntities(): List<LyricsWordEntity> =
    lines.flatMapIndexed { lineIndex, line ->
        line.words.mapIndexed { wordIndex, word ->
            LyricsWordEntity(
                lyricsId = id,
                lineIndex = lineIndex,
                wordIndex = wordIndex,
                startMs = word.startMs,
                endMs = word.endMs,
                text = word.text,
            )
        }
    }

fun LyricsEntity.toDomain(
    lines: List<LyricsLineEntity>,
    words: List<LyricsWordEntity>,
): Lyrics {
    val wordsByLine = words.groupBy { it.lineIndex }
    return Lyrics(
        id = id,
        trackKey = trackKey,
        source = providerId,
        format = runCatching { LyricsFormat.valueOf(format) }.getOrDefault(LyricsFormat.PLAIN_TEXT),
        isSynced = isSynced,
        lines = lines.sortedBy { it.lineIndex }.map { line ->
            LyricLine(
                startMs = line.startMs,
                endMs = line.endMs,
                text = line.text,
                words = wordsByLine[line.lineIndex].orEmpty().sortedBy { it.wordIndex }.map { word ->
                    LyricWord(text = word.text, startMs = word.startMs, endMs = word.endMs)
                },
            )
        },
        providerLyricsId = providerLyricsId,
    )
}

data class LookupFailure(
    val trackKey: String,
    val providerId: String,
    val lastAttemptAtEpochMs: Long,
    val message: String?,
)

fun LookupFailureEntity.toDomain() = LookupFailure(trackKey, providerId, lastAttemptAtEpochMs, message)

fun LookupFailure.toEntity() = LookupFailureEntity(trackKey, providerId, lastAttemptAtEpochMs, message)
