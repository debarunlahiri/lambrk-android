package com.lambrk.android.ui.viewmodels.messages

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.Contact
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewMessageState(
    /** Most interaction first. */
    val people: List<Contact> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    /** In the order picked. */
    val selected: List<User> = emptyList(),
    val creating: Boolean = false,
    /** Conversation id of a group that was just made. */
    val createdGroupId: String? = null,
)

@HiltViewModel
class NewMessageViewModel @Inject constructor(
    private val messages: MessageRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(NewMessageState())
    val state = _state.asStateFlow()

    fun load() {
        _state.value = NewMessageState()
        viewModelScope.launch {
            messages.people()
                .onSuccess { found -> _state.update { it.copy(people = found, loading = false) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun toggle(user: User) = _state.update { s ->
        s.copy(
            selected = if (s.selected.any { it.id == user.id }) s.selected.filterNot { it.id == user.id } else s.selected + user,
            error = null,
        )
    }

    fun createGroup() {
        val members = _state.value.selected.map { it.username }
        if (members.size < 2 || _state.value.creating) return
        viewModelScope.launch {
            _state.update { it.copy(creating = true, error = null) }
            messages.createGroup(members)
                .onSuccess { group -> _state.update { it.copy(creating = false, createdGroupId = group.conversationId) } }
                .onFailure { e -> _state.update { it.copy(creating = false, error = e.message) } }
        }
    }
}
