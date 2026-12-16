package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

/** Direct messages and group chats. The server has no socket, so screens poll these. */
interface MessageApi {
    @GET("api/conversations")
    suspend fun conversations(): Envelope<NodeConversationListDto>

    @GET("api/conversations/unread-count")
    suspend fun unreadCount(): Envelope<NodeUnreadCountDto>

    /** Who to message, most interaction first. */
    @GET("api/conversations/people")
    suspend fun people(): Envelope<NodePeopleDto>

    @POST("api/conversations/direct")
    suspend fun direct(@Body body: NodeDirectRequest): Envelope<NodeConversationWrapperDto>

    @POST("api/conversations/group")
    suspend fun group(@Body body: NodeGroupRequest): Envelope<NodeConversationWrapperDto>

    @GET("api/conversations/{id}")
    suspend fun conversation(@Path("id") id: String): Envelope<NodeConversationWrapperDto>

    @GET("api/conversations/{id}/messages")
    suspend fun messages(
        @Path("id") id: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 30,
    ): Envelope<NodeMessageListDto>

    @POST("api/conversations/{id}/messages")
    suspend fun send(@Path("id") id: String, @Body body: NodeSendMessageRequest): Envelope<NodeMessageWrapperDto>

    /** One photo, GIF, video or document, in the "file" field. */
    @Multipart
    @POST("api/conversations/{id}/attachments")
    suspend fun sendFile(@Path("id") id: String, @Part file: okhttp3.MultipartBody.Part): Envelope<NodeMessageWrapperDto>

    @POST("api/conversations/{id}/location")
    suspend fun sendLocation(@Path("id") id: String, @Body body: NodeLocationRequest): Envelope<NodeMessageWrapperDto>

    @PATCH("api/conversations/messages/{messageId}/location")
    suspend fun moveLocation(@Path("messageId") messageId: String, @Body body: NodeLocationRequest): Envelope<Unit>

    @POST("api/conversations/messages/{messageId}/stop-live")
    suspend fun stopLive(@Path("messageId") messageId: String): Envelope<Unit>

    @GET("api/conversations/{id}/media")
    suspend fun media(@Path("id") id: String): Envelope<NodeMessageListDto>

    @POST("api/conversations/{id}/mute")
    suspend fun mute(@Path("id") id: String, @Body body: NodeMuteRequest): Envelope<Unit>

    @POST("api/conversations/{id}/clear")
    suspend fun clear(@Path("id") id: String): Envelope<Unit>

    @POST("api/conversations/{id}/typing")
    suspend fun typing(@Path("id") id: String, @Body body: NodeTypingRequest): Envelope<Unit>

    @PATCH("api/conversations/messages/{messageId}")
    suspend fun edit(@Path("messageId") messageId: String, @Body body: NodeEditRequest): Envelope<Unit>

    /** Delete for me. */
    @POST("api/conversations/messages/{messageId}/hide")
    suspend fun hide(@Path("messageId") messageId: String): Envelope<Unit>

    @POST("api/conversations/messages/{messageId}/react")
    suspend fun react(@Path("messageId") messageId: String, @Body body: NodeReactRequest): Envelope<Unit>

    @POST("api/conversations/messages/{messageId}/forward")
    suspend fun forward(@Path("messageId") messageId: String, @Body body: NodeForwardRequest): Envelope<Unit>

    @POST("api/conversations/{id}/read")
    suspend fun markRead(@Path("id") id: String): Envelope<Unit>

    @DELETE("api/conversations/messages/{messageId}")
    suspend fun delete(@Path("messageId") messageId: String): Envelope<Unit>

    @PATCH("api/conversations/{id}")
    suspend fun rename(@Path("id") id: String, @Body body: NodeRenameRequest): Envelope<NodeConversationWrapperDto>

    /** A group's picture, in the "image" field. */
    @Multipart
    @PUT("api/conversations/{id}/icon")
    suspend fun setIcon(@Path("id") id: String, @Part image: okhttp3.MultipartBody.Part): Envelope<NodeConversationWrapperDto>

    @POST("api/conversations/{id}/admins")
    suspend fun setAdmin(@Path("id") id: String, @Body body: NodeAdminRequest): Envelope<NodeConversationWrapperDto>

    @DELETE("api/conversations/{id}/members/me")
    suspend fun leave(@Path("id") id: String): Envelope<Unit>
}
