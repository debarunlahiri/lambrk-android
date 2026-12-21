package com.lambrk.android.core.location

import android.location.Location
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import com.lambrk.android.MainActivity
import com.lambrk.android.core.common.AppException
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.MessageRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Sends the phone's position to live-location messages until their time is up or the person stops it.
 * A foreground service, so it keeps going with the app closed and is always visible in a notification.
 * It belongs to one account: switching or signing out ends it.
 */
@AndroidEntryPoint
class LiveLocationService : Service() {
    @Inject
    lateinit var messages: MessageRepository
    @Inject
    lateinit var auth: AuthRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Message id to the time (epoch ms) its share ends. */
    private val shares = mutableMapOf<String, Long>()
    private var ownerId: String? = null
    private var listening = false

    /** The last fix, how fast it was, and when something was last sent. */
    private var last: Location? = null
    private var lastSpeed = 0f
    private var sentAt = 0L

    private val listener = LocationListenerCompat { location ->
        val before = last
        // Not every fix says its speed; then it is worked out from the one before.
        val speed = when {
            location.hasSpeed() -> location.speed
            before != null && location.time > before.time -> before.distanceTo(location) / ((location.time - before.time) / 1000f)
            else -> 0f
        }
        last = location
        // Standing still, GPS still wanders a little.
        lastSpeed = if (speed < IDLE_SPEED) 0f else speed
        send(location, lastSpeed)
    }

    private fun send(location: Location, speed: Float) {
        sentAt = System.currentTimeMillis()
        shares.keys.toList().forEach { id ->
            scope.launch {
                messages.moveLiveLocation(id, location.latitude, location.longitude, speed)
                    // 410: stopped from another screen or expired on the server.
                    .onFailure { if ((it as? AppException)?.status == 410) end(id) }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            while (true) {
                delay(5_000)
                if (ownerId != null && auth.currentUser.value?.id != ownerId) {
                    // The server calls would go out as another account: just stop sending.
                    shares.clear()
                }
                // Location switched off or permission taken away: say so, rather than leave a share looking live.
                if (shares.isNotEmpty() && !canLocate()) endAll()
                // A phone at rest may get no new fixes: say it is still there, so it reads as idle and not lost.
                last?.takeIf { lastSpeed == 0f && System.currentTimeMillis() - sentAt >= IDLE_BEAT_MS }?.let { send(it, 0f) }
                shares.filterValues { it <= System.currentTimeMillis() }.keys.toList().forEach { shares.remove(it) }
                if (shares.isEmpty()) stop()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_START -> {
                val id = intent.getStringExtra(EXTRA_ID)
                showNotification()
                if (id != null) {
                    ownerId = auth.currentUser.value?.id
                    shares[id] = intent.getLongExtra(EXTRA_UNTIL, 0L)
                    listen()
                }
            }

            ACTION_STOP -> intent.getStringExtra(EXTRA_ID)?.let { id -> scope.launch { messages.stopLiveLocation(id); end(id) } }
                ?: scope.launch {
                    shares.keys.toList().forEach { messages.stopLiveLocation(it); shares.remove(it) }
                    stop()
                }
        }
        if (intent.action == ACTION_STOP && shares.isEmpty() && !listening) stopSelf()
        return START_NOT_STICKY
    }

    private fun canLocate() = DeviceLocation.allowed(this) && DeviceLocation.provider(this) != null

    /** Ends every share on the server too, so the others are told. */
    private suspend fun endAll() {
        shares.keys.toList().forEach {
            messages.stopLiveLocation(it)
            shares.remove(it)
        }
    }

    private fun end(id: String) {
        shares.remove(id)
        if (shares.isEmpty()) stop()
    }

    @SuppressLint("MissingPermission")
    private fun listen() {
        if (listening) return
        val manager = getSystemService(LocationManager::class.java)
        val provider = DeviceLocation.provider(this)
        if (manager == null || provider == null || !DeviceLocation.allowed(this)) {
            scope.launch { endAll(); stop() }
            return
        }
        val request = LocationRequestCompat.Builder(UPDATE_MS).setMinUpdateIntervalMillis(UPDATE_MS).build()
        LocationManagerCompat.requestLocationUpdates(manager, provider, request, ContextCompat.getMainExecutor(this), listener)
        listening = true
    }

    private fun stop() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun showNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, "Live location", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, LiveLocationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Sharing your live location")
            .setContentText("People in the chat can see where you are.")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Stop sharing", stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        if (listening) getSystemService(LocationManager::class.java)?.let { LocationManagerCompat.removeUpdates(it, listener) }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START = "com.lambrk.android.live.START"
        private const val ACTION_STOP = "com.lambrk.android.live.STOP"
        private const val EXTRA_ID = "messageId"
        private const val EXTRA_UNTIL = "until"
        private const val CHANNEL = "live_location"
        private const val NOTIFICATION_ID = 4102
        private const val UPDATE_MS = 2_000L
        private const val IDLE_BEAT_MS = 15_000L

        /** Metres a second; slower than this is standing still. */
        private const val IDLE_SPEED = 0.7f

        fun start(context: Context, messageId: String, untilMillis: Long) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, LiveLocationService::class.java).setAction(ACTION_START)
                    .putExtra(EXTRA_ID, messageId).putExtra(EXTRA_UNTIL, untilMillis),
            )
        }

        /** Ends one share; safe to call when the service isn't running. */
        fun stop(context: Context, messageId: String) {
            runCatching {
                context.startService(Intent(context, LiveLocationService::class.java).setAction(ACTION_STOP).putExtra(EXTRA_ID, messageId))
            }
        }
    }
}
