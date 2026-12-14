package com.lambrk.android.data.remote

import com.lambrk.android.domain.model.PagedList
import java.util.concurrent.ConcurrentHashMap

/**
 * The Node API pages with cursors; the UI asks for page numbers. Page 0 starts fresh and
 * each loaded page remembers the cursor of the next one.
 */
class CursorPager {
    private val cursors = ConcurrentHashMap<String, String>()

    suspend fun <T, R> load(
        key: String,
        page: Int,
        fetch: suspend (cursor: String?) -> Triple<List<T>, String?, Boolean>,
        map: (T) -> R,
    ): PagedList<R> {
        if (page == 0) cursors.keys.removeAll { it.startsWith("$key#") }
        val cursor = if (page == 0) null else cursors["$key#$page"] ?: return PagedList(emptyList(), page, isLast = true)
        val (items, next, hasMore) = fetch(cursor)
        if (hasMore && next != null) cursors["$key#${page + 1}"] = next
        return PagedList(items.map(map), page, isLast = !hasMore || next == null)
    }
}
