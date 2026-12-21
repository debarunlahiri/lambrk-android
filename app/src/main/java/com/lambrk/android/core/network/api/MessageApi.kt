package com.lambrk.android.core.network.api

import com.lambrk.android.core.network.dto.*
import retrofit2.http.*

/** Direct messages and group chats. Changes arrive as WebSocket nudges (RealtimeManager); screens poll only as a fallback. */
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
    suspend fun sendFile(
        @Path("id") id: String,
        @Part file: okhttp3.MultipartBody.Part,
        @retrofit2.http.Part("forwardCount") forwardCount: okhttp3.RequestBody? = null,
        /** The caption. */
        @retrofit2.http.Part("content") content: okhttp3.RequestBody? = null,
    ): Envelope<NodeMessageWrapperDto>

    /** A file that is already encrypted, with the encrypted message that says how to open it. */
    @retrofit2.http.Multipart
    @POST("api/conversations/{id}/attachments")
    suspend fun sendEncryptedFile(
        @Path("id") id: String,
        @retrofit2.http.Part file: okhttp3.MultipartBody.Part,
        @retrofit2.http.Part("content") content: okhttp3.RequestBody,
        @retrofit2.http.Part("forwardCount") forwardCount: okhttp3.RequestBody? = null,
    ): Envelope<NodeMessageWrapperDto>

    @POST("api/conversations/{id}/location")
    suspend fun sendLocation(@Path("id") id: String, @Body body: NodeLocationRequest): Envelope<NodeMessageWrapperDto>

    @retrofit2.http.GET("api/conversations/messages/{messageId}")
    suspend fun message(@Path("messageId") messageId: String): Envelope<NodeMessageWrapperDto>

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

    /** Replies for the newest message of a one-to-one chat, from that chat only. */
    @GET("api/conversations/{id}/suggestions")
    suspend fun suggestions(@Path("id") id: String): Envelope<NodeSuggestionsDto>

    /** "What did I miss?": one line about the last [count] unread messages; null summary when there are too few. */
    @GET("api/conversations/{id}/catchup")
    suspend fun catchUp(@Path("id") id: String, @Query("count") count: Int): Envelope<NodeCatchUpDto>

    /** This month's AI suggested replies used, and the limit. */
    @GET("api/conversations/ai-usage")
    suspend fun aiUsage(): Envelope<NodeAiUsageDto>

    @PUT("api/conversations/ai-replies")
    suspend fun setAiReplies(@Body body: NodeAiRepliesRequest): Envelope<NodeAiUsageDto>

    /** [feature]: summaries, catchup, search or recommendations. */
    @PUT("api/conversations/ai-features")
    suspend fun setAiFeature(@Body body: NodeAiFeatureRequest): Envelope<NodeAiUsageDto>

    /** Who is typing in each of my chats, for the inbox. */
    @GET("api/conversations/typing")
    suspend fun typingNow(): Envelope<NodeTypingNowDto>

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

    @GET("api/conversations/link-preview")
    suspend fun linkPreview(@Query("url") url: String): Envelope<NodeLinkPreviewWrapperDto>

    /** Lists a group in a community; a null id takes it off. */
    @PUT("api/conversations/{id}/community")
    suspend fun setCommunity(@Path("id") id: String, @Body body: NodeGroupCommunityRequest): Envelope<NodeConversationWrapperDto>

    @GET("api/conversations/community/{communityId}")
    suspend fun communityGroups(@Path("communityId") communityId: String): Envelope<NodeCommunityGroupListDto>

    @DELETE("api/conversations/community/{communityId}/{id}")
    suspend fun removeCommunityGroup(@Path("communityId") communityId: String, @Path("id") id: String): Envelope<Unit>

    /** Asks to join a group listed in a community. */
    @POST("api/conversations/{id}/join")
    suspend fun joinGroup(@Path("id") id: String): Envelope<Unit>

    @DELETE("api/conversations/{id}/join")
    suspend fun cancelJoinRequest(@Path("id") id: String): Envelope<Unit>

    @GET("api/conversations/{id}/requests")
    suspend fun joinRequests(@Path("id") id: String): Envelope<NodeJoinRequestsDto>

    @POST("api/conversations/{id}/requests/{userId}")
    suspend fun answerJoinRequest(
        @Path("id") id: String,
        @Path("userId") userId: String,
        @Body body: NodeJoinAnswerRequest
    ): Envelope<NodeConversationWrapperDto>

    @POST("api/conversations/{id}/report")
    suspend fun report(@Path("id") id: String, @Body body: NodeChatReportRequest): Envelope<Unit>

    @POST("api/conversations/{id}/admins")
    suspend fun setAdmin(@Path("id") id: String, @Body body: NodeAdminRequest): Envelope<NodeConversationWrapperDto>

    @POST("api/conversations/{id}/members")
    suspend fun addMembers(@Path("id") id: String, @Body body: NodeAddMembersRequest): Envelope<NodeConversationWrapperDto>

    @DELETE("api/conversations/{id}/members/{userId}")
    suspend fun removeMember(@Path("id") id: String, @Path("userId") userId: String): Envelope<NodeConversationWrapperDto>

    /** Votes to remove the group's creator, or takes the vote back. */
    @POST("api/conversations/{id}/creator-vote")
    suspend fun creatorVote(@Path("id") id: String, @Body body: NodeCreatorVoteRequest): Envelope<NodeConversationWrapperDto>

    @DELETE("api/conversations/{id}/members/me")
    suspend fun leave(@Path("id") id: String): Envelope<Unit>
}
