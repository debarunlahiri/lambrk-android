package com.lambrk.android.ui.viewmodels.stories

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.data.repository.StoryRepository
import com.lambrk.android.domain.model.StoryAuthor
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StoryPrivacyState(
    /** Null until read. */
    val audience: String? = null,
    val closeFriends: List<StoryAuthor> = emptyList(),
    /** My followers, to add from; null while loading. */
    val followers: List<User>? = null,
    val note: String? = null,
)

@HiltViewModel
class StoryPrivacyViewModel @Inject constructor(
    private val stories: StoryRepository,
    private val users: UserRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(StoryPrivacyState())
    val state = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            stories.privacy()
                .onSuccess { (audience, friends) -> _state.update { it.copy(audience = audience, closeFriends = friends, note = null) } }
                .onFailure { e -> _state.update { it.copy(note = e.message) } }
        }
    }

    fun choose(audience: String) {
        val before = _state.value.audience
        _state.update { it.copy(audience = audience, note = null) }
        viewModelScope.launch {
            stories.setAudience(audience)
                .onFailure { e -> _state.update { it.copy(audience = before, note = e.message ?: "Couldn't save") } }
        }
    }

    fun loadFollowers() {
        val me = auth.currentUser.value?.id ?: return
        viewModelScope.launch {
            val found = mutableListOf<User>()
            var page = 0
            do {
                val result = users.followers(me, page++).getOrNull() ?: break
                found += result.items
                _state.update { it.copy(followers = found.toList()) }
            } while (!result.isLast && page < 10)
            _state.update { it.copy(followers = found.toList()) }
        }
    }

    fun setCloseFriend(person: StoryAuthor, on: Boolean) {
        val before = _state.value.closeFriends
        _state.update { it.copy(closeFriends = if (on) listOf(person) + before else before.filterNot { f -> f.id == person.id }) }
        viewModelScope.launch {
            stories.setCloseFriend(person.id, on)
                .onFailure { e -> _state.update { it.copy(closeFriends = before, note = e.message ?: "Couldn't save") } }
        }
    }
}
