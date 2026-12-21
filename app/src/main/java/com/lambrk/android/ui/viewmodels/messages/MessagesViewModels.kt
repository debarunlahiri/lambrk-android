package com.lambrk.android.ui.viewmodels.messages

import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.realtime.RealtimeManager
import com.lambrk.android.domain.model.Conversation
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.ui.base.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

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
            _state.value =
                ConversationsState(loading = false, error = r.exceptionOrNull()?.message, emptyInbox = r.getOrNull()?.isEmpty() == true)
        }
    }
}
