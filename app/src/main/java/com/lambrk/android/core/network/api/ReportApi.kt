package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

interface ReportApi {
    @POST("api/reports")
    suspend fun report(@Body body: NodeReportRequest): Envelope<kotlinx.serialization.json.JsonElement>
}
