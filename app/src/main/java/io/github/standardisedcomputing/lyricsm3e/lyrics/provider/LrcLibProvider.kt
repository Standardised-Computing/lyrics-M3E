package io.github.standardisedcomputing.lyricsm3e.lyrics.provider

import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.result.DataError
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.serialization.JsonConvertException
import java.io.IOException
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable

class LrcLibProvider(
    private val client: HttpClient,
    private val baseUrl: String = "https://lrclib.net",
) : LyricsProvider {

    override val id: String = "lrclib"
    override val priority: Int = 0

    override suspend fun search(track: Track): Result<List<LyricsCandidate>> =
        try {
            val response = client.get("$baseUrl/api/get") {
                addTrackParameters(track)
            }
            when {
                response.status.isSuccess() -> Result.success(
                    listOf(response.body<LrcLibTrackDto>().toCandidate(id)),
                )

                response.status == HttpStatusCode.NotFound -> searchFallback(track)
                else -> Result.failure(DataError.Server(response.status.value))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: JsonConvertException) {
            Result.failure(DataError.Server(502, "Malformed provider response", e))
        } catch (e: SerializationException) {
            Result.failure(DataError.Server(502, "Malformed provider response", e))
        } catch (e: IOException) {
            Result.failure(DataError.Network(e))
        }

    private suspend fun searchFallback(track: Track): Result<List<LyricsCandidate>> {
        val response = client.get("$baseUrl/api/search") {
            addTrackParameters(track)
        }
        return if (response.status.isSuccess()) {
            Result.success(
                response.body<List<LrcLibTrackDto>>().map { dto -> dto.toCandidate(id) },
            )
        } else {
            Result.failure(DataError.Server(response.status.value))
        }
    }

    private fun HttpRequestBuilder.addTrackParameters(track: Track) {
        parameter("track_name", track.title)
        parameter("artist_name", track.artist)
        track.album?.let { album -> parameter("album_name", album) }
        track.durationMs?.let { durationMs -> parameter("duration", (durationMs / 1000).toString()) }
    }
}

@Serializable
private data class LrcLibTrackDto(
    val id: Long? = null,
    val name: String? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double? = null,
    val instrumental: Boolean? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
)

private fun LrcLibTrackDto.toCandidate(providerId: String): LyricsCandidate = LyricsCandidate(
    providerId = providerId,
    providerLyricsId = id?.toString(),
    trackName = trackName ?: name ?: "",
    artistName = artistName ?: "",
    albumName = albumName,
    durationMs = duration?.let { seconds -> (seconds * 1000).roundToLong().takeIf { ms -> ms > 0 } },
    instrumental = instrumental ?: false,
    plainLyrics = plainLyrics,
    syncedLyrics = syncedLyrics,
)
