package com.lambrk.android.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.lambrk.android.core.database.entity.CachedPostEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PostDao {
    @Query("SELECT * FROM cached_posts WHERE feedKey = :feedKey ORDER BY position ASC")
    fun observeFeed(feedKey: String): Flow<List<CachedPostEntity>>

    @Query("SELECT * FROM cached_posts WHERE postId = :postId")
    suspend fun findAll(postId: String): List<CachedPostEntity>

    @Query("SELECT * FROM cached_posts WHERE feedKey = :feedKey ORDER BY cachedAt DESC")
    suspend fun newestCached(feedKey: String): List<CachedPostEntity>

    @Query("SELECT MIN(position) FROM cached_posts WHERE feedKey = :feedKey")
    suspend fun minPosition(feedKey: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CachedPostEntity>)

    @Query("DELETE FROM cached_posts WHERE feedKey = :feedKey")
    suspend fun clearFeed(feedKey: String)

    @Query("DELETE FROM cached_posts WHERE postId = :postId")
    suspend fun deletePost(postId: String)

    @Query("DELETE FROM cached_posts WHERE feedKey = :feedKey AND postId = :postId")
    suspend fun deleteFromFeed(feedKey: String, postId: String)

    @Query("DELETE FROM cached_posts")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceFeed(feedKey: String, items: List<CachedPostEntity>) {
        clearFeed(feedKey)
        insertAll(items)
    }
}
