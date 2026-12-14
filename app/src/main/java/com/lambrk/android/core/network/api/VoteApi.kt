package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

interface VoteApi {
    /** voteType: upvote | downvote. Sending the same vote again removes it. */
    @POST("api/votes")
    suspend fun votePost(@Body body: NodePostVoteRequest): Envelope<kotlinx.serialization.json.JsonElement>

    @POST("api/comments/{id}/vote")
    suspend fun voteComment(@Path("id") commentId: String, @Body body: NodeVoteRequest): Envelope<kotlinx.serialization.json.JsonElement>
}
