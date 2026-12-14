package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

interface CommunityApi {
    /** sort: popular | new */
    @GET("api/communities")
    suspend fun list(
        @Query("search") search: String? = null,
        @Query("sort") sort: String = "popular",
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 25,
    ): Envelope<NodeCommunitiesDto>

    @GET("api/communities/{name}")
    suspend fun byName(@Path("name") name: String): Envelope<NodeCommunityWrapperDto>

    @POST("api/communities")
    suspend fun create(@Body body: NodeCreateCommunityRequest): Envelope<NodeCommunityWrapperDto>

    @POST("api/communities/{id}/subscribe")
    suspend fun join(@Path("id") id: String): Envelope<Unit>

    @POST("api/communities/{id}/unsubscribe")
    suspend fun leave(@Path("id") id: String): Envelope<Unit>
}
