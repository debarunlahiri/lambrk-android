package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.Envelope
import kotlinx.serialization.Serializable
import retrofit2.http.GET

/** The newest release. An app older than [minVersionCode] has to update; [url] is where to get it. */
@Serializable
data class AppReleaseDto(
    val versionCode: Int,
    val versionName: String,
    val minVersionCode: Int = 0,
    val url: String,
    val notes: String = "",
)

interface UpdateApi {
    @GET("api/app/version")
    suspend fun latest(): Envelope<AppReleaseDto>
}
