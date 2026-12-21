package com.lambrk.android.data.repository

import com.lambrk.android.core.datastore.SessionManager
import android.net.Uri
import com.lambrk.android.core.common.AppException
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.database.entity.CachedPostEntity
import com.lambrk.android.core.database.dao.PostDao
import com.lambrk.android.core.network.api.BookmarkApi
import com.lambrk.android.core.network.api.PostApi
import com.lambrk.android.core.network.api.ReportApi
import com.lambrk.android.core.network.dto.NodeReportRequest
import com.lambrk.android.core.network.api.VoteApi
import com.lambrk.android.core.network.dto.NodeFeedDto
import com.lambrk.android.core.network.dto.NodePostVoteRequest
import com.lambrk.android.core.network.dto.NodeSaveRequest
import com.lambrk.android.core.network.dto.PostDto
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.data.mapper.toDomain
import com.lambrk.android.core.network.dto.NodeWatchRequest
import com.lambrk.android.data.remote.CursorPager
import com.lambrk.android.data.remote.UriUploader
import com.lambrk.android.data.remote.toLegacy
import com.lambrk.android.domain.model.FeedType
import com.lambrk.android.domain.model.PagedList
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.domain.repository.PostRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val MAX_VIDEO_BYTES = 100L * 1024 * 1024
private const val MENTION_PAGES = 4
private const val MAX_MEDIA = 10

/** Posts published from this phone, kept at the top of the home feeds for a day. Cleared with the cache on sign-out. */
private const val PINNED_KEY = "pinned"
private const val PINNED_MS = 24L * 60 * 60 * 1000

@Singleton
class PostRepositoryImpl @Inject constructor(
    private val postApi: PostApi,
    private val voteApi: VoteApi,
    private val bookmarkApi: BookmarkApi,
    private val reportApi: ReportApi,
    private val uploader: UriUploader,
    private val postDao: PostDao,
    private val videoApi: com.lambrk.android.core.network.api.VideoApi,
    private val json: Json,
    private val session: SessionManager,
) : PostRepository {

    private val pager = CursorPager()

    // ─── Offline-first feeds ───

    override fun observeFeed(type: FeedType): Flow<List<Post>> =
        postDao.observeFeed(type.key).map { rows -> rows.mapNotNull { decode(it.json)?.toDomain() } }

    override suspend fun refreshFeed(type: FeedType) = safeCall {
        val feed = when (type) {
            FeedType.BEST -> postApi.feed(sort = "hot", limit = 30)
            FeedType.HOT -> postApi.trending(timeframe = "week", limit = 30)
            FeedType.NEW, FeedType.FOLLOWING -> postApi.feed(sort = "new", limit = 30)
            FeedType.TOP -> postApi.feed(sort = "top", limit = 30)
        }.require()
        // Only the default feed keeps your own fresh posts in sight; Hot, New and Top show their true order.
        val fromServer = feed.posts.map { it.toLegacy() }
        val posts = if (type == FeedType.BEST) withOwnPostsFirst(fromServer) else fromServer
        postDao.replaceFeed(type.key, posts.mapIndexed { i, p -> p.toEntity(type.key, i) })
    }

    // ─── Single post ───

    override suspend fun summary(id: String) = safeCall { postApi.summary(id).require().summary }

    override suspend fun getPost(id: String) = safeCall {
        postApi.get(id).require().post.toLegacy().toDomain()
    }.onFailure { if ((it as? AppException)?.status == 404) postDao.deletePost(id) }

    /**
     * A Node post is words alone, or one photo/GIF, or one video (sent with its first frame as the cover image).
     * The community is optional.
     */
    override suspend fun upNext(postId: String, offset: Int) = safeCall {
        val found = videoApi.related(postId, offset).require()
        PagedList(found.posts.map { it.toLegacy().toDomain() }, offset, !found.hasMore)
    }

    override suspend fun videoCategories() = safeCall {
        postApi.categories().require().categories.map { com.lambrk.android.domain.model.VideoCategory(it.id, it.name) }
    }

    override suspend fun createPost(
        content: String,
        communityId: String?,
        media: List<Uri>,
        loopMix: Boolean,
        onProgress: ((Float) -> Unit)?,
        video: com.lambrk.android.domain.model.VideoDetails?
    ) = safeCall {
        val details = video
        // The first file is the post's main one; up to nine more follow it in order.
        val files = media.filter { uri -> uploader.mimeType(uri).orEmpty().let { it.startsWith("image/") || it.startsWith("video/") } }
            .take(MAX_MEDIA)
        val first = files.firstOrNull()
        // Words alone make a post; a file that was picked but can't be posted is never silently dropped.
        if (first == null && (media.isNotEmpty() || content.isBlank())) throw AppException("Add some text, a photo, GIF or video to post.")
        fun isVideo(uri: Uri) = uploader.mimeType(uri)?.startsWith("video/") == true
        val video = first?.takeIf { isVideo(it) }
        val image = first?.takeIf { !isVideo(it) }
        if (loopMix && video == null) throw AppException("A LoopMix needs a video.")
        val rest = if (loopMix) emptyList() else files.drop(1)
        if (files.any { isVideo(it) && uploader.size(it) > MAX_VIDEO_BYTES }) {
            throw AppException("That video is too big. Pick one under 100 MB.")
        }

        val text = "text/plain".toMediaType()
        val caption = content.trim()
        val info = video?.let { withContext(Dispatchers.IO) { uploader.videoInfo(it) } }
        // Progress counts the files themselves (the cover frames are tiny).
        val total = files.sumOf { uploader.size(it).coerceAtLeast(0L) }.coerceAtLeast(1L)
        var sent = 0L
        val counter: ((Long) -> Unit)? = onProgress?.let { cb ->
            { n -> sent += n; cb((sent.toFloat() / total).coerceIn(0f, 1f)) }
        }

        fun cover(name: String, fileName: String, jpeg: ByteArray) =
            MultipartBody.Part.createFormData(name, fileName, jpeg.toRequestBody("image/jpeg".toMediaType()))

        val imagePart = when {
            video != null -> info?.coverJpeg?.let { cover("image", "cover.jpg", it) }
            else -> image?.let { uploader.part("image", it, counter) }
        }
        val extras = withContext(Dispatchers.IO) {
            rest.flatMapIndexed { index, uri ->
                listOfNotNull(
                    uploader.part("extras", uri, counter),
                    if (isVideo(uri)) uploader.videoInfo(uri).coverJpeg?.let { cover("covers", "$index.jpg", it) } else null,
                )
            }
        }
        val created = postApi.create(
            image = imagePart,
            video = video?.let { uploader.part("video", it, counter) },
            extras = extras,
            altText = (caption.ifBlank { details?.title?.ifBlank { null } ?: if (video != null) "Video" else "Image" }).take(500)
                .toRequestBody(text),
            communityId = communityId?.takeIf { it.isNotBlank() }?.toRequestBody(text),
            caption = caption.takeIf { it.isNotEmpty() }?.toRequestBody(text),
            isLoopMix = if (loopMix) "true".toRequestBody(text) else null,
            width = info?.width?.toString()?.toRequestBody(text),
            height = info?.height?.toString()?.toRequestBody(text),
            durationMs = info?.durationMs?.toString()?.toRequestBody(text),
            title = details?.title?.ifBlank { null }?.toRequestBody(text),
            categoryId = details?.categoryId?.toRequestBody(text),
            tags = details?.tags?.takeIf { it.isNotEmpty() }?.joinToString(",")?.toRequestBody(text),
        ).require().post.toLegacy()
        // Show it at the top of every home tab immediately (LoopMix clips live in their own tab).
        if (!loopMix) {
            val tops = FeedType.entries.map { created.toEntity(it.key, (postDao.minPosition(it.key) ?: 0) - 1) }
            postDao.insertAll(tops + created.toEntity(PINNED_KEY, 0))
        }
        created.toDomain()
    }

    override suspend fun report(postId: String, reason: String) = safeCall {
        reportApi.report(NodeReportRequest(postId, reason.take(500)))
        Unit
    }

    override suspend fun deletePost(id: String) = safeCall {
        postApi.delete(id)
        postDao.deletePost(id)
    }

    override suspend fun vote(post: Post, vote: Vote) = safeCall {
        if (vote == Vote.NONE) return@safeCall post
        val updated = applyVote(post, vote)
        updateCached(post.id) { dto ->
            dto.copy(
                userVote = updated.userVote.toWire(),
                likeCount = updated.likeCount,
                dislikeCount = updated.dislikeCount,
            )
        }
        try {
            // The backend toggles: sending the current vote again removes it, same as applyVote.
            voteApi.votePost(NodePostVoteRequest(post.id, if (vote == Vote.LIKE) "upvote" else "downvote"))
        } catch (e: Throwable) {
            updateCached(post.id) {
                it.copy(userVote = post.userVote.toWire(), likeCount = post.likeCount, dislikeCount = post.dislikeCount)
            }
            throw e
        }
        updated
    }

    override suspend fun setBookmarked(post: Post, bookmarked: Boolean) = safeCall {
        // POST /api/saved toggles; call again if the server ended up in the other state.
        var saved = bookmarkApi.toggle(NodeSaveRequest(post.id)).require().isSaved
        if (saved != bookmarked) saved = bookmarkApi.toggle(NodeSaveRequest(post.id)).require().isSaved
        updateCached(post.id) { it.copy(userSaved = saved) }
        post.copy(isBookmarked = saved)
    }

    // ─── Paged lists ───

    override suspend fun bookmarks(page: Int) = safeCall {
        pager.load("saved", page, { c -> bookmarkApi.list(cursor = c).require().triple() }) {
            it.toLegacy().toDomain().copy(isBookmarked = true)
        }
    }

    override suspend fun communityPosts(communityId: String, page: Int) = safeCall {
        pager.load(
            "community:$communityId", page,
            { c ->
                postApi.feed(sort = "new", communityId = communityId, cursor = c).require().triple()
            }
        ) { it.toLegacy().toDomain() }
    }

    override suspend fun userPosts(userId: String, page: Int) = safeCall {
        pager.load(
            "user:$userId", page,
            { c ->
                postApi.feed(sort = "new", authorId = userId, cursor = c).require().triple()
            }
        ) { it.toLegacy().toDomain() }
    }

    override suspend fun userLoopMixes(userId: String, page: Int) = safeCall {
        pager.load(
            "user-loopmix:$userId", page,
            { c ->
                postApi.feed(sort = "new", authorId = userId, cursor = c, loopMix = "true").require().triple()
            }
        ) { it.toLegacy().toDomain() }
    }

    /** The server has no mentions endpoint, so this scans the newest posts and LoopMix clips. */
    override suspend fun mentions(username: String) = safeCall {
        val mention = Regex("(?<![A-Za-z0-9_])@${Regex.escape(username)}(?![A-Za-z0-9_])", RegexOption.IGNORE_CASE)
        val found = mutableListOf<Post>()
        for (loopMix in listOf<String?>(null, "true")) {
            var cursor: String? = null
            var pages = 0
            do {
                val feed = postApi.feed(sort = "new", cursor = cursor, limit = 50, loopMix = loopMix).require()
                found += feed.posts.map { it.toLegacy().toDomain() }.filter { mention.containsMatchIn(it.content) }
                cursor = feed.nextCursor
            } while (feed.hasMore && cursor != null && ++pages < MENTION_PAGES)
        }
        found.distinctBy { it.id }.sortedByDescending { it.createdAt }
    }

    /**
     * LoopMix tab: LoopMix clips only (regular feeds never include them, the server excludes them).
     * type: "ALL" = For you (hot), "NEW" = Latest.
     */
    override suspend fun mediaPosts(type: String, page: Int): Result<PagedList<Post>> = safeCall {
        val sort = if (type.equals("NEW", ignoreCase = true)) "new" else "hot"
        pager.load(
            "loopmix:$sort", page,
            { c ->
                postApi.feed(sort = sort, cursor = c, loopMix = "true").require().triple()
            }
        ) { it.toLegacy().toDomain() }
    }

    override suspend fun related(postId: String) = safeCall {
        val community = postApi.get(postId).require().post.community?.id
        postApi.feed(sort = "hot", communityId = community, limit = 8).require().posts
            .filter { it.id != postId }
            .take(6)
            .map { it.toLegacy().toDomain() }
    }

    /** No view tracking on the Node backend. */
    override suspend fun recordView(postId: String) = Unit

    // Both only feed the ranking, so a failure is not worth telling anyone about.
    override suspend fun recordWatch(postId: String, watchedMs: Long, durationMs: Long?) {
        safeCall { postApi.watch(postId, NodeWatchRequest(watchedMs, durationMs)) }
    }

    override suspend fun notInterested(postId: String) {
        safeCall { postApi.notInterested(postId) }
    }

    // ─── Helpers ───

    /**
     * The server ranks Best, so a fresh post could drop out of sight on the next refresh.
     * Only the signed-in account's own are kept up, and only while the server still has them.
     */
    private suspend fun withOwnPostsFirst(feed: List<PostDto>): List<PostDto> {
        val me = session.currentUser?.id ?: return feed
        val since = System.currentTimeMillis() - PINNED_MS
        val fromServer = feed.associateBy { it.id }
        val pinned = postDao.newestCached(PINNED_KEY)
            .filter { it.cachedAt >= since }
            .mapNotNull { row -> decode(row.json)?.takeIf { it.author.id == me } }
        val own = mutableListOf<PostDto>()
        for (post in pinned) {
            val current = fromServer[post.id]
            if (current != null) {
                own += current
                continue
            }
            // Not in this page of the feed: ask whether it still exists before showing the saved copy.
            safeCall { postApi.get(post.id).require().post.toLegacy() }
                .onSuccess { own += it }
                .onFailure { if ((it as? AppException)?.status == 404) postDao.deletePost(post.id) else own += post }
        }
        val ownIds = own.mapTo(HashSet()) { it.id }
        return own + feed.filterNot { it.id in ownIds }
    }

    private fun NodeFeedDto.triple() = Triple(posts, nextCursor, hasMore)

    private fun Vote.toWire(): String? = when (this) {
        Vote.LIKE -> "UPVOTE"
        Vote.DISLIKE -> "DOWNVOTE"
        Vote.NONE -> null
    }

    private fun PostDto.toEntity(feedKey: String, position: Int) =
        CachedPostEntity(feedKey = feedKey, postId = id, position = position, json = json.encodeToString(PostDto.serializer(), this))

    private fun decode(raw: String): PostDto? = runCatching { json.decodeFromString(PostDto.serializer(), raw) }.getOrNull()

    private suspend fun updateCached(postId: String, transform: (PostDto) -> PostDto) {
        val rows = postDao.findAll(postId)
        if (rows.isEmpty()) return
        postDao.insertAll(
            rows.mapNotNull { row ->
                decode(row.json)?.let { row.copy(json = json.encodeToString(PostDto.serializer(), transform(it))) }
            },
        )
    }

    companion object {
        /** Toggle semantics: voting the same way again clears the vote. */
        fun applyVote(post: Post, vote: Vote): Post {
            var likes = post.likeCount
            var dislikes = post.dislikeCount
            when (post.userVote) {
                Vote.LIKE -> likes--
                Vote.DISLIKE -> dislikes--
                Vote.NONE -> Unit
            }
            val newVote = if (post.userVote == vote) Vote.NONE else vote
            when (newVote) {
                Vote.LIKE -> likes++
                Vote.DISLIKE -> dislikes++
                Vote.NONE -> Unit
            }
            return post.copy(userVote = newVote, likeCount = likes.coerceAtLeast(0), dislikeCount = dislikes.coerceAtLeast(0))
        }
    }
}
