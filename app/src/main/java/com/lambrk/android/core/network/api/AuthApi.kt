package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

interface AuthApi {
    @POST("api/auth/login")
    suspend fun login(@Body body: NodeLoginRequest): Envelope<NodeAuthDto>

    /** Creates an account and emails a verification code. Nobody is signed in until the code is entered. */
    @POST("api/auth/register")
    suspend fun register(@Body body: NodeRegisterRequest): Envelope<NodeCodeSentDto>

    @POST("api/auth/verify-email")
    suspend fun verifyEmail(@Body body: NodeVerifyRequest): Envelope<NodeVerifyDto>

    @POST("api/auth/resend-code")
    suspend fun resendCode(@Body body: NodeResendRequest): Envelope<NodeCodeSentDto>

    /** An old account with no email that can't sign in yet: password plus the address to verify. */
    @POST("api/auth/add-email")
    suspend fun addEmail(@Body body: NodeAddEmailRequest): Envelope<NodeCodeSentDto>

    /** Signed in: a code for a new address, or the one on file when [NodeEmailCodeRequest.email] is null. */
    @POST("api/auth/email/request-code")
    suspend fun requestEmailCode(@Body body: NodeEmailCodeRequest): Envelope<NodeCodeSentDto>

    @POST("api/auth/email/verify")
    suspend fun confirmEmailCode(@Body body: NodeEmailConfirmRequest): Envelope<NodeProfileDto>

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
