package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.Envelope
import com.lambrk.android.core.network.dto.NodeFeedDto
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path

@Serializable data class VideoProgressDto(val positionMs: Long = 0, val durationMs: Long = 0)

/** [watchedMs] is the watching since the last report. */
@Serializable data class VideoProgressRequest(val positionMs: Long, val durationMs: Long, val watchedMs: Long)

@Serializable data class VideoSummaryDto(
    val id: String,
    val title: String,
    val thumbnailUrl: String? = null,
    val createdAt: String,
    val views: Int = 0,
    val likes: Int = 0,
    val comments: Int = 0,
    val watchMs: Long = 0,
)

/** One day of a creator's numbers; [date] is YYYY-MM-DD. */
@Serializable data class DayDto(val date: String, val views: Int = 0, val watchMs: Long = 0, val likes: Int = 0, val comments: Int = 0)

/** All of the signed-in creator's videos together. */
@Serializable data class AnalyticsDto(
    val views: Int = 0,
    val viewers: Int = 0,
    val watchMs: Long = 0,
    val likes: Int = 0,
    val comments: Int = 0,
    val videos: List<VideoSummaryDto> = emptyList(),
    val daily: List<DayDto> = emptyList(),
)

@Serializable data class VideoStatsDto(
    val title: String = "Video",
    val thumbnailUrl: String? = null,
    val durationMs: Long = 0,
    val daily: List<DayDto> = emptyList(),
    /** Share of viewers still watching at each tenth, start to end. */
    val retention: List<Float> = emptyList(),
    val views: Int = 0,
    val viewers: Int = 0,
    val watchMs: Long = 0,
    val averageMs: Long = 0,
    val finished: Int = 0,
    val likes: Int = 0,
    val comments: Int = 0,
)

interface VideoApi {
    @GET("api/videos/{id}/progress")
    suspend fun progress(@Path("id") postId: String): Envelope<VideoProgressDto>

    @PUT("api/videos/{id}/progress")
    suspend fun saveProgress(@Path("id") postId: String, @Body body: VideoProgressRequest): Envelope<VideoProgressDto>

    @GET("api/videos/analytics")
    suspend fun analytics(): Envelope<AnalyticsDto>

    @GET("api/videos/{id}/stats")
    suspend fun stats(@Path("id") postId: String): Envelope<VideoStatsDto>

    @GET("api/videos/{id}/related")
    suspend fun related(@Path("id") postId: String, @retrofit2.http.Query("offset") offset: Int): Envelope<NodeFeedDto>
}
