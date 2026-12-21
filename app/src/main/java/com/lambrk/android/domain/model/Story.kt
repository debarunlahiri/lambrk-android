package com.lambrk.android.domain.model

data class StoryAuthor(val id: String, val username: String, val displayName: String, val avatarUrl: String? = null) {
    val initials: String
        get() = displayName.trim().ifBlank { username }.split(" ").filter { it.isNotBlank() }
            .take(2).joinToString("") { it.take(1) }.uppercase().ifBlank { "?" }
}

/** One person in the stories row on Home. */
data class StoryTrayItem(val author: StoryAuthor, val storyCount: Int, val hasUnseen: Boolean)

data class Story(
    val id: String,
    val mediaUrl: String,
    val isVideo: Boolean,
    val caption: String?,
    val durationMs: Int?,
    val createdAt: String?,
    val seen: Boolean,
    /** Only for your own stories. */
    val viewCount: Int?,
)

data class StoryViewer(val author: StoryAuthor, val viewedAt: String?)
