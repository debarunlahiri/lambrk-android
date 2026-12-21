package com.lambrk.android.ui.viewmodels.stories

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.data.repository.StoryRepository
import com.lambrk.android.domain.model.*
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// ─── Tray on Home ───


// ─── Viewer ───

data class StoryViewerState(
    val loading: Boolean = true,
    val stories: List<Story> = emptyList(),
    val author: StoryAuthor? = null,
    val isMe: Boolean = false,
    val nextUserId: String? = null,
    val error: String? = null,
    val viewers: List<StoryViewer>? = null,
)

@HiltViewModel
class StoryViewerViewModel @Inject constructor(
    savedState: androidx.lifecycle.SavedStateHandle,
    private val stories: StoryRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    private val userId: String = savedState.get<String>("userId").orEmpty()
    private val _state = MutableStateFlow(StoryViewerState())
    val state: StateFlow<StoryViewerState> = _state.asStateFlow()

    init {
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val tray = stories.lastTray
            val me = auth.currentUser.value
            val idx = tray.indexOfFirst { it.author.id == userId }
            // Next person: prefer those with unseen stories, in tray order.
            val next = if (idx >= 0) tray.drop(idx + 1).firstOrNull { it.author.id != me?.id }?.author?.id else null
            stories.userStories(userId)
                .onSuccess { list ->
                    val author = tray.firstOrNull { it.author.id == userId }?.author
                        ?: me?.takeIf { it.id == userId }?.let { StoryAuthor(it.id, it.username, it.displayName) }
                        ?: stories.authorOf(userId)
                    _state.update { it.copy(loading = false, stories = list, author = author, isMe = me?.id == userId, nextUserId = next) }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun seen(story: Story) {
        if (story.seen) return
        viewModelScope.launch { stories.markViewed(story.id) }
    }

    fun loadViewers(story: Story) {
        _state.update { it.copy(viewers = emptyList()) }
        viewModelScope.launch { stories.viewers(story.id).onSuccess { v -> _state.update { it.copy(viewers = v) } } }
    }

    fun closeViewers() = _state.update { it.copy(viewers = null) }

    fun delete(story: Story, onDone: (remaining: Int) -> Unit) {
        viewModelScope.launch {
            stories.delete(story.id).onSuccess {
                val left = _state.value.stories.filterNot { it.id == story.id }
                _state.update { it.copy(stories = left) }
                onDone(left.size)
            }
        }
    }
}
