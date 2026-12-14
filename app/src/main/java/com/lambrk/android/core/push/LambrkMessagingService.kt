package com.lambrk.android.core.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.lambrk.android.MainActivity
import com.lambrk.android.R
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

        val chat = data["type"] == "message"
        val channel = if (chat) "messages" else "activity"
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(
                    channel,
                    if (chat) "Messages" else "Activity",
                    if (chat) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
        // One notification per chat, so a busy conversation doesn't stack up.
        val id = (conversationId ?: (data["type"] + data["postId"] + data["body"])).hashCode()
        val open = PendingIntent.getActivity(
            this, id,
            PushNavigation.fill(Intent(this, MainActivity::class.java), data)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        NotificationManagerCompat.from(this).notify(
            id,
            NotificationCompat.Builder(this, channel)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(data["title"] ?: getString(R.string.app_name))
                .setContentText(data["body"].orEmpty())
                .setStyle(NotificationCompat.BigTextStyle().bigText(data["body"].orEmpty()))
                .setPriority(if (chat) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build(),
        )
    }
}
