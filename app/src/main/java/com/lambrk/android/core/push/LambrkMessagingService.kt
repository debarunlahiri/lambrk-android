package com.lambrk.android.core.push

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.realtime.RealtimeManager
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.MessageRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Draws the server's data-only pushes as notifications. */
@AndroidEntryPoint
class LambrkMessagingService : FirebaseMessagingService() {
    @Inject
    lateinit var registrar: PushRegistrar

    @Inject
    lateinit var session: SessionManager

    @Inject
    lateinit var realtime: RealtimeManager

    @Inject
    lateinit var messages: MessageRepository

    @Inject
    lateinit var auth: AuthRepository

    @Inject
    lateinit var linkWords: com.lambrk.android.data.repository.LinkWords

    @Inject
    lateinit var updates: com.lambrk.android.core.update.AppUpdates

    override fun onNewToken(token: String) = registrar.register(token)

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        // A release is out. It is for every install, so it names no account.
        if (data["type"] == "app_update") {
            // Already off the main thread.
            val update = runBlocking { withTimeoutOrNull(8_000) { updates.check() } }
            if (update != null && canNotify()) Notifications.update(this, update.versionName, update.url)
            return
        }
        // A push can arrive just after switching or signing out: never show one account's news to another.
        if (data["userId"] == null || data["userId"] != session.storedUserId()) return
        realtime.refreshCounts()

        val conversationId = data["conversationId"]?.ifBlank { null }
        val onScreen = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (onScreen && conversationId != null && conversationId == realtime.activeConversationId) return
        if (!canNotify()) return

        val words = readable(data)
        val text = words["text"]
        // Already off the main thread; a shared link is named rather than shown.
        Notifications.show(this, if (text == null) words else words + ("text" to runBlocking { linkWords.describe(text) }))
    }

    private fun canNotify() = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /**
     * The server can only say that an encrypted message arrived. This phone fetches it and opens it, so the
     * notification shows the words; if that isn't possible in time, it keeps saying "Encrypted message".
     */
    private fun readable(data: Map<String, String>): Map<String, String> {
        // By its end, so a server still sending the older wording is understood too.
        if (data["text"]?.endsWith(ENCRYPTED) != true) return data
        val conversationId = data["conversationId"] ?: return data
        val messageId = data["messageId"] ?: return data
        // Already off the main thread, and Firebase allows a little while here.
        val message = runBlocking {
            withTimeoutOrNull(8_000) {
                auth.isReady.first { it }
                messages.latest(conversationId).getOrNull()?.messages?.firstOrNull { it.id == messageId }
            }
        } ?: return data
        val text = when (message.type) {
            MessageType.IMAGE -> listOf("Photo", message.content).filter { it.isNotBlank() }.joinToString(" · ")
            MessageType.VIDEO -> listOf("Video", message.content).filter { it.isNotBlank() }.joinToString(" · ")
            MessageType.GIF -> "GIF"
            MessageType.FILE -> message.fileName ?: "Document"
            MessageType.LOCATION -> "Location"
            MessageType.LIVE_LOCATION -> "Live location"
            else -> runBlocking { linkWords.describe(message.content) }
        }
        return data + ("text" to text)
    }

    private companion object {
        /** What the server sends in place of the words. */
        const val ENCRYPTED = "Encrypted message"
    }
}
