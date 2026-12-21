package com.lambrk.android.core.common

import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.lambrk.android.core.crash.CrashReporter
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
    /** Machine-readable reason from the server, e.g. EMAIL_NOT_VERIFIED, OTP_WRONG, OTP_LOCKED. */
    val code: String? = null,
    /** Extra facts that came with the error (the masked email, the username, wrong-code tries left, ...). */
    val extras: Map<String, String> = emptyMap(),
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
                raw?.let(::nodeErrorMessage)?.let { UserMessages.forStatus(429, it) } ?: when {
                    retryAfter == null -> "You're going a bit fast. Please wait a moment and try again."
                    retryAfter < 60 -> "You're going a bit fast. Try again in $retryAfter seconds."
                    else -> "You're going a bit fast. Try again in ${(retryAfter + 59) / 60} minutes."
                }
            } else UserMessages.forStatus(code(), raw?.let(::nodeErrorMessage) ?: parsed?.detail ?: parsed?.message),
            status = code(),
            fieldErrors = parsed?.fieldErrors.orEmpty(),
            code = raw?.let(::nodeErrorCode),
            extras = raw?.let(::nodeErrorExtras).orEmpty(),
        )
    }

    is IOException -> AppException(UserMessages.forConnection(this))
    // Sign-in by Google runs through Firebase, whose own errors are for developers.
    is FirebaseNetworkException -> AppException(UserMessages.OFFLINE)
    is FirebaseException -> AppException(UserMessages.SIGN_IN_FAILED)
    else -> {
        // Nobody planned for this one: record it, and say nothing about the insides.
        CrashReporter.recordNonFatal(this)
        AppException(UserMessages.GENERIC)
    }
}

/** Node backend errors: `{ success: false, error: "msg" }` or `{ error: { message } }`. */
private fun nodeErrorMessage(raw: String): String? = runCatching {
    when (val error = errorJson.parseToJsonElement(raw).jsonObject["error"]) {
        is JsonPrimitive -> error.contentOrNull
        is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
        else -> null
    }
}.getOrNull()?.takeIf { it.isNotBlank() }

private fun nodeErrorCode(raw: String): String? = runCatching {
    errorJson.parseToJsonElement(raw).jsonObject["code"]?.jsonPrimitive?.contentOrNull
}.getOrNull()

/** Flattens the primitives of the error's `data` object plus `attemptsLeft` / `retryAfterSeconds`. */
private fun nodeErrorExtras(raw: String): Map<String, String> = runCatching {
    val root = errorJson.parseToJsonElement(raw).jsonObject
    buildMap {
        (root["data"] as? JsonObject)?.forEach { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { put(k, it) } }
        listOf("attemptsLeft", "retryAfterSeconds").forEach { k -> (root[k] as? JsonPrimitive)?.contentOrNull?.let { put(k, it) } }
    }
}.getOrDefault(emptyMap())
