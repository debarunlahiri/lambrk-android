package com.lambrk.android.ui.navigation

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

    fun open(route: Any) {
        when (route) {
            is LoginRoute -> signIn(null)
            is RegisterRoute -> { authUsername = null; authSheet = AuthSheetMode.CREATE }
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

    /** After signing in the user stays where they were; a new account continues to setup. */
    fun afterAuth(needsSetup: Boolean) {
        authSheet = null
        if (needsSetup) controller.navigate(SetupRoute) { launchSingleTop = true }
    }

    /** Back to the feed with a clean stack (after setup or sign-out). */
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
