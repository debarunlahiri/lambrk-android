package com.lambrk.android.data.repository

import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.CommunityApi
import com.lambrk.android.core.network.api.PostApi
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.data.mapper.toDomain
import com.lambrk.android.data.remote.toLegacy
import com.lambrk.android.domain.model.Community
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.repository.DiscoverRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DiscoverRepositoryImpl @Inject constructor(
    private val postApi: PostApi,
    private val communityApi: CommunityApi,
) : DiscoverRepository {

    override suspend fun trendingPosts(): Result<List<Post>> = safeCall {
        postApi.trending(timeframe = "day", limit = 20).require().posts.map { it.toLegacy().toDomain() }
    }

    override suspend fun recommendedPosts(): Result<List<Post>> = safeCall {
        postApi.feed(sort = "top", limit = 20).require().posts.map { it.toLegacy().toDomain() }
    }

    override suspend fun recommendedCommunities(): Result<List<Community>> = safeCall {
        // Picked for this person from what they read and post; the popular ones when that isn't available.
        val picked = runCatching { communityApi.recommended(limit = 12).require().communities }.getOrDefault(emptyList())
        (picked.ifEmpty { communityApi.list(sort = "popular", limit = 12).require().communities }).map { it.toLegacy().toDomain() }
    }

    override suspend fun discoverFeed(): Result<List<Post>> = safeCall {
        postApi.feed(sort = "hot", limit = 30).require().posts.map { it.toLegacy().toDomain() }
    }
}
