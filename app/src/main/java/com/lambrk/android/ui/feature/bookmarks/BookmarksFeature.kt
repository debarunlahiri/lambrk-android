package com.lambrk.android.ui.feature.bookmarks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.base.PostsViewModel
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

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

    init { load(reset = true) }

    fun load(reset: Boolean = false) {
        val s = _state.value
        if (!reset && (s.last || s.loading)) return
        val page = if (reset) 0 else s.page + 1
        viewModelScope.launch {
            _state.update { it.copy(loading = it.posts.isEmpty(), refreshing = reset && it.posts.isNotEmpty(), error = null) }
            postRepository.bookmarks(page)
                .onSuccess { p -> _state.update { it.copy(posts = if (reset) p.items else it.posts + p.items, page = page, last = p.isLast, loading = false, refreshing = false) } }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(nav: AppNavigator, vm: BookmarksViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val list = rememberLazyListState()
    list.OnNearEnd { vm.load() }
    Scaffold(topBar = { LambrkTopBar("Bookmarks", onBack = nav::back) }) { padding ->
        PullToRefreshBox(isRefreshing = s.refreshing, onRefresh = { vm.load(reset = true) }, modifier = Modifier.padding(padding).fillMaxSize()) {
            LazyColumn(state = list, contentPadding = PaddingValues(bottom = 96.dp)) {
                when {
                    s.loading -> item { LoadingState() }
                    s.error != null && s.posts.isEmpty() -> item { ErrorState(s.error!!, { vm.load(reset = true) }) }
                    s.posts.isEmpty() -> item { EmptyState("Nothing saved yet", "Tap the bookmark on any post to keep it here for later", EmptyArt.Bookmarks) }
                    else -> items(s.posts, key = { it.id }) { p -> PostCard(p, me, nav.postActions(vm), Modifier.animateItem()) }
                }
            }
        }
    }
}
