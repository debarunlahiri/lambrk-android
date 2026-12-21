package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

interface UserApi {
    /** Public profile with post / follower / following counts. */
    @GET("api/users/{username}")
    suspend fun profile(@Path("username") username: String): Envelope<NodeProfileDto>

    /** Places for the profile location; the server asks Google, so no key ships in the app. */
    @GET("api/places/autocomplete")
    suspend fun places(@Query("q") query: String): Envelope<NodePlacesDto>

    @PATCH("api/users/me")
    suspend fun updateMe(@Body body: NodeUpdateProfileRequest): Envelope<NodeProfileDto>

    @Multipart
    @PUT("api/users/me/avatar")
    suspend fun uploadAvatar(@Part image: okhttp3.MultipartBody.Part): Envelope<NodeProfileDto>

    @Multipart
    @PUT("api/users/me/cover")
    suspend fun uploadCover(@Part image: okhttp3.MultipartBody.Part): Envelope<NodeProfileDto>

    /** Turns "hide", "mute" or "block" on or off for another account. */
    @PUT("api/users/{id}/restriction")
    suspend fun restrict(@Path("id") userId: String, @Body body: NodeRestrictRequest): Envelope<kotlinx.serialization.json.JsonElement>

    @POST("api/users/{id}/report")
    suspend fun report(@Path("id") userId: String, @Body body: Map<String, String>): Envelope<kotlinx.serialization.json.JsonElement>

    @GET("api/users/me/restrictions")
    suspend fun restrictions(): Envelope<NodeRestrictionsDto>

    /** "hidden", "not_interested" or "fewer". */
    @POST("api/posts/{id}/feedback")
    suspend fun postFeedback(@Path("id") postId: String, @Body body: NodeFeedbackRequest): Envelope<kotlinx.serialization.json.JsonElement>

    @GET("api/users/me/privacy")
    suspend fun privacy(): Envelope<NodePrivacyDto>

    /** Only the fields sent are changed. */
    @PATCH("api/users/me/privacy")
    suspend fun updatePrivacy(@Body body: Map<String, Boolean>): Envelope<NodePrivacyDto>

    @GET("api/users/me/follow-requests")
    suspend fun followRequests(): Envelope<NodeUserListDto>

    @POST("api/users/me/follow-requests/{userId}")
    suspend fun answerFollowRequest(
        @Path("userId") userId: String,
        @Body body: NodeJoinAnswerRequest
    ): Envelope<kotlinx.serialization.json.JsonElement>

    @POST("api/users/{id}/follow")
    suspend fun follow(@Path("id") userId: String): Envelope<NodeFollowResultDto>

    @DELETE("api/users/{id}/follow")
    suspend fun unfollow(@Path("id") userId: String): Envelope<NodeFollowResultDto>

    @GET("api/users/{id}/followers")
    suspend fun followers(
        @Path("id") userId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 30
    ): Envelope<NodeUserListDto>

    @GET("api/users/{id}/following")
    suspend fun following(
        @Path("id") userId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 30
    ): Envelope<NodeUserListDto>
}
