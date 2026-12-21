package com.lambrk.android.ui.base

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.PostRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class LoginRequired(val action: String) : UiEvent
    data class Navigate(val route: Any) : UiEvent
}

/** Shared one-shot events + current user for every screen. */
abstract class BaseViewModel(protected val authRepository: AuthRepository) : ViewModel() {
    private val _events = Channel<UiEvent>(Channel.BUFFERED)
    val events: Flow<UiEvent> = _events.receiveAsFlow()

    val currentUserId: StateFlow<String?> =
        authRepository.currentUser.map { it?.id }.stateIn(viewModelScope, SharingStarted.Eagerly, authRepository.currentUser.value?.id)

    protected val isLoggedIn get() = authRepository.currentUser.value != null

    protected fun emit(event: UiEvent) {
        viewModelScope.launch { _events.send(event) }
    }

    protected fun message(text: String) = emit(UiEvent.Message(text))

    protected fun requireLogin(action: String, block: () -> Unit) {
        if (isLoggedIn) block() else emit(UiEvent.LoginRequired(action))
    }
}

/**
 * Handles like/dislike/bookmark/delete for any list of posts. Subclasses that hold posts in
 * memory override [replacePost]/[removePost]; Room-backed feeds update automatically.
 */
abstract class PostsViewModel(
    protected val postRepository: PostRepository,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    protected open fun replacePost(post: Post) = Unit
    protected open fun removePost(postId: String) = Unit

    fun vote(post: Post, vote: Vote) = requireLogin("vote on posts") {
        replacePost(com.lambrk.android.data.repository.PostRepositoryImpl.applyVote(post, vote))
        viewModelScope.launch {
            postRepository.vote(post, vote)
                .onSuccess { replacePost(it) }
                .onFailure { replacePost(post); message(it.message ?: "Couldn't vote") }
        }
    }

    fun toggleBookmark(post: Post) = requireLogin("bookmark this post") {
        val target = !post.isBookmarked
        replacePost(post.copy(isBookmarked = target))
        viewModelScope.launch {
            postRepository.setBookmarked(post, target)
                .onSuccess { message(if (target) "Saved to bookmarks" else "Removed from bookmarks") }
                .onFailure { replacePost(post); message(it.message ?: "Couldn't update bookmark") }
        }
    }

    fun report(post: Post, reason: String) = requireLogin("report posts") {
        viewModelScope.launch {
            postRepository.report(post.id, reason)
                .onSuccess { message("Thanks, we'll review this post") }
                .onFailure { message(it.message ?: "Couldn't send report") }
        }
    }

    /** Hides a post from this list only (no server call). */
    open fun hide(post: Post) {
        removePost(post.id)
        message("Got it. You'll see less like this")
    }

    fun delete(post: Post) {
        viewModelScope.launch {
            postRepository.deletePost(post.id)
                .onSuccess { removePost(post.id); message("Post deleted") }
                .onFailure { message(it.message ?: "Couldn't delete post") }
        }
    }
}
