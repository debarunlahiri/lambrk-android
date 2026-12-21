package com.lambrk.android.data.repository

import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.NotificationApi
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.data.mapper.toDomain
import com.lambrk.android.data.remote.CursorPager
import com.lambrk.android.data.remote.toLegacy
import com.lambrk.android.domain.model.AppNotification
import com.lambrk.android.domain.model.PagedList
import com.lambrk.android.domain.repository.NotificationRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationRepositoryImpl @Inject constructor(
    private val api: NotificationApi,
) : NotificationRepository {

    private val pager = CursorPager()

    override suspend fun list(page: Int, unreadOnly: Boolean): Result<PagedList<AppNotification>> = safeCall {
        pager.load(
            "notifications:$unreadOnly", page,
            { c ->
                val res = api.list(cursor = c, unreadOnly = unreadOnly).require()
                Triple(res.notifications, res.nextCursor, res.hasMore)
            }
        ) { it.toLegacy().toDomain() }
    }

    override suspend fun markRead(id: String) = safeCall {
        api.markRead(id)
        Unit
    }

    override suspend fun markSeen() = safeCall {
        api.markSeen()
        Unit
    }

    override suspend fun markAllRead() = safeCall {
        api.markAllRead()
        Unit
    }

    override suspend fun delete(id: String) = safeCall {
        api.delete(id)
        Unit
    }

    override suspend fun deleteAll() = safeCall {
        api.deleteAll()
        Unit
    }
}
