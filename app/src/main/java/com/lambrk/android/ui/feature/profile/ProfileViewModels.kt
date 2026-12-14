package com.lambrk.android.ui.feature.profile

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.base.PostsViewModel
import com.lambrk.android.ui.navigation.SocialRoute
import com.lambrk.android.ui.navigation.UserRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileState(
    val user: User? = null,
    val isMe: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
    val posts: List<Post> = emptyList(),
    val page: Int = 0,
    val last: Boolean = false,
    val loadingPosts: Boolean = false,
    val loopMixes: List<Post> = emptyList(),
    val loopPage: Int = 0,
    val loopLast: Boolean = false,
    val loadingLoops: Boolean = false,
    /** Null until loaded. */
    val mentions: List<Post>? = null,
    val busy: Boolean = false,
)

/** Used for both "/profile" (me) and "/user/{username}". */
@HiltViewModel
class ProfileViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val userRepository: UserRepository,
    postRepository: PostRepository,
    authRepository: AuthRepository,
) : PostsViewModel(postRepository, authRepository) {

    private val routeUsername: String? = runCatching { savedStateHandle.toRoute<UserRoute>().username }.getOrNull()
    private val _state = MutableStateFlow(ProfileState())
    val state: StateFlow<ProfileState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = it.user == null, error = null) }
            val me = authRepository.currentUser.value
            val username = routeUsername ?: me?.username
            val result = if (username != null) userRepository.byUsername(username) else authRepository.refreshMe()
            result
                .onSuccess { u -> _state.update { it.copy(user = u, isMe = u.id == me?.id, loading = false) }; loadContent() }
                .onFailure { e ->
                    // Fall back to the cached session user for my own profile.
                    val cached = if (routeUsername == null) me else null
                    _state.update { it.copy(user = it.user ?: cached, isMe = cached != null || it.isMe, loading = false, error = if (cached == null && it.user == null) e.message else null) }
                    if (cached != null) loadContent()
                }
        }
    }

    private fun loadContent() {
        loadPosts(reset = true)
        loadLoopMixes(reset = true)
        loadMentions()
    }

    fun loadLoopMixes(reset: Boolean = false) {
        val s = _state.value
        val id = s.user?.id ?: return
        if (s.loadingLoops || (!reset && s.loopLast)) return
        val page = if (reset) 0 else s.loopPage + 1
        viewModelScope.launch {
            _state.update { it.copy(loadingLoops = true) }
            postRepository.userLoopMixes(id, page)
                .onSuccess { p ->
                    val own = p.items.filter { it.isLoopMix }
                    _state.update { it.copy(loopMixes = if (reset) own else it.loopMixes + own, loopPage = page, loopLast = p.isLast, loadingLoops = false) }
                }
                .onFailure { _state.update { it.copy(loadingLoops = false) } }
        }
    }

    private fun loadMentions() {
        val username = _state.value.user?.username ?: return
        viewModelScope.launch {
            postRepository.mentions(username)
                .onSuccess { found -> _state.update { it.copy(mentions = found) } }
                .onFailure { _state.update { it.copy(mentions = it.mentions.orEmpty()) } }
        }
    }

    fun loadPosts(reset: Boolean = false) {
        val s = _state.value
        val id = s.user?.id ?: return
        if (s.loadingPosts || (!reset && s.last)) return
        val page = if (reset) 0 else s.page + 1
        viewModelScope.launch {
            _state.update { it.copy(loadingPosts = true) }
            postRepository.userPosts(id, page)
                .onSuccess { p -> _state.update { it.copy(posts = if (reset) p.items else it.posts + p.items, page = page, last = p.isLast, loadingPosts = false) } }
                .onFailure { _state.update { it.copy(loadingPosts = false) } }
        }
    }

    fun toggleFollow() = requireLogin("follow people") {
        val u = _state.value.user ?: return@requireLogin
        val target = !u.isFollowedByMe
        act({ userRepository.setFollowing(u.id, target) }) {
            u.copy(isFollowedByMe = target, followerCount = u.followerCount?.plus(if (target) 1 else -1))
        }
    }

    fun friendAction() = requireLogin("add friends") {
        val u = _state.value.user ?: return@requireLogin
        when {
            u.isFriend -> act({ userRepository.removeFriend(u.id) }) { u.copy(isFriend = false, friendshipStatus = null, friendCount = u.friendCount?.minus(1)) }
            u.friendshipStatus == "PENDING_SENT" || u.friendshipStatus == "PENDING_OUTGOING" ->
                act({ userRepository.cancelFriendRequest(u.id) }) { u.copy(friendshipStatus = null) }
            u.friendshipStatus == "PENDING_RECEIVED" || u.friendshipStatus == "PENDING_INCOMING" ->
                act({ userRepository.respondFriendRequest(u.id, true) }) { u.copy(isFriend = true, friendshipStatus = "ACCEPTED", friendCount = u.friendCount?.plus(1)) }
            else -> act({ userRepository.sendFriendRequest(u.id) }) { u.copy(friendshipStatus = "PENDING_SENT") }
        }
    }

    private fun act(call: suspend () -> Result<Unit>, onOk: () -> User) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            call()
                .onSuccess { _state.update { it.copy(busy = false, user = onOk()) } }
                .onFailure { e -> _state.update { it.copy(busy = false) }; message(e.message ?: "Something went wrong") }
        }
    }

    override fun replacePost(post: Post) = _state.update { s ->
        fun List<Post>.replaced() = map { if (it.id == post.id) post else it }
        s.copy(posts = s.posts.replaced(), loopMixes = s.loopMixes.replaced(), mentions = s.mentions?.replaced())
    }

    override fun removePost(postId: String) = _state.update { s ->
        fun List<Post>.without() = filterNot { it.id == postId }
        s.copy(posts = s.posts.without(), loopMixes = s.loopMixes.without(), mentions = s.mentions?.without())
    }
}

data class SocialState(
    val tab: Int = 0,
    val users: List<User> = emptyList(),
    val page: Int = 0,
    val last: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class SocialViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val userRepository: UserRepository,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    val route = savedStateHandle.toRoute<SocialRoute>()
    private val _state = MutableStateFlow(SocialState(tab = route.tab))
    val state: StateFlow<SocialState> = _state.asStateFlow()

    init { load(reset = true) }

    fun selectTab(t: Int) { _state.update { SocialState(tab = t) }; load(reset = true) }

    fun load(reset: Boolean = false) {
        val s = _state.value
        if (!reset && s.last) return
        val page = if (reset) 0 else s.page + 1
        viewModelScope.launch {
            val r = when (s.tab) {
                0 -> userRepository.followers(route.userId, page)
                1 -> userRepository.following(route.userId, page)
                else -> userRepository.friends(route.userId, page)
            }
            r.onSuccess { p -> _state.update { it.copy(users = if (reset) p.items else it.users + p.items, page = page, last = p.isLast, loading = false) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }
}

data class EditProfileState(
    val displayName: String = "",
    val bio: String = "",
    val location: String = "",
    val places: List<String> = emptyList(),
    val placesError: String? = null,
    val website: String = "",
    val avatarUrl: String? = null,
    val headerUrl: String? = null,
    val newAvatar: Uri? = null,
    val newHeader: Uri? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val error: String? = null,
)

/** The server keeps this many characters of a location. */
private const val MAX_LOCATION = 60

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    private val userRepository: UserRepository,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    private val _state = MutableStateFlow(
        authRepository.currentUser.value.let { u ->
            EditProfileState(
                displayName = u?.displayName.orEmpty(), bio = u?.bio.orEmpty(), location = u?.location.orEmpty(),
                website = u?.website.orEmpty(), avatarUrl = u?.avatarUrl, headerUrl = u?.headerImageUrl,
            )
        }
    )
    val state: StateFlow<EditProfileState> = _state.asStateFlow()
    val initials: String = authRepository.currentUser.value?.initials ?: "YO"

    fun update(t: (EditProfileState) -> EditProfileState) = _state.update { t(it).copy(error = null) }

    private var placesJob: Job? = null

    /** Typing in the location field: suggestions follow once the typing pauses. */
    fun onLocationChange(value: String) {
        val location = value.take(MAX_LOCATION)
        placesJob?.cancel()
        _state.update { it.copy(location = location, places = emptyList(), placesError = null, error = null) }
        val query = location.trim()
        if (query.length < 2) return
        placesJob = viewModelScope.launch {
            delay(300)
            userRepository.places(query)
                .onSuccess { found -> _state.update { it.copy(places = found) } }
                .onFailure { _state.update { it.copy(placesError = "Suggestions unavailable. You can still type your location.") } }
        }
    }

    fun onPlacePicked(place: String) {
        placesJob?.cancel()
        _state.update { it.copy(location = place.take(MAX_LOCATION), places = emptyList(), placesError = null) }
    }

    fun save() {
        val s = _state.value
        if (s.displayName.isBlank()) { _state.update { it.copy(error = "Display name is required") }; return }
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            userRepository.updateProfile(
                s.displayName, s.bio.ifBlank { null }, s.location.ifBlank { null }, s.website.ifBlank { null }, s.newAvatar, s.newHeader,
            )
                .onSuccess { _state.update { it.copy(saving = false, saved = true) }; message("Profile updated") }
                .onFailure { e -> _state.update { it.copy(saving = false, error = e.message) } }
        }
    }
}
