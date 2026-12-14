package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

/** "Saved posts" on the Node backend. POST toggles; check [NodeSavedDto.isSaved]. */
interface BookmarkApi {
    @POST("api/saved")
    suspend fun toggle(@Body body: NodeSaveRequest): Envelope<NodeSavedDto>

    @GET("api/saved")
    suspend fun list(@Query("cursor") cursor: String? = null, @Query("limit") limit: Int = 25): Envelope<NodeFeedDto>
}
