package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

interface CommunityApi {
    /** sort: popular | new */
    @GET("api/communities")
    suspend fun list(
        @Query("search") search: String? = null,
        @Query("sort") sort: String = "popular",
        /** True for only the ones the signed-in user created. */
        @Query("owned") owned: Boolean? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 25,
    ): Envelope<NodeCommunitiesDto>

    /** Communities the signed-in user might like, from what they post, upvote, comment on and have joined. */
    @GET("api/communities/recommended")
    suspend fun recommended(@Query("limit") limit: Int = 12): Envelope<NodeCommunitiesDto>

    @GET("api/communities/{name}")
    suspend fun byName(@Path("name") name: String): Envelope<NodeCommunityWrapperDto>

    @POST("api/communities")
    suspend fun create(@Body body: NodeCreateCommunityRequest): Envelope<NodeCommunityWrapperDto>

    @PATCH("api/communities/{id}")
    suspend fun update(@Path("id") id: String, @Body body: NodeUpdateCommunityRequest): Envelope<NodeCommunityWrapperDto>

    @Multipart
    @PUT("api/communities/{id}/icon")
    suspend fun uploadIcon(@Path("id") id: String, @Part image: okhttp3.MultipartBody.Part): Envelope<NodeCommunityWrapperDto>

    @Multipart
    @PUT("api/communities/{id}/banner")
    suspend fun uploadBanner(@Path("id") id: String, @Part image: okhttp3.MultipartBody.Part): Envelope<NodeCommunityWrapperDto>

    @POST("api/communities/{id}/subscribe")
    suspend fun join(@Path("id") id: String): Envelope<Unit>

    @POST("api/communities/{id}/unsubscribe")
    suspend fun leave(@Path("id") id: String): Envelope<Unit>
}
