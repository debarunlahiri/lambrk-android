package com.lambrk.android.ui.viewmodels.shared

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.domain.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * Posts and accounts dismissed in this run of the app, so every list drops them at once. The server
 * remembers them for good; entries are per signed-in account.
 */
object Dismissed {
    private val posts = mutableStateMapOf<String, Boolean>()
    private val authors = mutableStateMapOf<String, Boolean>()

    fun hides(viewerId: String?, post: Post) = posts["$viewerId:${post.id}"] == true || authors["$viewerId:${post.author.id}"] == true
    fun post(viewerId: String?, postId: String, gone: Boolean = true) {
        posts["$viewerId:$postId"] = gone
    }

    fun author(viewerId: String?, authorId: String, gone: Boolean = true) {
        authors["$viewerId:$authorId"] = gone
    }
}

/** What the options on someone else's post do. */
@HiltViewModel
class PostOptionsViewModel @Inject constructor(
    private val users: UserRepository,
    private val posts: PostRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    /** "hidden", "not_interested" or "fewer": the post goes at once, and comes back if it wasn't saved. */
    fun feedback(viewerId: String?, post: Post, kind: String) {
        Dismissed.post(viewerId, post.id)
        viewModelScope.launch {
            users.postFeedback(post.id, kind)
                .onSuccess { say(if (kind == "fewer") "You'll see fewer posts like this" else "Post hidden") }
                .onFailure { Dismissed.post(viewerId, post.id, false); say(it.message ?: "Couldn't do that") }
        }
    }

    /** "hide" or "block" take their posts away; "mute" only silences their notifications. */
    fun restrict(viewerId: String?, post: Post, kind: String) {
        val name = "@${post.author.username}"
        if (kind != "mute") Dismissed.author(viewerId, post.author.id)
        viewModelScope.launch {
            users.restrict(post.author.id, kind, true)
                .onSuccess {
                    say(
                        when (kind) {
                            "mute" -> "Muted $name. You won't get notifications from them."
                            "block" -> "Blocked $name"
                            else -> "You won't see posts from $name"
                        },
                    )
                }
                .onFailure { Dismissed.author(viewerId, post.author.id, false); say(it.message ?: "Couldn't do that") }
        }
    }

    fun report(post: Post, reason: String) {
        viewModelScope.launch {
            posts.report(post.id, reason)
                .onSuccess { say("Thanks, we'll review this post") }
                .onFailure { say(it.message ?: "Couldn't send report") }
        }
    }
}
