package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.Envelope
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT

/** [dateOfBirth] is YYYY-MM-DD, null until the person gives it. [changeUntil] is when it becomes fixed. */
@Serializable
data class AgeDto(val dateOfBirth: String? = null, val minimumAge: Int = 18, val canChange: Boolean = true, val changeUntil: String? = null)
@Serializable
data class SetBirthDateRequest(val dateOfBirth: String)
@Serializable
data class SafetyReportRequest(val details: String, val about: String)

interface AgeApi {
    @GET("api/age")
    suspend fun age(): Envelope<AgeDto>

    @PUT("api/age")
    suspend fun setBirthDate(@Body body: SetBirthDateRequest): Envelope<AgeDto>

    @POST("api/safety/report")
    suspend fun report(@Body body: SafetyReportRequest): Envelope<Unit>
}
