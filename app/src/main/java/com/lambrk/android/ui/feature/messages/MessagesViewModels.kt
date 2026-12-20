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
import kotlinx.coroutines.Job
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

    val connected: StateFlow<Boolean> = realtime.connected
    val offline: StateFlow<Boolean> = repo.offline

    val conversations: StateFlow<List<Conversation>> =
        repo.observeConversations().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _state = MutableStateFlow(ConversationsState())
    val state: StateFlow<ConversationsState> = _state.asStateFlow()

    /** Chat id -> usernames typing there right now. */
    private val _typing = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val typing: StateFlow<Map<String, List<String>>> = _typing.asStateFlow()

    /** Asked when the server says someone is typing, and again once that has had time to wear off. */
    suspend fun pollTyping() {
        repo.typingNow().onSuccess { if (it != _typing.value) _typing.value = it }
    }

    private var typingRecheck: Job? = null

    init {
        refresh()
        viewModelScope.launch {
            realtime.chatEvents.collect { ev ->
                if (ev.type == "typing") {
                    pollTyping()
                    // Typing has no "stopped" nudge when the person just walks away: look once more after it expires.
                    typingRecheck?.cancel()
                    typingRecheck = viewModelScope.launch { delay(6_500); pollTyping() }
                } else {
                    refresh()
                    pollTyping()
                }
            }
        }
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
    /** Tap-to-send replies to the newest message (one-to-one chats only) and the message they answer. */
    val suggestions: List<String> = emptyList(),
    val suggestionsFor: String? = null,
    /** Typing hides them; they come back with the next message. */
    val suggestionsHidden: Boolean = false,
    /** Unread messages when the chat was opened, and the "what did I miss" line once asked for. */
    val unreadAtOpen: Int = 0,
    val catchUp: String? = null,
    val catchUpLoading: Boolean = false,
    val catchUpDismissed: Boolean = false,
    val left: Boolean = false,
    val muted: Boolean = false,
    val iconUrl: String? = null,
    val encrypted: Boolean = false,
    val adminIds: Set<String> = emptySet(),
    val createdById: String? = null,
    val creatorVote: com.lambrk.android.domain.model.CreatorVote? = null,
    val community: com.lambrk.android.domain.model.CommunityRef? = null,
    val mutedUntil: String? = null,
    val joinRequests: Int = 0,
    /** Who is waiting; null until the requests page asks. */
    val requesters: List<com.lambrk.android.domain.model.User>? = null,
    val readAt: Map<String, String> = emptyMap(),
    val deliveredAt: Map<String, String> = emptyMap(),
    /** A new group name or icon is being saved. */
    val savingGroup: Boolean = false,
    /** Ids of the accounts I have blocked. */
    val blocked: Set<String> = emptySet(),
    /** Attachments still uploading, shown at the bottom of the chat. */
    val outgoing: List<Outgoing> = emptyList(),
    /** 0..1 while the attachment being opened is fetched. */
    val openingProgress: Float = 0f,
    val locating: Boolean = false,
    /** A downloaded attachment the screen should now show or open. */
    val opened: Pair<ChatMessage, File>? = null,
    val openingId: String? = null,
    /** Null until the details sheet asks for it. */
    val shared: List<ChatMessage>? = null,
    /** At most one of these: the message being answered or rewritten. */
    /** Cards for the Lambrk links in the chat, by link. */
    val previews: Map<String, LinkPreview> = emptyMap(),
    /** Cards for other web links, by link; null while loading or when the page offers none. */
    val webPreviews: Map<String, com.lambrk.android.domain.model.WebPreview?> = emptyMap(),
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
    aiFeatures: com.lambrk.android.core.ai.AiFeatureStore,
    private val downloads: com.lambrk.android.core.download.ChatDownloads,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    val savedFiles = downloads.saved
    val savingFiles = downloads.active
    val downloadProgress = downloads.progress

    fun download(files: List<ChatMessage>) = downloads.add(files)

    /** "What did I miss?" can be switched off in Settings > AI features. */
    val aiFeatures: StateFlow<com.lambrk.android.domain.model.AiFeatures> = aiFeatures.flags

    private val route = savedStateHandle.toRoute<ChatRoute>()
    private val _state = MutableStateFlow(ChatState(route.username))
    val state: StateFlow<ChatState> = _state.asStateFlow()
    val me: String? get() = authRepository.currentUser.value?.username
    val myUser get() = authRepository.currentUser.value
    private var lastTypingSent = 0L
    val connected: StateFlow<Boolean> = realtime.connected
    val offline: StateFlow<Boolean> = repo.offline
    /** The history on screen came from the phone, and is read again once the server answers. */
    private var saved = false

    init {
        viewModelScope.launch {
            val opened = if (route.conversationId.isNotBlank()) repo.conversation(route.conversationId) else repo.open(route.username)
            opened
                .onSuccess { conv ->
                    _state.update {
                        it.withGroup(conv).copy(isGroup = conv.isGroup, conversationId = conv.conversationId, muted = conv.muted, unreadAtOpen = conv.unreadCount)
                    }
                    realtime.activeConversationId = conv.conversationId
                    if (conv.unreadCount > 0) realtime.decrementMessages(conv.unreadCount)
                    loadMore(reset = true)
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
        // The server nudges when anything changes in a chat; the open one then asks again.
        viewModelScope.launch {
            realtime.chatEvents.collect { ev ->
                val open = _state.value.conversationId ?: return@collect
                if (ev.conversationId == null || ev.conversationId == open) poll()
            }
        }
        // A moving location arrives whole, so there is nothing to ask for.
        viewModelScope.launch {
            repo.liveMoves.collect { move ->
                change(move.messageId) {
                    it.copy(latitude = move.latitude, longitude = move.longitude, speed = move.speed, locationAge = 0, locationUpdatedAt = move.at)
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
                    if (reset) saved = repo.offline.value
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
            if (saved) {
                saved = false
                loadMore(reset = true)
            }
            // A position pushed while this answer was on its way is newer than the one in it.
            val held = _state.value.messages.filter { it.type == MessageType.LIVE_LOCATION }.associateBy { it.id }
            val latest = update.messages.map { new ->
                val old = held[new.id]
                val pushed = parseInstant(old?.locationUpdatedAt)
                val answered = parseInstant(new.locationUpdatedAt)
                if (old == null || pushed == null || answered == null || !pushed.isAfter(answered) || new.isDeleted) new
                else new.copy(latitude = old.latitude, longitude = old.longitude, speed = old.speed, locationAge = old.locationAge, locationUpdatedAt = old.locationUpdatedAt)
            }
            val known = _state.value.messages.mapTo(HashSet()) { it.id }
            val arrived = if (_state.value.outgoing.isEmpty()) latest
            else latest.filterNot { it.id !in known && it.senderUsername == me && it.attachmentUrl != null }
            _state.update { s ->
                s.copy(messages = (arrived + s.messages).distinctBy { it.id }.sortedByDescending { it.createdAt }, typing = update.typing, members = update.members.ifEmpty { s.members }, adminIds = if (update.members.isEmpty()) s.adminIds else update.adminIds, readAt = update.readAt.ifEmpty { s.readAt }, deliveredAt = update.deliveredAt.ifEmpty { s.deliveredAt })
            }
            if (latest.any { it.id !in known && it.senderUsername != me }) repo.markRead(id)
            // A share still running further up isn't in the newest page, so it is asked for by itself.
            val fresh = latest.mapTo(HashSet()) { it.id }
            _state.value.messages
                .filter { it.id !in fresh && it.type == MessageType.LIVE_LOCATION && !it.liveEnded && parseInstant(it.liveUntil)?.isAfter(java.time.Instant.now()) == true }
                .forEach { old -> repo.message(old.id).onSuccess { now -> change(now.id) { now } } }
        }
    }

    private fun ChatState.withGroup(conv: com.lambrk.android.domain.model.Conversation) =
        copy(title = conv.title, members = conv.members, iconUrl = conv.iconUrl, adminIds = conv.adminIds, createdById = conv.createdById, creatorVote = conv.creatorVote, community = conv.community, muted = conv.muted, mutedUntil = conv.mutedUntil, joinRequests = conv.joinRequests, readAt = conv.readAt, deliveredAt = conv.deliveredAt, encrypted = conv.encrypted)

    fun rename(title: String) = changeGroup("Couldn't rename the group") { repo.renameGroup(it, title.trim()) }

    fun setIcon(uri: Uri) = changeGroup("Couldn't change the group icon") { repo.setGroupIcon(it, uri) }

    fun setAdmin(userId: String, admin: Boolean) = changeGroup("Couldn't change admins") { repo.setGroupAdmin(it, userId, admin) }

    fun addMembers(usernames: List<String>) = changeGroup("Couldn't add members") { repo.addMembers(it, usernames) }

    fun removeMember(userId: String) = changeGroup("Couldn't remove them") { repo.removeMember(it, userId) }

    fun voteToRemoveCreator(remove: Boolean) = changeGroup("Couldn't save your vote") { repo.voteToRemoveCreator(it, remove) }

    fun setCommunity(communityId: String?) = changeGroup("Couldn't change the community") { repo.setGroupCommunity(it, communityId) }

    fun loadRequests() {
        val id = _state.value.conversationId ?: return
        viewModelScope.launch {
            repo.joinRequests(id)
                .onSuccess { found -> _state.update { it.copy(requesters = found) } }
                .onFailure { e -> _state.update { it.copy(requesters = it.requesters.orEmpty()) }; message(e.message ?: "Couldn't load requests") }
        }
    }

    fun answerRequest(userId: String, approve: Boolean) {
        val id = _state.value.conversationId ?: return
        if (_state.value.savingGroup) return
        viewModelScope.launch {
            _state.update { it.copy(savingGroup = true) }
            repo.answerJoinRequest(id, userId, approve)
                .onSuccess { conv -> _state.update { s -> s.withGroup(conv).copy(savingGroup = false, requesters = s.requesters?.filterNot { it.id == userId }) } }
                .onFailure { e -> _state.update { it.copy(savingGroup = false) }; message(e.message ?: "Couldn't answer the request") }
        }
    }

    /** The member screens ask again on opening: polling doesn't carry roles or votes in full. */
    fun refreshGroup() {
        val id = _state.value.conversationId ?: return
        viewModelScope.launch {
            repo.conversation(id).onSuccess { conv -> _state.update { it.withGroup(conv) } }
        }
    }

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

    fun loadCatchUp() {
        val s = _state.value
        val id = s.conversationId ?: return
        if (s.catchUpLoading) return
        _state.update { it.copy(catchUpLoading = true) }
        viewModelScope.launch {
            repo.catchUp(id, s.unreadAtOpen)
                .onSuccess { line ->
                    _state.update { it.copy(catchUp = line, catchUpLoading = false, catchUpDismissed = line == null) }
                    if (line == null) message("Nothing to summarize right now")
                }
                .onFailure { e -> _state.update { it.copy(catchUpLoading = false) }; message(e.message ?: "Couldn't summarize") }
        }
    }

    fun dismissCatchUp() = _state.update { it.copy(catchUpDismissed = true) }

    private var suggestJob: Job? = null

    /**
     * Called with the newest message whenever it changes. Replies are asked for only when it is words from the other
     * person in a one-to-one chat, once per message, and shown again for each new one.
     */
    fun suggestFor(newest: ChatMessage?) {
        val s = _state.value
        val id = s.conversationId
        if (newest == null || id == null || s.isGroup || newest.id == s.suggestionsFor) return
        suggestJob?.cancel()
        val answerable = newest.senderUsername != me && newest.type == MessageType.TEXT && !newest.isDeleted
        _state.update { it.copy(suggestions = emptyList(), suggestionsFor = newest.id, suggestionsHidden = false) }
        if (!answerable) return
        suggestJob = viewModelScope.launch {
            repo.suggestions(id).onSuccess { found ->
                val messageId = found.messageId
                // Out of AI replies this month: the same simple ones the notification shows.
                val replies = if (found.basic) com.lambrk.android.core.push.Notifications.keywordSuggestions(newest.content).map { it.toString() } else found.replies
                if (messageId == newest.id) _state.update { st -> if (st.suggestionsFor == newest.id) st.copy(suggestions = replies) else st }
            }
        }
    }

    /** A tapped suggestion goes out as it is. */
    fun sendSuggestion(text: String) {
        _state.update { it.copy(draft = text, suggestions = emptyList()) }
        send()
    }

    fun onDraft(v: String) {
        val wasEmpty = _state.value.draft.isBlank()
        // Typing puts the suggested replies away; they come back with the next message.
        _state.update { it.copy(draft = v, suggestionsHidden = it.suggestionsHidden || v.isNotBlank()) }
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

    /** Fetches the card for a web link, once. */
    fun previewWeb(url: String) {
        if (url in _state.value.webPreviews) return
        _state.update { it.copy(webPreviews = it.webPreviews + (url to null)) }
        viewModelScope.launch {
            // A link without a card is still a link, so a failure says nothing.
            repo.linkPreview(url).onSuccess { found -> _state.update { it.copy(webPreviews = it.webPreviews + (url to found)) } }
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

    /**
     * Sends photos, videos, GIFs or documents, each with its caption (which may be empty), one after another in the
     * order picked. Still photos sent together stay one group until all are up, and then show as one album.
     */
    fun sendFiles(files: List<Attachment>) {
        val id = _state.value.conversationId ?: return
        if (files.isEmpty()) return
        if (_state.value.outgoing.isNotEmpty()) {
            message("Wait for the current upload to finish")
            return
        }
        val album = files.size > 1 && files.all { it.isAlbumPhoto }
        _state.update { it.copy(outgoing = files.mapIndexed { key, file -> Outgoing(key, file) }) }
        fun progress(key: Int, p: Float) = _state.update { s ->
            s.copy(outgoing = s.outgoing.map { if (it.key == key) it.copy(progress = p.coerceIn(0f, 1f)) else it })
        }
        viewModelScope.launch {
            var failed = 0
            var reason: String? = null
            val sent = mutableListOf<ChatMessage>()
            files.forEachIndexed { key, file ->
                var percent = -1
                repo.sendFile(id, file.uri, file.caption.trim()) { p ->
                    val now = (p * 100).toInt()
                    if (now != percent) { percent = now; progress(key, p) }
                }
                    .onSuccess { m ->
                        if (album) {
                            sent += m
                            progress(key, 1f)
                        } else {
                            added(m)
                            _state.update { s -> s.copy(outgoing = s.outgoing.filterNot { it.key == key }) }
                        }
                    }
                    .onFailure {
                        failed++
                        reason = it.message
                        _state.update { s -> s.copy(outgoing = s.outgoing.filterNot { item -> item.key == key }) }
                    }
            }
            sent.forEach(::added)
            _state.update { it.copy(outgoing = emptyList()) }
            if (failed > 0) {
                message(if (files.size == 1) reason ?: "Couldn't send that file" else "$failed of ${files.size} files couldn't be sent")
            }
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
                    _state.update { s -> s.copy(messages = s.messages.map { if (it.id == m.id) it.copy(liveUntil = now, liveEnded = true) else it }) }
                }
                .onFailure { message(it.message ?: "Couldn't stop sharing") }
        }
    }

    /** Videos and documents are downloaded before they can be played or opened. */
    fun open(m: ChatMessage) {
        if (_state.value.openingId != null) return
        _state.update { it.copy(openingId = m.id, openingProgress = 0f) }
        viewModelScope.launch {
            repo.download(m) { p -> _state.update { it.copy(openingProgress = p) } }
                .onSuccess { file -> _state.update { it.copy(opened = m to file) } }
                .onFailure { message(it.message ?: "Couldn't open that") }
            _state.update { it.copy(openingId = null) }
        }
    }

    /** A shared video's file on this phone, fetched if need be; its address only opens for members. */
    suspend fun videoFile(url: String): String? {
        val message = _state.value.shared?.firstOrNull { it.attachmentUrl == url } ?: return null
        return repo.download(message).getOrNull()?.let { Uri.fromFile(it).toString() }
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

    fun setMuted(muted: Boolean, hours: Int? = null) {
        val id = _state.value.conversationId ?: return
        viewModelScope.launch {
            repo.setMuted(id, muted, hours)
                .onSuccess {
                    // Shown until the server's own time arrives with the next refresh.
                    val until = hours?.takeIf { muted }?.let { java.time.Instant.now().plusSeconds(it * 3_600L).toString() }
                    _state.update { it.copy(muted = muted, mutedUntil = until) }
                    realtime.refreshUnreadMessages()
                }
                .onFailure { message(it.message ?: "Couldn't change notifications") }
        }
    }

    /**
     * Reports this chat. [exit] then leaves the group; [block] blocks the person in a one-to-one chat and clears it,
     * or blocks the group, which also leaves it, so that nobody can add this account back.
     * Neither happens unless the report has gone through.
     */
    fun report(reason: String, exit: Boolean = false, block: Boolean = false) {
        val id = _state.value.conversationId ?: return
        val group = _state.value.isGroup
        val person = _state.value.members.firstOrNull()?.takeUnless { group }
        viewModelScope.launch {
            repo.reportChat(id, reason, withMessages = group || block, blockGroup = group && block)
                .onSuccess {
                    message("Thanks, we'll review this ${if (group) "group" else "chat"}")
                    if (exit || (group && block)) leave()
                    if (block && person != null) {
                        users.restrict(person.id, "block", true)
                            .onSuccess {
                                repo.clearHistory(id)
                                _state.update { it.copy(blocked = it.blocked + person.id, left = true) }
                            }
                            .onFailure { e -> message(e.message ?: "Couldn't block them") }
                    }
                }
                .onFailure { message(it.message ?: "Couldn't send report") }
        }
    }

    fun loadBlocked() {
        viewModelScope.launch {
            users.restrictions().onSuccess { list ->
                _state.update { s -> s.copy(blocked = list.filter { it.kind == "block" }.map { it.user.id }.toSet()) }
            }
        }
    }

    fun block(person: User, on: Boolean) {
        viewModelScope.launch {
            users.restrict(person.id, "block", on)
                .onSuccess {
                    _state.update { it.copy(blocked = if (on) it.blocked + person.id else it.blocked - person.id) }
                    message(if (on) "@${person.username} is blocked" else "@${person.username} is unblocked")
                }
                .onFailure { message(it.message ?: "That didn't work. Please try again.") }
        }
    }

    /** Reports one person, such as a member of a group. */
    fun reportPerson(person: User, reason: String) {
        viewModelScope.launch {
            users.report(person.id, reason)
                .onSuccess { message("Thanks, we'll review @${person.username}") }
                .onFailure { message(it.message ?: "Couldn't send report") }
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
