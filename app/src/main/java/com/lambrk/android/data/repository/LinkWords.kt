package com.lambrk.android.data.repository

import android.content.Context
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.ui.components.messages.LambrkLink
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One line for a message that shares something from Lambrk ("Sent a LoopMix") where its address would be.
 * Other websites' links are left as they are. A post's short code doesn't say what kind it is, so that is
 * asked for once and remembered.
 */
@Singleton
class LinkWords @Inject constructor(
    @ApplicationContext context: Context,
    private val posts: PostRepository,
) {
    private val kinds = context.getSharedPreferences("lambrk_link_kinds", Context.MODE_PRIVATE)

    /** With whatever is already known, without asking the server. */
    fun known(text: String): String {
        val link = LambrkLink.find(text) ?: return text
        val kind = if (link.isProfile) "profile" else kinds.getString(link.value, null) ?: "post"
        val words = text.replace(link.url, "").trim()
        return if (words.isEmpty()) "Sent a $kind" else "Sent a $kind · $words"
    }

    /** [known], after finding out what kind of post it is. */
    suspend fun describe(text: String): String {
        val link = LambrkLink.find(text) ?: return text
        if (!link.isProfile && !kinds.contains(link.value)) {
            // Not found, or no connection: it stays "a post" and is asked again next time.
            withTimeoutOrNull(3_000) { posts.getPost(link.value).getOrNull() }
                ?.let { kinds.edit().putString(link.value, kindOf(it)).apply() }
        }
        return known(text)
    }

    private fun kindOf(post: Post) = when {
        post.isLoopMix -> "LoopMix"
        post.media.any { it.isVideo } -> "video"
        else -> "post"
    }
}
