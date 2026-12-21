package com.lambrk.android.core.upload

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.lambrk.android.domain.model.VideoDetails
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class DraftMedia(val file: String, val isVideo: Boolean)

/**
 * Something the user is publishing. It is saved the moment they tap Publish (media copied into the app's
 * own storage) and removed only after the server accepted it, so a failed or interrupted upload is still here.
 */
@Serializable
data class Draft(
    val id: String,
    /** post, loopmix, video or story (see ComposeKind). */
    val kind: String,
    val caption: String = "",
    val communityId: String? = null,
    val communityName: String? = null,
    val media: List<DraftMedia> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val lastError: String? = null,
    /** User who made it; null for drafts saved before multiple accounts. */
    val ownerId: String? = null,
    /** Title, category and tags from the video upload screen. */
    val video: VideoDetails? = null,
)

@Singleton
class DraftStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val root = File(context.filesDir, "drafts").apply { mkdirs() }
    private val _drafts = MutableStateFlow(loadAll())
    val drafts: StateFlow<List<Draft>> = _drafts.asStateFlow()

    private fun dir(id: String) = File(root, id)

    private fun loadAll(): List<Draft> = root.listFiles().orEmpty()
        .mapNotNull { d -> runCatching { json.decodeFromString<Draft>(File(d, "draft.json").readText()) }.getOrNull() }
        .sortedByDescending { it.createdAt }

    fun get(id: String): Draft? = _drafts.value.firstOrNull { it.id == id }

    /** Copies the picked files next to the draft so they stay readable (picker permissions expire). */
    fun create(
        kind: String,
        caption: String,
        communityId: String?,
        communityName: String?,
        uris: List<Uri>,
        ownerId: String?,
        video: VideoDetails? = null
    ): Draft {
        val id = UUID.randomUUID().toString()
        val d = dir(id).apply { mkdirs() }
        val media = uris.mapIndexed { i, uri ->
            val mime = context.contentResolver.getType(uri).orEmpty()
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: if (mime.startsWith("video/")) "mp4" else "jpg"
            val name = "$i.$ext"
            context.contentResolver.openInputStream(uri)?.use { input -> File(d, name).outputStream().use { input.copyTo(it) } }
                ?: throw com.lambrk.android.core.common.AppException("We couldn't read the selected file. Please choose it again.")
            DraftMedia(name, mime.startsWith("video/"))
        }
        val draft = Draft(id, kind, caption, communityId, communityName, media, ownerId = ownerId, video = video)
        save(draft)
        return draft
    }

    fun save(draft: Draft) {
        File(dir(draft.id), "draft.json").writeText(json.encodeToString(Draft.serializer(), draft))
        _drafts.update { list -> (list.filterNot { it.id == draft.id } + draft).sortedByDescending { it.createdAt } }
    }

    fun markFailed(id: String, error: String) = get(id)?.let { save(it.copy(lastError = error)) }

    fun delete(id: String) {
        dir(id).deleteRecursively()
        _drafts.update { list -> list.filterNot { it.id == id } }
    }

    fun uris(draft: Draft): List<Uri> = draft.media.map { Uri.fromFile(File(dir(draft.id), it.file)) }

    /** First photo (or null for video-only drafts), for thumbnails. */
    fun thumbnail(draft: Draft): Uri? = draft.media.firstOrNull { !it.isVideo }?.let { Uri.fromFile(File(dir(draft.id), it.file)) }
}
