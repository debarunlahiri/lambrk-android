package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.*

interface StoryApi {
    /** People with active stories: me first, then who I follow (unseen first). */
    @GET("api/stories")
    suspend fun tray(): Envelope<NodeStoryTrayDto>

    @GET("api/stories/user/{userId}")
    suspend fun userStories(@Path("userId") userId: String): Envelope<NodeStoryListDto>

    @Multipart
    @POST("api/stories")
    suspend fun create(
        @Part image: MultipartBody.Part?,
        @Part video: MultipartBody.Part?,
        @Part("caption") caption: RequestBody?,
        @Part("durationMs") durationMs: RequestBody?,
    ): Envelope<NodeStoryCreatedDto>

    @POST("api/stories/{id}/view")
    suspend fun markViewed(@Path("id") id: String): Envelope<NodeEmptyDto>

    @GET("api/stories/{id}/viewers")
    suspend fun viewers(@Path("id") id: String): Envelope<NodeStoryViewersDto>

    @GET("api/stories/settings")
    suspend fun settings(): Envelope<NodeStorySettingsDto>

    @PUT("api/stories/settings")
    suspend fun setAudience(@Body body: NodeStoryAudienceDto): Envelope<NodeStoryAudienceDto>

    @PUT("api/stories/close-friends/{userId}")
    suspend fun setCloseFriend(@Path("userId") userId: String, @Body body: NodeCloseFriendDto): Envelope<NodeEmptyDto>

    @DELETE("api/stories/{id}")
    suspend fun delete(@Path("id") id: String): Envelope<NodeEmptyDto>
}
