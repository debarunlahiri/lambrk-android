package com.lambrk.android.ui.viewmodels.bookmarks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.ui.base.PostsViewModel
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** Generic paged post list state reused by bookmarks. */
data class PagedPostsState(
    val posts: List<Post> = emptyList(),
    val page: Int = 0,
    val last: Boolean = false,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class BookmarksViewModel @Inject constructor(
    postRepository: PostRepository,
    authRepository: AuthRepository,
) : PostsViewModel(postRepository, authRepository) {

    private val _state = MutableStateFlow(PagedPostsState())
    val state: StateFlow<PagedPostsState> = _state.asStateFlow()

    init {
        load(reset = true)
    }

    fun load(reset: Boolean = false) {
        val s = _state.value
        if (!reset && (s.last || s.loading)) return
        val page = if (reset) 0 else s.page + 1
        viewModelScope.launch {
            _state.update { it.copy(loading = it.posts.isEmpty(), refreshing = reset && it.posts.isNotEmpty(), error = null) }
            postRepository.bookmarks(page)
                .onSuccess { p ->
                    _state.update {
                        it.copy(
                            posts = if (reset) p.items else it.posts + p.items,
                            page = page,
                            last = p.isLast,
                            loading = false,
                            refreshing = false
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, refreshing = false, error = e.message) } }
        }
    }

    override fun replacePost(post: Post) = _state.update { s ->
        // Un-bookmarking removes it from this screen.
        if (!post.isBookmarked) s.copy(posts = s.posts.filterNot { it.id == post.id })
        else s.copy(posts = s.posts.map { if (it.id == post.id) post else it })
    }

    override fun removePost(postId: String) = _state.update { s -> s.copy(posts = s.posts.filterNot { it.id == postId }) }
}
