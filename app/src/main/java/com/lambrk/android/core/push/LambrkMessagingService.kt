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
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Draws the server's data-only pushes as notifications. */
@AndroidEntryPoint
class LambrkMessagingService : FirebaseMessagingService() {
    @Inject lateinit var registrar: PushRegistrar
    @Inject lateinit var session: SessionManager
    @Inject lateinit var realtime: RealtimeManager

    override fun onNewToken(token: String) = registrar.register(token)

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        // A push can arrive just after switching or signing out: never show one account's news to another.
        if (data["userId"] == null || data["userId"] != session.storedUserId()) return
        realtime.refreshCounts()

        val conversationId = data["conversationId"]?.ifBlank { null }
        val onScreen = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (onScreen && conversationId != null && conversationId == realtime.activeConversationId) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        Notifications.show(this, data)
    }
}
