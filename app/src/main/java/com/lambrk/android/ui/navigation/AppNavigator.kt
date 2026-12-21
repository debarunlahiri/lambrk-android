package com.lambrk.android.ui.navigation

import androidx.navigation.toRoute
import androidx.navigation.NavDestination.Companion.hasRoute
import com.lambrk.android.domain.model.Post
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation.NavHostController
import com.lambrk.android.ui.base.PostsViewModel
import com.lambrk.android.ui.components.PostActions

enum class AuthSheetMode { SIGN_IN, CREATE }

@Stable
class AppNavigator(val controller: NavHostController) {

    /** Sign-in bottom sheet; null when hidden. Shown by LambrkRoot. */
    var authSheet by mutableStateOf<AuthSheetMode?>(null)
        private set

    /** Username to pre-fill in the sign-in sheet. */
    var authUsername by mutableStateOf<String?>(null)
        private set

    fun signIn(username: String?) {
        authUsername = username
        authSheet = AuthSheetMode.SIGN_IN
    }

    fun back() {
        if (!controller.popBackStack()) controller.navigate(HomeRoute)
    }

    /** Leaves the video pages altogether, however many are stacked. */
    fun closeVideos() {
        while (controller.currentBackStackEntry?.destination?.hasRoute<VideoWatchRoute>() == true) {
            if (!controller.popBackStack()) {
                controller.navigate(HomeRoute)
                return
            }
        }
    }

    /** Whether the page underneath is the video watched before this one. */
    fun hasPreviousVideo() = controller.previousBackStackEntry?.destination?.hasRoute<VideoWatchRoute>() == true

    fun open(route: Any) {
        when (route) {
            is LoginRoute -> signIn(null)
            is RegisterRoute -> {
                authUsername = null; authSheet = AuthSheetMode.CREATE
            }
            // Each video watched is its own page, so back goes to the one before. A second tap on the same
            // video must not stack it twice.
            is VideoWatchRoute -> {
                val shown = controller.currentBackStackEntry
                val same =
                    shown?.destination?.hasRoute<VideoWatchRoute>() == true && shown.toRoute<VideoWatchRoute>().postId == route.postId
                if (!same) controller.navigate(route)
            }

            else -> controller.navigate(route) { launchSingleTop = true }
        }
    }

    fun post(id: String) = open(PostRoute(id))

    /** LoopMix clips open in the Reels-style player; everything else opens the post page. */
    fun openPost(post: Post) = if (post.isLoopMix) open(LoopMixPlayerRoute(post.id)) else post(post.id)
    fun user(username: String) = open(UserRoute(username))
    fun community(name: String) = open(CommunityRoute(name))
    fun chat(username: String) = open(ChatRoute(username))
    fun conversation(id: String) = open(ChatRoute(conversationId = id))
    fun login() = open(LoginRoute)

    fun dismissAuth() {
        authSheet = null
    }

    /** After signing in the user stays where they were. */
    fun afterAuth() {
        authSheet = null
    }

    /** Back to the feed with a clean stack (after sign-out). */
    fun resetToHome() {
        controller.navigate(HomeRoute) {
            popUpTo(controller.graph.id) { inclusive = true }
            launchSingleTop = true
        }
    }

    fun postActions(vm: PostsViewModel) = PostActions(
        onOpen = { openPost(it) },
        onAuthor = { user(it) },
        onCommunity = { community(it) },
        onVote = vm::vote,
        onBookmark = vm::toggleBookmark,
        onDelete = vm::delete,
    )
}
