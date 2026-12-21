package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.Envelope
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

/** [source] is where the post was on screen: HOME, PROFILE, SEARCH and so on. */
@Serializable
data class SeenDto(val postId: String, val source: String)

@Serializable
data class SeenRequest(val country: String? = null, val views: List<SeenDto>)

@Serializable
data class SeenResultDto(val counted: Int = 0)

@Serializable
data class SliceDto(val label: String, val count: Int)

/** Who has seen the posts, as totals. The breakdowns by person are empty until [enough] people have. */
@Serializable
data class AudienceDto(
    val followers: Int = 0,
    val nonFollowers: Int = 0,
    val sources: List<SliceDto> = emptyList(),
    val enough: Boolean = false,
    val minimum: Int = 5,
    val ages: List<SliceDto> = emptyList(),
    val genders: List<SliceDto> = emptyList(),
    val countries: List<SliceDto> = emptyList(),
    val regions: List<SliceDto> = emptyList(),
)

/** One post's numbers; [kind] is POST, VIDEO or LOOPMIX. */
@Serializable
data class ContentDto(
    val id: String,
    val kind: String,
    val title: String,
    val thumbnailUrl: String? = null,
    val createdAt: String,
    val views: Int = 0,
    val likes: Int = 0,
    val comments: Int = 0,
)

@Serializable
data class ReportDto(
    val views: Int = 0,
    val viewers: Int = 0,
    val likes: Int = 0,
    val comments: Int = 0,
    val watchMs: Long = 0,
    val daily: List<DayDto> = emptyList(),
    val audience: AudienceDto = AudienceDto(),
    val items: List<ContentDto> = emptyList(),
)

/** What a person chose to share for creators' totals: gender is WOMAN, MAN, NONBINARY or nothing. */
@Serializable
data class AboutDto(val gender: String? = null, val region: String? = null)

interface AnalyticsApi {
    @POST("api/analytics/views")
    suspend fun seen(@Body body: SeenRequest): Envelope<SeenResultDto>

    @GET("api/analytics")
    suspend fun report(): Envelope<ReportDto>

    @GET("api/analytics/posts/{id}")
    suspend fun postReport(@Path("id") postId: String): Envelope<ReportDto>

    @GET("api/analytics/about")
    suspend fun about(): Envelope<AboutDto>

    @PUT("api/analytics/about")
    suspend fun saveAbout(@Body body: AboutDto): Envelope<AboutDto>
}
