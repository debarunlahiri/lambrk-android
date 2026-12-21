package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.Envelope
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

@Serializable
data class MyKeyDto(val publicKey: String? = null, val backup: String? = null)

/** The phone and app making a change, kept with the server's record of it. */
@Serializable
data class SetKeyRequest(val publicKey: String, val backup: String?, val device: String, val osVersion: String, val appVersion: String)
@Serializable
data class E2eeMemberDto(val userId: String, val name: String, val publicKey: String? = null)
@Serializable
data class E2eeChatDto(
    /** In force now: switched on, and everyone has a key. */
    val encrypted: Boolean = false,
    /** What the chat's switch is set to. */
    val wanted: Boolean = false,
    val members: List<E2eeMemberDto> = emptyList()
)

@Serializable
data class EncryptRequest(val enabled: Boolean, val device: String, val osVersion: String, val appVersion: String)

interface E2eeApi {
    @GET("api/e2ee/keys/me")
    suspend fun myKey(): Envelope<MyKeyDto>

    @PUT("api/e2ee/keys/me")
    suspend fun setKey(@Body body: SetKeyRequest): Envelope<Unit>

    @GET("api/e2ee/conversations/{id}")
    suspend fun chat(@Path("id") id: String): Envelope<E2eeChatDto>

    @POST("api/e2ee/conversations/{id}")
    suspend fun setEncrypted(@Path("id") id: String, @Body body: EncryptRequest): Envelope<E2eeChatDto>
}
