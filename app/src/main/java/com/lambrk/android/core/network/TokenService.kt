package com.lambrk.android.core.network

import com.lambrk.android.core.config.AppConfig
import com.lambrk.android.core.network.dto.Envelope
import com.lambrk.android.core.network.dto.NodeLogoutRequest
import com.lambrk.android.core.network.dto.NodeRefreshRequest
import com.lambrk.android.core.network.dto.NodeTokensDto
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

sealed interface RefreshResult {
    data class Success(val tokens: NodeTokensDto) : RefreshResult

    /** The server no longer accepts this login. */
    data object Rejected : RefreshResult

    /** Network or server trouble; the login may still be fine. */
    data object Unreachable : RefreshResult
}

/**
 * Token calls for any account, not only the active one. Uses its own client so the app's
 * interceptors never attach (or refresh) the active account's token. All calls block.
 */
@Singleton
class TokenService @Inject constructor(
    private val json: Json,
) {
    private val client = OkHttpClient()

    fun refresh(refreshToken: String): RefreshResult = runCatching {
        val body = json.encodeToString(NodeRefreshRequest.serializer(), NodeRefreshRequest(refreshToken))
        client.newCall(request("api/auth/refresh-token", body).build()).execute().use { res ->
            when {
                res.isSuccessful -> json.decodeFromString(Envelope.serializer(NodeTokensDto.serializer()), res.body.string())
                    .data?.let { RefreshResult.Success(it) } ?: RefreshResult.Unreachable

                res.code in listOf(400, 401, 403) -> RefreshResult.Rejected
                else -> RefreshResult.Unreachable
            }
        }
    }.getOrDefault(RefreshResult.Unreachable)

    /** Best effort: revokes a login that is being removed from this device. */
    fun revoke(accessToken: String?, refreshToken: String) {
        fun logout(access: String?, refresh: String): Int {
            val body = json.encodeToString(NodeLogoutRequest.serializer(), NodeLogoutRequest(refresh))
            val builder = request("api/auth/logout", body)
            if (access != null) builder.header("Authorization", "Bearer $access")
            return client.newCall(builder.build()).execute().use { it.code }
        }
        runCatching {
            if (logout(accessToken, refreshToken) == 401) {
                (refresh(refreshToken) as? RefreshResult.Success)?.tokens?.let { logout(it.accessToken, it.refreshToken) }
            }
        }
    }

    private fun request(path: String, body: String) = Request.Builder()
        .url(AppConfig.apiBaseUrl + path)
        .post(body.toRequestBody("application/json".toMediaType()))
}
