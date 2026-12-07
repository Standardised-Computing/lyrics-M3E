package io.github.standardisedcomputing.lyricsm3e.core.model

import java.text.Normalizer
import java.util.Locale

/**
 * Normalises a title/artist fragment for lookup keys: strips diacritics,
 * bracketed qualifiers such as "(Remastered)", featured-artist suffixes and
 * punctuation, then lowercases and collapses whitespace. Scripts without
 * Latin diacritics (CJK, Hangul Jamo, Devanagari vowel signs) are preserved:
 * only Unicode category Mn (non-spacing marks) is removed.
 */
fun normalizeKeyPart(value: String): String {
    val withoutBrackets = value.replace(Regex("\\([^)]*\\)|\\[[^\\]]*\\]"), " ")
    val decomposed = Normalizer.normalize(withoutBrackets, Normalizer.Form.NFD)
    val withoutMarks = decomposed.replace(Regex("\\p{Mn}+"), "")
    // Recompose so Hangul syllables (decomposed by NFD above) compare equal.
    val recomposed = Normalizer.normalize(withoutMarks, Normalizer.Form.NFC)
    val lowered = recomposed.lowercase(Locale.ROOT).replace("&", " and ")
    val flattened = lowered.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    val withoutFeatured = flattened.replace(Regex("\\s+(feat|featuring|ft)\\b.*$"), "").trim()
    return withoutFeatured.replace(Regex("\\s+"), " ")
}

/**
 * Stable lookup key for a [Track]: normalised artist and title, plus the
 * duration in whole seconds when known. Album is deliberately excluded —
 * players frequently omit it or disagree on editions.
 */
fun trackKey(track: Track): String {
    val base = "${normalizeKeyPart(track.artist)}|${normalizeKeyPart(track.title)}"
    val duration = track.durationMs
    return if (duration != null) "$base|${duration / 1000}" else base
}
