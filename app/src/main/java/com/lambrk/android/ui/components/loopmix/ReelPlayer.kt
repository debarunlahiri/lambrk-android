package com.lambrk.android.ui.components.loopmix

import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.lambrk.android.core.media.VideoCache
import com.lambrk.android.ui.components.Fa
import kotlinx.coroutines.delay

/** One reel's ExoPlayer plus whether its first frame is on screen (until then the cover shows). */
@Stable
class ReelPlayerState(val player: ExoPlayer) {
    var firstFrameShown by mutableStateOf(false)
        internal set

    /** Width / height of the video (0 until known). Vertical clips fill the screen, others are letterboxed. */
    var aspect by mutableFloatStateOf(0f)
        internal set

    val fillsScreen: Boolean get() = aspect in 0.01f..0.75f

    fun seekBy(deltaMs: Long) {
        val duration = player.duration.takeIf { it > 0 } ?: return
        player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, duration))
    }
}

@OptIn(UnstableApi::class)
@Composable
fun rememberReelPlayer(url: String): ReelPlayerState {
    val context = LocalContext.current
    val state = remember(url) {
        ReelPlayerState(
            VideoCache.player(context).apply {
                setMediaItem(MediaItem.fromUri(url))
                repeatMode = Player.REPEAT_MODE_ONE
                prepare()
            },
        )
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, state) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                state.firstFrameShown = true
            }

            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    state.aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }
        }
        state.player.addListener(listener)
        // Pausing/resuming (background, errors, …) is handled by KeepPlaying in the reel.
        onDispose {
            state.player.removeListener(listener)
            state.player.release()
        }
    }
    return state
}

@OptIn(UnstableApi::class)
@Composable
fun ReelSurface(state: ReelPlayerState, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                player = state.player
            }
        },
        update = {
            it.player = state.player
            // Vertical clips fill the whole screen, under the status bar (cropping the edges, like Reels).
            it.resizeMode = if (state.fillsScreen) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        },
    )
}

/** Polls position/duration while the reel is on screen (ExoPlayer has no position callback). */
@Composable
fun rememberPlaybackProgress(state: ReelPlayerState, active: Boolean): Pair<Long, Long> {
    var position by remember(state) { mutableLongStateOf(0L) }
    var duration by remember(state) { mutableLongStateOf(0L) }
    LaunchedEffect(state, active) {
        while (active) {
            position = state.player.currentPosition
            duration = state.player.duration.coerceAtLeast(0L)
            delay(150)
        }
    }
    return position to duration
}

/**
 * Thin seek bar along the bottom of a reel. Drag or tap to seek; while dragging it grows
 * and shows "0:12 / 0:45".
 */
@Composable
fun ReelSeekBar(
    position: Long,
    duration: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onScrubbing: (Boolean) -> Unit = {},
) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val fraction = drag ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val dragging = drag != null
    LaunchedEffect(dragging) { onScrubbing(dragging) }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (dragging) {
            Text(
                "${formatClock((fraction * duration).toLong())} / ${formatClock(duration)}",
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(16.dp))
        }
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(22.dp)
                .pointerInput(duration) {
                    detectTapGestures { o ->
                        if (duration > 0) onSeek(((o.x / size.width).coerceIn(0f, 1f) * duration).toLong())
                    }
                }
                .pointerInput(duration) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> drag = (o.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            drag?.let { f -> if (duration > 0) onSeek((f * duration).toLong()) }
                            drag = null
                        },
                        onDragCancel = { drag = null },
                    ) { change, _ ->
                        change.consume()
                        drag = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val track = if (dragging) 5.dp else 2.5.dp
            val thumb = if (dragging) 14.dp else 8.dp
            Box(Modifier.fillMaxWidth().height(track).clip(CircleShape).background(Color.White.copy(alpha = 0.3f)))
            Box(Modifier.fillMaxWidth(fraction).height(track).clip(CircleShape).background(Color.White))
            Box(
                Modifier
                    .offset(x = (maxWidth * fraction - thumb / 2).coerceIn(0.dp, maxWidth - thumb))
                    .size(thumb)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

/** "−10s" / "+10s" bubble on the side that was double-tapped. [count] stacks repeated taps. */
@Composable
fun SeekFlash(forward: Boolean, count: Int, trigger: Int, modifier: Modifier = Modifier) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger == 0) return@LaunchedEffect
        alpha.snapTo(1f)
        delay(550)
        alpha.animateTo(0f, tween(220))
    }
    Column(
        modifier
            .graphicsLayer { this.alpha = alpha.value }
            .size(112.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.35f)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(if (forward) Fa.Forward else Fa.Rewind, null, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(6.dp))
        Text(
            "${if (forward) "+" else "−"}${10 * count.coerceAtLeast(1)}s",
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

fun formatClock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return if (m >= 60) "%d:%02d:%02d".format(m / 60, m % 60, s) else "%d:%02d".format(m, s)
}
