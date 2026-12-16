package com.lambrk.android.ui.feature.messages

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.core.location.DeviceLocation
import com.lambrk.android.core.location.LiveLocationService
import com.lambrk.android.core.realtime.RealtimeManager
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.domain.model.Reaction
import com.lambrk.android.ui.util.parseInstant
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import com.lambrk.android.data.mapper.toDomain
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.Conversation
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.navigation.ChatRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ConversationsState(val loading: Boolean = true, val error: String? = null, val emptyInbox: Boolean = false)

@HiltViewModel
class ConversationsViewModel @Inject constructor(
    private val repo: MessageRepository,
    realtime: RealtimeManager,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    val conversations: StateFlow<List<Conversation>> =
        repo.observeConversations().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _state = MutableStateFlow(ConversationsState())
    val state: StateFlow<ConversationsState> = _state.asStateFlow()

    init {
        refresh()
        viewModelScope.launch { realtime.chatEvents.collect { refresh() } }
    }

    fun refresh() {
        viewModelScope.launch {
            val r = repo.refreshConversations()
            _state.value = ConversationsState(loading = false, error = r.exceptionOrNull()?.message, emptyInbox = r.getOrNull()?.isEmpty() == true)
        }
    }
}

data class ChatState(
    val title: String,
    val isGroup: Boolean = false,
    val members: List<User> = emptyList(),
    val conversationId: String? = null,
    val messages: List<ChatMessage> = emptyList(), // newest first
    val page: Int = 0,
    val last: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
    val draft: String = "",
    val sending: Boolean = false,
    /** Usernames of the others typing right now. */
    val typing: List<String> = emptyList(),
    val left: Boolean = false,
    val muted: Boolean = false,
    val iconUrl: String? = null,
    val adminIds: Set<String> = emptySet(),
    val createdById: String? = null,
    val readAt: Map<String, String> = emptyMap(),
    /** A new group name or icon is being saved. */
    val savingGroup: Boolean = false,
    /** 0..1 while an attachment is uploading. */
    val uploading: Float? = null,
    val locating: Boolean = false,
    /** A downloaded attachment the screen should now show or open. */
    val opened: Pair<ChatMessage, File>? = null,
    val openingId: String? = null,
    /** Null until the details sheet asks for it. */
    val shared: List<ChatMessage>? = null,
    /** At most one of these: the message being answered or rewritten. */
    /** Cards for the Lambrk links in the chat, by link. */
    val previews: Map<String, LinkPreview> = emptyMap(),
    /** A message the screen should scroll to and highlight. */
    val jumpTo: String? = null,
    val replyingTo: ChatMessage? = null,
    val editing: ChatMessage? = null,
)

@HiltViewModel
class ChatViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: MessageRepository,
    private val realtime: RealtimeManager,
    private val posts: PostRepository,
    private val users: UserRepository,
    @ApplicationContext private val context: Context,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    private val route = savedStateHandle.toRoute<ChatRoute>()
    private val _state = MutableStateFlow(ChatState(route.username))
    val state: StateFlow<ChatState> = _state.asStateFlow()
    val me: String? get() = authRepository.currentUser.value?.username
    val myUser get() = authRepository.currentUser.value
    private var lastTypingSent = 0L

    init {
        viewModelScope.launch {
            val opened = if (route.conversationId.isNotBlank()) repo.conversation(route.conversationId) else repo.open(route.username)
            opened
                .onSuccess { conv ->
                    _state.update {
                        it.withGroup(conv).copy(isGroup = conv.isGroup, conversationId = conv.conversationId, muted = conv.muted)
                    }
                    realtime.activeConversationId = conv.conversationId
                    if (conv.unreadCount > 0) realtime.decrementMessages(conv.unreadCount)
                    loadMore(reset = true)
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
        viewModelScope.launch {
            realtime.chatEvents.collect { ev ->
                val msg = ev.message?.toDomain() ?: return@collect
                if (msg.conversationId != _state.value.conversationId) return@collect
                _state.update { s ->
                    val exists = s.messages.any { it.id == msg.id }
                    s.copy(messages = if (exists) s.messages.map { if (it.id == msg.id) msg else it } else listOf(msg) + s.messages)
                }
                if (msg.senderUsername != me && !msg.isRead) {
                    realtime.sendReadReceipt(msg.id)
                    repo.markRead(msg.conversationId)
                }
            }
        }
    }

    fun loadMore(reset: Boolean = false) {
        val s = _state.value
        val id = s.conversationId ?: return
        if (!reset && s.last) return
        val page = if (reset) 0 else s.page + 1
        viewModelScope.launch {
            repo.messages(id, page)
                .onSuccess { p ->
                    _state.update {
                        val all = if (reset) p.items else (it.messages + p.items).distinctBy { m -> m.id }
                        it.copy(messages = all, page = page, last = p.isLast, loading = false)
                    }
                    if (reset) repo.markRead(id)
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    /** Picks up new, seen and deleted messages; the screen calls this while it is visible. */
    suspend fun poll() {
        val id = _state.value.conversationId ?: return
        if (_state.value.loading) return
        repo.latest(id).onSuccess { update ->
            val latest = update.messages
            val known = _state.value.messages.mapTo(HashSet()) { it.id }
            _state.update { s ->
                s.copy(messages = (latest + s.messages).distinctBy { it.id }.sortedByDescending { it.createdAt }, typing = update.typing, members = update.members.ifEmpty { s.members }, adminIds = if (update.members.isEmpty()) s.adminIds else update.adminIds, readAt = update.readAt.ifEmpty { s.readAt })
            }
            if (latest.any { it.id !in known && it.senderUsername != me }) repo.markRead(id)
        }
    }

    private fun ChatState.withGroup(conv: com.lambrk.android.domain.model.Conversation) =
        copy(title = conv.title, members = conv.members, iconUrl = conv.iconUrl, adminIds = conv.adminIds, createdById = conv.createdById, readAt = conv.readAt)

    fun rename(title: String) = changeGroup("Couldn't rename the group") { repo.renameGroup(it, title.trim()) }

    fun setIcon(uri: Uri) = changeGroup("Couldn't change the group icon") { repo.setGroupIcon(it, uri) }

    fun setAdmin(userId: String, admin: Boolean) = changeGroup("Couldn't change admins") { repo.setGroupAdmin(it, userId, admin) }

    private fun changeGroup(failed: String, call: suspend (String) -> Result<com.lambrk.android.domain.model.Conversation>) {
        val id = _state.value.conversationId ?: return
        if (_state.value.savingGroup) return
        viewModelScope.launch {
            _state.update { it.copy(savingGroup = true) }
            call(id)
                .onSuccess { conv -> _state.update { it.withGroup(conv).copy(savingGroup = false) } }
                .onFailure { e -> _state.update { it.copy(savingGroup = false) }; message(e.message ?: failed) }
        }
    }

    fun leave() {
        val id = _state.value.conversationId ?: return
        viewModelScope.launch {
            repo.leaveGroup(id)
                .onSuccess { _state.update { it.copy(left = true) } }
                .onFailure { message(it.message ?: "Couldn't leave the group") }
        }
    }

    fun onDraft(v: String) {
        val wasEmpty = _state.value.draft.isBlank()
        _state.update { it.copy(draft = v) }
        val id = _state.value.conversationId ?: return
        val now = System.currentTimeMillis()
        if (v.isNotBlank()) {
            // Repeated while typing: the server forgets it after a few seconds.
            if (now - lastTypingSent > 2_000) {
                lastTypingSent = now
                viewModelScope.launch { repo.setTyping(id, true) }
            }
        } else if (!wasEmpty) {
            lastTypingSent = 0L
            viewModelScope.launch { repo.setTyping(id, false) }
        }
    }

    fun send() {
        val s = _state.value
        val id = s.conversationId ?: return
        val text = s.draft.trim()
        if (text.isEmpty() || s.sending) return
        val editing = s.editing
        val replyingTo = s.replyingTo
        viewModelScope.launch {
            _state.update { it.copy(sending = true, draft = "", editing = null, replyingTo = null) }
            // What to put back if it doesn't go through.
            fun restore(error: String?) {
                _state.update { it.copy(sending = false, draft = text, editing = editing, replyingTo = replyingTo) }
                message(error ?: "Couldn't send")
            }
            if (editing != null) {
                repo.edit(editing.id, text)
                    .onSuccess {
                        _state.update { st -> st.copy(sending = false) }
                        change(editing.id) { it.copy(content = text, edited = true) }
                    }
                    .onFailure { restore(it.message) }
            } else {
                repo.send(id, text, replyingTo?.id)
                    .onSuccess { m -> _state.update { st -> st.copy(sending = false) }; added(m) }
                    .onFailure { restore(it.message) }
            }
        }
    }

    private var seeking = false

    /** Goes to an earlier message, loading history until it is there. */
    fun jumpTo(messageId: String) {
        val id = _state.value.conversationId ?: return
        if (seeking) return
        seeking = true
        viewModelScope.launch {
            while (_state.value.messages.none { it.id == messageId } && !_state.value.last) {
                val page = _state.value.page + 1
                val older = repo.messages(id, page).getOrNull() ?: break
                _state.update { it.copy(messages = (it.messages + older.items).distinctBy { m -> m.id }, page = page, last = older.isLast) }
            }
            if (_state.value.messages.any { it.id == messageId }) _state.update { it.copy(jumpTo = messageId) }
            else message("That message is no longer here")
            seeking = false
        }
    }

    fun jumped() = _state.update { it.copy(jumpTo = null) }

    /** Fetches what a shared link points to, once. */
    fun preview(link: LambrkLink) {
        if (link.url in _state.value.previews) return
        put(link, LinkPreview.Loading)
        viewModelScope.launch {
            val found = if (link.isProfile) {
                users.byUsername(link.value).map { LinkPreview.OfProfile(it) }
            } else {
                posts.getPost(link.value).map { LinkPreview.OfPost(it) }
            }
            put(link, found.getOrDefault(LinkPreview.Unavailable))
        }
    }

    private fun put(link: LambrkLink, preview: LinkPreview) = _state.update { it.copy(previews = it.previews + (link.url to preview)) }

    fun reply(m: ChatMessage) = _state.update {
        it.copy(replyingTo = m, editing = null, draft = if (it.editing != null) "" else it.draft)
    }

    fun edit(m: ChatMessage) = _state.update { it.copy(editing = m, replyingTo = null, draft = m.content) }

    fun cancelReplyOrEdit() = _state.update {
        it.copy(replyingTo = null, editing = null, draft = if (it.editing != null) "" else it.draft)
    }

    /** Tapping the reaction you already gave takes it back. */
    fun react(m: ChatMessage, emoji: String) {
        val mine = m.reactions.firstOrNull { it.mine }?.emoji
        val next = if (mine == emoji) null else emoji
        val before = m.reactions
        val after = before
            .map { if (it.mine) it.copy(count = it.count - 1, mine = false) else it }
            .let { list ->
                when {
                    next == null -> list
                    list.any { it.emoji == next } -> list.map { if (it.emoji == next) it.copy(count = it.count + 1, mine = true) else it }
                    else -> list + Reaction(next, 1, true)
                }
            }
            .filter { it.count > 0 }
        change(m.id) { it.copy(reactions = after) }
        viewModelScope.launch {
            repo.react(m.id, next).onFailure { e ->
                change(m.id) { it.copy(reactions = before) }
                message(e.message ?: "Couldn't react")
            }
        }
    }

    fun deleteForMe(m: ChatMessage) {
        viewModelScope.launch {
            repo.hide(m.id)
                .onSuccess { _state.update { s -> s.copy(messages = s.messages.filterNot { it.id == m.id }) } }
                .onFailure { message(it.message ?: "Couldn't delete") }
        }
    }

    private fun change(id: String, how: (ChatMessage) -> ChatMessage) =
        _state.update { s -> s.copy(messages = s.messages.map { if (it.id == id) how(it) else it }) }

    fun delete(m: ChatMessage) {
        viewModelScope.launch {
            if (m.type == MessageType.LIVE_LOCATION) LiveLocationService.stop(context, m.id)
            repo.delete(m.id)
                .onSuccess {
                    _state.update { s ->
                        s.copy(messages = s.messages.map {
                            if (it.id == m.id) it.copy(isDeleted = true, type = MessageType.TEXT, attachmentUrl = null, content = "This message was deleted", reactions = emptyList(), replyTo = null) else it
                        })
                    }
                }
                .onFailure { message(it.message ?: "Couldn't delete") }
        }
    }

    /** Sends a photo, GIF, video or document picked by the user. */
    fun sendFile(uri: Uri) {
        val id = _state.value.conversationId ?: return
        if (_state.value.uploading != null) {
            message("Wait for the current upload to finish")
            return
        }
        _state.update { it.copy(uploading = 0f) }
        viewModelScope.launch {
            repo.sendFile(id, uri) { p -> _state.update { it.copy(uploading = p) } }
                .onSuccess(::added)
                .onFailure { message(it.message ?: "Couldn't send that file") }
            _state.update { it.copy(uploading = null) }
        }
    }

    /** The screen has already asked for the location permission. */
    fun sendLocation(liveMinutes: Int?) {
        val id = _state.value.conversationId ?: return
        if (_state.value.locating) return
        if (DeviceLocation.provider(context) == null) {
            message("Turn on location to share it")
            return
        }
        _state.update { it.copy(locating = true) }
        viewModelScope.launch {
            val here = DeviceLocation.current(context)
            if (here == null) {
                message("Couldn't find your location. Try again in a moment.")
            } else {
                repo.sendLocation(id, here.latitude, here.longitude, liveMinutes)
                    .onSuccess { m ->
                        added(m)
                        val until = parseInstant(m.liveUntil)?.toEpochMilli()
                        if (until != null) runCatching { LiveLocationService.start(context, m.id, until) }
                    }
                    .onFailure { message(it.message ?: "Couldn't share your location") }
            }
            _state.update { it.copy(locating = false) }
        }
    }

    fun stopLive(m: ChatMessage) {
        viewModelScope.launch {
            repo.stopLiveLocation(m.id)
                .onSuccess {
                    LiveLocationService.stop(context, m.id)
                    val now = java.time.Instant.now().toString()
                    _state.update { s -> s.copy(messages = s.messages.map { if (it.id == m.id) it.copy(liveUntil = now) else it }) }
                }
                .onFailure { message(it.message ?: "Couldn't stop sharing") }
        }
    }

    /** Videos and documents are downloaded before they can be played or opened. */
    fun open(m: ChatMessage) {
        if (_state.value.openingId != null) return
        _state.update { it.copy(openingId = m.id) }
        viewModelScope.launch {
            repo.download(m)
                .onSuccess { file -> _state.update { it.copy(opened = m to file) } }
                .onFailure { message(it.message ?: "Couldn't open that") }
            _state.update { it.copy(openingId = null) }
        }
    }

    fun openedShown() = _state.update { it.copy(opened = null) }

    fun loadShared() {
        val id = _state.value.conversationId ?: return
        viewModelScope.launch {
            repo.sharedMedia(id)
                .onSuccess { list -> _state.update { it.copy(shared = list) } }
                .onFailure { e -> _state.update { it.copy(shared = it.shared.orEmpty()) }; message(e.message ?: "Couldn't load media") }
        }
    }

    fun setMuted(muted: Boolean) {
        val id = _state.value.conversationId ?: return
        viewModelScope.launch {
            repo.setMuted(id, muted)
                .onSuccess { _state.update { it.copy(muted = muted) }; realtime.refreshUnreadMessages() }
                .onFailure { message(it.message ?: "Couldn't change notifications") }
        }
    }

    fun clearHistory() {
        val id = _state.value.conversationId ?: return
        viewModelScope.launch {
            repo.clearHistory(id)
                .onSuccess { _state.update { it.copy(messages = emptyList(), last = true, shared = emptyList()) } }
                .onFailure { message(it.message ?: "Couldn't clear the chat") }
        }
    }

    /** Puts a message this phone just sent at the bottom of the chat. */
    private fun added(m: ChatMessage) = _state.update { s -> s.copy(messages = (listOf(m) + s.messages).distinctBy { it.id }) }

    override fun onCleared() {
        if (realtime.activeConversationId == _state.value.conversationId) realtime.activeConversationId = null
        super.onCleared()
    }
}
