package com.lambrk.android.ui.navigation

import kotlinx.serialization.Serializable

// Type-safe Navigation Compose destinations (one per web page, landing page excluded).

/** Not destinations: navigating to these opens the sign-in bottom sheet (see [AppNavigator]). */
@Serializable
data object LoginRoute
@Serializable
data object RegisterRoute

@Serializable
data object HomeRoute
@Serializable
data object HotRoute
@Serializable
data object LoopMixRoute

/** Full-screen LoopMix player that starts at one clip, then keeps scrolling through other videos. */
@Serializable
data class LoopMixPlayerRoute(val postId: String)
@Serializable
data object ExploreRoute
@Serializable
data object DiscoverRoute
@Serializable
data class SearchRoute(val query: String = "")
@Serializable
data class PostRoute(val postId: String)

/** A creator's video analytics: one video, or with no [postId] all of them. */
@Serializable
data class AnalyticsRoute(val postId: String = "")

/** A post's video with its details and comments; [media] is which of the post's pictures and videos. */
@Serializable
data class VideoWatchRoute(val postId: String, val media: Int = 0, val startMs: Long = 0L, val fullScreen: Boolean = false)

/** Composer; [kind] is one of [ComposeKind] (post, LoopMix video or regular video). */
@Serializable
data class ComposeRoute(val kind: String = ComposeKind.POST, val communityId: String? = null)

/** Full-screen story viewer for one person; moves on to the next person when it ends. */
@Serializable
data class StoryViewerRoute(val userId: String)

object ComposeKind {
    const val STORY = "story"

    /** Not a composer: opens the drafts list from the Create sheet. */
    const val DRAFTS = "drafts"
    const val POST = "post"
    const val LOOPMIX = "loopmix"
    const val VIDEO = "video"
}

/** Posts that failed to upload (or are still uploading). */
@Serializable
data object DraftsRoute
@Serializable
data object CreateCommunityRoute
@Serializable
data class CommunityRoute(val name: String)
@Serializable
data class EditCommunityRoute(val name: String)

/** Setting up the group chat of a community that was just made. */
@Serializable
data class CommunityGroupRoute(val communityId: String, val title: String)
@Serializable
data object NotificationsRoute
@Serializable
data object MessagesRoute

/** A chat, opened by the other person's [username] or, for groups and the inbox, by [conversationId]. */
@Serializable
data class ChatRoute(val username: String = "", val conversationId: String = "")

// Details of the chat underneath, each on its own screen.
@Serializable
data object ChatDetailsRoute
@Serializable
data object ChatMembersRoute
@Serializable
data object ChatAddMembersRoute
@Serializable
data object ChatMediaRoute
@Serializable
data object ChatRenameRoute
@Serializable
data object ChatCommunityRoute
@Serializable
data object ChatReportRoute
@Serializable
data object ChatRequestsRoute

/** Sharing a place, or with [messageId] looking at one that was shared. */
@Serializable
data class ChatLocationRoute(val messageId: String = "")
@Serializable
data class ChatEncryptionRoute(val conversationId: String)
@Serializable
data object BookmarksRoute
@Serializable
data object ProfileRoute
@Serializable
data class UserRoute(val username: String)
@Serializable
data class SocialRoute(val userId: String, val username: String, val tab: Int = 0)
@Serializable
data object SettingsRoute
@Serializable
data object FollowRequestsRoute
@Serializable
data object AiRepliesRoute
@Serializable
data object AccountSettingsRoute
@Serializable
data object PrivacySettingsRoute
@Serializable
data object FollowSettingsRoute
@Serializable
data object RestrictionsRoute
@Serializable
data object EditProfileRoute
@Serializable
data object FilesRoute
