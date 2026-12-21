package com.lambrk.android.core.upload

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lambrk.android.MainActivity
import com.lambrk.android.core.common.AppException
import com.lambrk.android.core.common.toAppException
import com.lambrk.android.data.repository.StoryRepository
import com.lambrk.android.domain.model.VideoDetails
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.ui.navigation.ComposeKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** One item being published right now (or waiting its turn). */
data class ActiveUpload(val draftId: String, val label: String, val progress: Float, val preparing: Boolean)

sealed interface UploadEvent {
    /** [thumbnail] is the published photo (a URL), if any; [postId] opens the post. */
    data class Published(
        val message: String,
        val thumbnail: String?,
        val postId: String?,
        val isLoopMix: Boolean,
        /** Set for a story: whose viewer to open. */
        val storyUserId: String? = null,
    ) : UploadEvent

    /** The draft is kept; [thumbnail] is its local photo, if any. */
    data class Failed(val message: String, val draftId: String, val thumbnail: Uri?) : UploadEvent
}

/**
 * Publishes in the background so the user can keep using the app: every item is saved as a draft first,
 * uploaded one at a time with real progress (shown in the app and in a notification via [UploadService]),
 * deleted from drafts on success and kept on failure.
 */
@Singleton
class UploadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val drafts: DraftStore,
    private val posts: PostRepository,
    private val stories: StoryRepository,
    private val auth: AuthRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val queue = Channel<String>(Channel.UNLIMITED)

    private val _active = MutableStateFlow<List<ActiveUpload>>(emptyList())
    val active: StateFlow<List<ActiveUpload>> = _active.asStateFlow()

    private val _events = MutableSharedFlow<UploadEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<UploadEvent> = _events.asSharedFlow()

    /** The signed-in account's drafts. */
    val draftList = combine(drafts.drafts, auth.currentUser) { all, user -> all.filter { it.ownedBy(user?.id) } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private fun Draft.ownedBy(userId: String?) = ownerId == null || ownerId == userId

    init {
        createChannels()
        scope.launch { for (id in queue) process(id) }
    }

    /** Saves the item as a draft (copying its media) and queues it. Returns right away. */
    fun enqueue(
        kind: String,
        caption: String,
        communityId: String?,
        communityName: String?,
        media: List<Uri>,
        video: VideoDetails? = null
    ) {
        val label = labelFor(kind)
        val tempId = "pending-${System.nanoTime()}"
        _active.update { it + ActiveUpload(tempId, label, 0f, preparing = true) }
        startService()
        val ownerId = auth.currentUser.value?.id
        scope.launch {
            val draft = try {
                withContext(Dispatchers.IO) { drafts.create(kind, caption, communityId, communityName, media, ownerId, video) }
            } catch (e: Exception) {
                _active.update { list -> list.filterNot { it.draftId == tempId } }
                _events.emit(UploadEvent.Failed("We couldn't read the selected file. Please choose it again.", "", null))
                return@launch
            }
            _active.update { list -> list.map { if (it.draftId == tempId) it.copy(draftId = draft.id, preparing = false) else it } }
            queue.send(draft.id)
        }
    }

    /** Tries a saved draft again. */
    fun retry(draftId: String) {
        val draft = drafts.get(draftId) ?: return
        if (_active.value.any { it.draftId == draftId }) return
        drafts.save(draft.copy(lastError = null))
        _active.update { it + ActiveUpload(draftId, labelFor(draft.kind), 0f, preparing = false) }
        startService()
        queue.trySend(draftId)
    }

    fun discard(draftId: String) {
        if (_active.value.any { it.draftId == draftId }) return
        drafts.delete(draftId)
    }

    fun thumbnail(draft: Draft): Uri? = drafts.thumbnail(draft)

    private suspend fun process(id: String) {
        val draft = drafts.get(id) ?: run { _active.update { l -> l.filterNot { it.draftId == id } }; return }
        var last = -1
        val onProgress: (Float) -> Unit = { p ->
            val pct = (p * 100).toInt()
            if (pct != last) {
                last = pct
                _active.update { list -> list.map { if (it.draftId == id) it.copy(progress = p) else it } }
            }
        }
        val uris = drafts.uris(draft)
        try {
            if (!draft.ownedBy(auth.currentUser.value?.id)) throw AppException("Switch back to the account that made this to publish it.")
            if (draft.kind == ComposeKind.STORY) {
                val photo = stories.create(uris.first(), draft.caption, onProgress).getOrThrow()
                drafts.delete(id)
                finish(UploadEvent.Published("Your story is live", photo, null, false, auth.currentUser.value?.id), "Story shared")
            } else {
                val post = posts.createPost(
                    draft.caption,
                    draft.communityId,
                    uris,
                    loopMix = draft.kind == ComposeKind.LOOPMIX,
                    onProgress = onProgress,
                    video = draft.video
                ).getOrThrow()
                val photo = post.media.firstOrNull()?.let { it.thumbnailUrl ?: it.url }
                drafts.delete(id)
                val what = if (draft.kind == ComposeKind.LOOPMIX) "LoopMix" else "Post"
                finish(UploadEvent.Published("$what published", photo, post.id, post.isLoopMix), "$what published")
            }
        } catch (e: Exception) {
            val message = e.toAppException().message
            drafts.markFailed(id, message)
            finish(UploadEvent.Failed(message, id, drafts.get(id)?.let { drafts.thumbnail(it) }), "Upload failed, saved to drafts")
        } finally {
            _active.update { list -> list.filterNot { it.draftId == id } }
        }
    }

    private suspend fun finish(event: UploadEvent, notificationText: String) {
        _events.emit(event)
        notifyResult(notificationText, failed = event is UploadEvent.Failed)
    }

    private fun labelFor(kind: String) = when (kind) {
        ComposeKind.STORY -> "story"
        ComposeKind.LOOPMIX -> "LoopMix"
        ComposeKind.VIDEO -> "video"
        else -> "post"
    }

    private fun startService() {
        try {
            ContextCompat.startForegroundService(context, Intent(context, UploadService::class.java))
        } catch (_: Exception) {
            // Not allowed to start a foreground service right now: the upload still runs while the app lives.
        }
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_PROGRESS, "Uploads in progress", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_RESULT, "Upload results", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun notifyResult(text: String, failed: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(if (failed) android.R.drawable.stat_notify_error else android.R.drawable.stat_sys_upload_done)
            .setContentTitle(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(if (failed) NotificationCompat.CATEGORY_ERROR else NotificationCompat.CATEGORY_STATUS)
            .build()
        NotificationManagerCompat.from(context).notify(System.currentTimeMillis().toInt(), n)
    }

    companion object {
        const val CHANNEL_PROGRESS = "uploads_progress"
        const val CHANNEL_RESULT = "uploads_result"
    }
}
