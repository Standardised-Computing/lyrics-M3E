package io.github.standardisedcomputing.lyricsm3e.lyrics.provider

import io.github.standardisedcomputing.lyricsm3e.core.model.Track

data class LyricsCandidate(
    val providerId: String,
    val providerLyricsId: String?,
    val trackName: String,
    val artistName: String,
    val albumName: String?,
    val durationMs: Long?,
    val instrumental: Boolean,
    val plainLyrics: String?,
    val syncedLyrics: String?,
)

interface LyricsProvider {
    val id: String
    val priority: Int

    suspend fun search(track: Track): Result<List<LyricsCandidate>>
}
