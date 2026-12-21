package com.lambrk.android.data.repository

import com.lambrk.android.core.network.dto.NodeRestrictRequest
import com.lambrk.android.core.network.dto.NodeFeedbackRequest
import com.lambrk.android.domain.model.Restriction
import com.lambrk.android.core.network.dto.NodeJoinAnswerRequest
import android.net.Uri
import com.lambrk.android.core.common.AppException
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.network.api.UserApi
import com.lambrk.android.core.network.dto.NodeUpdateProfileRequest
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.data.mapper.toDomain
import com.lambrk.android.data.remote.CursorPager
import com.lambrk.android.data.remote.toLegacy
import com.lambrk.android.domain.model.PagedList
import com.lambrk.android.domain.model.PrivacySettings
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.UserRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Public profiles and follows come from the Node backend (/api/users).
 * Friend requests don't exist there yet and fail with a clear message.
 */
@Singleton
class UserRepositoryImpl @Inject constructor(
    private val userApi: UserApi,
    private val session: SessionManager,
    private val uploader: com.lambrk.android.data.remote.UriUploader,
) : UserRepository {

    private val pager = CursorPager()

    override suspend fun byUsername(username: String) = safeCall {
        val profile = userApi.profile(username).require().user
        val dto = profile.toLegacy()
        if (session.currentUser?.id == dto.id) session.updateUser(dto)
        dto.toDomain().copy(hasStory = profile.hasStory, storyUnseen = profile.storyUnseen)
    }

    override suspend fun places(query: String) = safeCall {
        userApi.places(query).require().places.map { it.description }
    }

    override suspend fun updateProfile(
        displayName: String,
        bio: String?,
        location: String?,
        website: String?,
        avatar: Uri?,
        header: Uri?,
        username: String?,
    ): Result<User> = safeCall {
        var dto = userApi.updateMe(NodeUpdateProfileRequest(displayName, bio, location, website, username)).require().user.toLegacy()
        // New photos are uploaded after the text; each answer carries the latest profile.
        if (avatar != null) dto = userApi.uploadAvatar(uploader.part("image", avatar)).require().user.toLegacy()
        if (header != null) dto = userApi.uploadCover(uploader.part("image", header)).require().user.toLegacy()
        session.updateUser(dto)
        dto.toDomain()
    }

    override suspend fun setFollowing(userId: String, follow: Boolean): Result<Unit> = safeCall {
        (if (follow) userApi.follow(userId) else userApi.unfollow(userId)).require()
        Unit
    }

    override suspend fun sendFriendRequest(userId: String): Result<Unit> = unsupported(NO_SOCIAL)
    override suspend fun cancelFriendRequest(userId: String): Result<Unit> = unsupported(NO_SOCIAL)
    override suspend fun respondFriendRequest(userId: String, accept: Boolean): Result<Unit> = unsupported(NO_SOCIAL)
    override suspend fun removeFriend(userId: String): Result<Unit> = unsupported(NO_SOCIAL)

    override suspend fun followers(userId: String, page: Int) = safeCall {
        pager.load(
            "followers:$userId", page,
            { c ->
                userApi.followers(userId, c).require().let { Triple(it.users, it.nextCursor, it.hasMore) }
            }
        ) { it.toLegacy().toDomain() }
    }

    override suspend fun following(userId: String, page: Int) = safeCall {
        pager.load(
            "following:$userId", page,
            { c ->
                userApi.following(userId, c).require().let { Triple(it.users, it.nextCursor, it.hasMore) }
            }
        ) { it.toLegacy().toDomain() }
    }

    override suspend fun friends(userId: String, page: Int) = empty(page)

    override suspend fun privacy(): Result<PrivacySettings> = safeCall {
        userApi.privacy().require().privacy.toDomain()
    }

    override suspend fun updatePrivacy(field: String, value: Boolean): Result<PrivacySettings> = safeCall {
        userApi.updatePrivacy(mapOf(field to value)).require().privacy.toDomain()
    }

    override suspend fun restrict(userId: String, kind: String, on: Boolean): Result<Unit> = safeCall {
        userApi.restrict(userId, NodeRestrictRequest(kind, on))
        Unit
    }

    override suspend fun report(userId: String, reason: String): Result<Unit> = safeCall {
        userApi.report(userId, mapOf("reason" to reason))
        Unit
    }

    override suspend fun restrictions() = safeCall {
        userApi.restrictions().require().restrictions.map { Restriction(it.kind, it.user.toLegacy().toDomain()) }
    }

    override suspend fun postFeedback(postId: String, kind: String): Result<Unit> = safeCall {
        userApi.postFeedback(postId, NodeFeedbackRequest(kind))
        Unit
    }

    override suspend fun followRequests(): Result<List<User>> = safeCall {
        userApi.followRequests().require().users.map { it.toLegacy().toDomain() }
    }

    override suspend fun answerFollowRequest(userId: String, approve: Boolean): Result<Unit> = safeCall {
        userApi.answerFollowRequest(userId, NodeJoinAnswerRequest(approve))
        Unit
    }

    override suspend fun deleteAccount(): Result<Unit> = unsupported("Deleting your account isn't available yet")

    private fun empty(page: Int): Result<PagedList<User>> = Result.success(PagedList(emptyList(), page, isLast = true))

    private fun <T> unsupported(message: String): Result<T> = Result.failure(AppException(message))

    private companion object {
        const val NO_SOCIAL = "Friends aren't available yet"
    }
}
