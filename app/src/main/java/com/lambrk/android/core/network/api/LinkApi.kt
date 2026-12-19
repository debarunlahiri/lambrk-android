package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.Envelope
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST

@Serializable data class LinkEventRequest(val kind: String, val link: String, val channel: String?, val source: String)

interface LinkApi {
    @POST("api/links/events")
    suspend fun record(@Body body: LinkEventRequest): Envelope<Unit>
}
