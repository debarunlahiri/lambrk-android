package com.lambrk.android.core.network

import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * HTTP 429: if the server says to retry within [MAX_WAIT_SECONDS], wait and retry once.
 * Only for GETs (safe to repeat); uploads and other writes surface the error instead.
 */
@Singleton
class RateLimitInterceptor @Inject constructor() : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        if (response.code != 429 || request.method != "GET") return response

        val wait = response.header("Retry-After")?.trim()?.toLongOrNull() ?: return response
        if (wait > MAX_WAIT_SECONDS) return response
        response.close()
        Thread.sleep(wait.coerceAtLeast(1) * 1000)
        return chain.proceed(request)
    }

    private companion object {
        const val MAX_WAIT_SECONDS = 5L
    }
}
