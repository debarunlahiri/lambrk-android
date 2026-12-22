package com.lambrk.android.core.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.lambrk.android.R
import java.util.UUID
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch

private const val CHANNEL = "video_playback"
private const val ID = 7001
private const val SKIP_MS = 10_000L

private const val PREVIOUS = "previous"
private const val REWIND = "rewind"
private const val PLAY_PAUSE = "play_pause"
private const val FORWARD = "forward"
private const val NEXT = "next"

/**
 * The media notification for the video [player] is showing: its picture, title, seek bar, play or
 * pause, ten seconds back and on, previous and, where there is one, next. It is there while the app is on screen, the floating window included, as videos don't
 * play once it is out of sight. [onPlay] and [onPause] are how the screen's own player is told.
 * Without [onPrevious], previous starts this video again.
 */
@Composable
fun PlaybackNotification(
    player: Player?,
    title: String,
    author: String,
    thumbnailUrl: String?,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    enabled: Boolean = true,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val play by rememberUpdatedState(onPlay)
    val pause by rememberUpdatedState(onPause)
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)

    LaunchedEffect(owner, player, title, author, thumbnailUrl, enabled) {
        if (player == null || !enabled) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Video playback", NotificationManager.IMPORTANCE_LOW),
                )
            }
            // Its own tag, so one player going away never takes the next one's notification with it.
            val tag = UUID.randomUUID().toString()
            val session = MediaSession(context, tag)
            var art: Bitmap? = null

            fun playing() = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            fun resume() {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                play()
            }

            fun skip(by: Long) {
                val end = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
                player.seekTo((player.currentPosition + by).coerceIn(0L, end))
            }
            fun press(what: String) {
                when (what) {
                    PREVIOUS -> previous?.invoke() ?: player.seekTo(0)
                    REWIND -> skip(-SKIP_MS)
                    PLAY_PAUSE -> if (playing()) pause() else resume()
                    FORWARD -> skip(SKIP_MS)
                    NEXT -> next?.invoke()
                }
            }

            fun describe() {
                session.setMetadata(
                    MediaMetadata.Builder()
                        .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                        .putString(MediaMetadata.METADATA_KEY_ARTIST, author)
                        .putLong(MediaMetadata.METADATA_KEY_DURATION, player.duration.coerceAtLeast(0L))
                        .apply { art?.let { putBitmap(MediaMetadata.METADATA_KEY_ART, it) } }
                        .build(),
                )
                session.setPlaybackState(
                    PlaybackState.Builder()
                        .setActions(
                            PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                                PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SEEK_TO or
                                PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                                if (next != null) PlaybackState.ACTION_SKIP_TO_NEXT else 0L,
                        )
                        .addCustomAction(PlaybackState.CustomAction.Builder(REWIND, "Back 10 seconds", R.drawable.ic_replay_10).build())
                        .addCustomAction(PlaybackState.CustomAction.Builder(FORWARD, "Forward 10 seconds", R.drawable.ic_forward_10).build())
                        .setState(
                            if (playing()) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                            player.currentPosition.coerceAtLeast(0L),
                            if (player.isPlaying) player.playbackParameters.speed else 0f,
                            SystemClock.elapsedRealtime(),
                        )
                        .build(),
                )
            }

            // Android 13 and later draws the buttons from the session; older versions use these.
            fun button(what: String, icon: Int, label: String): Notification.Action {
                val pending = PendingIntent.getBroadcast(
                    context, what.hashCode(), Intent(tag).setPackage(context.packageName).putExtra("press", what),
                    PendingIntent.FLAG_IMMUTABLE,
                )
                return Notification.Action.Builder(Icon.createWithResource(context, icon), label, pending).build()
            }

            fun show() {
                val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Notification.Builder(context, CHANNEL)
                } else {
                    @Suppress("DEPRECATION")
                    Notification.Builder(context)
                }
                val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val playing = playing()
                val buttons = listOfNotNull(
                    button(PREVIOUS, R.drawable.ic_skip_previous, "Previous"),
                    button(REWIND, R.drawable.ic_replay_10, "Back 10 seconds"),
                    button(
                        PLAY_PAUSE,
                        if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                        if (playing) "Pause" else "Play",
                    ),
                    button(FORWARD, R.drawable.ic_forward_10, "Forward 10 seconds"),
                    if (next != null) button(NEXT, R.drawable.ic_skip_next, "Next") else null,
                )
                buttons.forEach { builder.addAction(it) }
                builder
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(title)
                    .setContentText(author)
                    .setLargeIcon(art)
                    .setOnlyAlertOnce(true)
                    .setShowWhen(false)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(1, 2, 3))
                if (open != null) {
                    builder.setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
                }
                // A media notification needs no permission, but some phones still refuse it.
                runCatching { manager.notify(tag, ID, builder.build()) }
            }

            // Android 7 ignores the buttons without these; later versions always have them on.
            @Suppress("DEPRECATION")
            session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            session.setCallback(
                object : MediaSession.Callback() {
                    override fun onPlay() = resume()
                    override fun onPause() = pause()
                    override fun onSeekTo(pos: Long) = player.seekTo(pos)
                    override fun onSkipToPrevious() = press(PREVIOUS)
                    override fun onSkipToNext() = press(NEXT)
                    override fun onRewind() = press(REWIND)
                    override fun onFastForward() = press(FORWARD)
                    override fun onCustomAction(action: String, extras: Bundle?) = press(action)
                },
            )
            val pressed = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    press(intent.getStringExtra("press") ?: return)
                }
            }
            ContextCompat.registerReceiver(context, pressed, IntentFilter(tag), ContextCompat.RECEIVER_NOT_EXPORTED)

            var shownPlaying = playing()
            val listener = object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    describe()
                    // Reposted only when the button changes; Android limits how often it can be.
                    if (playing() != shownPlaying) {
                        shownPlaying = playing()
                        show()
                    }
                }
            }

            try {
                player.addListener(listener)
                describe()
                session.isActive = true
                show()
                launch {
                    val request = ImageRequest.Builder(context).data(thumbnailUrl).size(512).allowHardware(false).build()
                    val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return@launch
                    art = image.toBitmap()
                    describe()
                    show()
                }
                // The next video is known a little after this one starts.
                launch {
                    snapshotFlow { next != null }.collect {
                        describe()
                        show()
                    }
                }
                awaitCancellation()
            } finally {
                player.removeListener(listener)
                context.unregisterReceiver(pressed)
                manager.cancel(tag, ID)
                session.release()
            }
        }
    }
}
