package io.github.standardisedcomputing.lyricsm3e.lyrics.provider

import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.result.DataError
import io.github.standardisedcomputing.lyricsm3e.lyrics.net.createLyricsHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcLibProviderTest {

    private val testTrack = Track(
        title = "Test Song",
        artist = "Test Artist",
        album = "Test Album",
        durationMs = 213_500,
        packageName = "com.example.music",
    )

    @Test
    fun `get 200 maps fields including duration ms`() = runTest {
        val engine = MockEngine {
            respond(
                content = TRACK_JSON,
                status = HttpStatusCode.OK,
                headers = JSON_HEADERS,
            )
        }
        val client = createLyricsHttpClient(engine = engine, userAgent = "test")
        try {
            val provider = LrcLibProvider(client)
            val result = provider.search(testTrack)

            assertTrue(result.isSuccess)
            val candidates = result.getOrThrow()
            assertEquals(1, candidates.size)
            val candidate = candidates.single()
            assertEquals("lrclib", candidate.providerId)
            assertEquals("12345", candidate.providerLyricsId)
            assertEquals("Test Song", candidate.trackName)
            assertEquals("Test Artist", candidate.artistName)
            assertEquals("Test Album", candidate.albumName)
            assertEquals(213_500L, candidate.durationMs)
            assertEquals(false, candidate.instrumental)
            assertEquals("plain words", candidate.plainLyrics)
            assertEquals("[00:01.00] synced words", candidate.syncedLyrics)
        } finally {
            client.close()
        }
    }

    @Test
    fun `get 404 falls back to search and hits both paths`() = runTest {
        val requestedPaths = mutableListOf<String>()
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            requestedPaths += path
            when (path) {
                "/api/get" -> respond(
                    content = "",
                    status = HttpStatusCode.NotFound,
                    headers = JSON_HEADERS,
                )

                "/api/search" -> respond(
                    content = "[$TRACK_JSON]",
                    status = HttpStatusCode.OK,
                    headers = JSON_HEADERS,
                )

                else -> respond(content = "", status = HttpStatusCode.NotFound, headers = JSON_HEADERS)
            }
        }
        val client = createLyricsHttpClient(engine = engine, userAgent = "test")
        try {
            val provider = LrcLibProvider(client)
            val result = provider.search(testTrack)

            assertTrue(result.isSuccess)
            assertEquals(listOf("/api/get", "/api/search"), requestedPaths)
            val candidates = result.getOrThrow()
            assertEquals(1, candidates.size)
            assertEquals("12345", candidates.single().providerLyricsId)
        } finally {
            client.close()
        }
    }

    @Test
    fun `search 429 maps to server failure with code 429`() = runTest {
        val engine = MockEngine { request ->
            when (request.url.encodedPath) {
                "/api/get" -> respond(
                    content = "",
                    status = HttpStatusCode.NotFound,
                    headers = JSON_HEADERS,
                )

                else -> respond(
                    content = "",
                    status = HttpStatusCode.TooManyRequests,
                    headers = JSON_HEADERS,
                )
            }
        }
        val client = createLyricsHttpClient(engine = engine, userAgent = "test")
        try {
            val provider = LrcLibProvider(client)
            val result = provider.search(testTrack)

            assertTrue(result.isFailure)
            val error = result.exceptionOrNull()
            assertTrue(error is DataError.Server)
            assertEquals(429, (error as DataError.Server).code)
        } finally {
            client.close()
        }
    }

    @Test
    fun `malformed json maps to server failure 502`() = runTest {
        val engine = MockEngine {
            respond(
                content = "this is not json",
                status = HttpStatusCode.OK,
                headers = JSON_HEADERS,
            )
        }
        val client = createLyricsHttpClient(engine = engine, userAgent = "test")
        try {
            val provider = LrcLibProvider(client)
            val result = provider.search(testTrack)

            assertTrue(result.isFailure)
            val error = result.exceptionOrNull()
            assertTrue(error is DataError.Server)
            assertEquals(502, (error as DataError.Server).code)
        } finally {
            client.close()
        }
    }

    private companion object {
        val JSON_HEADERS = headersOf(HttpHeaders.ContentType, "application/json")

        const val TRACK_JSON = """
            {
              "id": 12345,
              "name": "Test Song",
              "trackName": "Test Song",
              "artistName": "Test Artist",
              "albumName": "Test Album",
              "duration": 213.5,
              "instrumental": false,
              "plainLyrics": "plain words",
              "syncedLyrics": "[00:01.00] synced words",
              "hasWordSync": false
            }
        """
    }
}
