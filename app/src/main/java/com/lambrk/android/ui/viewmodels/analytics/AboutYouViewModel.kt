package com.lambrk.android.ui.viewmodels.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.AboutDto
import com.lambrk.android.core.network.api.AnalyticsApi
import com.lambrk.android.core.network.dto.require
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AboutState(
    /** Null until read. */
    val about: AboutDto? = null,
    val saving: Boolean = false,
    /** How the last save went, or why nothing could be read. */
    val note: String? = null,
)

@HiltViewModel
class AboutYouViewModel @Inject constructor(private val api: AnalyticsApi) : ViewModel() {
    private val _state = MutableStateFlow(AboutState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            safeCall { api.about().require() }
                .onSuccess { found -> _state.update { it.copy(about = found) } }
                .onFailure { e -> _state.update { it.copy(note = e.message) } }
        }
    }

    fun edit(about: AboutDto) = _state.update { it.copy(about = about, note = null) }

    fun save() {
        val about = _state.value.about ?: return
        _state.update { it.copy(saving = true, note = null) }
        viewModelScope.launch {
            safeCall { api.saveAbout(about).require() }
                .onSuccess { saved -> _state.update { AboutState(about = saved, note = "Saved") } }
                .onFailure { e -> _state.update { it.copy(saving = false, note = e.message ?: "Couldn't save") } }
        }
    }
}
