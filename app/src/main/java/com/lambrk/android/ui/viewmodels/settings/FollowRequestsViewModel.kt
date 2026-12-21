package com.lambrk.android.ui.viewmodels.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [people] is null while loading. */
data class FollowRequestsState(val people: List<User>? = null, val error: String? = null, val busy: String? = null)

@HiltViewModel
class FollowRequestsViewModel @Inject constructor(
    private val users: UserRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(FollowRequestsState())
    val state = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(error = null) }
            users.followRequests()
                .onSuccess { found -> _state.update { it.copy(people = found) } }
                .onFailure { e -> _state.update { it.copy(error = e.message ?: "Couldn't load requests") } }
        }
    }

    fun answer(userId: String, approve: Boolean) {
        if (_state.value.busy != null) return
        viewModelScope.launch {
            _state.update { it.copy(busy = userId, error = null) }
            users.answerFollowRequest(userId, approve)
                .onSuccess { _state.update { s -> s.copy(busy = null, people = s.people?.filterNot { it.id == userId }) } }
                .onFailure { e -> _state.update { it.copy(busy = null, error = e.message) } }
        }
    }
}
