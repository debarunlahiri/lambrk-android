package com.lambrk.android.ui.viewmodels.share

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.ui.components.share.ShareItem
import com.lambrk.android.ui.components.share.link
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A person (by [username]) or a group chat (by [conversationId]) a post can be sent to. */
data class ShareTarget(
    val key: String,
    val title: String,
    val avatarUrl: String?,
    val username: String? = null,
    val conversationId: String? = null,
    val online: Boolean = false,
    val lastSeenAt: String? = null,
)

data class ShareState(
    val targets: List<ShareTarget> = emptyList(),
    val loading: Boolean = false,
    val selected: Set<String> = emptySet(),
    val sending: Boolean = false,
    val error: String? = null,
    val sent: Boolean = false,
)

@HiltViewModel
class ShareViewModel @Inject constructor(
    private val messages: MessageRepository,
    private val auth: AuthRepository,
    private val links: com.lambrk.android.core.links.LinkRecorder,
) : ViewModel() {
    fun record(item: ShareItem, channel: String) = links.shared(item.link, channel)
    private val _state = MutableStateFlow(ShareState())
    val state = _state.asStateFlow()
    val signedIn: Boolean get() = auth.currentUser.value != null

    fun load() {
        _state.value = ShareState(loading = signedIn)
        if (!signedIn) return
        viewModelScope.launch {
            val people = messages.people()
            val groups = messages.refreshConversations().getOrDefault(emptyList()).filter { it.isGroup }
            _state.update { s ->
                s.copy(
                    loading = false,
                    error = people.exceptionOrNull()?.message,
                    targets = groups.map {
                        ShareTarget(
                            "g${it.conversationId}",
                            it.title,
                            it.iconUrl,
                            conversationId = it.conversationId
                        )
                    } +
                        people.getOrDefault(emptyList()).map {
                            ShareTarget(
                                "u${it.user.id}",
                                it.user.displayName,
                                it.user.avatarUrl,
                                username = it.user.username,
                                online = it.user.online,
                                lastSeenAt = it.user.lastSeenAt
                            )
                        },
                )
            }
        }
    }

    /** With [onlyOne], picking a chat drops the one picked before. */
    fun toggle(key: String, onlyOne: Boolean = false) = _state.update { s ->
        val picked = when {
            key in s.selected -> s.selected - key
            onlyOne -> setOf(key)
            else -> s.selected + key
        }
        s.copy(selected = picked, error = null)
    }

    /** Copies chat messages to everyone picked. */
    fun forward(chosen: List<ChatMessage>) {
        val s = _state.value
        if (s.sending || s.selected.isEmpty()) return
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            var failure: String? = null
            val ids = s.targets.filter { it.key in s.selected }.mapNotNull { target ->
                target.conversationId ?: messages.open(target.username.orEmpty()).onFailure { failure = it.message }
                    .getOrNull()?.conversationId
            }
            if (failure == null) messages.forward(chosen, ids).onFailure { failure = it.message }
            _state.update { it.copy(sending = false, error = failure, sent = failure == null) }
        }
    }

    /** Sends [text] to everyone picked. Those that fail stay selected so they can be retried. */
    fun send(text: String) {
        val s = _state.value
        if (s.sending || s.selected.isEmpty()) return
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            var failure: String? = null
            val delivered = mutableSetOf<String>()
            s.targets.filter { it.key in s.selected }.forEach { target ->
                val id = target.conversationId ?: messages.open(target.username.orEmpty()).onFailure { failure = it.message }
                    .getOrNull()?.conversationId
                if (id != null) messages.send(id, text).onSuccess { delivered += target.key }.onFailure { failure = it.message }
            }
            _state.update { it.copy(sending = false, selected = it.selected - delivered, error = failure, sent = failure == null) }
        }
    }
}
