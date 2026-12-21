package com.lambrk.android.core.push

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.realtime.RealtimeManager
import com.lambrk.android.domain.repository.CommentRepository
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.domain.repository.NotificationRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** Reply, "Mark as read" and "Mute", used from a notification without opening the app. */
@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {
    @Inject
    lateinit var messages: MessageRepository
    @Inject
    lateinit var notifications: NotificationRepository
    @Inject
    lateinit var comments: CommentRepository
    @Inject
    lateinit var session: SessionManager
    @Inject
    lateinit var realtime: RealtimeManager

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        val shade = NotificationManagerCompat.from(context)
        // A notification left over from another account must not act as this one.
        if (intent.getStringExtra("userId") != session.storedUserId()) {
            shade.cancel(id)
            return
        }
        val action = intent.action
        val conversationId = intent.getStringExtra("conversationId")?.ifBlank { null }
        val postId = intent.getStringExtra("postId")?.ifBlank { null }
        val commentId = intent.getStringExtra("commentId")?.ifBlank { null }
        val notificationId = intent.getStringExtra("notificationId")?.ifBlank { null }
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifications.KEY_REPLY)?.toString()?.trim()

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Android allows a receiver about ten seconds.
                withTimeoutOrNull(9_000) {
                    when (action) {
                        Notifications.ACTION_REPLY -> when {
                            reply.isNullOrEmpty() -> Unit
                            // A reply to a comment notification is a comment; to a chat one, a message.
                            postId != null && conversationId == null -> comments.create(postId, reply, commentId)
                                .onSuccess {
                                    notificationId?.let { notifications.markRead(it) }
                                    shade.cancel(id)
                                }
                                // Left in place, so the text can be tried again from the app.
                                .onFailure { shade.cancel(id) }

                            conversationId != null -> {
                                val sent = messages.send(conversationId, reply).isSuccess
                                if (sent) messages.markRead(conversationId)
                                Notifications.replied(context, conversationId, reply, sent)
                            }
                        }

                        Notifications.ACTION_READ -> {
                            if (conversationId != null) messages.markRead(conversationId)
                            notificationId?.let { notifications.markRead(it) }
                            shade.cancel(id)
                        }

                        Notifications.ACTION_MUTE -> if (conversationId != null) {
                            messages.setMuted(conversationId, true, Notifications.MUTE_HOURS).onSuccess { shade.cancel(id) }
                        }
                    }
                    realtime.refreshCounts()
                }
            } finally {
                pending.finish()
            }
        }
    }
}
