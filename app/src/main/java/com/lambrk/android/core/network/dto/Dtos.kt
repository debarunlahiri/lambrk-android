package com.lambrk.android.core.network.dto

import kotlinx.serialization.Serializable

// DTOs mirror the contract used by lambrk-web (src/lib/api.ts).

@Serializable
data class PageDto<T>(
    val content: List<T> = emptyList(),
    val totalElements: Long? = null,
    val totalPages: Int? = null,
    val number: Int? = null,
    val size: Int? = null,
    val last: Boolean? = null,
    val page: PageMetaDto? = null,
) {
    /** Spring returns either flat paging fields or a nested `page` object. */
    val isLast: Boolean
        get() {
            last?.let { return it }
            val current = number ?: page?.number ?: 0
            val total = totalPages ?: page?.totalPages ?: 0
            return current + 1 >= total
        }
}

@Serializable
data class PageMetaDto(
    val size: Int = 0,
    val number: Int = 0,
    val totalElements: Long = 0,
    val totalPages: Int = 0,
)

@Serializable
data class ApiErrorDto(
    val type: String? = null,
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val message: String? = null,
    val fieldErrors: Map<String, String>? = null,
)

// ─── Auth ───

@Serializable
data class AuthResponseDto(
    val accessToken: String,
    val refreshToken: String,
    val tokenType: String? = null,
    val expiresIn: Long = 0,
    val user: UserDto,
)

@Serializable
data class LoginRequestDto(val username: String, val password: String)

@Serializable
data class RegisterRequestDto(
    val username: String,
    val email: String,
    val password: String,
    val displayName: String,
)

@Serializable
data class GoogleSignInRequestDto(val idToken: String)

// ─── Users ───

@Serializable
data class UserDto(
    val id: String,
    val username: String,
    val displayName: String? = null,
    val bio: String? = null,
    val location: String? = null,
    val website: String? = null,
    val avatarUrl: String? = null,
    val headerImageUrl: String? = null,
    val isActive: Boolean? = null,
    val isVerified: Boolean = false,
    val karma: Int = 0,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val followedByCurrentUser: Boolean? = null,
    val followingCurrentUser: Boolean? = null,
    val friend: Boolean? = null,
    val friendshipStatus: String? = null,
    val followerCount: Int? = null,
    val followingCount: Int? = null,
    val friendCount: Int? = null,
    val privateAccount: Boolean? = null,
    val canViewFollowerCount: Boolean? = null,
    val canViewFollowingCount: Boolean? = null,
    val canViewFollowerList: Boolean? = null,
    val followRequested: Boolean = false,
    val canViewFollowingList: Boolean? = null,
    val canShowAddFriendButton: Boolean? = null,
    val canShowFollowButton: Boolean? = null,
    val messageButtonEnabled: Boolean? = null,
    val postCount: Int? = null,
)

@Serializable
data class UpdateUserRequestDto(
    val displayName: String? = null,
    val bio: String? = null,
    val location: String? = null,
    val website: String? = null,
    val avatarUrl: String? = null,
    val headerImageUrl: String? = null,
)

@Serializable
data class PrivacySettingsDto(
    val userId: String? = null,
    val privateAccount: Boolean = false,
    val hideFollowerCount: Boolean = false,
    val hideFollowingCount: Boolean = false,
    val hideFollowerList: Boolean = false,
    val hideFollowingList: Boolean = false,
    val hideAddFriendButton: Boolean = false,
    val hideFollowButton: Boolean = false,
    val hideFromMutualList: Boolean = false,
    val messageButtonEnabled: Boolean = true,
    val updatedAt: String? = null,
)

@Serializable
data class FriendRequestBodyDto(val source: String = "profile", val message: String? = null)

@Serializable
data class FriendRequestDto(
    val id: String,
    val requester: UserDto,
    val addressee: UserDto,
    val status: String,
    val source: String? = null,
    val requestMessage: String? = null,
    val createdAt: String? = null,
)

@Serializable
data class SocialStatsDto(val followerCount: Int = 0, val followingCount: Int = 0, val friendCount: Int = 0)

// ─── Categories & Communities ───

@Serializable
data class CategoryDto(
    val id: String,
    val name: String,
    val description: String? = null,
    val iconUrl: String? = null,
    val imageUrl: String? = null,
    val color: String? = null,
    val slug: String = "",
    val communityCount: Int = 0,
)

@Serializable
data class CommunityDto(
    val id: String,
    val name: String,
    val title: String? = null,
    val description: String? = null,
    val sidebarText: String? = null,
    val headerImageUrl: String? = null,
    val iconImageUrl: String? = null,
    val isPublic: Boolean? = null,
    val isRestricted: Boolean? = null,
    val isOver18: Boolean? = null,
    val memberCount: Int? = null,
    val subscriberCount: Int? = null,
    val activeUserCount: Int? = null,
    val createdBy: UserDto? = null,
    val createdAt: String? = null,
    val isUserSubscribed: Boolean? = null,
    val isUserModerator: Boolean? = null,
    val categories: List<CategoryDto>? = null,
)

@Serializable
data class CreateCommunityRequestDto(
    val name: String,
    val title: String,
    val description: String,
    val sidebarText: String,
    val isPublic: Boolean,
    val isRestricted: Boolean,
    val isOver18: Boolean,
    val categoryIds: List<String>,
    val iconImageUrl: String? = null,
    val headerImageUrl: String? = null,
)

// ─── Posts & Feed ───

@Serializable
data class PostMediaDto(
    val id: String? = null,
    val url: String,
    val thumbnailUrl: String? = null,
    val type: String? = null,
    val mimeType: String? = null,
    val altText: String? = null,
)

@Serializable
data class PostDto(
    val id: String,
    val title: String? = null,
    val content: String = "",
    val url: String? = null,
    val postType: String? = null,
    val thumbnailUrl: String? = null,
    val flairText: String? = null,
    val isSpoiler: Boolean = false,
    val isStickied: Boolean = false,
    val isLocked: Boolean = false,
    val isOver18: Boolean = false,
    val score: Int = 0,
    val likeCount: Int = 0,
    val dislikeCount: Int = 0,
    val commentCount: Int = 0,
    val viewCount: Int = 0,
    val repostCount: Int = 0,
    val author: UserDto,
    val community: CommunityDto? = null,
    val media: List<PostMediaDto>? = null,
    val createdAt: String,
    val updatedAt: String? = null,
    val editedAt: String? = null,
    val userVote: String? = null,
    val userSaved: Boolean? = null,
    /** Vertical clip made for the LoopMix tab. */
    val isLoopMix: Boolean = false,
    val categoryName: String? = null,
    val tags: List<String> = emptyList(),
    val shortCode: String? = null,
)

@Serializable
data class FeedResponseDto(
    val posts: List<PostDto> = emptyList(),
    val totalAvailable: Int = 0,
    val hasMore: Boolean = false,
)

@Serializable
data class CreatePostRequestDto(
    val title: String? = null,
    val content: String,
    val url: String? = null,
    val postType: String = "TEXT",
    val isSpoiler: Boolean = false,
    val isOver18: Boolean = false,
    val communityId: String? = null,
    val mediaIds: List<String>? = null,
)

@Serializable
data class VoteRequestDto(val voteType: String, val postId: String? = null, val commentId: String? = null)

@Serializable
data class BookmarkStatusDto(val bookmarked: Boolean = false)

// ─── Comments ───

@Serializable
data class CommentDto(
    val id: String,
    val content: String = "",
    val isEdited: Boolean = false,
    val isDeleted: Boolean = false,
    val score: Int = 0,
    val likeCount: Int = 0,
    val dislikeCount: Int = 0,
    val replyCount: Int = 0,
    val depthLevel: Int = 0,
    val author: UserDto,
    val postId: String? = null,
    val parentId: String? = null,
    val replies: List<CommentDto>? = null,
    val createdAt: String,
    val userVote: String? = null,
)

@Serializable
data class CreateCommentRequestDto(val content: String, val postId: String, val parentCommentId: String? = null)

// ─── Files ───

@Serializable
data class FileDto(
    val fileId: String,
    val fileName: String? = null,
    val originalFileName: String? = null,
    val fileUrl: String,
    val thumbnailUrl: String? = null,
    val type: String? = null,
    val fileSize: Long = 0,
    val mimeType: String? = null,
    val description: String? = null,
    val isPublic: Boolean? = null,
    val uploadedAt: String? = null,
)

@Serializable
data class FileStatsDto(
    val totalFiles: Int = 0,
    val totalSize: Long = 0,
    val imageCount: Int = 0,
    val videoCount: Int = 0,
    val avatarCount: Int = 0,
)

// ─── Notifications ───

@Serializable
data class NotificationDto(
    val id: String,
    val type: String,
    val title: String? = null,
    val message: String? = null,
    val relatedPostId: String? = null,
    val relatedPostTitle: String? = null,
    val relatedCommentId: String? = null,
    val relatedCommentPreview: String? = null,
    val relatedUserId: String? = null,
    val relatedUsername: String? = null,
    val actionUrl: String? = null,
    val isRead: Boolean = false,
    val createdAt: String,
    val conversationId: String? = null,
    val actorUsername: String? = null,
    val actorAvatarUrl: String? = null,
    val imageUrl: String? = null,
    val context: String? = null,
)

// ─── Messages ───

@Serializable
data class ChatMessageDto(
    val id: String,
    val conversationId: String,
    val senderId: String? = null,
    val senderUsername: String,
    val senderAvatarUrl: String? = null,
    val recipientId: String? = null,
    val recipientUsername: String? = null,
    val content: String? = null,
    val messageType: String = "TEXT",
    val attachmentUrl: String? = null,
    val isRead: Boolean = false,
    val isDeleted: Boolean = false,
    val createdAt: String,
)

@Serializable
data class ConversationDto(
    val id: String,
    val conversationId: String,
    val otherParticipantId: String? = null,
    val otherParticipantUsername: String,
    val lastMessage: String? = null,
    val lastMessageSenderId: String? = null,
    val lastMessageAt: String? = null,
    val unreadCount: Int = 0,
    val createdAt: String? = null,
)

@Serializable
data class SendMessageRequestDto(
    val recipientUsername: String,
    val content: String,
    val messageType: String = "TEXT",
    val attachmentUrl: String? = null,
    val attachmentType: String? = null,
)

/** Payload pushed on /user/queue/messages. */
@Serializable
data class ChatEventDto(
    val eventType: String? = null,
    val conversationId: String? = null,
    val actorUsername: String? = null,
    val message: ChatMessageDto? = null,
)

// ─── Search & Recommendations ───

@Serializable
data class SearchResponseDto(
    val posts: List<PostDto> = emptyList(),
    val comments: List<CommentDto> = emptyList(),
    val users: List<UserDto> = emptyList(),
    val communities: List<CommunityDto> = emptyList(),
)

@Serializable
data class RecommendationResponseDto(
    val type: String? = null,
    val posts: List<PostDto> = emptyList(),
    val communities: List<CommunityDto> = emptyList(),
    val users: List<UserDto> = emptyList(),
    val explanation: String? = null,
)
