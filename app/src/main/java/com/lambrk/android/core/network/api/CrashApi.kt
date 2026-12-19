package com.lambrk.android.core.network.api

import com.lambrk.android.core.crash.CrashReport
import com.lambrk.android.core.network.dto.Envelope
import retrofit2.http.Body
import retrofit2.http.POST

interface CrashApi {
    @POST("api/crashes")
    suspend fun send(@Body report: CrashReport): Envelope<Unit>
}
