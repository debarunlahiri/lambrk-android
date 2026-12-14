package com.lambrk.android.ui.feature.stories

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.media.StoryMedia
import com.lambrk.android.core.upload.UploadManager
import com.lambrk.android.data.repository.StoryRepository
import com.lambrk.android.domain.model.StoryFilter
import com.lambrk.android.domain.model.StoryLimits
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.ui.navigation.ComposeKind
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StoryCreateState(
    val media: Uri? = null,
    val isVideo: Boolean = false,
    /** Filtering would freeze an animated GIF, so it is shared as is. */
    val canFilter: Boolean = true,
    val filter: StoryFilter = StoryFilter.ORIGINAL,
    val caption: String = "",
    val checking: Boolean = false,
    val sharing: Boolean = false,
    /** Already has the most stories allowed. */
    val full: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
)

@HiltViewModel
class StoryCreateViewModel @Inject constructor(
    private val uploads: UploadManager,
    private val stories: StoryRepository,
    private val auth: AuthRepository,
    private val storyMedia: StoryMedia,
) : ViewModel() {
    private val _state = MutableStateFlow(StoryCreateState())
    val state: StateFlow<StoryCreateState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val me = auth.currentUser.value?.id ?: return@launch
            // If this fails (offline), the server still enforces the limit.
            stories.userStories(me).onSuccess { list ->
                if (list.size >= StoryLimits.MAX_ACTIVE) {
                    _state.update { it.copy(full = true, error = "You already have ${StoryLimits.MAX_ACTIVE} stories up. Delete one or wait for one to expire.") }
                }
            }
        }
    }

    fun captureUri(video: Boolean): Uri = storyMedia.captureUri(video)

    fun pick(uri: Uri, mimeType: String?) {
        val isVideo = mimeType?.startsWith("video/") == true
        viewModelScope.launch {
            _state.update { it.copy(checking = true) }
            stories.checkMedia(uri, isVideo)
                .onSuccess {
                    _state.update {
                        it.copy(media = uri, isVideo = isVideo, canFilter = mimeType != "image/gif", filter = StoryFilter.ORIGINAL, checking = false, error = if (it.full) it.error else null)
                    }
                }
                .onFailure { e -> _state.update { it.copy(checking = false, error = e.message) } }
        }
    }

    fun filter(filter: StoryFilter) = _state.update { it.copy(filter = filter) }

    fun caption(text: String) = _state.update { it.copy(caption = text.take(200)) }

    fun cameraMissing() = _state.update { it.copy(error = "No camera app found on this phone.") }

    /** Applies the filter, queues the story for background upload and closes the screen. */
    fun share() {
        val s = _state.value
        val media = s.media ?: return
        if (s.done || s.sharing || s.full) return
        _state.update { it.copy(sharing = true, error = null) }
        viewModelScope.launch {
            try {
                val output = if (s.filter == StoryFilter.ORIGINAL) media else storyMedia.applyFilter(media, s.isVideo, s.filter)
                uploads.enqueue(ComposeKind.STORY, s.caption, null, null, listOf(output))
                _state.update { it.copy(done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(sharing = false, error = e.message ?: "Couldn't apply the filter") }
            }
        }
    }
}
