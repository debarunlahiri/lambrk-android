package com.lambrk.android.domain.model

enum class Vote {
    LIKE, DISLIKE, NONE;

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
    /** Asked to follow a private account and not yet answered. */
    val followRequested: Boolean = false,
    val canShowFollowButton: Boolean,
    val canShowAddFriendButton: Boolean,
    val canViewFollowerList: Boolean,
    val canViewFollowingList: Boolean,
    val messageButtonEnabled: Boolean,
    val postCount: Int? = null,
    /** Only on people from chats: whether they are around now, and when they last were. */
    val online: Boolean = false,
    val lastSeenAt: String? = null,
    /** Only on profiles: they have a story this person may watch, and one not yet watched. */
    val hasStory: Boolean = false,
    val storyUnseen: Boolean = false,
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
    /** A video's category and search words. */
    val categoryName: String? = null,
    /** Names the post in its share link. */
    val shortCode: String? = null,
    val tags: List<String> = emptyList(),
)

data class VideoCategory(val id: String, val name: String)

/** What the video upload screen asks for beyond a description. */
@kotlinx.serialization.Serializable
data class VideoDetails(
    val title: String = "",
    val categoryId: String? = null,
    val tags: List<String> = emptyList(),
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
    /** A picture of the post it is about. */
    val imageUrl: String? = null,
    /** Where it happened: "Post", "LoopMix" or a group's name. */
    val context: String? = null,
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
    /** What the last message is, for its icon; null when unknown or deleted. */
    val lastMessageType: MessageType? = null,
    val lastMessageMine: Boolean = false,
    val muted: Boolean = false,
    /** A group's own picture, if it has one. */
    val iconUrl: String? = null,
    /** User ids of a group's admins, the signed-in user's included. */
    val adminIds: Set<String> = emptySet(),
    val createdById: String? = null,
    /** Null when the group's creator is no longer in it. */
    val creatorVote: CreatorVote? = null,
    /** The community the group is listed in, if any. */
    val community: CommunityRef? = null,
    /** When a timed mute ends; null when not muted, or muted until turned back on. */
    val mutedUntil: String? = null,
    /** People waiting to be let in; always 0 unless the signed-in user is an admin. */
    val joinRequests: Int = 0,
    /** How far each member has read, by user id. */
    val readAt: Map<String, String> = emptyMap(),
    /** When each member's device last picked messages up, by user id. */
    val deliveredAt: Map<String, String> = emptyMap(),
    /** End-to-end encrypted. */
    val encrypted: Boolean = false,
)

/** What a web page in a message says about itself. */
data class WebPreview(val url: String, val title: String, val description: String?, val imageUrl: String?, val siteName: String)

data class CommunityRef(val id: String, val name: String)

/** A group listed in a community. */
data class CommunityGroup(
    val id: String,
    val title: String,
    val iconUrl: String?,
    val memberCount: Int,
    val isMember: Boolean,
    val requested: Boolean = false
)

/** A vote to remove a group's creator: it passes at [needed]. */
data class CreatorVote(val count: Int, val needed: Int, val mine: Boolean)

/** A live location that has just moved. */
data class LiveMove(val messageId: String, val latitude: Double, val longitude: Double, val speed: Float?, val at: String)

/** What a poll of an open chat returns. */
data class ChatUpdate(
    val messages: List<ChatMessage>,
    val typing: List<String>,
    val members: List<User> = emptyList(),
    val adminIds: Set<String> = emptySet(),
    val readAt: Map<String, String> = emptyMap(),
    val deliveredAt: Map<String, String> = emptyMap()
)

/** Someone to message; [relation] says how you are connected. */
data class Contact(val user: User, val relation: String?)

/** Passed on this often, a message is labelled so and goes to one chat at a time. The server uses the same number. */
const val MANY_FORWARDS = 5

val ChatMessage.forwardedManyTimes: Boolean get() = forwardCount >= MANY_FORWARDS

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
    val liveEnded: Boolean = false,
    /** Metres a second, and seconds since the last position, for a live location. */
    val speed: Float? = null,
    val locationAge: Long? = null,
    val locationUpdatedAt: String? = null,
    val edited: Boolean = false,
    val forwarded: Boolean = false,
    /** How many times it has been passed on to get here. */
    val forwardCount: Int = 0,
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

/** An account the user has hidden, muted or blocked; [kind] says which. */
data class Restriction(val kind: String, val user: User)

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

data class UsernameCheck(val available: Boolean, val message: String?, val suggestion: String?)

/** Where the signed-in account stands on proving its email. [daysLeft] counts down for accounts still in their grace. */
/** AI suggested replies used this month, of [limit]; the count starts over at [resetsAt] (ISO time). */
data class AiUsage(
    val used: Int,
    val limit: Int,
    val resetsAt: String?,
    val enabled: Boolean = true,
    val features: AiFeatures = AiFeatures(),
) {
    val exhausted: Boolean get() = limit > 0 && used >= limit

    /** Credits still available this month; one is spent each time AI writes suggested replies. */
    val creditsLeft: Int get() = (limit - used).coerceAtLeast(0)
}

/** The AI features besides suggested replies, each one switched by the person in Settings. */
data class AiFeatures(
    val summaries: Boolean = true,
    val catchup: Boolean = true,
    val search: Boolean = true,
    val recommendations: Boolean = true,
)

data class EmailVerification(val verified: Boolean, val email: String?, val daysLeft: Int?)

/** A verification code was emailed to [email] (masked, e.g. d*****@gmail.com). A new one can be asked for after [resendInSeconds]. */
data class CodeSent(val email: String?, val resendInSeconds: Int = 60)

/** A login saved on this device. [needsSignIn] means the saved session is no longer accepted. */
data class SavedAccount(val user: User, val needsSignIn: Boolean)
