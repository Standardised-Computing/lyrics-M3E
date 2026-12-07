package io.github.standardisedcomputing.lyricsm3e.lyrics

import io.github.standardisedcomputing.lyricsm3e.core.model.Lyrics
import io.github.standardisedcomputing.lyricsm3e.core.model.Track
import io.github.standardisedcomputing.lyricsm3e.core.model.trackKey
import io.github.standardisedcomputing.lyricsm3e.core.result.DataError
import io.github.standardisedcomputing.lyricsm3e.data.database.LookupFailure
import io.github.standardisedcomputing.lyricsm3e.data.repository.LyricsCache
import io.github.standardisedcomputing.lyricsm3e.lyrics.parser.LyricsParserFactory
import io.github.standardisedcomputing.lyricsm3e.lyrics.parser.ParsedLyrics
import io.github.standardisedcomputing.lyricsm3e.lyrics.provider.LyricsCandidate
import io.github.standardisedcomputing.lyricsm3e.lyrics.provider.LyricsProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import java.io.IOException

sealed interface LyricsLookup {
    data class Found(val lyrics: Lyrics) : LyricsLookup

    data object NotFound : LyricsLookup

    data class Failed(val error: DataError) : LyricsLookup
}

/**
 * Cache-first lyrics retrieval (plan §5.2): Room hit, then providers in
 * priority order with ranked acceptance, negative caching for an hour,
 * single-flight de-duplication per track, and bounded retries for transient
 * failures. Provider problems are reported as [LyricsLookup] values — this
 * class never throws except [CancellationException].
 */
class LyricsRepository(
    private val cache: LyricsCache,
    private val providers: List<LyricsProvider>,
    private val negativeCacheTtlMs: Long = DEFAULT_NEGATIVE_TTL_MS,
    private val nowEpochMs: () -> Long = { System.currentTimeMillis() },
    private val maxAttemptsPerProvider: Int = 2,
    private val sleeper: suspend (Long) -> Unit = { delay(it) },
    private val onDiagnostic: (String) -> Unit = {},
) {
    private val lock = Any()
    private val inFlight = mutableMapOf<String, CompletableDeferred<LyricsLookup>>()

    suspend fun getLyrics(
        track: Track,
        forceRefresh: Boolean = false,
    ): LyricsLookup {
        val key = trackKey(track)

        if (!forceRefresh) {
            val cached = try {
                cache.getLyrics(key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataError.Local) {
                null // unreadable cache behaves as a miss; network may still succeed
            }
            if (cached != null) return LyricsLookup.Found(cached)

            val failure = try {
                cache.getFailure(key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataError.Local) {
                null
            }
            if (failure != null && nowEpochMs() - failure.lastAttemptAtEpochMs < negativeCacheTtlMs) {
                return LyricsLookup.NotFound
            }
        }

        val (flight, isOwner) = synchronized(lock) {
            val existing = inFlight[key]
            if (existing != null) {
                existing to false
            } else {
                val created = CompletableDeferred<LyricsLookup>()
                inFlight[key] = created
                created to true
            }
        }
        if (!isOwner) return flight.await()

        try {
            val result = lookup(track, key)
            flight.complete(result)
            return result
        } catch (e: CancellationException) {
            flight.completeExceptionally(e)
            throw e
        } finally {
            synchronized(lock) {
                if (inFlight[key] === flight) inFlight.remove(key)
            }
        }
    }

    private suspend fun lookup(
        track: Track,
        key: String,
    ): LyricsLookup {
        var lastError: DataError? = null
        var sawProviderResponse = false

        for (provider in providers.sortedBy { it.priority }) {
            val result = withRetry { provider.search(track) }
            val error = result.exceptionOrNull()
            if (error != null) {
                lastError = (error as? DataError) ?: DataError.Network(error)
                continue
            }
            sawProviderResponse = true
            val candidates = result.getOrThrow().filter {
                !it.syncedLyrics.isNullOrBlank() || !it.plainLyrics.isNullOrBlank()
            }
            val chosen = LyricsMatcher.rank(track, candidates)
                .firstOrNull { LyricsMatcher.isAcceptable(track, it) }
                ?.candidate ?: continue

            val (rawContent, parsed) = chooseRaw(chosen)
            val lyrics = Lyrics(
                id = provider.id + ":" + (chosen.providerLyricsId ?: "key-${key.hashCode()}"),
                trackKey = key,
                source = provider.id,
                format = parsed.format,
                isSynced = parsed.isSynced,
                lines = parsed.lines,
                providerLyricsId = chosen.providerLyricsId,
            )
            try {
                cache.put(track, lyrics, rawContent)
            } catch (e: CancellationException) {
                throw e
            } catch (e: DataError.Local) {
                // Fetched lyrics remain usable this session even if caching failed.
            }
            onDiagnostic("provider=${provider.id} outcome=found")
            return LyricsLookup.Found(lyrics)
        }

        val failure = LookupFailure(
            trackKey = key,
            providerId = providers.firstOrNull()?.id ?: "none",
            lastAttemptAtEpochMs = nowEpochMs(),
            message = if (sawProviderResponse) "not found" else lastError?.message,
        )
        try {
            cache.recordFailure(failure)
        } catch (e: CancellationException) {
            throw e
        } catch (e: DataError.Local) {
            // Best-effort negative caching only.
        }
        return if (sawProviderResponse) {
            onDiagnostic("outcome=not-found")
            LyricsLookup.NotFound
        } else {
            val error = lastError ?: DataError.Network(IOException("No lyrics providers configured"))
            onDiagnostic("outcome=failed error=${describe(error)}")
            LyricsLookup.Failed(error)
        }
    }

    private fun chooseRaw(candidate: LyricsCandidate): Pair<String, ParsedLyrics> {
        val synced = candidate.syncedLyrics
        if (!synced.isNullOrBlank()) {
            val parsed = LyricsParserFactory.parse(synced)
            if (parsed.lines.any { it.text.isNotBlank() }) return synced to parsed
        }
        val plain = candidate.plainLyrics ?: synced.orEmpty()
        return plain to LyricsParserFactory.parse(plain)
    }

    private suspend fun withRetry(block: suspend () -> Result<List<LyricsCandidate>>): Result<List<LyricsCandidate>> {
        var lastResult: Result<List<LyricsCandidate>>? = null
        for (attempt in 1..maxAttemptsPerProvider.coerceAtLeast(1)) {
            val result = block()
            lastResult = result
            val error = result.exceptionOrNull() ?: return result
            if (attempt >= maxAttemptsPerProvider || !isRetryable(error)) return result
            sleeper(BASE_BACKOFF_MS shl (attempt - 1))
        }
        return lastResult ?: Result.failure(DataError.Network(IOException("No attempt executed")))
    }

    private fun describe(error: DataError): String = when (error) {
        is DataError.Network -> "network"
        is DataError.Server -> "server-${error.code}"
        is DataError.Local -> "local"
        is DataError.NotFound -> "not-found"
    }

    private fun isRetryable(error: Throwable): Boolean = when (error) {
        is DataError.Network -> true
        is DataError.Server -> error.code >= 500 || error.code == 429
        else -> false
    }

    companion object {
        const val DEFAULT_NEGATIVE_TTL_MS = 3_600_000L
        private const val BASE_BACKOFF_MS = 500L
    }
}
