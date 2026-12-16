package com.lambrk.android.domain.model

enum class Vote { LIKE, DISLIKE, NONE;
    companion object {
        fun from(raw: String?) = when (raw?.uppercase()) {
            "LIKE", "UPVOTE" -> LIKE
            "DISLIKE", "DOWNVOTE" -> DISLIKE
            else -> NONE
        }
    }
}

data class User(
    val id: String,
    val username: String,
    val displayName: String,
    val bio: String?,
    val location: String?,
    val website: String?,
    val avatarUrl: String?,
    val headerImageUrl: String?,
    val isVerified: Boolean,
    val karma: Int,
    val createdAt: String?,
    val followerCount: Int?,
    val followingCount: Int?,
    val friendCount: Int?,
    val isFollowedByMe: Boolean,
    val isFriend: Boolean,
    val friendshipStatus: String?,
    val isPrivate: Boolean,
    val canShowFollowButton: Boolean,
    val canShowAddFriendButton: Boolean,
    val canViewFollowerList: Boolean,
    val canViewFollowingList: Boolean,
    val messageButtonEnabled: Boolean,
    val postCount: Int? = null,
    /** Only on people from chats: whether they are around now, and when they last were. */
    val online: Boolean = false,
    val lastSeenAt: String? = null,
) {
    val initials: String
        get() = displayName.split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercase() }.ifBlank { username.take(2).uppercase() }
}

data class Category(val id: String, val name: String, val description: String?, val color: String?, val communityCount: Int)

data class Community(
    val id: String,
    val name: String,
    val title: String,
    val description: String?,
    val sidebarText: String?,
    val iconUrl: String?,
    val headerUrl: String?,
    val memberCount: Int,
    val activeUserCount: Int,
    val isOver18: Boolean,
    val isSubscribed: Boolean,
    val isModerator: Boolean,
    val isPublic: Boolean,
    val isRestricted: Boolean,
    val creatorId: String?,
    val categories: List<Category>,
    val createdAt: String?,
)

data class Media(val url: String, val thumbnailUrl: String?, val isVideo: Boolean, val isGif: Boolean)

data class Post(
    val id: String,
    val title: String?,
    val content: String,
    val author: User,
    val community: Community?,
    val media: List<Media>,
    val likeCount: Int,
    val dislikeCount: Int,
    val commentCount: Int,
    val viewCount: Int,
    val score: Int,
    val isOver18: Boolean,
    val isSpoiler: Boolean,
    val isStickied: Boolean,
    val flairText: String?,
    val createdAt: String,
    val userVote: Vote,
    val isBookmarked: Boolean,
    /** Plays in the full-screen LoopMix player instead of the post page. */
    val isLoopMix: Boolean = false,
)

data class Comment(
    val id: String,
    val content: String,
    val author: User,
    val postId: String?,
    val parentId: String?,
    val likeCount: Int,
    val dislikeCount: Int,
    val replyCount: Int,
    val replies: List<Comment>,
    val createdAt: String,
    val userVote: Vote,
    val isDeleted: Boolean,
)

data class AppNotification(
    val id: String,
    val type: String,
    val title: String,
    val message: String,
    val relatedPostId: String?,
    val relatedUsername: String?,
    val preview: String?,
    val isRead: Boolean,
    val createdAt: String,
    val conversationId: String? = null,
    /** Who did it, when known. */
    val actorUsername: String? = null,
    val actorAvatarUrl: String? = null,
)

data class Conversation(
    val conversationId: String,
    /** The other person's username, or the group's name. */
    val title: String,
    val isGroup: Boolean,
    /** Everyone except the signed-in user. */
    val members: List<User>,
    val lastMessage: String?,
    val lastMessageAt: String?,
    val unreadCount: Int,
    val lastMessageMine: Boolean = false,
    val muted: Boolean = false,
    /** A group's own picture, if it has one. */
    val iconUrl: String? = null,
    /** User ids of a group's admins, the signed-in user's included. */
    val adminIds: Set<String> = emptySet(),
    val createdById: String? = null,
    /** How far each member has read, by user id. */
    val readAt: Map<String, String> = emptyMap(),
)

/** What a poll of an open chat returns. */
data class ChatUpdate(val messages: List<ChatMessage>, val typing: List<String>, val members: List<User> = emptyList(), val adminIds: Set<String> = emptySet(), val readAt: Map<String, String> = emptyMap())

/** Someone to message; [relation] says how you are connected. */
data class Contact(val user: User, val relation: String?)

enum class MessageType { TEXT, IMAGE, GIF, VIDEO, FILE, LOCATION, LIVE_LOCATION }

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val senderUsername: String,
    val senderAvatarUrl: String?,
    val content: String,
    val attachmentUrl: String?,
    val isRead: Boolean,
    val isDeleted: Boolean,
    val createdAt: String,
    val type: MessageType = MessageType.TEXT,
    val fileName: String? = null,
    val mimeType: String? = null,
    val fileSize: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** A live location keeps moving until this time. */
    val liveUntil: String? = null,
    val locationUpdatedAt: String? = null,
    val edited: Boolean = false,
    val forwarded: Boolean = false,
    val replyTo: ReplyPreview? = null,
    val reactions: List<Reaction> = emptyList(),
)

/** The message being answered, as shown above the answer. */
data class ReplyPreview(
    val id: String,
    val senderUsername: String,
    val text: String,
    val type: MessageType = MessageType.TEXT,
    /** Set when the answered message is a photo or GIF. */
    val imageUrl: String? = null,
)

/** How many people reacted with [emoji]; [mine] if the signed-in user is one of them. */
data class Reaction(val emoji: String, val count: Int, val mine: Boolean)

data class AppFile(
    val id: String,
    val name: String,
    val url: String,
    val thumbnailUrl: String?,
    val type: String?,
    val mimeType: String?,
    val size: Long,
    val uploadedAt: String?,
) {
    val isVideo get() = mimeType?.startsWith("video/") == true
}

data class FileStats(val totalFiles: Int, val totalSize: Long, val imageCount: Int, val videoCount: Int)

data class PrivacySettings(
    val privateAccount: Boolean = false,
    val hideFollowerCount: Boolean = false,
    val hideFollowerList: Boolean = false,
    val hideFollowingCount: Boolean = false,
    val hideFollowingList: Boolean = false,
    val hideAddFriendButton: Boolean = false,
    val hideFollowButton: Boolean = false,
    val hideFromMutualList: Boolean = false,
    val messageButtonEnabled: Boolean = true,
)

data class SearchResults(
    val posts: List<Post> = emptyList(),
    val users: List<User> = emptyList(),
    val communities: List<Community> = emptyList(),
    val comments: List<Comment> = emptyList(),
)

data class PagedList<T>(val items: List<T>, val page: Int, val isLast: Boolean)

/** Feeds that are cached in Room. */
enum class FeedType(val key: String) { BEST("best"), HOT("hot"), NEW("new"), TOP("top"), FOLLOWING("following") }

/** Shown once after creating an account (setup screen): the recovery token can't be retrieved later. */
data class UsernameCheck(val available: Boolean, val message: String?, val suggestion: String?)

data class AccountSetup(
    val username: String,
    val recoveryToken: String?,
    val recoveryQrDataUrl: String?,
    val viaGoogle: Boolean,
)

/** A login saved on this device. [needsSignIn] means the saved session is no longer accepted. */
data class SavedAccount(val user: User, val needsSignIn: Boolean)
