package com.lambrk.android.ui.viewmodels.community

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.domain.model.Contact
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.CommunityGroupRoute
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CommunityGroupState(
    val title: String,
    val people: List<Contact> = emptyList(),
    val loading: Boolean = true,
    /** Usernames picked to start the group with. */
    val selected: Set<String> = emptySet(),
    val creating: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
)

@HiltViewModel
class CommunityGroupViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val messages: MessageRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<CommunityGroupRoute>()
    private val _state = MutableStateFlow(CommunityGroupState(route.title.take(80)))
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            messages.people()
                .onSuccess { found -> _state.update { it.copy(people = found, loading = false) } }
                // The group can still be made without anyone picked.
                .onFailure { _state.update { it.copy(loading = false) } }
        }
    }

    fun rename(title: String) = _state.update { it.copy(title = title.take(80), error = null) }

    fun toggle(username: String) = _state.update {
        it.copy(selected = if (username in it.selected) it.selected - username else it.selected + username, error = null)
    }

    fun create() {
        val s = _state.value
        if (s.title.isBlank() || s.creating) return
        viewModelScope.launch {
            _state.update { it.copy(creating = true, error = null) }
            messages.createGroup(s.selected.toList(), s.title.trim(), route.communityId)
                .onSuccess { _state.update { it.copy(creating = false, done = true) } }
                .onFailure { e -> _state.update { it.copy(creating = false, error = e.message) } }
        }
    }
}
