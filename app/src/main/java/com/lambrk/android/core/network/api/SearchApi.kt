package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

interface SearchApi {
    /** type: all | users | posts | loopmix | comments */
    @GET("api/search")
    suspend fun search(@Query("q") query: String, @Query("type") type: String = "all"): Envelope<NodeSearchDto>
}
