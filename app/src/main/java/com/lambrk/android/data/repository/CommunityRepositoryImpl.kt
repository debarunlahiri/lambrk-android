package com.lambrk.android.data.repository

import android.net.Uri
import com.lambrk.android.core.common.AppException
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.CommentApi
import com.lambrk.android.core.network.api.CommunityApi
import com.lambrk.android.core.network.api.VoteApi
import com.lambrk.android.core.network.dto.NodeCommunitiesDto
import com.lambrk.android.core.network.dto.NodeCreateCommentRequest
import com.lambrk.android.core.network.dto.NodeCreateCommunityRequest
import com.lambrk.android.core.network.dto.NodeUpdateCommunityRequest
import com.lambrk.android.core.network.dto.NodeVoteRequest
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.data.mapper.toDomain
import com.lambrk.android.data.remote.CursorPager
import com.lambrk.android.data.remote.toLegacy
import com.lambrk.android.data.remote.toThreaded
import com.lambrk.android.domain.model.Category
import com.lambrk.android.domain.model.Comment
import com.lambrk.android.domain.model.Community
import com.lambrk.android.domain.model.PagedList
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.domain.repository.CommentRepository
import com.lambrk.android.domain.repository.CommunityRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommunityRepositoryImpl @Inject constructor(
    private val api: CommunityApi,
    private val uploader: com.lambrk.android.data.remote.UriUploader,
) : CommunityRepository {

    private val pager = CursorPager()

    override suspend fun trending(page: Int) = list("popular", page)

    override suspend fun all(page: Int) = list("new", page)

    override suspend fun search(query: String) = safeCall {
        api.list(search = query.trim(), limit = 20).require().communities.map { it.toLegacy().toDomain() }
    }

    override suspend fun byName(name: String) = safeCall {
        api.byName(name).require().community.toLegacy().toDomain()
    }

    /** Images are uploaded afterwards with [uploadImages]; the backend has no categories. */
    override suspend fun create(
        name: String,
        title: String,
        description: String,
        sidebarText: String,
        isPublic: Boolean,
        isRestricted: Boolean,
        isOver18: Boolean,
        categoryIds: List<String>,
        icon: Uri?,
        banner: Uri?,
    ) = safeCall {
        api.create(
            NodeCreateCommunityRequest(
                name = name.trim(),
                displayName = title.trim().ifBlank { name.trim() },
                description = description.trim().ifBlank { null },
                isPublic = isPublic,
                rules = sidebarText.trim().ifBlank { null },
                isRestricted = isRestricted,
                isOver18 = isOver18,
            ),
        ).require().community.toLegacy().toDomain()
    }

    override suspend fun update(
        communityId: String,
        title: String,
        description: String,
        sidebarText: String,
        isPublic: Boolean,
        isRestricted: Boolean,
        isOver18: Boolean,
    ) = safeCall {
        val request = NodeUpdateCommunityRequest(title.trim(), description.trim(), sidebarText.trim(), isPublic, isRestricted, isOver18)
        api.update(communityId, request).require().community.toLegacy().toDomain()
    }

    override suspend fun uploadImages(communityId: String, icon: Uri?, banner: Uri?) = safeCall {
        if (icon != null) api.uploadIcon(communityId, uploader.part("image", icon)).require()
        if (banner != null) api.uploadBanner(communityId, uploader.part("image", banner)).require()
        Unit
    }

    override suspend fun setSubscribed(communityId: String, subscribed: Boolean): Result<Unit> = safeCall {
        if (subscribed) api.join(communityId) else api.leave(communityId)
        Unit
    }

    /** Posting doesn't require membership, so offer every community. */
    override suspend fun mySubscriptions() = safeCall {
        api.list(sort = "popular", limit = 100).require().communities.map { it.toLegacy().toDomain() }
    }

    override suspend fun ownedCommunities() = safeCall {
        api.list(sort = "new", owned = true, limit = 100).require().communities.map { it.toLegacy().toDomain() }
    }

    override suspend fun categories(): Result<List<Category>> = Result.success(emptyList())

    private suspend fun list(sort: String, page: Int): Result<PagedList<Community>> = safeCall {
        pager.load("communities:$sort", page, { c -> api.list(sort = sort, cursor = c).require().triple() }) {
            it.toLegacy().toDomain()
        }
    }

    private fun NodeCommunitiesDto.triple() = Triple(communities, nextCursor, hasMore)
}

@Singleton
class CommentRepositoryImpl @Inject constructor(
    private val api: CommentApi,
    private val voteApi: VoteApi,
) : CommentRepository {

    private val pager = CursorPager()

    override suspend fun comments(postId: String, page: Int, sort: String): Result<PagedList<Comment>> = safeCall {
        // Fetch a page of the flat list, then nest replies under their parent.
        pager.load(
            "comments:$postId:$sort", page,
            { c ->
                val res = api.list(postId, cursor = c, sort = sort).require()
                Triple(listOf(res.comments), res.nextCursor, res.hasMore)
            }
        ) { it }.let { paged ->
            PagedList(paged.items.flatten().toThreaded().map { it.toDomain() }, paged.page, paged.isLast)
        }
    }

    override suspend fun create(postId: String, content: String, parentId: String?) = safeCall {
        api.create(NodeCreateCommentRequest(postId, content.trim(), parentId)).require().comment.toLegacy().toDomain()
    }

    override suspend fun vote(commentId: String, vote: Vote) = safeCall {
        if (vote == Vote.NONE) return@safeCall
        voteApi.voteComment(commentId, NodeVoteRequest(if (vote == Vote.LIKE) "upvote" else "downvote"))
        Unit
    }

    override suspend fun delete(commentId: String): Result<Unit> =
        Result.failure(AppException("Deleting comments isn't available yet"))
}
