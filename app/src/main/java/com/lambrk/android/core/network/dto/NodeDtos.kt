package com.lambrk.android.core.network.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/*
 * Wire format of the Lambrk Node backend (gateway :4400).
 * Every response is wrapped as { success, data, message } or { success: false, error }.
 * These are adapted into the app's existing DTOs in data/remote/NodeAdapters.kt.
 */

@Serializable
data class Envelope<T>(
    val success: Boolean = true,
    val data: T? = null,
    val message: String? = null,
)

/** Returns [Envelope.data] or fails with the server message. */
fun <T> Envelope<T>.require(): T = data ?: throw IllegalStateException(message ?: "Empty response from server")

// ─── Auth ───

@Serializable
data class NodeUserDto(
    val id: String,
    val username: String,
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val coverUrl: String? = null,
    val bio: String? = null,
    val location: String? = null,
    val website: String? = null,
    val karma: Int = 0,
    val createdAt: String? = null,
    /** Only on profile / follower-list responses. */
    val postCount: Int? = null,
    val followerCount: Int? = null,
    val followingCount: Int? = null,
    val isFollowedByMe: Boolean? = null,
    /** Only on people from chats. */
    val online: Boolean = false,
    val lastSeenAt: String? = null,
    /** Only on members of a group chat. */
    val isAdmin: Boolean = false,
    val lastReadAt: String? = null,
)

@Serializable data class NodeFollowResultDto(val following: Boolean = false, val followerCount: Int = 0)

@Serializable
data class NodeUserListDto(
    val users: List<NodeUserDto> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

@Serializable
data class NodeAuthDto(
    val user: NodeUserDto,
    val accessToken: String,
    val refreshToken: String,
    /** Only on signup: generated password, shown once. */
    val password: String? = null,
    /** Only on signup: account recovery token, shown once. */
    val recoveryToken: String? = null,
    val recoveryTokenQR: String? = null,
    val isNewUser: Boolean = false,
)

@Serializable data class NodeTokensDto(val accessToken: String, val refreshToken: String)
@Serializable data class NodeWatchRequest(val watchedMs: Long, val durationMs: Long? = null)

@Serializable data class NodePlaceDto(val id: String, val description: String)

@Serializable data class NodePlacesDto(val places: List<NodePlaceDto> = emptyList())

@Serializable data class NodeUpdateProfileRequest(val displayName: String, val bio: String? = null, val location: String? = null, val website: String? = null)

@Serializable data class NodeProfileDto(val user: NodeUserDto)

@Serializable data class NodeLoginRequest(val username: String, val password: String, val rememberMe: Boolean = true)
@Serializable data class NodeSignupRequest(val customUsername: String? = null, val displayName: String? = null, val bio: String? = null)
@Serializable data class NodeUsernameCheckDto(val available: Boolean = false, val message: String? = null, val suggestion: String? = null)
@Serializable data class NodeRefreshRequest(val refreshToken: String)
@Serializable data class NodeLogoutRequest(val refreshToken: String?)
@Serializable data class NodeChangePasswordRequest(val currentPassword: String, val newPassword: String)
@Serializable data class NodeGoogleRequest(val idToken: String)

// ─── Communities ───

@Serializable
data class NodeCommunityDto(
    val id: String,
    val name: String,
    val displayName: String? = null,
    val description: String? = null,
    val iconUrl: String? = null,
    val bannerUrl: String? = null,
    val rules: String? = null,
    val isPublic: Boolean = true,
    val isRestricted: Boolean = false,
    val isOver18: Boolean = false,
    val creator: NodeUserDto? = null,
    val postCount: Int? = null,
    val memberCount: Int? = null,
    val isUserSubscribed: Boolean? = null,
    val createdAt: String? = null,
)

@Serializable data class NodeCommunityWrapperDto(val community: NodeCommunityDto)

@Serializable
data class NodeCommunitiesDto(
    val communities: List<NodeCommunityDto> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

@Serializable
data class NodeCreateCommunityRequest(
    val name: String,
    val displayName: String,
    val description: String? = null,
    val isPublic: Boolean = true,
    val rules: String? = null,
    val isRestricted: Boolean = false,
    val isOver18: Boolean = false,
)

@Serializable
data class NodeUpdateCommunityRequest(
    val displayName: String,
    val description: String,
    val rules: String,
    val isPublic: Boolean,
    val isRestricted: Boolean,
    val isOver18: Boolean,
)

// ─── Posts ───

@Serializable
data class NodePostDto(
    val id: String,
    /** Photo/GIF, or the cover frame of a video post. */
    val imageUrl: String? = null,
    val videoUrl: String? = null,
    /** IMAGE | GIF | VIDEO */
    val mediaType: String? = null,
    val isLoopMix: Boolean = false,
    val durationMs: Int? = null,
    val thumbnailUrl: String? = null,
    val caption: String? = null,
    val altText: String? = null,
    val isGif: Boolean = false,
    val width: Int? = null,
    val height: Int? = null,
    val upvotes: Int = 0,
    val downvotes: Int = 0,
    val netScore: Int = 0,
    val commentCount: Int = 0,
    val createdAt: String,
    val user: NodeUserDto,
    val community: NodeCommunityDto? = null,
    /** Files two onwards, in order. */
    val extraMedia: List<NodeExtraMediaDto> = emptyList(),
    /** 1 / -1 from feeds, "upvote" / "downvote" from the vote endpoint, or null. */
    val userVote: JsonElement? = null,
    val isSaved: Boolean? = null,
)

@Serializable data class NodePostWrapperDto(val post: NodePostDto)

@Serializable
data class NodeFeedDto(
    val posts: List<NodePostDto> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

@Serializable data class NodePostVoteRequest(val postId: String, val voteType: String)
@Serializable data class NodeVoteRequest(val voteType: String)
@Serializable data class NodeSaveRequest(val postId: String)
@Serializable data class NodeSavedDto(val isSaved: Boolean = false)
@Serializable data class NodeReportRequest(val postId: String, val reason: String)

// ─── Comments ───

@Serializable
data class NodeCommentDto(
    val id: String,
    val content: String = "",
    val imageUrl: String? = null,
    val postId: String? = null,
    val parentId: String? = null,
    val upvotes: Int = 0,
    val downvotes: Int = 0,
    val netScore: Int = 0,
    val depth: Int = 0,
    val isDeleted: Boolean = false,
    val createdAt: String,
    val user: NodeUserDto,
    val userVote: JsonElement? = null,
)

@Serializable data class NodeCommentWrapperDto(val comment: NodeCommentDto)

@Serializable
data class NodeCommentsDto(
    val comments: List<NodeCommentDto> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

@Serializable data class NodeCreateCommentRequest(val postId: String, val content: String, val parentId: String? = null)

// ─── Notifications ───

@Serializable
data class NodeNotificationDto(
    val id: String,
    val type: String,
    val content: String = "",
    val postId: String? = null,
    val commentId: String? = null,
    val actorUsername: String? = null,
    val actorAvatarUrl: String? = null,
    val conversationId: String? = null,
    val isRead: Boolean = false,
    val createdAt: String,
)

@Serializable
data class NodeNotificationsDto(
    val notifications: List<NodeNotificationDto> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

// ─── Media ───

@Serializable
data class NodeMediaDto(
    val url: String,
    val thumbnailUrl: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val fileSize: Long = 0,
    val isGif: Boolean = false,
)

// ─── Messages ───

@Serializable
data class NodeConversationDto(
    val id: String,
    val isGroup: Boolean = false,
    val title: String? = null,
    val members: List<NodeUserDto> = emptyList(),
    val lastMessage: String? = null,
    val lastMessageAt: String? = null,
    val unreadCount: Int = 0,
    val lastMessageMine: Boolean = false,
    val muted: Boolean = false,
    val iconUrl: String? = null,
    val createdById: String? = null,
)

@Serializable
data class NodeMessageDto(
    val id: String,
    val conversationId: String,
    val sender: NodeUserDto,
    val type: String = "TEXT",
    val content: String = "",
    /** Members-only path on the API, for attachments. */
    val fileUrl: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val fileSize: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val liveUntil: String? = null,
    val locationUpdatedAt: String? = null,
    val editedAt: String? = null,
    val forwarded: Boolean = false,
    val replyTo: NodeReplyDto? = null,
    val reactions: List<NodeReactionDto> = emptyList(),
    val isDeleted: Boolean = false,
    val isRead: Boolean = false,
    val createdAt: String,
)

@Serializable data class NodeConversationListDto(val conversations: List<NodeConversationDto> = emptyList())
@Serializable data class NodeConversationWrapperDto(val conversation: NodeConversationDto)
@Serializable
data class NodeMessageListDto(
    val messages: List<NodeMessageDto> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
    /** Usernames of the others typing right now. */
    val typing: List<String> = emptyList(),
    /** Everyone in the chat, for who is online. */
    val members: List<NodeUserDto> = emptyList(),
)
@Serializable data class NodeTypingRequest(val typing: Boolean)
@Serializable data class NodeMessageWrapperDto(val message: NodeMessageDto)
@Serializable data class NodeUnreadCountDto(val count: Int = 0)
@Serializable data class NodeDirectRequest(val username: String)

/** [relation] is "Mutual", "Following", "Follows you" or null. */
@Serializable
data class NodePersonDto(
    val id: String,
    val username: String,
    val displayName: String? = null,
    val avatarUrl: String? = null,
    val relation: String? = null,
    val online: Boolean = false,
    val lastSeenAt: String? = null,
)

@Serializable data class NodePeopleDto(val people: List<NodePersonDto> = emptyList())
@Serializable data class NodeGroupRequest(val usernames: List<String>, val title: String? = null)
@Serializable data class NodeSendMessageRequest(val content: String, val replyTo: String? = null)
@Serializable data class NodeReplyDto(val id: String, val senderUsername: String, val text: String = "", val type: String = "TEXT", val imageUrl: String? = null)
@Serializable data class NodeReactionDto(val emoji: String, val count: Int, val mine: Boolean = false)
@Serializable data class NodeEditRequest(val content: String)
@Serializable data class NodeReactRequest(val emoji: String?)
@Serializable data class NodeForwardRequest(val conversationIds: List<String>)
@Serializable data class NodeLocationRequest(val latitude: Double, val longitude: Double, val liveMinutes: Int? = null)
@Serializable data class NodeMuteRequest(val muted: Boolean)
@Serializable data class NodeRenameRequest(val title: String)
@Serializable data class NodeAdminRequest(val userId: String, val admin: Boolean)
@Serializable data class NodeDeviceRequest(val token: String)

// ─── Search ───

@Serializable
data class NodeSearchDto(
    val users: List<NodeUserDto> = emptyList(),
    val posts: List<NodePostDto> = emptyList(),
    val comments: List<NodeCommentDto> = emptyList(),
)

/** IMAGE | GIF | VIDEO */
@Serializable
data class NodeExtraMediaDto(val url: String, val mediaType: String = "IMAGE", val thumbnailUrl: String? = null)
