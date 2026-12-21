package com.lambrk.android.ui.viewmodels.stories

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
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
import kotlinx.coroutines.launch

// ─── Tray on Home ───


@HiltViewModel
class StoryTrayViewModel @Inject constructor(
    private val stories: StoryRepository,
    private val auth: AuthRepository,
    uploads: com.lambrk.android.core.upload.UploadManager,
) : ViewModel() {
    private val _items = MutableStateFlow<List<StoryTrayItem>>(emptyList())
    val items: StateFlow<List<StoryTrayItem>> = _items.asStateFlow()

    init {
        // A story just posted gets its ring straight away, without leaving Home.
        viewModelScope.launch {
            uploads.events.collect { if (it is com.lambrk.android.core.upload.UploadEvent.Published && it.storyUserId != null) refresh() }
        }
    }

    fun refresh() {
        if (auth.currentUser.value == null) {
            _items.value = emptyList(); return
        }
        viewModelScope.launch { stories.tray().onSuccess { _items.value = it } }
    }
}
