package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

interface CommentApi {
    @GET("api/comments/{postId}")
    suspend fun list(
        @Path("postId") postId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 50,
        @Query("sort") sort: String = "new",
    ): Envelope<NodeCommentsDto>

    @POST("api/comments")
    suspend fun create(@Body body: NodeCreateCommentRequest): Envelope<NodeCommentWrapperDto>
}
