package com.lambrk.android.ui.feature.explore

import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.Category
import com.lambrk.android.domain.model.Community
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.SearchResults
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.CommunityRepository
import com.lambrk.android.domain.repository.DiscoverRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.domain.repository.SearchRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.base.PostsViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExploreState(
    val loading: Boolean = true,
    val error: String? = null,
    val categories: List<Category> = emptyList(),
    val selectedCategory: String? = null,
    val trending: List<Community> = emptyList(),
    val recommended: List<Community> = emptyList(),
    val query: String = "",
    /** One of the keys in searchTabs. */
    val searchType: String = "all",
    val searchResults: SearchResults? = null,
    val searching: Boolean = false,
    val searchError: String? = null,
) {
    val visibleTrending get() = selectedCategory?.let { id -> trending.filter { c -> c.categories.any { it.id == id } } } ?: trending
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val communityRepository: CommunityRepository,
    private val discoverRepository: DiscoverRepository,
    private val searchRepository: SearchRepository,
    postRepository: PostRepository,
    authRepository: AuthRepository,
) : PostsViewModel(postRepository, authRepository) {

    private val _state = MutableStateFlow(ExploreState())
    val state: StateFlow<ExploreState> = _state.asStateFlow()
    private val queries = MutableStateFlow("")
    private val types = MutableStateFlow("all")

    init {
        load()
        viewModelScope.launch {
            // Typing is debounced; collectLatest drops the answer to a query that has since changed.
            combine(queries.debounce(300), types) { q, type -> q.trim() to type }
                .distinctUntilChanged()
                .collectLatest { (q, type) ->
                    if (q.isBlank()) {
                        _state.update { it.copy(searchResults = null, searching = false, searchError = null) }
                        return@collectLatest
                    }
                    _state.update { it.copy(searching = true, searchError = null) }
                    searchRepository.search(q, type, remember = false)
                        .onSuccess { r -> _state.update { it.copy(searching = false, searchResults = r) } }
                        .onFailure { e -> _state.update { it.copy(searching = false, searchResults = null, searchError = e.message) } }
                }
        }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val cats = async { communityRepository.categories() }
            val trending = async { communityRepository.trending() }
            val rec = async { discoverRepository.recommendedCommunities() }
            val t = trending.await()
            _state.update {
                it.copy(
                    loading = false,
                    error = t.exceptionOrNull()?.message,
                    categories = cats.await().getOrDefault(emptyList()),
                    trending = t.getOrNull()?.items.orEmpty(),
                    recommended = rec.await().getOrDefault(emptyList()),
                )
            }
        }
    }

    fun onQuery(q: String) { _state.update { it.copy(query = q) }; queries.value = q }
    fun selectSearchType(type: String) { _state.update { it.copy(searchType = type) }; types.value = type }
    fun selectCategory(id: String?) = _state.update { it.copy(selectedCategory = if (it.selectedCategory == id) null else id) }

    fun toggleJoin(c: Community) = requireLogin("join communities") {
        viewModelScope.launch {
            communityRepository.setSubscribed(c.id, !c.isSubscribed)
                .onSuccess {
                    val upd = c.copy(isSubscribed = !c.isSubscribed)
                    fun List<Community>.swap() = map { if (it.id == c.id) upd else it }
                    _state.update { it.copy(trending = it.trending.swap(), recommended = it.recommended.swap(), searchResults = it.searchResults?.let { r -> r.copy(communities = r.communities.swap()) }) }
                }
                .onFailure { message(it.message ?: "Couldn't update membership") }
        }
    }

    override fun replacePost(post: Post) = _state.update { s ->
        s.copy(searchResults = s.searchResults?.let { r -> r.copy(posts = r.posts.map { if (it.id == post.id) post else it }) })
    }

    override fun removePost(postId: String) = _state.update { s ->
        s.copy(searchResults = s.searchResults?.let { r -> r.copy(posts = r.posts.filterNot { it.id == postId }) })
    }
}

data class DiscoverState(
    val loading: Boolean = true,
    val error: String? = null,
    val tab: Int = 0, // 0 = For you, 1 = Trending
    val forYou: List<Post> = emptyList(),
    val trending: List<Post> = emptyList(),
    val communities: List<Community> = emptyList(),
)

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    private val discoverRepository: DiscoverRepository,
    postRepository: PostRepository,
    authRepository: AuthRepository,
) : PostsViewModel(postRepository, authRepository) {

    private val _state = MutableStateFlow(DiscoverState())
    val state: StateFlow<DiscoverState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val rec = async { if (isLoggedIn) discoverRepository.recommendedPosts() else discoverRepository.discoverFeed() }
            val trending = async { discoverRepository.trendingPosts() }
            val comms = async { discoverRepository.recommendedCommunities() }
            val r = rec.await()
            val forYou = r.getOrNull().takeUnless { it.isNullOrEmpty() } ?: discoverRepository.discoverFeed().getOrDefault(emptyList())
            val t = trending.await()
            _state.update {
                it.copy(
                    loading = false,
                    error = if (forYou.isEmpty()) (r.exceptionOrNull() ?: t.exceptionOrNull())?.message else null,
                    forYou = forYou, trending = t.getOrDefault(emptyList()),
                    communities = comms.await().getOrDefault(emptyList()),
                )
            }
        }
    }

    fun selectTab(i: Int) = _state.update { it.copy(tab = i) }

    override fun replacePost(post: Post) = _state.update { s ->
        s.copy(forYou = s.forYou.map { if (it.id == post.id) post else it }, trending = s.trending.map { if (it.id == post.id) post else it })
    }

    override fun removePost(postId: String) = _state.update { s ->
        s.copy(forYou = s.forYou.filterNot { it.id == postId }, trending = s.trending.filterNot { it.id == postId })
    }
}
