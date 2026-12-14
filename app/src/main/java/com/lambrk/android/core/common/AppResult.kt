package com.lambrk.android.core.common

import com.lambrk.android.core.network.dto.ApiErrorDto
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import java.io.IOException

/** Error surfaced to the UI with a human-readable message. */
class AppException(
    override val message: String,
    val status: Int = 0,
    val fieldErrors: Map<String, String> = emptyMap(),
) : Exception(message)

private val errorJson = Json { ignoreUnknownKeys = true; isLenient = true }

/** Runs [block], mapping network/HTTP failures into [AppException] like the web client does. */
suspend inline fun <T> safeCall(crossinline block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e.toAppException())
}

fun Throwable.toAppException(): AppException = when (this) {
    is AppException -> this
    is HttpException -> {
        val raw = response()?.errorBody()?.string()
        val retryAfter = response()?.headers()?.get("Retry-After")?.toLongOrNull()
        val parsed = raw?.let { runCatching { errorJson.decodeFromString(ApiErrorDto.serializer(), it) }.getOrNull() }
        AppException(
            message = if (code() == 429) {
                // Only uploads and failed sign-ins are limited; the gateway says which one.
                raw?.let(::nodeErrorMessage) ?: when {
                    retryAfter == null -> "You're going a bit fast. Please wait a moment and try again."
                    retryAfter < 60 -> "You're going a bit fast. Try again in $retryAfter seconds."
                    else -> "You're going a bit fast. Try again in ${(retryAfter + 59) / 60} minutes."
                }
            } else raw?.let(::nodeErrorMessage) ?: parsed?.detail ?: parsed?.message ?: when (code()) {
                401 -> "Please sign in to continue."
                403 -> "You don't have permission to do that."
                404 -> "Not found."
                429 -> "Too many requests. Please wait a moment."
                503 -> "The server is starting up. Try again in a moment."
                else -> "Request failed (HTTP ${code()})."
            },
            status = code(),
            fieldErrors = parsed?.fieldErrors.orEmpty(),
        )
    }
    is IOException -> AppException("Cannot connect to server. Please check your connection or try again later.")
    else -> AppException(message ?: "An unexpected error occurred. Please try again.")
}

/** Node backend errors: `{ success: false, error: "msg" }` or `{ error: { message } }`. */
private fun nodeErrorMessage(raw: String): String? = runCatching {
    when (val error = errorJson.parseToJsonElement(raw).jsonObject["error"]) {
        is JsonPrimitive -> error.contentOrNull
        is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
        else -> null
    }
}.getOrNull()?.takeIf { it.isNotBlank() }
