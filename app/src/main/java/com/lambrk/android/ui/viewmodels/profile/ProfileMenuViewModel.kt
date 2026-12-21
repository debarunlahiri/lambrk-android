package com.lambrk.android.ui.viewmodels.profile

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileMenuState(
    val userId: String = "",
    /** "restrict" and "block", when they are on. */
    val on: Set<String> = emptySet(),
    /** Something to tell the person, once. */
    val note: String? = null,
)

@HiltViewModel
class ProfileMenuViewModel @Inject constructor(private val users: UserRepository) : ViewModel() {
    private val _state = MutableStateFlow(ProfileMenuState())
    val state = _state.asStateFlow()

    fun open(userId: String) {
        _state.value = ProfileMenuState(userId)
        viewModelScope.launch {
            users.restrictions().onSuccess { list ->
                _state.update { s ->
                    if (s.userId == userId) s.copy(on = list.filter { it.user.id == userId }.map { it.kind }.toSet()) else s
                }
            }
        }
    }

    fun set(userId: String, kind: String, on: Boolean, done: String, after: () -> Unit) {
        viewModelScope.launch {
            users.restrict(userId, kind, on)
                .onSuccess { _state.update { it.copy(on = if (on) it.on + kind else it.on - kind, note = done) }; after() }
                .onFailure { e -> _state.update { it.copy(note = e.message ?: "That didn't work. Please try again.") } }
        }
    }

    fun report(userId: String, reason: String) {
        viewModelScope.launch {
            users.report(userId, reason)
                .onSuccess { _state.update { it.copy(note = "Thanks. We'll review this account.") } }
                .onFailure { e -> _state.update { it.copy(note = e.message ?: "Couldn't send the report") } }
        }
    }

    fun told() = _state.update { it.copy(note = null) }
}
