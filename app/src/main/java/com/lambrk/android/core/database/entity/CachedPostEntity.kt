package com.lambrk.android.core.database.entity

import androidx.room.Entity
import androidx.room.Index

/**
 * A post cached for a particular feed (home tabs, hot, bookmarks, a profile…).
 * The full API payload is stored as JSON so the cache always matches what the server sent.
 */
@Entity(
    tableName = "cached_posts",
    primaryKeys = ["feedKey", "postId"],
    indices = [Index("postId")],
)
data class CachedPostEntity(
    val feedKey: String,
    val postId: String,
    val position: Int,
    val json: String,
    val cachedAt: Long = System.currentTimeMillis(),
)
