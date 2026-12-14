package com.lambrk.android.data.repository

import com.lambrk.android.core.common.AppException
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.database.dao.SearchDao
import com.lambrk.android.core.database.entity.RecentSearchEntity
import com.lambrk.android.core.network.api.CommunityApi
import com.lambrk.android.core.network.api.SearchApi
import com.lambrk.android.core.network.dto.NodeSearchDto
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.data.mapper.toDomain
import com.lambrk.android.data.remote.toLegacy
import com.lambrk.android.domain.model.SearchResults
import com.lambrk.android.domain.repository.SearchRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** People, posts, LoopMix and comments come from /api/search; communities from their own endpoint. */
@Singleton
class SearchRepositoryImpl @Inject constructor(
    private val searchApi: SearchApi,
    private val communityApi: CommunityApi,
    private val dao: SearchDao,
) : SearchRepository {

    override val recentSearches: Flow<List<String>> = dao.observeRecent().map { list -> list.map { it.query } }

    override suspend fun search(query: String, type: String, remember: Boolean) = safeCall {
        val q = query.trim()
        if (q.isEmpty()) throw AppException("Type something to search")
        if (remember) dao.upsert(RecentSearchEntity(q))
        val communities = if (type == "all" || type == "communities") {
            communityApi.list(search = q, limit = 20).require().communities.map { it.toLegacy().toDomain() }
        } else {
            emptyList()
        }
        val found = if (type != "communities") searchApi.search(q, type).require() else NodeSearchDto()
        SearchResults(
            posts = found.posts.map { it.toLegacy().toDomain() },
            users = found.users.map { it.toLegacy().toDomain() },
            communities = communities,
            comments = found.comments.map { it.toLegacy().toDomain() },
        )
    }

    override suspend fun suggestions(query: String) = safeCall {
        if (query.isBlank()) return@safeCall emptyList()
        communityApi.list(search = query.trim(), limit = 6).require().communities.map { it.name }
    }

    override suspend fun removeRecent(query: String) = dao.delete(query)

    override suspend fun clearRecent() = dao.clear()
}
