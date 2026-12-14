package com.lambrk.android.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.lambrk.android.core.database.dao.ConversationDao
import com.lambrk.android.core.database.dao.PostDao
import com.lambrk.android.core.database.dao.SearchDao
import com.lambrk.android.core.database.entity.CachedPostEntity
import com.lambrk.android.core.database.entity.ConversationEntity
import com.lambrk.android.core.database.entity.RecentSearchEntity

@Database(
    entities = [CachedPostEntity::class, RecentSearchEntity::class, ConversationEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class LambrkDatabase : RoomDatabase() {
    abstract fun postDao(): PostDao
    abstract fun searchDao(): SearchDao
    abstract fun conversationDao(): ConversationDao
}
