package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.*

interface PostApi {
    /** One line about a long post, written by the AI; null when it is short or the AI is off. */
    @GET("api/ai/posts/{id}/summary")
    suspend fun summary(@Path("id") id: String): Envelope<NodePostSummaryDto>

    /** sort: hot | new | top. Filter by community or author (profile pages). */
    @GET("api/posts/feed")
    suspend fun feed(
        @Query("sort") sort: String = "hot",
        @Query("communityId") communityId: String? = null,
        @Query("authorId") authorId: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 25,
        /** IMAGE (photos + GIFs) | VIDEO */
        @Query("mediaType") mediaType: String? = null,
        /** "true" = LoopMix clips only. */
        @Query("loopmix") loopMix: String? = null,
    ): Envelope<NodeFeedDto>

    /** timeframe: hour | day | week | month | all */
    @GET("api/posts/trending")
    suspend fun trending(
        @Query("timeframe") timeframe: String = "day",
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 25,
    ): Envelope<NodeFeedDto>

    @GET("api/posts/categories")
    suspend fun categories(): Envelope<NodeVideoCategoriesDto>

    @GET("api/posts/{id}")
    suspend fun get(@Path("id") id: String): Envelope<NodePostWrapperDto>

    /**
     * A post is one photo/GIF, or one video plus its cover frame (sent as "image").
     * Community is optional; isLoopMix marks a vertical clip for the LoopMix tab.
     */
    @Multipart
    @POST("api/posts")
    suspend fun create(
        @Part image: MultipartBody.Part?,
        @Part video: MultipartBody.Part?,
        /** Files two onwards ("extras") and the video cover frames among them ("covers"). */
        @Part extras: List<MultipartBody.Part>,
        @Part("altText") altText: RequestBody,
        @Part("communityId") communityId: RequestBody?,
        @Part("caption") caption: RequestBody?,
        @Part("isLoopMix") isLoopMix: RequestBody?,
        @Part("width") width: RequestBody?,
        @Part("height") height: RequestBody?,
        @Part("durationMs") durationMs: RequestBody?,
        @Part("title") title: RequestBody?,
        @Part("categoryId") categoryId: RequestBody?,
        /** Comma-separated. */
        @Part("tags") tags: RequestBody?,
    ): Envelope<NodePostWrapperDto>

    /** LoopMix watch time and dislikes-by-menu; the "For you" order learns from them. */
    @POST("api/posts/{id}/watch")
    suspend fun watch(@Path("id") id: String, @Body body: NodeWatchRequest): Envelope<Unit>

    @POST("api/posts/{id}/not-interested")
    suspend fun notInterested(@Path("id") id: String): Envelope<Unit>

    @DELETE("api/posts/{id}")
    suspend fun delete(@Path("id") id: String): Envelope<Unit>
}
