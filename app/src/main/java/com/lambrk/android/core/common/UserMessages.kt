package com.lambrk.android.core.common

import java.io.FileNotFoundException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** The words people see when something fails: plain, and never what the code or the server said internally. */
object UserMessages {
    const val GENERIC = "Something went wrong. Please try again."
    const val OFFLINE = "You appear to be offline. Check your connection and try again."
    const val SLOW = "This is taking longer than usual. Please try again."
    const val UNAVAILABLE = "We're having trouble on our side. Please try again in a moment."
    const val SIGN_IN_FAILED = "We couldn't sign you in with Google. Please try again."

    /** Signs that a message was written for a developer. */
    private val TECHNICAL = Regex(
        "exception|prisma|\\bsql|\\bnull\\b|undefined|ECONN|ENOENT|ETIMEDOUT|EPIPE|\\bjson\\b|serializ|stack ?trace|" +
            "java\\.|kotlin\\.|android\\.|https?://|\\bHTTP\\b|/Users/|content://|file://|[{}<>\\n]",
        RegexOption.IGNORE_CASE,
    )

    /** What to show for a server reply with [status]; its own [message] is kept when it reads as one for people. */
    fun forStatus(status: Int, message: String?): String = when {
        status == 408 || status == 504 -> SLOW
        status >= 500 -> UNAVAILABLE
        !message.isNullOrBlank() && message.length <= 200 && !TECHNICAL.containsMatchIn(message) -> message
        status == 400 || status == 422 -> "That didn't work. Please check what you entered and try again."
        status == 401 -> "Please sign in to continue."
        status == 403 -> "You don't have permission to do that."
        status == 404 -> "This is no longer available."
        status == 409 -> "That already exists."
        status == 413 -> "That file is too large."
        status == 429 -> "You're going a bit fast. Please wait a moment and try again."
        else -> GENERIC
    }

    fun forConnection(e: IOException): String = when (e) {
        is UnknownHostException, is ConnectException -> OFFLINE
        is SocketTimeoutException -> SLOW
        is FileNotFoundException -> "We couldn't read that file. Please choose it again."
        else -> "We couldn't connect. Check your connection and try again."
    }
}
