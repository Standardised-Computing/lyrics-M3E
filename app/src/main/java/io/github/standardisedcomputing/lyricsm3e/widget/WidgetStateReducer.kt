package io.github.standardisedcomputing.lyricsm3e.widget

import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.Track

/**
 * Pure reduction from playback/lyrics/sync inputs to the widget snapshot.
 *
 * Stale guard: lyrics whose trackKey does not match the current track are
 * treated as absent, so a previous track's lines can never render under the
 * new track's title (plan §7.3/§12).
 */
object WidgetStateReducer {

    fun reduce(
        track: Track?,
        lyrics: Lyrics?,
        activeIndex: Int,
        isPlaying: Boolean,
        isLoading: Boolean,
        playbackAvailable: Boolean,
        themeMode: WidgetThemeMode,
        lineCount: Int,
        expectedTrackKey: String?,
        dynamicColor: Boolean = true,
    ): LyricsWidgetState {
        val total = lineCount.coerceIn(1, 9)
        val usableLyrics = lyrics?.takeIf { expectedTrackKey == null || it.trackKey == expectedTrackKey }

        if (track == null || !playbackAvailable) {
            return LyricsWidgetState(
                trackTitle = track?.title,
                artist = track?.artist,
                isPlaying = isPlaying,
                hasLyrics = false,
                isLoading = isLoading,
                playbackAvailable = false,
                themeMode = themeMode,
                dynamicColor = dynamicColor,
                trackKey = expectedTrackKey,
            )
        }

        if (usableLyrics == null || usableLyrics.lines.isEmpty()) {
            return LyricsWidgetState(
                trackTitle = track.title,
                artist = track.artist,
                isPlaying = isPlaying,
                hasLyrics = false,
                isLoading = isLoading,
                playbackAvailable = true,
                themeMode = themeMode,
                dynamicColor = dynamicColor,
                trackKey = expectedTrackKey,
            )
        }

        val texts = usableLyrics.lines.map { it.text }
        val previousCount = (total - 1) / 2
        val nextCount = total - 1 - previousCount

        return if (usableLyrics.isSynced && activeIndex >= 0) {
            val index = activeIndex.coerceIn(0, texts.lastIndex)
            LyricsWidgetState(
                trackTitle = track.title,
                artist = track.artist,
                previousLines = texts.subList(maxOf(0, index - previousCount), index),
                currentLine = texts[index],
                nextLines = texts.subList(index + 1, minOf(texts.size, index + 1 + nextCount)),
                isPlaying = isPlaying,
                hasLyrics = true,
                isLoading = isLoading,
                playbackAvailable = true,
                themeMode = themeMode,
                dynamicColor = dynamicColor,
                trackKey = expectedTrackKey,
                lyricsId = usableLyrics.id,
            )
        } else {
            // Unsynchronised lyrics, or synced playback before the first
            // timestamp: show the opening lines as upcoming context.
            LyricsWidgetState(
                trackTitle = track.title,
                artist = track.artist,
                previousLines = emptyList(),
                currentLine = null,
                nextLines = texts.take(total),
                isPlaying = isPlaying,
                hasLyrics = true,
                isLoading = isLoading,
                playbackAvailable = true,
                themeMode = themeMode,
                dynamicColor = dynamicColor,
                trackKey = expectedTrackKey,
                lyricsId = usableLyrics.id,
            )
        }
    }
}
