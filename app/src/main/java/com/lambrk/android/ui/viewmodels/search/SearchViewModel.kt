package com.lambrk.android.ui.viewmodels.search

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.SearchResults
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.domain.repository.SearchRepository
import com.lambrk.android.ui.base.PostsViewModel
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.SearchRoute
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

val searchTabs = listOf(
    "all" to "All",
    "users" to "People",
    "posts" to "Posts",
    "loopmix" to "LoopMix",
    "communities" to "Communities",
    "comments" to "Comments"
)

data class SearchState(
    val query: String = "",
    val type: String = "all",
    val loading: Boolean = false,
    val error: String? = null,
    val results: SearchResults? = null,
    val suggestions: List<String> = emptyList(),
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val searchRepository: SearchRepository,
    postRepository: PostRepository,
    authRepository: AuthRepository,
) : PostsViewModel(postRepository, authRepository) {

    private val _state = MutableStateFlow(SearchState(query = savedStateHandle.toRoute<SearchRoute>().query))
    val state: StateFlow<SearchState> = _state.asStateFlow()
    val recent: StateFlow<List<String>> =
        searchRepository.recentSearches.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private var suggestJob: Job? = null

    init {
        if (_state.value.query.isNotBlank()) search()
    }

    fun onQuery(q: String) {
        _state.update { it.copy(query = q) }
        suggestJob?.cancel()
        if (q.length < 2) {
            _state.update { it.copy(suggestions = emptyList()) }; return
        }
        suggestJob = viewModelScope.launch {
            delay(250)
            searchRepository.suggestions(q).onSuccess { s -> _state.update { it.copy(suggestions = s.take(6)) } }
        }
    }

    fun selectType(t: String) {
        _state.update { it.copy(type = t) }; if (_state.value.results != null) search()
    }

    fun search(query: String = _state.value.query) {
        if (query.isBlank()) return
        suggestJob?.cancel()
        viewModelScope.launch {
            _state.update { it.copy(query = query, loading = true, error = null, suggestions = emptyList()) }
            searchRepository.search(query, _state.value.type)
                .onSuccess { r -> _state.update { it.copy(loading = false, results = r) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun clear() = _state.update { SearchState(type = it.type) }
    fun removeRecent(q: String) {
        viewModelScope.launch { searchRepository.removeRecent(q) }
    }

    fun clearRecent() {
        viewModelScope.launch { searchRepository.clearRecent() }
    }

    override fun replacePost(post: Post) = _state.update { s ->
        s.copy(results = s.results?.let { r -> r.copy(posts = r.posts.map { if (it.id == post.id) post else it }) })
    }

    override fun removePost(postId: String) = _state.update { s ->
        s.copy(results = s.results?.let { r -> r.copy(posts = r.posts.filterNot { it.id == postId }) })
    }
}
