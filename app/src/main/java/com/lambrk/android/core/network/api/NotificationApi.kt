package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

interface NotificationApi {
    @GET("api/notifications")
    suspend fun list(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 25,
        @Query("unreadOnly") unreadOnly: Boolean = false,
    ): Envelope<NodeNotificationsDto>

    @POST("api/notifications/{id}/read")
    suspend fun markRead(@Path("id") id: String): Envelope<Unit>

    @GET("api/notifications/unread-count")
    suspend fun unreadCount(): Envelope<NodeUnreadCountDto>

    /** The notifications screen was opened: the badge restarts from zero, no notification is marked read. */
    @POST("api/notifications/seen")
    suspend fun markSeen(): Envelope<Unit>

    @POST("api/notifications/read-all")
    suspend fun markAllRead(): Envelope<Unit>

    @DELETE("api/notifications/{id}")
    suspend fun delete(@Path("id") id: String): Envelope<Unit>

    @DELETE("api/notifications")
    suspend fun deleteAll(): Envelope<Unit>

    /** This phone receives the signed-in account's pushes. */
    @POST("api/devices")
    suspend fun registerDevice(@Body body: NodeDeviceRequest): Envelope<Unit>

    @HTTP(method = "DELETE", path = "api/devices", hasBody = true)
    suspend fun unregisterDevice(@Body body: NodeDeviceRequest): Envelope<Unit>
}
