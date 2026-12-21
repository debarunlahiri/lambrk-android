package com.lambrk.android.core.upload

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.lambrk.android.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Keeps the app alive while uploads run and shows their progress in a notification.
 * The work itself is done by [UploadManager]; this only mirrors its progress and stops when it is idle.
 */
@AndroidEntryPoint
class UploadService : Service() {
    @Inject
    lateinit var manager: UploadManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!started) {
            started = true
            show(build(manager.active.value))
            scope.launch {
                manager.active.collect { list ->
                    if (list.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        show(build(list))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun show(n: Notification) {
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NOTIFICATION_ID, n)
    }

    private fun build(list: List<ActiveUpload>): Notification {
        val current = list.firstOrNull()
        val title = when {
            current == null -> "Uploading"
            list.size == 1 -> if (current.preparing) "Preparing your ${current.label}" else "Uploading your ${current.label}"
            else -> "Uploading ${list.size} items"
        }
        val pct = ((current?.progress ?: 0f) * 100).toInt()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, UploadManager.CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(if (current?.preparing == true) "Getting ready..." else "$pct%")
            .setProgress(100, pct, current?.preparing == true && pct == 0 && false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val NOTIFICATION_ID = 4101
    }
}
