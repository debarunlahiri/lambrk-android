package com.lambrk.android.ui.viewmodels.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.ai.AiFeatureStore
import com.lambrk.android.domain.model.AiUsage
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AiRepliesState(val usage: AiUsage? = null, val loading: Boolean = true, val error: String? = null)

@HiltViewModel
class AiRepliesViewModel @Inject constructor(
    private val repo: MessageRepository,
    private val store: AiFeatureStore,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {
    private val _state = MutableStateFlow(AiRepliesState())
    val state: StateFlow<AiRepliesState> = _state.asStateFlow()

    init {
        load()
    }

    private fun shown(u: AiUsage) {
        store.set(u.features)
        _state.update { it.copy(usage = u, loading = false) }
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.aiUsage()
                .onSuccess(::shown)
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "Couldn't load AI features") } }
        }
    }

    fun setEnabled(enabled: Boolean) {
        val before = _state.value.usage ?: return
        _state.update { it.copy(usage = before.copy(enabled = enabled)) }
        viewModelScope.launch {
            repo.setAiReplies(enabled)
                .onSuccess(::shown)
                .onFailure { e -> _state.update { it.copy(usage = before) }; message(e.message ?: "Couldn't change this") }
        }
    }

    /** [feature]: summaries, catchup, search or recommendations. */
    fun setFeature(feature: String, enabled: Boolean) {
        val before = _state.value.usage ?: return
        val f = before.features
        val now = when (feature) {
            "summaries" -> f.copy(summaries = enabled)
            "catchup" -> f.copy(catchup = enabled)
            "search" -> f.copy(search = enabled)
            else -> f.copy(recommendations = enabled)
        }
        _state.update { it.copy(usage = before.copy(features = now)) }
        store.set(now)
        viewModelScope.launch {
            repo.setAiFeature(feature, enabled)
                .onSuccess(::shown)
                .onFailure { e ->
                    _state.update { it.copy(usage = before) }
                    store.set(before.features)
                    message(e.message ?: "Couldn't change this")
                }
        }
    }
}
