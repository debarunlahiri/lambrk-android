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
fun <T> Envelope<T>.require(): T =
    data ?: throw com.lambrk.android.core.common.AppException(com.lambrk.android.core.common.UserMessages.forStatus(0, message))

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
    /** Privacy, only on profile responses. */
    val followRequested: Boolean = false,
    val privateAccount: Boolean = false,
    val canShowFollowButton: Boolean = true,
    val canViewFollowerList: Boolean = true,
    val canViewFollowingList: Boolean = true,
    val messageButtonEnabled: Boolean = true,
    /** Only on profile responses. */
    val hasStory: Boolean = false,
    val storyUnseen: Boolean = false,
    /** Only on people from chats. */
    val online: Boolean = false,
    val lastSeenAt: String? = null,
    /** Only on members of a group chat. */
    val isAdmin: Boolean = false,
    val lastReadAt: String? = null,
    val lastDeliveredAt: String? = null,
    /** Only on the signed-in user's own profile / sign-in. */
    val email: String? = null,
    val emailVerification: NodeEmailVerificationDto? = null,
)

/** Where the signed-in account stands on proving its email. */
@Serializable
data class NodeEmailVerificationDto(
    val verified: Boolean = true,
    val email: String? = null,
    /** Unverified accounts can sign in until then (ISO time). */
    val deadline: String? = null,
    val daysLeft: Int? = null,
    val blocked: Boolean = false,
)

@Serializable
data class NodeFollowResultDto(val following: Boolean = false, val followerCount: Int = 0)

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
    val isNewUser: Boolean = false,
    val emailVerification: NodeEmailVerificationDto? = null,
)

@Serializable
data class NodeTokensDto(val accessToken: String, val refreshToken: String)
@Serializable
data class NodeWatchRequest(val watchedMs: Long, val durationMs: Long? = null)

@Serializable
data class NodePlaceDto(val id: String, val description: String)

@Serializable
data class NodePlacesDto(val places: List<NodePlaceDto> = emptyList())

@Serializable
data class NodeUpdateProfileRequest(
    val displayName: String,
    val bio: String? = null,
    val location: String? = null,
    val website: String? = null,
    val username: String? = null
)

@Serializable
data class NodeProfileDto(val user: NodeUserDto)
@Serializable
data class NodePrivacyDto(val privacy: PrivacySettingsDto)
@Serializable
data class NodeRestrictRequest(val kind: String, val on: Boolean)
@Serializable
data class NodeRestrictionDto(val kind: String, val user: NodeUserDto)
@Serializable
data class NodeRestrictionsDto(val restrictions: List<NodeRestrictionDto> = emptyList())
@Serializable
data class NodeFeedbackRequest(val kind: String)

@Serializable
data class NodeLoginRequest(val username: String, val password: String, val rememberMe: Boolean = true)

/** [username] holds whatever was typed: a username or an email address. */
@Serializable
data class NodeRegisterRequest(
    val username: String,
    val email: String,
    val password: String,
    val displayName: String? = null,
    val dateOfBirth: String? = null
)

/** A code was emailed. [email] is masked, e.g. d*****@gmail.com. */
@Serializable
data class NodeCodeSentDto(
    val email: String? = null,
    val username: String? = null,
    val expiresAt: String? = null,
    val resendAvailableAt: String? = null,
    val sent: Boolean = true,
)

@Serializable
data class NodeVerifyRequest(val identifier: String, val code: String)

/** Tokens come back only when the code finished a brand-new sign-up. */
@Serializable
data class NodeVerifyDto(
    val verified: Boolean = false,
    val user: NodeUserDto? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null,
)

@Serializable
data class NodeResendRequest(val identifier: String)
@Serializable
data class NodeAddEmailRequest(val identifier: String, val password: String, val email: String)
@Serializable
data class NodeEmailCodeRequest(val email: String? = null)
@Serializable
data class NodeEmailConfirmRequest(val code: String)
@Serializable
data class NodeSignupRequest(val customUsername: String? = null, val displayName: String? = null, val bio: String? = null)
@Serializable
data class NodeUsernameCheckDto(val available: Boolean = false, val message: String? = null, val suggestion: String? = null)
@Serializable
data class NodeRefreshRequest(val refreshToken: String)
@Serializable
data class NodeLogoutRequest(val refreshToken: String?)
@Serializable
data class NodeChangePasswordRequest(val currentPassword: String, val newPassword: String)
@Serializable
data class NodeGoogleRequest(val idToken: String)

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

@Serializable
data class NodeCommunityWrapperDto(val community: NodeCommunityDto)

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
    val viewCount: Int = 0,
    val shortCode: String? = null,
    val title: String? = null,
    val category: NodeVideoCategoryDto? = null,
    val tags: List<String> = emptyList(),
)

@Serializable
data class NodeVideoCategoryDto(val id: String, val name: String)
@Serializable
data class NodeVideoCategoriesDto(val categories: List<NodeVideoCategoryDto> = emptyList())

@Serializable
data class NodePostWrapperDto(val post: NodePostDto)

@Serializable
data class NodeFeedDto(
    val posts: List<NodePostDto> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

@Serializable
data class NodePostVoteRequest(val postId: String, val voteType: String)
@Serializable
data class NodeVoteRequest(val voteType: String)
@Serializable
data class NodeSaveRequest(val postId: String)
@Serializable
data class NodeSavedDto(val isSaved: Boolean = false)
@Serializable
data class NodeReportRequest(val postId: String, val reason: String)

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

@Serializable
data class NodeCommentWrapperDto(val comment: NodeCommentDto)

@Serializable
data class NodeCommentsDto(
    val comments: List<NodeCommentDto> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

@Serializable
data class NodeCreateCommentRequest(val postId: String, val content: String, val parentId: String? = null)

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
    val preview: String? = null,
    val imageUrl: String? = null,
    /** "Post", "LoopMix" or a group's name. */
    val context: String? = null,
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
    val encrypted: Boolean = false,
    /** The newest message, still encrypted. */
    val lastSealed: NodeSealedDto? = null,
    val isGroup: Boolean = false,
    val title: String? = null,
    val members: List<NodeUserDto> = emptyList(),
    val lastMessage: String? = null,
    val lastMessageType: String? = null,
    val lastMessageAt: String? = null,
    val unreadCount: Int = 0,
    val lastMessageMine: Boolean = false,
    val muted: Boolean = false,
    val iconUrl: String? = null,
    val createdById: String? = null,
    val creatorVote: NodeCreatorVoteDto? = null,
    val community: NodeCommunityRefDto? = null,
    val mutedUntil: String? = null,
    val joinRequests: Int = 0,
)

@Serializable
data class NodeCommunityRefDto(val id: String, val name: String)
@Serializable
data class NodeCommunityGroupDto(
    val id: String,
    val title: String,
    val iconUrl: String? = null,
    val memberCount: Int = 0,
    val isMember: Boolean = false,
    val requested: Boolean = false,
)

@Serializable
data class NodeJoinRequestsDto(val users: List<NodeUserDto> = emptyList())
@Serializable
data class NodeJoinAnswerRequest(val approve: Boolean)
@Serializable
data class NodeCommunityGroupListDto(val groups: List<NodeCommunityGroupDto> = emptyList())
@Serializable
data class NodeGroupCommunityRequest(val communityId: String?)

@Serializable
data class NodeCreatorVoteDto(val count: Int = 0, val needed: Int = 0, val mine: Boolean = false)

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
    val liveEnded: Boolean = false,
    val speed: Float? = null,
    val locationAge: Long? = null,
    val locationUpdatedAt: String? = null,
    val editedAt: String? = null,
    val forwarded: Boolean = false,
    val forwardCount: Int = 0,
    val replyTo: NodeReplyDto? = null,
    val reactions: List<NodeReactionDto> = emptyList(),
    val isDeleted: Boolean = false,
    val isRead: Boolean = false,
    val createdAt: String,
)

@Serializable
data class NodeLinkPreviewDto(
    val url: String,
    val title: String,
    val description: String? = null,
    val image: String? = null,
    val siteName: String = "",
)

@Serializable
data class NodeLinkPreviewWrapperDto(val preview: NodeLinkPreviewDto? = null)

@Serializable
data class NodeConversationListDto(val conversations: List<NodeConversationDto> = emptyList())
@Serializable
data class NodeConversationWrapperDto(val conversation: NodeConversationDto)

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

@Serializable
data class NodeTypingRequest(val typing: Boolean)
/** Tap-to-send replies for the chat's newest message (empty when none fit). */
/** [basic] is set when the user's AI replies for the month are used up: the app writes its own. */
@Serializable
data class NodeSuggestionsDto(val messageId: String? = null, val replies: List<String> = emptyList(), val basic: Boolean = false)
@Serializable
data class NodePostSummaryDto(val summary: String? = null, val tooShort: Boolean = false)
@Serializable
data class NodeCatchUpDto(val count: Int = 0, val summary: String? = null)
@Serializable
data class NodeAiFeaturesDto(
    val summaries: Boolean = true,
    val catchup: Boolean = true,
    val search: Boolean = true,
    val recommendations: Boolean = true,
)

@Serializable
data class NodeAiUsageDto(
    val used: Int = 0,
    val limit: Int = 0,
    val enabled: Boolean = true,
    val resetsAt: String? = null,
    val features: NodeAiFeaturesDto = NodeAiFeaturesDto(),
)

@Serializable
data class NodeAiFeatureRequest(val feature: String, val enabled: Boolean)
@Serializable
data class NodeAiRepliesRequest(val enabled: Boolean)

/** Chat id -> usernames typing there right now. */
@Serializable
data class NodeTypingNowDto(val typing: Map<String, List<String>> = emptyMap())
@Serializable
data class NodeMessageWrapperDto(val message: NodeMessageDto)
@Serializable
data class NodeUnreadCountDto(val count: Int = 0)
@Serializable
data class NodeDirectRequest(val username: String)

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

@Serializable
data class NodePeopleDto(val people: List<NodePersonDto> = emptyList())
@Serializable
data class NodeGroupRequest(val usernames: List<String>, val title: String? = null, val communityId: String? = null)
@Serializable
data class NodeSendMessageRequest(val content: String, val replyTo: String? = null, val forwardCount: Int? = null)
@Serializable
data class NodeSealedDto(val content: String, val senderId: String)
@Serializable
data class NodeReplyDto(
    val id: String,
    val senderUsername: String,
    val text: String = "",
    val type: String = "TEXT",
    val imageUrl: String? = null,
    val sealed: NodeSealedDto? = null
)

@Serializable
data class NodeReactionDto(val emoji: String, val count: Int, val mine: Boolean = false)
@Serializable
data class NodeEditRequest(val content: String)
@Serializable
data class NodeReactRequest(val emoji: String?)
@Serializable
data class NodeForwardRequest(val conversationIds: List<String>)
@Serializable
data class NodeLocationRequest(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val liveMinutes: Int? = null,
    val speed: Float? = null,
    /** Encrypted chats send the place locked in here instead of the coordinates. */
    val content: String? = null,
    val forwardCount: Int? = null,
)

@Serializable
data class NodeMuteRequest(val muted: Boolean, val hours: Int? = null)
@Serializable
data class NodeChatReportRequest(val reason: String, val evidence: String? = null, val block: Boolean? = null)
@Serializable
data class NodeRenameRequest(val title: String)
@Serializable
data class NodeAdminRequest(val userId: String, val admin: Boolean)
@Serializable
data class NodeAddMembersRequest(val usernames: List<String>)
@Serializable
data class NodeCreatorVoteRequest(val remove: Boolean)
@Serializable
data class NodeDeviceRequest(val token: String)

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
