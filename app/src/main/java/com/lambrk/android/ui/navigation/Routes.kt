package com.lambrk.android.ui.navigation

import kotlinx.serialization.Serializable

// Type-safe Navigation Compose destinations (one per web page, landing page excluded).

/** Not destinations: navigating to these opens the sign-in bottom sheet (see [AppNavigator]). */
@Serializable data object LoginRoute
@Serializable data object RegisterRoute

/** Full-screen account setup shown after creating an account (recovery key + password). */
@Serializable data object SetupRoute
@Serializable data object HomeRoute
@Serializable data object HotRoute
@Serializable data object LoopMixRoute

/** Full-screen LoopMix player that starts at one clip, then keeps scrolling through other videos. */
@Serializable data class LoopMixPlayerRoute(val postId: String)
@Serializable data object ExploreRoute
@Serializable data object DiscoverRoute
@Serializable data class SearchRoute(val query: String = "")
@Serializable data class PostRoute(val postId: String)
/** Composer; [kind] is one of [ComposeKind] (post, LoopMix video or regular video). */
@Serializable data class ComposeRoute(val kind: String = ComposeKind.POST, val communityId: String? = null)

/** Full-screen story viewer for one person; moves on to the next person when it ends. */
@Serializable data class StoryViewerRoute(val userId: String)

object ComposeKind {
    const val STORY = "story"
    /** Not a composer: opens the drafts list from the Create sheet. */
    const val DRAFTS = "drafts"
    const val POST = "post"
    const val LOOPMIX = "loopmix"
    const val VIDEO = "video"
}
/** Posts that failed to upload (or are still uploading). */
@Serializable data object DraftsRoute
@Serializable data object CreateCommunityRoute
@Serializable data class CommunityRoute(val name: String)
@Serializable data class EditCommunityRoute(val name: String)
@Serializable data object NotificationsRoute
@Serializable data object MessagesRoute
/** A chat, opened by the other person's [username] or, for groups and the inbox, by [conversationId]. */
@Serializable data class ChatRoute(val username: String = "", val conversationId: String = "")
@Serializable data object BookmarksRoute
@Serializable data object ProfileRoute
@Serializable data class UserRoute(val username: String)
@Serializable data class SocialRoute(val userId: String, val username: String, val tab: Int = 0)
@Serializable data object SettingsRoute
@Serializable data object EditProfileRoute
@Serializable data object FilesRoute
