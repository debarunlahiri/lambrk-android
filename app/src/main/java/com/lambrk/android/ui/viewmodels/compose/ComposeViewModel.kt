package com.lambrk.android.ui.viewmodels.compose

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.domain.model.Community
import com.lambrk.android.domain.model.VideoCategory
import com.lambrk.android.domain.model.VideoDetails
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.CommunityRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.navigation.ComposeKind
import com.lambrk.android.ui.navigation.ComposeRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val MAX_POST_CHARS = 500
const val MAX_TITLE_CHARS = 100

/** Most tags on one video. */
const val MAX_WORDS = 15
private const val MAX_WORD_CHARS = 30

data class PendingMedia(val uri: Uri, val isVideo: Boolean)

data class ComposeState(
    val kind: String = ComposeKind.POST,
    val content: String = "",
    val media: List<PendingMedia> = emptyList(),
    val communities: List<Community> = emptyList(),
    val communityId: String? = null,
    val publishing: Boolean = false,
    val error: String? = null,
    /** True once the post is handed to the background uploader; the screen closes. */
    val queued: Boolean = false,
    // The video upload screen's own fields.
    val videoTitle: String = "",
    /** Null until the server has listed them. */
    val categories: List<VideoCategory>? = null,
    val categoryId: String? = null,
    val tags: List<String> = emptyList(),
    val tagDraft: String = "",
) {
    val remaining get() = MAX_POST_CHARS - content.length

    /** A post holds up to ten photos and videos; a LoopMix is a single clip. */
    val isFull get() = media.size >= if (kind == ComposeKind.LOOPMIX) 1 else 10
    val isVideoKind get() = kind == ComposeKind.LOOPMIX || kind == ComposeKind.VIDEO
    val canPublish
        get() = !publishing && remaining >= 0 &&
            (if (isVideoKind) media.any { it.isVideo } else content.isNotBlank() || media.isNotEmpty()) &&
            (kind != ComposeKind.VIDEO || videoTitle.isNotBlank())
    val title
        get() = when (kind) {
            ComposeKind.LOOPMIX -> "New LoopMix"
            ComposeKind.VIDEO -> "Upload video"
            else -> "Create post"
        }
    val placeholder
        get() = when (kind) {
            ComposeKind.LOOPMIX -> "Add a caption for your LoopMix…"
            ComposeKind.VIDEO -> "Describe your video…"
            else -> "What's on your mind? Share your thoughts, ideas, or moments..."
        }
}

@HiltViewModel
class ComposeViewModel @Inject constructor(
    private val uploads: com.lambrk.android.core.upload.UploadManager,
    private val communityRepository: CommunityRepository,
    private val postRepository: PostRepository,
    authRepository: AuthRepository,
    savedStateHandle: SavedStateHandle,
) : BaseViewModel(authRepository) {

    private val route = savedStateHandle.toRoute<ComposeRoute>()
    private val _state = MutableStateFlow(ComposeState(kind = route.kind, communityId = route.communityId))
    val state: StateFlow<ComposeState> = _state.asStateFlow()

    init {
        if (route.kind == ComposeKind.VIDEO) loadCategories()
        viewModelScope.launch {
            communityRepository.mySubscriptions().onSuccess { list -> _state.update { it.copy(communities = list) } }
        }
    }

    fun loadCategories() {
        if (!_state.value.categories.isNullOrEmpty()) return
        _state.update { it.copy(categories = null) }
        viewModelScope.launch {
            val found = postRepository.videoCategories()
            found.onFailure { message(it.message ?: "Couldn't load categories") }
            _state.update { it.copy(categories = found.getOrDefault(emptyList())) }
        }
    }

    fun onTitle(v: String) = _state.update { it.copy(videoTitle = v.take(MAX_TITLE_CHARS)) }
    fun selectCategory(id: String) = _state.update { it.copy(categoryId = id) }
    fun onTagDraft(v: String) {
        _state.update { it.copy(tagDraft = v) }
        if (v.contains(',')) addTags()
    }

    fun addTags() = _state.update { it.copy(tags = joined(it.tags, it.tagDraft.split(',')), tagDraft = "") }
    fun removeTag(word: String) = _state.update { it.copy(tags = it.tags - word) }

    private fun joined(old: List<String>, typed: List<String>) =
        (old + typed.map { it.trim().trimStart('#').take(MAX_WORD_CHARS) }.filter { it.isNotEmpty() }).distinct().take(MAX_WORDS)

    fun onContent(v: String) = _state.update { it.copy(content = v, error = null) }
    fun selectCommunity(id: String?) = _state.update { it.copy(communityId = id) }
    fun removeMedia(i: Int) = _state.update { it.copy(media = it.media.filterIndexed { idx, _ -> idx != i }) }

    /** LoopMix holds exactly one clip: picking again replaces it. */
    fun replaceVideo(uri: Uri) = _state.update { it.copy(media = listOf(PendingMedia(uri, true)), error = null) }

    fun addMedia(picked: List<PendingMedia>) = _state.update { s ->
        s.copy(media = (s.media + picked).distinctBy { it.uri }.take(10), error = null)
    }

    /** Hands the post to the background uploader and closes right away; progress and result show app-wide. */
    fun publish() {
        val s = _state.value
        if (!s.canPublish) return
        val community = s.communities.firstOrNull { it.id == s.communityId }?.name
        // A tag still being typed counts too.
        addTags()
        val details = _state.value.takeIf { it.kind == ComposeKind.VIDEO }
            ?.let { VideoDetails(it.videoTitle.trim(), it.categoryId, it.tags) }
        uploads.enqueue(s.kind, s.content.trim(), s.communityId, community, s.media.map { it.uri }, details)
        _state.update { it.copy(queued = true) }
    }
}
