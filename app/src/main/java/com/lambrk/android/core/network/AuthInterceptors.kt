package com.lambrk.android.core.network

import com.lambrk.android.core.datastore.AccountStore
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.network.dto.AuthResponseDto
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import javax.inject.Inject
import javax.inject.Singleton

/** Auth endpoints that must never carry (or refresh) a bearer token. */
private val PUBLIC_AUTH_PATHS = setOf(
    "/api/auth/login", "/api/auth/signup", "/api/auth/google",
    "/api/auth/register", "/api/auth/verify-email", "/api/auth/resend-code", "/api/auth/add-email",
    "/api/auth/refresh-token", "/api/auth/recover",
)

internal fun isPublicAuth(path: String) = path in PUBLIC_AUTH_PATHS

/** Adds `Authorization: Bearer <token>` to every request except public auth endpoints. */
@Singleton
class AuthInterceptor @Inject constructor(
    private val sessionManager: SessionManager,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (isPublicAuth(request.url.encodedPath)) return chain.proceed(request)
        val token = sessionManager.accessToken ?: return chain.proceed(request)
        return chain.proceed(
            request.newBuilder()
                .header("Authorization", "Bearer $token")
                .tag(RequestOwner::class.java, RequestOwner(sessionManager.currentUser?.id))
                .build()
        )
    }
}

/** The account a request was sent as, so it is never retried as a different one. */
data class RequestOwner(val userId: String?)

/**
 * On 401, refreshes the session once (POST /api/auth/refresh-token {refreshToken}) and
 * retries. Clears the session if the server rejects the refresh.
 */
@Singleton
class TokenAuthenticator @Inject constructor(
    private val sessionManager: SessionManager,
    private val accounts: AccountStore,
    private val tokenService: TokenService,
) : Authenticator {

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        if (isPublicAuth(response.request.url.encodedPath)) return null
        if (responseCount(response) >= 2) return null

        val failedToken = response.request.header("Authorization")?.removePrefix("Bearer ")
        synchronized(lock) {
            val owner = response.request.tag(RequestOwner::class.java)?.userId
            // The user switched accounts while this request was in flight.
            if (owner != null && owner != sessionManager.currentUser?.id) return null
            // Another thread may already have refreshed.
            val current = sessionManager.accessToken
            if (current != null && current != failedToken) {
                return response.request.newBuilder().header("Authorization", "Bearer $current").build()
            }
            val refresh = sessionManager.refreshToken ?: return null
            val user = sessionManager.currentUser ?: return null
            return when (val result = tokenService.refresh(refresh)) {
                is RefreshResult.Success -> {
                    val tokens = result.tokens
                    sessionManager.saveBlocking(
                        AuthResponseDto(
                            accessToken = tokens.accessToken,
                            refreshToken = tokens.refreshToken,
                            expiresIn = 15 * 60,
                            user = user
                        ),
                    )
                    response.request.newBuilder().header("Authorization", "Bearer ${tokens.accessToken}").build()
                }

                RefreshResult.Rejected -> {
                    accounts.expire(user.id)
                    sessionManager.clearBlocking()
                    null
                }

                RefreshResult.Unreachable -> null
            }
        }
    }

    private fun responseCount(response: Response): Int {
        var r: Response? = response
        var count = 1
        while (r?.priorResponse != null) {
            count++
            r = r.priorResponse
        }
        return count
    }
}
