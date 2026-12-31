package io.github.standardisedcomputing.lyricsm3e.core.result

/**
 * Domain error type mapped at repository boundaries (plan §2/§11, data-layer
 * error model). Platform exceptions (IOException, SQLiteException, Ktor
 * failures) never leak past repositories; they are remapped to one of these.
 * CancellationException is never wrapped — it is rethrown by repositories.
 */
sealed class DataError(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {
    class Network(
        cause: Throwable,
    ) : DataError("Network error", cause)

    class Server(
        val code: Int,
        message: String? = null,
        cause: Throwable? = null,
    ) : DataError(message ?: "Server error $code", cause)

    class Local(
        cause: Throwable,
    ) : DataError("Local storage error", cause)

    class NotFound(
        detail: String = "Not found",
    ) : DataError(detail)
}
