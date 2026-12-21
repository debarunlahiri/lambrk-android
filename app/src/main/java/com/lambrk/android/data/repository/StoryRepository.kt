package com.lambrk.android.data.repository

import android.net.Uri
import com.lambrk.android.core.common.AppException
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.StoryApi
import com.lambrk.android.core.network.dto.*
import com.lambrk.android.data.remote.UriUploader
import com.lambrk.android.data.remote.absoluteUrl
import com.lambrk.android.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

/** Stories (photo or video that disappears after 24 hours). */
@Singleton
class StoryRepository @Inject constructor(
    private val api: StoryApi,
    private val uploader: UriUploader,
) {
    /** Last tray fetched; the viewer uses it to move on to the next person. */
    @Volatile
    var lastTray: List<StoryTrayItem> = emptyList()
        private set

    private fun NodeStoryUserDto.toAuthor() =
        StoryAuthor(id, username, displayName?.takeIf { it.isNotBlank() } ?: username, absoluteUrl(avatarUrl))

    suspend fun tray() = safeCall {
        api.tray().require().items.map { StoryTrayItem(it.user.toAuthor(), it.storyCount, it.hasUnseen) }
            .also { lastTray = it }
    }

    /** Whose stories were last read, for someone who isn't in the tray. */
    private val authors = java.util.concurrent.ConcurrentHashMap<String, StoryAuthor>()

    fun authorOf(userId: String) = authors[userId]

    /** Who can watch my stories, and my close friends. */
    suspend fun privacy() = safeCall {
        api.settings().require().let { it.audience to it.closeFriends.map { friend -> friend.toAuthor() } }
    }

    suspend fun setAudience(audience: String) = safeCall { api.setAudience(NodeStoryAudienceDto(audience)).require().audience }

    suspend fun setCloseFriend(userId: String, on: Boolean) = safeCall {
        api.setCloseFriend(userId, NodeCloseFriendDto(on))
        Unit
    }

    suspend fun userStories(userId: String) = safeCall {
        api.userStories(userId).require().stories.also { list ->
            list.firstOrNull()?.user?.let { authors[userId] = it.toAuthor() }
        }.map {
            Story(
                it.id,
                absoluteUrl(it.mediaUrl).orEmpty(),
                it.mediaType == "VIDEO",
                it.caption,
                it.durationMs,
                it.createdAt,
                it.seen,
                it.viewCount
            )
        }
    }

    /** Returns the photo URL for a snackbar thumbnail (null for videos). */
    suspend fun create(media: Uri, caption: String, onProgress: ((Float) -> Unit)? = null) = safeCall {
        val mime = uploader.mimeType(media).orEmpty()
        val isVideo = mime.startsWith("video/")
        if (!isVideo && !mime.startsWith("image/")) throw AppException("Pick a photo or a video.")
        checkSize(media)
        val text = "text/plain".toMediaType()
        val durationMs = if (isVideo) withContext(Dispatchers.IO) { uploader.videoInfo(media).durationMs } else null
        checkDuration(durationMs)
        val total = uploader.size(media).coerceAtLeast(1L)
        var sent = 0L
        val counter: ((Long) -> Unit)? = onProgress?.let { cb -> { n -> sent += n; cb((sent.toFloat() / total).coerceIn(0f, 1f)) } }
        val created = api.create(
            image = if (!isVideo) uploader.part("image", media, counter) else null,
            video = if (isVideo) uploader.part("video", media, counter) else null,
            caption = caption.trim().takeIf { it.isNotEmpty() }?.toRequestBody(text),
            durationMs = durationMs?.toString()?.toRequestBody(text),
        ).require().story
        if (created.mediaType == "VIDEO") null else absoluteUrl(created.mediaUrl)
    }

    /** Checked as soon as media is picked, so nobody writes a caption for something that can't be posted. */
    suspend fun checkMedia(media: Uri, isVideo: Boolean) = safeCall {
        withContext(Dispatchers.IO) {
            checkSize(media)
            if (isVideo) checkDuration(uploader.videoInfo(media).durationMs)
        }
    }

    private fun checkSize(media: Uri) {
        if (uploader.size(media) > StoryLimits.MAX_BYTES) {
            throw AppException("That file is too big. Pick one under ${StoryLimits.MAX_MEGABYTES} MB.")
        }
    }

    private fun checkDuration(durationMs: Long?) {
        if (durationMs != null && durationMs > StoryLimits.MAX_VIDEO_MS) {
            throw AppException("Story videos can be up to ${StoryLimits.MAX_VIDEO_SECONDS} seconds.")
        }
    }

    suspend fun markViewed(id: String) = safeCall { api.markViewed(id).require(); Unit }

    suspend fun viewers(id: String) = safeCall {
        api.viewers(id).require().viewers.map {
            StoryViewer(
                StoryAuthor(
                    it.id,
                    it.username,
                    it.displayName?.takeIf { n -> n.isNotBlank() } ?: it.username,
                    absoluteUrl(it.avatarUrl)), it.viewedAt)
        }
    }

    suspend fun delete(id: String) = safeCall { api.delete(id).require(); Unit }
}
