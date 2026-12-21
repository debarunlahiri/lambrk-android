package com.lambrk.android.ui.viewmodels.home

import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.FeedType
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.ui.base.PostsViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One feed tab: its cached posts plus load status. */
data class FeedPage(
    val posts: List<Post> = emptyList(),
    val refreshing: Boolean = false,
    val error: String? = null,
    val loadedOnce: Boolean = false,
)

data class FeedUiState(
    val tab: FeedType = FeedType.BEST,
    val pages: Map<FeedType, FeedPage> = emptyMap(),
) {
    fun page(type: FeedType): FeedPage = pages[type] ?: FeedPage()
    val current: FeedPage get() = page(tab)
}

private data class LoadStatus(val refreshing: Boolean = false, val error: String? = null, val loadedOnce: Boolean = false)

/** Offline-first feeds: Room is the source of truth, each tab refreshes its own cache. */
@HiltViewModel
class FeedViewModel @Inject constructor(
    postRepository: PostRepository,
    authRepository: AuthRepository,
) : PostsViewModel(postRepository, authRepository) {

    private val tab = MutableStateFlow(FeedType.BEST)
    private val status = MutableStateFlow<Map<FeedType, LoadStatus>>(emptyMap())

    private val cached = combine(FeedType.entries.map { type -> postRepository.observeFeed(type) }) { lists ->
        FeedType.entries.zip(lists).toMap()
    }

    val state: StateFlow<FeedUiState> = combine(tab, cached, status) { current, posts, statuses ->
        FeedUiState(
            tab = current,
            pages = FeedType.entries.associateWith { type ->
                val st = statuses[type] ?: LoadStatus()
                FeedPage(posts[type].orEmpty(), st.refreshing, st.error, st.loadedOnce)
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedUiState())

    private var started = false

    fun start(initial: FeedType) {
        if (started) return
        started = true
        tab.value = initial
        ensureLoaded(initial)
    }

    fun selectTab(type: FeedType) {
        tab.value = type
    }

    /** Loads a tab from the network the first time it's shown (pull to refresh after that). */
    fun ensureLoaded(type: FeedType) {
        val st = status.value[type]
        if (st?.loadedOnce != true && st?.refreshing != true) refresh(type)
    }

    fun refresh() = refresh(tab.value)

    fun refresh(type: FeedType) {
        viewModelScope.launch {
            status.update { it + (type to (it[type] ?: LoadStatus()).copy(refreshing = true, error = null)) }
            val result = postRepository.refreshFeed(type)
            status.update { it + (type to LoadStatus(false, result.exceptionOrNull()?.message, true)) }
        }
    }
}
