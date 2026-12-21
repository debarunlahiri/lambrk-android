package com.lambrk.android.ui.viewmodels.profile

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
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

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

    init {
        load()
    }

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
                    _state.update {
                        it.copy(
                            user = it.user ?: cached,
                            isMe = cached != null || it.isMe,
                            loading = false,
                            error = if (cached == null && it.user == null) e.message else null
                        )
                    }
                    if (cached != null) loadContent()
                }
        }
    }

    /** The first showing is loaded by [init]; every return to the screen reads it all again. */
    private var shown = false

    fun onResume() {
        if (!shown) {
            shown = true
            return
        }
        refresh()
    }

    /** The profile (photo, cover, counts) and every tab, without a spinner over what's already there. */
    private fun refresh() {
        val current = _state.value.user ?: return load()
        viewModelScope.launch {
            // Reading your own profile also updates the photo used across the app.
            userRepository.byUsername(current.username).onSuccess { u ->
                _state.update { it.copy(user = u, isMe = u.id == authRepository.currentUser.value?.id) }
            }
            val id = current.id
            postRepository.userPosts(id, 0).onSuccess { p ->
                _state.update {
                    // Pages already scrolled through stay, so the grid doesn't jump back up.
                    val posts = merged(p.items, it.posts, p.isLast)
                    if (posts.size > p.items.size) it.copy(posts = posts) else it.copy(posts = posts, page = 0, last = p.isLast)
                }
            }
            postRepository.userLoopMixes(id, 0).onSuccess { p ->
                val own = p.items.filter { it.isLoopMix }
                _state.update {
                    val clips = merged(own, it.loopMixes, p.isLast)
                    if (clips.size > own.size) it.copy(loopMixes = clips) else it.copy(loopMixes = clips, loopPage = 0, loopLast = p.isLast)
                }
            }
            loadMentions()
        }
    }

    /** The newest page, followed by what was already loaded beyond it. */
    private fun merged(fresh: List<Post>, old: List<Post>, onlyPage: Boolean): List<Post> {
        if (onlyPage || fresh.isEmpty()) return fresh
        // Everything up to the oldest post of the new page is replaced by it, deleted ones included.
        val end = old.indexOfFirst { it.id == fresh.last().id }
        return if (end < 0) fresh else fresh + old.drop(end + 1)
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
                    _state.update {
                        it.copy(
                            loopMixes = if (reset) own else it.loopMixes + own,
                            loopPage = page,
                            loopLast = p.isLast,
                            loadingLoops = false
                        )
                    }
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
                .onSuccess { p ->
                    _state.update {
                        it.copy(
                            posts = if (reset) p.items else it.posts + p.items,
                            page = page,
                            last = p.isLast,
                            loadingPosts = false
                        )
                    }
                }
                .onFailure { _state.update { it.copy(loadingPosts = false) } }
        }
    }

    fun toggleFollow() = requireLogin("follow people") {
        val u = _state.value.user ?: return@requireLogin
        // Tapping "Requested" takes the request back.
        val target = !(u.isFollowedByMe || u.followRequested)
        act({ userRepository.setFollowing(u.id, target) }) {
            when {
                // A private account has to say yes first.
                target && u.isPrivate -> u.copy(followRequested = true)
                target -> u.copy(isFollowedByMe = true, followerCount = u.followerCount?.plus(1))
                else -> u.copy(
                    isFollowedByMe = false, followRequested = false,
                    followerCount = u.followerCount?.minus(if (u.isFollowedByMe) 1 else 0),
                )
            }
        }
    }

    fun friendAction() = requireLogin("add friends") {
        val u = _state.value.user ?: return@requireLogin
        when {
            u.isFriend -> act({ userRepository.removeFriend(u.id) }) {
                u.copy(
                    isFriend = false,
                    friendshipStatus = null,
                    friendCount = u.friendCount?.minus(1)
                )
            }

            u.friendshipStatus == "PENDING_SENT" || u.friendshipStatus == "PENDING_OUTGOING" ->
                act({ userRepository.cancelFriendRequest(u.id) }) { u.copy(friendshipStatus = null) }

            u.friendshipStatus == "PENDING_RECEIVED" || u.friendshipStatus == "PENDING_INCOMING" ->
                act({ userRepository.respondFriendRequest(u.id, true) }) {
                    u.copy(
                        isFriend = true,
                        friendshipStatus = "ACCEPTED",
                        friendCount = u.friendCount?.plus(1)
                    )
                }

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

    init {
        load(reset = true)
    }

    fun selectTab(t: Int) {
        _state.update { SocialState(tab = t) }; load(reset = true)
    }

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
            r.onSuccess { p ->
                _state.update {
                    it.copy(
                        users = if (reset) p.items else it.users + p.items,
                        page = page,
                        last = p.isLast,
                        loading = false
                    )
                }
            }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }
}

data class EditProfileState(
    val username: String = "",
    /** The username the account has now, to tell a real change from the field being left alone. */
    val currentUsername: String = "",
    /** Null while fine or unchecked; otherwise why the typed username can't be used. */
    val usernameError: String? = null,
    val usernameChecking: Boolean = false,
    /** The server confirmed the typed username is free. */
    val usernameAvailable: Boolean = false,
    val displayName: String = "",
    val bio: String = "",
    val location: String = "",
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
private val USERNAME = Regex("^[A-Za-z0-9_]{3,30}$")

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    private val userRepository: UserRepository,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    private val _state = MutableStateFlow(
        authRepository.currentUser.value.let { u ->
            EditProfileState(
                username = u?.username.orEmpty(), currentUsername = u?.username.orEmpty(),
                displayName = u?.displayName.orEmpty(), bio = u?.bio.orEmpty(), location = u?.location.orEmpty(),
                website = u?.website.orEmpty(), avatarUrl = u?.avatarUrl, headerUrl = u?.headerImageUrl,
            )
        }
    )
    val state: StateFlow<EditProfileState> = _state.asStateFlow()
    val initials: String = authRepository.currentUser.value?.initials ?: "YO"

    fun update(t: (EditProfileState) -> EditProfileState) = _state.update { t(it).copy(error = null) }

    private var usernameJob: Job? = null

    /** Typing a new username: checked against the rules, then with the server once the typing pauses. */
    fun onUsernameChange(value: String) {
        val v = value.trim().take(30)
        usernameJob?.cancel()
        val unchanged = v.equals(_state.value.currentUsername, ignoreCase = true)
        when {
            unchanged || v.isEmpty() -> _state.update {
                it.copy(
                    username = v,
                    usernameError = null,
                    usernameChecking = false,
                    usernameAvailable = false,
                    error = null
                )
            }

            !USERNAME.matches(v) -> _state.update {
                it.copy(
                    username = v,
                    usernameError = "Use 3-30 letters, numbers or underscores",
                    usernameChecking = false,
                    usernameAvailable = false,
                    error = null
                )
            }

            else -> {
                _state.update {
                    it.copy(
                        username = v,
                        usernameError = null,
                        usernameChecking = true,
                        usernameAvailable = false,
                        error = null
                    )
                }
                usernameJob = viewModelScope.launch {
                    delay(400)
                    authRepository.checkUsername(v)
                        .onSuccess { r ->
                            if (_state.value.username == v) {
                                _state.update {
                                    it.copy(
                                        usernameChecking = false,
                                        usernameAvailable = r.available,
                                        usernameError = if (r.available) null else r.message ?: "That username is already taken"
                                    )
                                }
                            }
                        }
                        .onFailure { if (_state.value.username == v) _state.update { it.copy(usernameChecking = false) } }
                }
            }
        }
    }

    /** The location only ever comes from the place picker; empty removes it. */
    fun onPlacePicked(place: String) = update { it.copy(location = place.take(MAX_LOCATION)) }

    fun save() {
        val s = _state.value
        if (s.displayName.isBlank()) {
            _state.update { it.copy(error = "Display name is required") }; return
        }
        if (s.username.isBlank() || s.usernameError != null || s.usernameChecking) {
            _state.update { it.copy(error = s.usernameError ?: "Pick a valid username") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true) }
            userRepository.updateProfile(
                s.displayName, s.bio.ifBlank { null }, s.location.ifBlank { null }, s.website.ifBlank { null }, s.newAvatar, s.newHeader,
                username = s.username.takeUnless { it == s.currentUsername },
            )
                .onSuccess { _state.update { it.copy(saving = false, saved = true) }; message("Profile updated") }
                .onFailure { e ->
                    // A name taken in the meantime shows under the username field, not just as a banner.
                    val taken = e.message?.contains("username", ignoreCase = true) == true && e.message?.contains(
                        "taken",
                        ignoreCase = true
                    ) == true
                    _state.update {
                        it.copy(
                            saving = false,
                            error = e.message,
                            usernameError = if (taken) e.message else it.usernameError,
                            usernameAvailable = false
                        )
                    }
                }
        }
    }
}
