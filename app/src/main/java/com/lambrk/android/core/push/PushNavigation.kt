package com.lambrk.android.core.push

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where a tapped notification leads; [userId] is the account it was for. */
data class PushTarget(val userId: String, val conversationId: String?, val postId: String?, val username: String?)

/** Hands a tapped notification from the activity to the navigation graph. */
object PushNavigation {
    private const val EXTRA_USER = "push.userId"
    private const val EXTRA_CONVERSATION = "push.conversationId"
    private const val EXTRA_POST = "push.postId"
    private const val EXTRA_USERNAME = "push.username"

    private val _target = MutableStateFlow<PushTarget?>(null)
    val target: StateFlow<PushTarget?> = _target.asStateFlow()

    fun fill(intent: Intent, data: Map<String, String>): Intent = intent
        .putExtra(EXTRA_USER, data["userId"])
        .putExtra(EXTRA_CONVERSATION, data["conversationId"]?.ifBlank { null })
        .putExtra(EXTRA_POST, data["postId"]?.ifBlank { null })
        .putExtra(EXTRA_USERNAME, data["username"]?.ifBlank { null })

    fun open(intent: Intent?) {
        val userId = intent?.getStringExtra(EXTRA_USER) ?: return
        _target.value = PushTarget(
            userId,
            intent.getStringExtra(EXTRA_CONVERSATION),
            intent.getStringExtra(EXTRA_POST),
            intent.getStringExtra(EXTRA_USERNAME),
        )
    }

    fun done() {
        _target.value = null
    }
}
