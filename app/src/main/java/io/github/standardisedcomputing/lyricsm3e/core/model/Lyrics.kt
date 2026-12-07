package io.github.standardisedcomputing.lyricsm3e.core.model

enum class LyricsFormat {
    PLAIN_TEXT,
    LRC,
    ENHANCED_LRC,
    TTML,
}

data class LyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
) {
    init {
        require(startMs >= 0) { "LyricWord startMs must be >= 0" }
        require(endMs >= startMs) { "LyricWord endMs must be >= startMs" }
    }
}

data class LyricLine(
    val startMs: Long,
    val endMs: Long? = null,
    val text: String,
    val words: List<LyricWord> = emptyList(),
) {
    init {
        require(startMs >= 0) { "LyricLine startMs must be >= 0" }
        require(endMs == null || endMs >= startMs) { "LyricLine endMs must be >= startMs" }
    }
}

data class Lyrics(
    val id: String,
    val trackKey: String,
    val source: String,
    val format: LyricsFormat,
    val isSynced: Boolean,
    val lines: List<LyricLine>,
    val providerLyricsId: String? = null,
) {
    val isWordTimed: Boolean get() = lines.any { it.words.isNotEmpty() }
}
