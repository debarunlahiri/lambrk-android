package com.lambrk.android.ui.viewmodels.stories

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.media.CropRect
import com.lambrk.android.core.media.StoryMedia
import com.lambrk.android.core.upload.UploadManager
import com.lambrk.android.data.remote.UriUploader
import com.lambrk.android.data.repository.StoryRepository
import com.lambrk.android.domain.model.StoryFilter
import com.lambrk.android.domain.model.StoryLimits
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.ui.navigation.ComposeKind
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    /** Width over height of the picked media. */
    val aspect: Float = 9f / 16f,
    /** A video's full length, and the part of it to post. */
    val durationMs: Long = 0,
    val trimStartMs: Long = 0,
    val trimEndMs: Long = 0,
    val crop: CropRect? = null,
)

@HiltViewModel
class StoryCreateViewModel @Inject constructor(
    private val uploads: UploadManager,
    private val stories: StoryRepository,
    private val auth: AuthRepository,
    private val storyMedia: StoryMedia,
    private val uploader: UriUploader,
) : ViewModel() {
    private val _state = MutableStateFlow(StoryCreateState())
    val state: StateFlow<StoryCreateState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val me = auth.currentUser.value?.id ?: return@launch
            // If this fails (offline), the server still enforces the limit.
            stories.userStories(me).onSuccess { list ->
                if (list.size >= StoryLimits.MAX_ACTIVE) {
                    _state.update {
                        it.copy(
                            full = true,
                            error = "You already have ${StoryLimits.MAX_ACTIVE} stories up. Delete one or wait for one to expire."
                        )
                    }
                }
            }
        }
    }

    fun captureFile(video: Boolean): File = storyMedia.captureFile(video)

    /** A photo or video the camera has just written. */
    fun captured(file: File, video: Boolean) = pick(storyMedia.shareUri(file), if (video) "video/mp4" else "image/jpeg")

    fun pick(uri: Uri, mimeType: String?) {
        val isVideo = mimeType?.startsWith("video/") == true
        fun ready(aspect: Float, durationMs: Long) = _state.update {
            it.copy(
                media = uri, isVideo = isVideo, canFilter = mimeType != "image/gif", filter = StoryFilter.ORIGINAL,
                checking = false, error = if (it.full) it.error else null, aspect = aspect, crop = null,
                durationMs = durationMs, trimStartMs = 0, trimEndMs = minOf(durationMs, MAX_TRIM_MS),
            )
        }
        viewModelScope.launch {
            _state.update { it.copy(checking = true, error = null) }
            if (isVideo) {
                // A long or large video is fine here: it is trimmed and re-encoded before posting.
                val info = withContext(Dispatchers.IO) { uploader.videoInfo(uri) }
                val length = info.durationMs ?: 0
                if (length <= 0) {
                    _state.update { it.copy(checking = false, error = "Couldn't read that video") }
                } else {
                    val w = info.width ?: 9
                    val h = info.height?.takeIf { it > 0 } ?: 16
                    ready(w.toFloat() / h, length)
                }
            } else {
                stories.checkMedia(uri, false)
                    .onSuccess { ready(storyMedia.imageAspect(uri) ?: (9f / 16f), 0) }
                    .onFailure { e -> _state.update { it.copy(checking = false, error = e.message) } }
            }
        }
    }

    /** Back to the camera, dropping what was picked. */
    fun discard() = _state.update { it.copy(media = null, caption = "", crop = null, error = if (it.full) it.error else null) }

    fun trim(startMs: Long, endMs: Long) = _state.update { it.copy(trimStartMs = startMs, trimEndMs = endMs) }

    fun crop(rect: CropRect?) = _state.update { it.copy(crop = rect) }

    fun cameraFailed(message: String) = _state.update { it.copy(error = message) }

    fun filter(filter: StoryFilter) = _state.update { it.copy(filter = filter) }

    fun caption(text: String) = _state.update { it.copy(caption = text.take(200)) }

    /** Applies the edits, queues the story for background upload and closes the screen. */
    fun share() {
        val s = _state.value
        val media = s.media ?: return
        if (s.done || s.sharing || s.full) return
        _state.update { it.copy(sharing = true, error = null) }
        viewModelScope.launch {
            try {
                val trimmed = s.isVideo && (s.trimStartMs > 0 || s.trimEndMs < s.durationMs)
                val tooBig = s.isVideo && withContext(Dispatchers.IO) { uploader.size(media) } > StoryLimits.MAX_BYTES
                val edited = s.filter != StoryFilter.ORIGINAL || s.crop != null || trimmed || tooBig
                val output = if (!edited) media else storyMedia.export(media, s.isVideo, s.filter, s.crop, s.trimStartMs, s.trimEndMs)
                stories.checkMedia(output, s.isVideo).getOrThrow()
                uploads.enqueue(ComposeKind.STORY, s.caption, null, null, listOf(output))
                _state.update { it.copy(done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        sharing = false,
                        error = (e as? com.lambrk.android.core.common.AppException)?.message
                            ?: "We couldn't prepare your story. Please try again."
                    )
                }
            }
        }
    }

    private companion object {
        const val MAX_TRIM_MS = StoryLimits.MAX_VIDEO_SECONDS * 1000L
    }
}
