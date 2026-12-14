package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

interface AuthApi {
    @POST("api/auth/login")
    suspend fun login(@Body body: NodeLoginRequest): Envelope<NodeAuthDto>

    /** Creates an account; returns a one-time generated password and recovery token. */
    @POST("api/auth/signup")
    suspend fun signup(@Body body: NodeSignupRequest): Envelope<NodeAuthDto>

    /** Live check while typing a username on the sign-up form. */
    @GET("api/auth/username-available")
    suspend fun usernameAvailable(@Query("username") username: String): Envelope<NodeUsernameCheckDto>

    @POST("api/auth/google")
    suspend fun google(@Body body: NodeGoogleRequest): Envelope<NodeAuthDto>

    @GET("api/auth/profile")
    suspend fun profile(): Envelope<NodeProfileDto>

    @POST("api/auth/change-password")
    suspend fun changePassword(@Body body: NodeChangePasswordRequest): Envelope<Unit>

    @POST("api/auth/logout")
    suspend fun logout(@Body body: NodeLogoutRequest): Envelope<Unit>
}
