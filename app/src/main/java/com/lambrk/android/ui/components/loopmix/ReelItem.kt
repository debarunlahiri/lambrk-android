package com.lambrk.android.ui.components.loopmix

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.LocalSharePost
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.util.compact
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ─── State ───


// ─── Screen ───

private const val PHOTO_MS = 5_000L

internal val OverlayShadow = Shadow(color = Color.Black.copy(alpha = 0.5f), blurRadius = 8f)

// ─── One reel ───

/**
 * Gestures (video):
 * - tap: pause / play
 * - double-tap left third / right third: −10 s / +10 s (repeated taps stack)
 * - double-tap middle: like with a heart burst
 * - press and hold: 2× speed while held
 * Seek bar along the bottom; pausing also offers a lasting 2× speed. Sound is in the top bar.
 */
@Composable
internal fun ReelItem(
    post: Post,
    active: Boolean,
    muted: Boolean,
    nav: AppNavigator,
    onVote: (Post, Vote) -> Unit,
    onDoubleTapLike: (Post) -> Unit,
    onBookmark: (Post) -> Unit,
    onComments: (Post) -> Unit,
    onMore: (Post) -> Unit,
    autoScroll: Boolean,
    /** Asks to move to the next reel; false if there is none to move to. */
    onFinished: () -> Boolean,
    onWatched: (postId: String, watchedMs: Long, durationMs: Long?) -> Unit,
) {
    val share = LocalSharePost.current
    val scope = rememberCoroutineScope()
    val video = post.media.firstOrNull { it.isVideo }
    val heart = remember { Animatable(0f) }
    // While the seek bar is dragged, caption and buttons hide so the time readout has the stage.
    var scrubbing by remember(post.id) { mutableStateOf(false) }
    val chromeAlpha by animateFloatAsState(if (scrubbing) 0f else 1f, tween(150), label = "chrome")

    fun burstLike() {
        onDoubleTapLike(post)
        scope.launch {
            heart.snapTo(0f)
            heart.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
            delay(450)
            heart.animateTo(0f, tween(180))
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (video != null) {
            ReelVideo(
                url = video.url,
                cover = video.thumbnailUrl,
                active = active,
                muted = muted,
                onLike = ::burstLike,
                onScrubbing = { scrubbing = it },
                autoScroll = autoScroll,
                onFinished = onFinished,
                onWatched = { watched, duration -> onWatched(post.id, watched, duration) },
            )
        } else {
            ReelImages(
                post,
                onLike = ::burstLike,
                active = active,
                autoScroll = autoScroll,
                onFinished = onFinished,
                onWatched = { watched -> onWatched(post.id, watched, null) },
            )
        }

        // Double-tap like.
        Icon(
            Fa.ThumbsUpSolid,
            null,
            tint = Color.White,
            modifier = Modifier
                .align(Alignment.Center)
                .size(100.dp)
                .scale(heart.value)
                .graphicsLayer { alpha = heart.value },
        )

        ReelCaption(
            post = post,
            nav = nav,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, end = 80.dp, bottom = 36.dp)
                .graphicsLayer { alpha = chromeAlpha },
        )

        Column(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 36.dp)
                .graphicsLayer { alpha = chromeAlpha }
                .width(52.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color.Black.copy(alpha = 0.32f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(26.dp))
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val liked = post.userVote == Vote.LIKE
            val disliked = post.userVote == Vote.DISLIKE
            RailAction(
                icon = if (liked) Fa.ThumbsUpSolid else Fa.ThumbsUp,
                label = compact(post.likeCount),
                description = if (liked) "Remove like" else "Like",
            ) { onVote(post, Vote.LIKE) }
            RailAction(
                icon = if (disliked) Fa.ThumbsDownSolid else Fa.ThumbsDown,
                label = compact(post.dislikeCount),
                description = if (disliked) "Remove dislike" else "Dislike",
            ) { onVote(post, Vote.DISLIKE) }
            RailAction(Fa.Comment, compact(post.commentCount), "Comments") { onComments(post) }
            RailAction(
                icon = if (post.isBookmarked) Fa.BookmarkSolid else Fa.Bookmark,
                label = null,
                description = if (post.isBookmarked) "Remove from saved" else "Save",
            ) { onBookmark(post) }
            RailAction(Fa.Share, null, "Share") { share(post) }
            RailAction(Fa.More, null, "More options") { onMore(post) }
        }
    }
}

@Composable
private fun BoxScope.ReelVideo(
    url: String,
    cover: String?,
    active: Boolean,
    muted: Boolean,
    onLike: () -> Unit,
    onScrubbing: (Boolean) -> Unit,
    autoScroll: Boolean,
    onFinished: () -> Boolean,
    onWatched: (watchedMs: Long, durationMs: Long) -> Unit,
) {
    val reel = rememberReelPlayer(url)
    var paused by remember(url) { mutableStateOf(false) }
    var holdFast by remember { mutableStateOf(false) }
    var fast by rememberSaveable(url) { mutableStateOf(false) }
    // Double-tap seek bubbles: which side, how many stacked taps, and a trigger to replay the fade.
    var seekForward by remember { mutableStateOf(true) }
    var seekCount by remember { mutableIntStateOf(0) }
    var seekTrigger by remember { mutableIntStateOf(0) }
    var lastSeekAt by remember { mutableLongStateOf(0L) }

    // Only the user's tap (or scrolling away) pauses; every other pause resumes on its own.
    com.lambrk.android.core.media.KeepPlaying(reel.player, wanted = active && !paused)
    LaunchedEffect(active) { if (!active) paused = false }
    LaunchedEffect(muted) { reel.player.volume = if (muted) 0f else 1f }
    LaunchedEffect(holdFast, fast) { reel.player.setPlaybackSpeed(if (holdFast || fast) 2f else 1f) }
    val (position, duration) = rememberPlaybackProgress(reel, active)

    // With auto scroll on, the clip plays once and hands over; otherwise it repeats.
    val finished by rememberUpdatedState(onFinished)
    DisposableEffect(reel, active, autoScroll) {
        reel.player.repeatMode = if (autoScroll) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
        fun handOver() {
            if (active && autoScroll && !finished()) {
                reel.player.seekTo(0)
                reel.player.play()
            }
        }

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) handOver()
            }
        }
        reel.player.addListener(listener)
        onDispose { reel.player.removeListener(listener) }
    }

    // Time actually played while on screen, reported on leaving. Pauses and buffering don't count.
    val watched by rememberUpdatedState(onWatched)
    DisposableEffect(reel, active) {
        var playedMs = 0L
        var startedAt = 0L
        fun tick(playing: Boolean) {
            val now = SystemClock.elapsedRealtime()
            if (startedAt > 0) playedMs += ((now - startedAt) * reel.player.playbackParameters.speed).toLong()
            startedAt = if (playing) now else 0L
        }

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = tick(isPlaying)
        }
        if (active) {
            reel.player.addListener(listener)
            tick(reel.player.isPlaying)
        }
        onDispose {
            if (active) {
                tick(false)
                reel.player.removeListener(listener)
                // A clip that never loaded says nothing about what the viewer likes.
                val length = reel.player.duration
                if (length > 0) watched(playedMs, length)
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(url) {
                detectTapGestures(
                    onTap = { paused = !paused },
                    onDoubleTap = { o ->
                        val third = size.width / 3f
                        when {
                            o.x < third || o.x > third * 2 -> {
                                val forward = o.x > third * 2
                                val now = System.currentTimeMillis()
                                seekCount = if (forward == seekForward && now - lastSeekAt < 900) seekCount + 1 else 1
                                seekForward = forward
                                lastSeekAt = now
                                seekTrigger++
                                reel.seekBy(if (forward) 10_000L else -10_000L)
                            }

                            else -> onLike()
                        }
                    },
                    onLongPress = { holdFast = true },
                    onPress = {
                        tryAwaitRelease()
                        holdFast = false
                    },
                )
            },
    ) {
        ReelSurface(reel, Modifier.fillMaxSize())
        if (!reel.firstFrameShown && cover != null) {
            AsyncImage(cover, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }

    // Readability gradient behind caption and actions.
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(300.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))),
    )

    // Paused: big play button, with the lasting speed switch under it.
    if (paused) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { paused = false },
                contentAlignment = Alignment.Center,
            ) { Icon(Fa.Play, "Play", tint = Color.White, modifier = Modifier.size(26.dp).offset(x = 2.dp)) }
            Spacer(Modifier.height(16.dp))
            Text(
                if (fast) "Speed 2×" else "Speed 1×",
                color = if (fast) Color.Black else Color.White,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (fast) Color.White else Color.Black.copy(alpha = 0.45f))
                    .clickable { fast = !fast }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }

    SeekFlash(
        forward = seekForward,
        count = seekCount,
        trigger = seekTrigger,
        modifier = Modifier
            .align(if (seekForward) Alignment.CenterEnd else Alignment.CenterStart)
            .padding(horizontal = 28.dp),
    )

    // Holding: "2× ▶▶" pill.
    if (holdFast) {
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("2×", color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Icon(Fa.Forward, null, tint = Color.White, modifier = Modifier.size(12.dp))
        }
    }

    ReelSeekBar(
        position = position,
        duration = duration,
        onSeek = { reel.player.seekTo(it) },
        onScrubbing = onScrubbing,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** Photo/GIF reels (older posts): swipe between images, double-tap to like. */
@Composable
private fun BoxScope.ReelImages(
    post: Post,
    onLike: () -> Unit,
    active: Boolean,
    autoScroll: Boolean,
    onFinished: () -> Boolean,
    onWatched: (watchedMs: Long) -> Unit,
) {
    val media = post.media
    val inner = rememberPagerState { media.size }

    // Auto scroll gives each picture a few seconds, then moves on.
    val finished by rememberUpdatedState(onFinished)
    LaunchedEffect(active, autoScroll, inner.currentPage) {
        if (!active || !autoScroll) return@LaunchedEffect
        delay(PHOTO_MS)
        if (inner.currentPage < media.lastIndex) inner.animateScrollToPage(inner.currentPage + 1) else finished()
    }
    val watched by rememberUpdatedState(onWatched)
    DisposableEffect(post.id, active) {
        val shownAt = SystemClock.elapsedRealtime()
        onDispose { if (active) watched(SystemClock.elapsedRealtime() - shownAt) }
    }
    HorizontalPager(
        state = inner,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(post.id) { detectTapGestures(onDoubleTap = { onLike() }) },
        userScrollEnabled = media.size > 1,
    ) { i ->
        AsyncImage(media[i].url, post.content.ifBlank { null }, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
    if (media.size > 1) {
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp, start = 12.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(media.size) { i ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (i == inner.currentPage) 0.95f else 0.35f)),
                )
            }
        }
    }
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(300.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))),
    )
}
