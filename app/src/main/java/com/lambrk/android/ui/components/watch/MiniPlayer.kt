package com.lambrk.android.ui.components.watch

import android.graphics.Rect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.lambrk.android.core.media.PlaybackNotification
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.VideoPlayer
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.LambrkMotion
import com.lambrk.android.ui.navigation.VideoWatchRoute
import com.lambrk.android.ui.screens.watch.TrackWatching
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CORNER = 16.dp

/** A video pulled down off its page, still playing while the rest of the app is used. */
data class MiniVideo(val postId: String, val media: Int, val url: String, val startAtMs: Long, val paused: Boolean) {
    /** Where the mini player has got to, for the video's page to carry on from. */
    var positionMs: Long = startAtMs

    /** For the media notification. */
    var title: String = ""
    var author: String = ""

    /** Where on screen the video was before it changed places; it moves out of there. */
    var from: androidx.compose.ui.geometry.Rect? = null
        private set
    var thumbnailUrl: String? = null
        private set

    /** [drop] is how far the video had been pulled down from [bounds]. */
    fun leaving(bounds: Rect?, thumbnail: String?, drop: Float = 0f) {
        from = bounds?.let {
            androidx.compose.ui.geometry.Rect(it.left.toFloat(), it.top + drop, it.right.toFloat(), it.bottom + drop)
        }
        thumbnailUrl = thumbnail
    }
}

/** The mini player's video while it grows back into its page. */
var arrivingVideo by mutableStateOf<MiniVideo?>(null)

/**
 * Draws this as moving from [from] to where it has been laid out, [to], as [done] goes from 0 to 1.
 */
internal fun Modifier.movingFrom(
    from: androidx.compose.ui.geometry.Rect?,
    to: androidx.compose.ui.geometry.Rect?,
    done: () -> Float,
) = graphicsLayer {
    val left = 1f - done()
    if (from == null || left == 0f) return@graphicsLayer
    // Not measured yet, so not drawn yet.
    if (to == null) {
        alpha = 0f
        return@graphicsLayer
    }
    transformOrigin = TransformOrigin(0f, 0f)
    scaleX = 1f + (from.width / to.width - 1f) * left
    scaleY = 1f + (from.height / to.height - 1f) * left
    translationX = (from.left - to.left) * left
    translationY = (from.top - to.top) * left
}

/** The one video in the mini player, if any. */
var miniVideo by mutableStateOf<MiniVideo?>(null)

/**
 * The small player floating over the app: drag it about, tap it to go back to the video's page.
 * Leaving the app turns it into the phone's picture-in-picture window.
 * [quiet] is for screens with sound of their own.
 */
@Composable
fun MiniPlayer(nav: AppNavigator, quiet: Boolean) {
    val video = miniVideo ?: return
    key(video.url) {
        var player by remember { mutableStateOf<Player?>(null) }
        var paused by remember { mutableStateOf(video.paused) }
        var resumes by remember { mutableIntStateOf(0) }
        var bounds by remember { mutableStateOf<Rect?>(null) }
        // How far from its resting corner, at the bottom right; let go and it settles into the nearest corner.
        val moved = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
        val scope = rememberCoroutineScope()
        val density = LocalDensity.current
        val topInset = WindowInsets.statusBars.getTop(density)
        var spot by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

        // 0 where the video's page had it, 1 at rest as the mini player.
        val shrunk = remember { Animatable(if (video.from == null) 1f else 0f) }
        var showing by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shrunk.animateTo(1f, tween(LambrkMotion.MEDIUM, easing = LambrkMotion.Emphasized)) }

        fun snap() {
            val now = spot ?: return
            // The top and left corners, measured from where it rests; below the status bar and top bar.
            val left = moved.value.x - now.left + with(density) { 12.dp.toPx() }
            val top = moved.value.y - now.top + topInset + with(density) { 64.dp.toPx() }
            val to = Offset(if (moved.value.x < left / 2) left else 0f, if (moved.value.y < top / 2) top else 0f)
            scope.launch { moved.animateTo(to, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)) }
        }

        fun expand(fullScreen: Boolean) {
            val at = player?.currentPosition?.coerceAtLeast(0L) ?: video.startAtMs
            // Full screen is asked for from the floating window, which has nowhere to grow from.
            if (!fullScreen) {
                video.leaving(bounds, video.thumbnailUrl)
                arrivingVideo = video
            }
            miniVideo = null
            nav.open(VideoWatchRoute(video.postId, video.media, at, fullScreen))
        }
        // A finished video stops, ready to be played again.
        DisposableEffect(player) {
            val playing = player
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) paused = true
                }
            }
            playing?.addListener(listener)
            onDispose { playing?.removeListener(listener) }
        }
        TrackWatching(video.postId, player)
        PlaybackNotification(
            player, video.title, video.author, video.thumbnailUrl,
            onPlay = { paused = false; resumes++ },
            onPause = { paused = true },
            enabled = !quiet,
        )
        LaunchedEffect(player) {
            val playing = player ?: return@LaunchedEffect
            while (true) {
                delay(500)
                video.positionMs = playing.currentPosition.coerceAtLeast(0L)
            }
        }
        val pip = rememberPictureInPicture(player, bounds) { expand(fullScreen = true) }

        Box(Modifier.fillMaxSize()) {
            Box(
                // In the floating window the video is all there is.
                if (pip.active) Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                else Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(end = 12.dp, bottom = 92.dp)
                    .offset { IntOffset(moved.value.x.roundToInt(), moved.value.y.roundToInt()) }
                    .width(220.dp)
                    .aspectRatio(16f / 9f)
                    .onGloballyPositioned {
                        val r = it.boundsInWindow()
                        spot = r
                        bounds = Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
                    }
                    // After the measuring above, which is of the resting place.
                    .movingFrom(video.from, spot) { shrunk.value }
                    .shadow(10.dp, RoundedCornerShape(CORNER))
                    .clip(RoundedCornerShape(CORNER))
                    .background(Color.Black)
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(CORNER)),
            ) {
                VideoPlayer(
                    video.url, playWhenReady = !paused && !quiet, modifier = Modifier.fillMaxSize(),
                    // A texture moves and clips with the card.
                    inList = true, cornerRadius = if (pip.active) 0.dp else CORNER, startAtMs = video.startAtMs, onPlayer = { player = it },
                    playWhilePaused = true, resumeRequest = resumes, loop = false,
                    onFirstFrame = { showing = true },
                )
                // The still picture stands in until the video has its first frame.
                if (!showing) {
                    AsyncImage(video.thumbnailUrl, null, contentScale = ContentScale.Fit, modifier = Modifier.matchParentSize())
                }
                if (!pip.active) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .pointerInput(Unit) {
                                detectDragGestures(onDragEnd = ::snap, onDragCancel = ::snap) { change, amount ->
                                    change.consume()
                                    scope.launch { moved.snapTo(moved.value + amount) }
                                }
                            }
                            .clickable(onClickLabel = "Open video") { expand(fullScreen = false) },
                    )
                    IconButton(
                        onClick = { miniVideo = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(36.dp)
                    ) {
                        Icon(Fa.Close, "Close video", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { paused = !paused; if (!paused) resumes++ },
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .size(36.dp),
                    ) {
                        Icon(
                            if (paused) Fa.Play else Fa.Pause,
                            if (paused) "Play" else "Pause",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}
