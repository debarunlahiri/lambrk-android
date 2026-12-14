package com.lambrk.android.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val conversationId: String,
    val otherUsername: String,
    val lastMessage: String?,
    val lastMessageAt: String?,
    val unreadCount: Int,
)
