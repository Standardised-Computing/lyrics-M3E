package io.github.standardisedcomputing.lyricsm3e.lyrics.net

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException
import kotlinx.serialization.json.Json

fun createLyricsHttpClient(
    engine: HttpClientEngine = OkHttp.create(),
    userAgent: String,
): HttpClient = HttpClient(engine) {
    install(ContentNegotiation) {
        json(
            Json {
                ignoreUnknownKeys = true
                coerceInputValues = true
                encodeDefaults = true
            },
        )
    }
    install(HttpRequestRetry) {
        maxRetries = 2
        retryOnServerErrors(2)
        exponentialDelay(baseDelayMs = 500, maxDelayMs = 4_000)
        retryOnExceptionIf { _, cause -> cause is IOException }
    }
    install(HttpTimeout) {
        requestTimeoutMillis = 15_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 15_000
    }
    expectSuccess = false
    defaultRequest {
        header(HttpHeaders.UserAgent, userAgent)
    }
}
