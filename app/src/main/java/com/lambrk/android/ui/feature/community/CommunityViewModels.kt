package com.lambrk.android.ui.feature.community

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.domain.model.Category
import com.lambrk.android.domain.model.Community
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.CommunityRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.base.PostsViewModel
import com.lambrk.android.ui.navigation.CommunityRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CommunityState(
    val community: Community? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val posts: List<Post> = emptyList(),
    val page: Int = 0,
    val last: Boolean = false,
    val loadingMore: Boolean = false,
    val joining: Boolean = false,
)

@HiltViewModel
class CommunityViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    postRepository: PostRepository,
    private val communityRepository: CommunityRepository,
    authRepository: AuthRepository,
) : PostsViewModel(postRepository, authRepository) {

    private val name = savedStateHandle.toRoute<CommunityRoute>().name
    private val _state = MutableStateFlow(CommunityState())
    val state: StateFlow<CommunityState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            communityRepository.byName(name)
                .onSuccess { c -> _state.update { it.copy(community = c, loading = false) }; loadPosts(reset = true) }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun loadPosts(reset: Boolean = false) {
        val s = _state.value
        val id = s.community?.id ?: return
        if (s.loadingMore || (!reset && s.last)) return
        val page = if (reset) 0 else s.page + 1
        viewModelScope.launch {
            _state.update { it.copy(loadingMore = true) }
            postRepository.communityPosts(id, page)
                .onSuccess { p -> _state.update { it.copy(posts = if (reset) p.items else it.posts + p.items, page = page, last = p.isLast, loadingMore = false) } }
                .onFailure { e -> _state.update { it.copy(loadingMore = false) }; message(e.message ?: "Couldn't load posts") }
        }
    }

    fun toggleJoin() = requireLogin("join communities") {
        val c = _state.value.community ?: return@requireLogin
        val target = !c.isSubscribed
        viewModelScope.launch {
            _state.update { it.copy(joining = true) }
            communityRepository.setSubscribed(c.id, target)
                .onSuccess {
                    _state.update {
                        it.copy(joining = false, community = c.copy(isSubscribed = target, memberCount = (c.memberCount + if (target) 1 else -1).coerceAtLeast(0)))
                    }
                }
                .onFailure { e -> _state.update { it.copy(joining = false) }; message(e.message ?: "Couldn't update membership") }
        }
    }

    override fun replacePost(post: Post) = _state.update { s -> s.copy(posts = s.posts.map { if (it.id == post.id) post else it }) }
    override fun removePost(postId: String) = _state.update { s -> s.copy(posts = s.posts.filterNot { it.id == postId }) }
}

data class CreateCommunityState(
    val name: String = "",
    val title: String = "",
    val description: String = "",
    val sidebar: String = "",
    val isPublic: Boolean = true,
    val isRestricted: Boolean = false,
    val isOver18: Boolean = false,
    val categories: List<Category> = emptyList(),
    val selectedCategories: Set<String> = emptySet(),
    val icon: Uri? = null,
    val banner: Uri? = null,
    val saving: Boolean = false,
    val error: String? = null,
    val createdName: String? = null,
) {
    val nameValid get() = Regex("^[A-Za-z0-9_]{3,21}$").matches(name)
    val canSubmit get() = nameValid && title.isNotBlank() && description.isNotBlank() && !saving
}

@HiltViewModel
class CreateCommunityViewModel @Inject constructor(
    private val communityRepository: CommunityRepository,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    private val _state = MutableStateFlow(CreateCommunityState())
    val state: StateFlow<CreateCommunityState> = _state.asStateFlow()

    init {
        viewModelScope.launch { communityRepository.categories().onSuccess { c -> _state.update { it.copy(categories = c) } } }
    }

    fun update(transform: (CreateCommunityState) -> CreateCommunityState) = _state.update { transform(it).copy(error = null) }

    fun toggleCategory(id: String) = _state.update {
        it.copy(selectedCategories = if (id in it.selectedCategories) it.selectedCategories - id else it.selectedCategories + id)
    }

    fun submit() {
        val s = _state.value
        if (!s.canSubmit) {
            _state.update { it.copy(error = if (!s.nameValid) "Name must be 3–21 letters, numbers or underscores" else "Fill in title and description") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            communityRepository.create(
                s.name, s.title, s.description, s.sidebar, s.isPublic, s.isRestricted, s.isOver18,
                s.selectedCategories.toList(), s.icon, s.banner,
            )
                .onSuccess { c -> _state.update { it.copy(saving = false, createdName = c.name) } }
                .onFailure { e -> _state.update { it.copy(saving = false, error = e.message) } }
        }
    }
}
