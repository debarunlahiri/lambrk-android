package com.lambrk.android.ui.components

import androidx.compose.ui.unit.Dp
import android.view.LayoutInflater
import com.lambrk.android.R
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/** ExoPlayer wrapped for Compose; pauses with the lifecycle and releases on dispose. */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    url: String,
    playWhenReady: Boolean,
    modifier: Modifier = Modifier,
    showControls: Boolean = false,
    loop: Boolean = true,
    muted: Boolean = false,
    /** Set where the video can be pinched and dragged. */
    zoom: ZoomState? = null,
    /** In a scrolling list, where the video surface has to move with the content. */
    inList: Boolean = false,
    onFirstFrame: () -> Unit = {},
    startAtMs: Long = 0L,
    onPlayer: (Player) -> Unit = {},
    seekBarOnEdge: Boolean = false,
    playWhilePaused: Boolean = false,
    fullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    /** Raise this to start the video again, undoing a pause. */
    resumeRequest: Int = 0,
    /** Raise this to pause the video, as the controls would. */
    pauseRequest: Int = 0,
    /** Rounds the video's own corners; a clip around it doesn't reach the video surface on every phone. */
    cornerRadius: Dp = 0.dp,
    /** Fill the space even if that changes the picture's shape. */
    stretched: Boolean = false,
    onToggleStretch: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onControlsShown: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val player = remember(url) {
        com.lambrk.android.core.media.VideoCache.player(context).apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            if (startAtMs > 0) seekTo(startAtMs)
            prepare()
        }
    }
    LaunchedEffect(player) { onPlayer(player) }
    // What the person chose with the controls; swiping back to a paused video keeps it paused.
    var paused by remember(url) { mutableStateOf(false) }
    LaunchedEffect(resumeRequest) { if (resumeRequest > 0) paused = false }
    LaunchedEffect(pauseRequest) { if (pauseRequest > 0) paused = true }
    com.lambrk.android.core.media.KeepPlaying(player, wanted = playWhenReady && !paused, whilePaused = playWhilePaused)
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }

    val lifecycleOwner = LocalLifecycleOwner.current
    val firstFrame by rememberUpdatedState(onFirstFrame)
    DisposableEffect(lifecycleOwner, player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() = firstFrame()
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val view = if (inList) LayoutInflater.from(ctx).inflate(R.layout.player_in_list, null) as PlayerView else PlayerView(ctx)
                view.apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    useController = false // controls are drawn in Compose, see VideoControls
                    if (cornerRadius.value > 0f) {
                        val radius = cornerRadius.value * resources.displayMetrics.density
                        outlineProvider = object : android.view.ViewOutlineProvider() {
                            override fun getOutline(view: android.view.View, outline: android.graphics.Outline) =
                                outline.setRoundRect(0, 0, view.width, view.height, radius)
                        }
                        clipToOutline = true
                    }
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                }
            },
            update = {
                it.player = player
                it.resizeMode = if (stretched) AspectRatioFrameLayout.RESIZE_MODE_FILL else AspectRatioFrameLayout.RESIZE_MODE_FIT
                // The view itself is moved: a graphics layer doesn't carry a video surface with it.
                if (zoom != null) {
                    it.scaleX = zoom.scale
                    it.scaleY = zoom.scale
                    it.translationX = zoom.offset.x
                    it.translationY = zoom.offset.y + zoom.dragY
                }
            },
        )
        if (showControls) VideoControls(
            player, paused, onPausedChange = { paused = it }, seekBarOnEdge = seekBarOnEdge,
            fullscreen = fullscreen, onToggleFullscreen = onToggleFullscreen,
            stretched = stretched, onToggleStretch = onToggleStretch,
            onPrevious = onPrevious, onNext = onNext, onControlsShown = onControlsShown,
        )
    }
}
