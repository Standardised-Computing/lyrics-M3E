package io.github.standardisedcomputing.lyricsm3e.lyrics

import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.model.normalizeKeyPart
import io.github.standardisedcomputing.lyricsm3e.lyrics.provider.LyricsCandidate
import kotlin.math.abs
import kotlin.math.max

data class ScoredCandidate(
    val candidate: LyricsCandidate,
    val score: Double,
    val titleSimilarity: Double,
    val artistSimilarity: Double,
)

/**
 * Deterministic candidate scoring (plan §5.3): title 40%, artist 30%,
 * duration 20%, album 10%. Missing optional fields (album, either duration)
 * contribute a neutral 0.5 to their term. Instrumental candidates with
 * lyrics text are penalised — they are almost always wrong matches.
 */
object LyricsMatcher {

    const val MIN_SCORE = 0.55
    const val MIN_TITLE_SIMILARITY = 0.50
    const val MIN_ARTIST_SIMILARITY = 0.25

    fun rank(
        track: Track,
        candidates: List<LyricsCandidate>,
    ): List<ScoredCandidate> =
        candidates.map { score(track, it) }
            .sortedWith(
                compareByDescending<ScoredCandidate> { it.score }
                    .thenBy { it.candidate.providerLyricsId ?: "" },
            )

    fun score(
        track: Track,
        candidate: LyricsCandidate,
    ): ScoredCandidate {
        val titleSimilarity = similarity(track.title, candidate.trackName)
        val artistSimilarity = similarity(track.artist, candidate.artistName)
        val durationSimilarity = durationSimilarity(track.durationMs, candidate.durationMs)
        val albumSimilarity = if (!track.album.isNullOrBlank() && !candidate.albumName.isNullOrBlank()) {
            similarity(track.album, candidate.albumName)
        } else {
            0.5
        }
        var reached = 0.40 * titleSimilarity +
            0.30 * artistSimilarity +
            0.20 * durationSimilarity +
            0.10 * albumSimilarity
        if (candidate.instrumental) reached *= 0.5
        return ScoredCandidate(candidate, reached.coerceIn(0.0, 1.0), titleSimilarity, artistSimilarity)
    }

    /**
     * Guards against obvious title/artist mismatches even when the duration
     * happens to line up. A blank track artist (player omitted it) cannot
     * reject an otherwise strong match.
     */
    fun isAcceptable(
        track: Track,
        scored: ScoredCandidate,
    ): Boolean {
        if (scored.score < MIN_SCORE) return false
        if (scored.titleSimilarity < MIN_TITLE_SIMILARITY) return false
        if (track.artist.isNotBlank() && scored.artistSimilarity < MIN_ARTIST_SIMILARITY) return false
        return true
    }

    fun similarity(left: String, right: String): Double {
        val a = normalizeKeyPart(left)
        val b = normalizeKeyPart(right)
        if (a.isEmpty() || b.isEmpty()) return if (a == b) 1.0 else 0.0
        if (a == b) return 1.0
        val aTokens = a.split(' ').toSet()
        val bTokens = b.split(' ').toSet()
        val jaccard = (aTokens intersect bTokens).size.toDouble() /
            (aTokens union bTokens).size.toDouble()
        val levenshteinRatio = 1.0 - levenshteinDistance(a, b).toDouble() / max(a.length, b.length)
        return (0.5 * jaccard + 0.5 * levenshteinRatio).coerceIn(0.0, 1.0)
    }

    fun durationSimilarity(
        trackMs: Long?,
        candidateMs: Long?,
    ): Double {
        if (trackMs == null || candidateMs == null) return 0.5
        val diffSeconds = abs(trackMs - candidateMs) / 1000.0
        return when {
            diffSeconds <= 1.0 -> 1.0
            diffSeconds <= 2.0 -> 0.9
            diffSeconds <= 3.0 -> 0.8
            diffSeconds <= 5.0 -> 0.65
            diffSeconds <= 8.0 -> 0.5
            diffSeconds <= 12.0 -> 0.35
            diffSeconds <= 20.0 -> 0.2
            else -> 0.05
        }
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val substitutionCost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(
                    previous[j] + 1,
                    current[j - 1] + 1,
                    previous[j - 1] + substitutionCost,
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }
}
