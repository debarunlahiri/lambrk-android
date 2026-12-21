package com.lambrk.android.core.media

import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/**
 * Keeps [player] playing whenever [wanted] is true. The only pause that sticks is the caller's
 * (wanted = false, e.g. the user tapped pause or scrolled away). Anything else resumes by itself:
 * - app goes to background → paused, then resumes on return
 * - network / decoder error → re-prepares and retries (1s, 2s, 4s… up to 8s) from the same spot
 * - player paused or stopped by the system for any other reason → played again
 */
@Composable
fun KeepPlaying(
    player: ExoPlayer,
    wanted: Boolean,
    /** Carry on while paused but still visible, as in picture-in-picture; only stopping ends it. */
    whilePaused: Boolean = false,
) {
    val keeper = remember(player) { PlaybackKeeper(player) }
    LaunchedEffect(keeper, wanted) { keeper.wanted = wanted }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, keeper, whilePaused) {
        keeper.onScreen = owner.lifecycle.currentState.isAtLeast(if (whilePaused) Lifecycle.State.STARTED else Lifecycle.State.RESUMED)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> if (!whilePaused) keeper.onScreen = false
                Lifecycle.Event.ON_STOP -> keeper.onScreen = false
                Lifecycle.Event.ON_START -> if (whilePaused) keeper.onScreen = true
                Lifecycle.Event.ON_RESUME -> keeper.onScreen = true
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        player.addListener(keeper)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            player.removeListener(keeper)
            keeper.stop()
        }
    }
}

@OptIn(UnstableApi::class)
internal class PlaybackKeeper(private val player: ExoPlayer) : Player.Listener {
    private val handler = Handler(Looper.getMainLooper())
    private var backoffMs = 0L

    var wanted = false
        set(value) {
            field = value; sync()
        }
    var onScreen = true
        set(value) {
            field = value; sync()
        }

    private val shouldPlay get() = wanted && onScreen
    private val kick = Runnable { if (shouldPlay) resume() }

    private fun sync() {
        handler.removeCallbacks(kick)
        if (shouldPlay) resume() else player.pause()
    }

    private fun resume() {
        when (player.playbackState) {
            Player.STATE_IDLE -> player.prepare() // after an error: keeps the position
            Player.STATE_ENDED -> player.seekToDefaultPosition()
        }
        player.play()
    }

    private fun later(ms: Long) {
        handler.removeCallbacks(kick)
        handler.postDelayed(kick, ms)
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        // A pause the person made (player controls) stays; system pauses (focus loss, headphones
        // unplugged, end of item, remote) are undone.
        if (!playWhenReady && shouldPlay && reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) later(250)
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
            Player.STATE_READY -> backoffMs = 0
            Player.STATE_ENDED -> if (shouldPlay && player.repeatMode != Player.REPEAT_MODE_OFF) later(0)
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        if (!shouldPlay) return
        backoffMs = (backoffMs * 2).coerceIn(1_000L, 8_000L)
        later(backoffMs)
    }

    fun stop() = handler.removeCallbacksAndMessages(null)
}
