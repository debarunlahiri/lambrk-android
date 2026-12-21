package com.lambrk.android.ui.viewmodels.shared

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.ai.AiFeatureStore
import com.lambrk.android.domain.repository.PostRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A post's summary: asked for once, then kept while the screen lives. */
sealed interface SummaryState {
    data object Loading : SummaryState
    data class Done(val text: String) : SummaryState
    data object Unavailable : SummaryState
}

@HiltViewModel
class PostSummaryViewModel @Inject constructor(private val posts: PostRepository, aiFeatures: AiFeatureStore) : ViewModel() {
    /** Summaries can be switched off in Settings > AI features. */
    val enabled: StateFlow<com.lambrk.android.domain.model.AiFeatures> = aiFeatures.flags

    private val _states = MutableStateFlow<Map<String, SummaryState>>(emptyMap())
    val states: StateFlow<Map<String, SummaryState>> = _states.asStateFlow()

    fun ask(postId: String) {
        if (_states.value[postId] is SummaryState.Loading) return
        _states.update { it + (postId to SummaryState.Loading) }
        viewModelScope.launch {
            val line = posts.summary(postId).getOrNull()
            _states.update { it + (postId to (line?.let(SummaryState::Done) ?: SummaryState.Unavailable)) }
        }
    }
}
