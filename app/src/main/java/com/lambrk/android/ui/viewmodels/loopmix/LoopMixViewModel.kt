package com.lambrk.android.ui.viewmodels.loopmix

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.datastore.LoopMixPrefs
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.ui.base.PostsViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ─── State ───


data class LoopMixState(
    val type: String = "ALL",
    val posts: List<Post> = emptyList(),
    val page: Int = 0,
    val last: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
    val refreshing: Boolean = false,
    /** Goes up with each finished pull-to-refresh, to send the pager back to the top. */
    val refreshes: Int = 0,
)

internal val filters = listOf("ALL" to "For you", "NEW" to "Latest")

@HiltViewModel
class LoopMixViewModel @Inject constructor(
    postRepository: PostRepository,
    authRepository: AuthRepository,
    savedStateHandle: SavedStateHandle,
    private val prefs: LoopMixPrefs,
) : PostsViewModel(postRepository, authRepository) {

    /** Set when opened as [com.lambrk.android.ui.navigation.LoopMixPlayerRoute]: this clip plays first. */
    val startPostId: String? = savedStateHandle.get<String>("postId")
    private var pinned: Post? = null

    private val _state = MutableStateFlow(LoopMixState())
    val state: StateFlow<LoopMixState> = _state.asStateFlow()
    private var loadJob: Job? = null

    val autoScroll: StateFlow<Boolean> = prefs.autoScroll

    fun toggleAutoScroll() = prefs.setAutoScroll(!prefs.autoScroll.value)

    init {
        val start = startPostId
        if (start == null) {
            load(reset = true)
        } else {
            _state.update { LoopMixState() }
            viewModelScope.launch {
                postRepository.getPost(start)
                    .onSuccess { p ->
                        pinned = p
                        _state.update { it.copy(posts = listOf(p), loading = false) }
                    }
                    .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
                load(reset = true)
            }
        }
    }

    fun setType(type: String) {
        if (type == _state.value.type) return
        _state.update { LoopMixState(type = type) }
        load(reset = true)
    }

    fun retry() {
        _state.update { it.copy(loading = true, error = null) }
        load(reset = true)
    }

    /** Pull down on the first clip: a newly ranked and shuffled feed. */
    fun refresh() {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true) }
        load(reset = true)
    }

    fun load(reset: Boolean = false) {
        val s = _state.value
        // Starting over drops whatever page was still on its way.
        if (reset) loadJob?.cancel() else if (loadJob?.isActive == true || s.last) return
        val page = if (reset) 0 else s.page + 1
        loadJob = viewModelScope.launch {
            postRepository.mediaPosts(s.type, page)
                .onSuccess { p ->
                    val fresh = p.items.filter { it.media.isNotEmpty() }
                    _state.update {
                        it.copy(
                            // The clip the player was opened on always stays first.
                            posts = ((if (reset) listOfNotNull(pinned) else it.posts) + fresh).distinctBy { x -> x.id },
                            page = page,
                            last = p.isLast,
                            loading = false,
                            error = null,
                            refreshing = false,
                            refreshes = if (it.refreshing) it.refreshes + 1 else it.refreshes,
                        )
                    }
                }
                .onFailure { e ->
                    // A failed refresh keeps the clips already there, so say why nothing changed.
                    if (_state.value.refreshing) message(e.message ?: "Couldn't refresh")
                    _state.update { it.copy(loading = false, refreshing = false, error = e.message) }
                }
        }
    }

    fun onPageShown(index: Int) {
        if (index >= _state.value.posts.size - 3) load()
    }

    /** The viewer moved off a clip after watching this much of it. */
    fun onWatched(postId: String, watchedMs: Long, durationMs: Long?) {
        if (!isLoggedIn) return
        // NonCancellable: the last clip is reported while the screen is closing.
        viewModelScope.launch(NonCancellable) { postRepository.recordWatch(postId, watchedMs, durationMs) }
    }

    override fun hide(post: Post) {
        super.hide(post)
        if (isLoggedIn) viewModelScope.launch { postRepository.notInterested(post.id) }
    }

    fun commentAdded(postId: String) = _state.update { s ->
        s.copy(posts = s.posts.map { if (it.id == postId) it.copy(commentCount = it.commentCount + 1) else it })
    }

    /** Double-tap like: only ever likes, never un-likes (same as Reels). */
    fun doubleTapLike(post: Post) {
        if (post.userVote != Vote.LIKE) vote(post, Vote.LIKE)
    }

    override fun replacePost(post: Post) {
        if (pinned?.id == post.id) pinned = post
        _state.update { s -> s.copy(posts = s.posts.map { if (it.id == post.id) post else it }) }
    }

    override fun removePost(postId: String) {
        if (pinned?.id == postId) pinned = null
        _state.update { s -> s.copy(posts = s.posts.filterNot { it.id == postId }) }
    }
}
