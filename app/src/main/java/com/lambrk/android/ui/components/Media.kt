package com.lambrk.android.ui.components

import androidx.compose.ui.unit.Dp
import android.view.LayoutInflater
import com.lambrk.android.R
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.Media
import com.lambrk.android.ui.theme.Lambrk

/**
 * A post's media edge to edge, as on X and Instagram. Several items swipe sideways in a pager with a
 * counter and dots. The frame takes the first item's shape, kept between 4:5 and 1.91:1.
 */
/** The tallest a post's media frame may be in a feed. */
private val MEDIA_MAX_HEIGHT = 420.dp

@Composable
fun MediaCarousel(
    media: List<Media>,
    modifier: Modifier = Modifier,
    /** Where a tapped video goes, given its place in [media]; without it, the full-screen viewer. */
    onOpenVideo: ((Int) -> Unit)? = null,
) {
    if (media.isEmpty()) return
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var ratio by rememberSaveable(media[0].url) { mutableFloatStateOf(4f / 3f) }
    val pager = rememberPagerState { media.size }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Tall media is capped at MEDIA_MAX_HEIGHT: the frame gets wider than the media's own shape and crops.
        // A plain layout modifier, not BoxWithConstraints: subcomposition per post is costly in a scrolling feed.
        Box(
            Modifier.fillMaxWidth().layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = minOf((width / ratio).roundToInt(), MEDIA_MAX_HEIGHT.roundToPx())
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) { placeable.place(0, 0) }
            },
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { it }) { page ->
                MediaTile(
                    // The full-screen viewer has its own sound, so the one underneath stops.
                    media[page], Modifier.fillMaxSize(), mayPlay = viewerIndex == null,
                    onSize = { width, height -> if (page == 0) ratio = (width / height).coerceIn(0.8f, 1.91f) },
                ) {
                    if (onOpenVideo != null && media[page].isVideo) onOpenVideo(page) else viewerIndex = page
                }
            }
            if (media.size > 1) {
                Text(
                    "${pager.currentPage + 1}/${media.size}", color = Color.White, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                        .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        if (media.size > 1) PagerDots(pager, Modifier.padding(top = 2.dp))
    }
    viewerIndex?.let { start -> MediaViewer(media, start) { viewerIndex = null } }
}

/**
 * A short buzz. Driven directly because Compose's lighter haptics are silent on many phones.
 */
private fun Vibrator.buzz(millis: Long) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        @Suppress("DEPRECATION")
        vibrate(millis)
    }
}

/** Dots under a pager. Holding them and dragging sideways runs through the pages, as on Instagram. */
@Composable
private fun PagerDots(pager: PagerState, modifier: Modifier = Modifier) {
    val c = Lambrk.colors
    val scope = rememberCoroutineScope()
    val vibrator = LocalContext.current.getSystemService(Vibrator::class.java)
    var scrubbing by remember { mutableStateOf(false) }

    Box(
        modifier
            .pointerInput(pager) {
                // How far the finger travels for one page.
                val step = 16.dp.toPx()
                var startPage = 0
                var target = 0
                var travelled = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        scrubbing = true
                        startPage = pager.currentPage
                        target = startPage
                        travelled = 0f
                        vibrator.buzz(35)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        travelled += amount.x
                        val page = (startPage + (travelled / step).roundToInt()).coerceIn(0, pager.pageCount - 1)
                        if (page != target) {
                            target = page
                            vibrator.buzz(18)
                            scope.launch { pager.scrollToPage(page) }
                        }
                    },
                    onDragEnd = { scrubbing = false },
                    onDragCancel = { scrubbing = false },
                )
            }
            // Much bigger than the dots themselves, so they are easy to catch.
            .padding(horizontal = 24.dp, vertical = 4.dp),
    ) {
        Row(
            Modifier
                .clip(CircleShape)
                .background(if (scrubbing) c.surface else Color.Transparent)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(pager.pageCount) { i ->
                val color = if (i == pager.currentPage) c.accent else c.muted.copy(alpha = 0.4f)
                Box(Modifier.size(if (scrubbing) 8.dp else 6.dp).clip(CircleShape).background(color))
            }
        }
    }
}

/** A video plays by itself once this much of it is on screen, and pauses below it. */
private const val PLAY_WHEN_VISIBLE = 0.6f

/** One sound setting for every video in the lists, silent until someone turns it on. */
private var listVideosMuted by mutableStateOf(true)

/** Whether videos in lists start by themselves; set in Settings. */
val LocalVideoAutoplay = compositionLocalOf { true }

/** The video whose play button was last tapped; while it stays in view it is the one that plays. */
private var chosenVideo by mutableStateOf<Any?>(null)

/** How long a video stays in view before its player is made. */
private const val START_AFTER_MS = 250L

/** How much of each video in a list is on screen, so that only the most visible one plays. */
private val videosOnScreen = mutableStateMapOf<Any, Float>()

@Composable
private fun MediaTile(media: Media, modifier: Modifier, mayPlay: Boolean, onSize: (Float, Float) -> Unit, onClick: () -> Unit) {
    val key = remember { Any() }
    DisposableEffect(key) { onDispose { videosOnScreen.remove(key) } }
    val inView by remember {
        derivedStateOf {
            val chosen = chosenVideo?.takeIf { (videosOnScreen[it] ?: 0f) >= PLAY_WHEN_VISIBLE }
            (videosOnScreen[key] ?: 0f) >= PLAY_WHEN_VISIBLE && (chosen ?: videosOnScreen.maxByOrNull { it.value }?.key) === key
        }
    }
    val autoplay = LocalVideoAutoplay.current
    // What the person chose with the button; until then the Settings choice decides.
    var choice by remember(media.url) { mutableStateOf<Boolean?>(null) }
    val wanted = choice ?: autoplay
    val playing = media.isVideo && mayPlay && inView && wanted
    val play = { choice = true; chosenVideo = key }
    // The player is made the first time it's needed and then kept, so a video resumes where it was.
    var started by remember(media.url) { mutableStateOf(false) }
    // Building a player is heavy, so wait until the video has stayed in view: one that is only
    // scrolled past never gets one, and the list doesn't hitch.
    LaunchedEffect(playing) {
        if (playing && !started) {
            delay(START_AFTER_MS)
            started = true
        }
    }
    var showing by remember(media.url) { mutableStateOf(false) }

    Box(
        modifier
            .then(
                if (media.isVideo) Modifier.onGloballyPositioned {
                    val seen = it.boundsInWindow()
                    val whole = it.size.width.toFloat() * it.size.height
                    videosOnScreen[key] = if (whole > 0f) seen.width * seen.height / whole else 0f
                } else Modifier,
            )
            .background(if (media.isVideo) Color.Black else Lambrk.colors.surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (started) {
            VideoPlayer(
                media.url, playWhenReady = playing, muted = listVideosMuted, inList = true,
                onFirstFrame = { showing = true }, modifier = Modifier.matchParentSize(),
            )
        }
        // The cover stays over the player until there is a picture, fitted the same way as the video,
        // so nothing moves or goes black when playing starts.
        if (!media.isVideo || !showing) {
            AsyncImage(
                model = if (media.isVideo) media.thumbnailUrl ?: media.url else media.url,
                contentDescription = null,
                contentScale = if (media.isVideo) ContentScale.Fit else ContentScale.Crop,
                onSuccess = { state ->
                    val size = state.painter.intrinsicSize
                    if (size.isSpecified && size.width > 0f && size.height > 0f) onSize(size.width, size.height)
                },
                modifier = Modifier.matchParentSize(),
            )
        }
        if (started) {
            // Over the player view, so a tap still opens the viewer.
            Box(Modifier.matchParentSize().clickable(onClickLabel = "Open video", onClick = onClick))
            // Drawn after that, so the buttons don't open the viewer.
            Row(Modifier.align(Alignment.BottomEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TileButton(if (playing) Fa.Pause else Fa.Play, if (playing) "Pause" else "Play") {
                    if (playing) choice = false else play()
                }
                TileButton(if (listVideosMuted) Fa.VolumeOff else Fa.VolumeOn, if (listVideosMuted) "Unmute" else "Mute") {
                    listVideosMuted = !listVideosMuted
                }
            }
        }
        if (media.isVideo && !playing) {
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = play),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Fa.Play, "Play", tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
    }
}

/** A small round button over a video in a list. */
@Composable
private fun TileButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(16.dp)) }
}

/** Full-screen swipeable viewer (ImagePreviewModal on the web). */
@Composable
fun MediaViewer(
    media: List<Media>,
    startIndex: Int,
    /** For videos the player can't stream: where to play one from once fetched, null if that failed. */
    videoSource: (suspend (Media) -> String?)? = null,
    /** Buttons for the page on show, at the top left. */
    actions: @Composable (page: Int) -> Unit = {},
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val pager = rememberPagerState(initialPage = startIndex) { media.size }
        var chrome by remember { mutableStateOf(true) }
        var zoomed by remember { mutableStateOf(false) }
        var dragAway by remember { mutableFloatStateOf(0f) }
        // A video's own taps drive its controls, so the close button stays put there.
        val showChrome = chrome || media.getOrNull(pager.currentPage)?.isVideo == true
        LaunchedEffect(pager.currentPage) { zoomed = false; dragAway = 0f }

        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - dragAway))) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), userScrollEnabled = !zoomed) { page ->
                val m = media[page]
                if (m.isVideo) {
                    // Its own taps drive the controls; pinch and swipe-to-close work as on a photo.
                    val zoom = remember(m.url) { ZoomState() }
                    ZoomableBox(
                        zoom,
                        active = page == pager.currentPage,
                        onZoomChange = { zoomed = it },
                        onDismiss = onDismiss,
                        onDragAway = { dragAway = it },
                    ) {
                        // Null while it's being fetched, empty if it couldn't be.
                        val source by produceState(if (videoSource == null) m.url else null, m.url) {
                            if (videoSource != null) value = videoSource(m).orEmpty()
                        }
                        val ready = source
                        when {
                            ready == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
                            ready.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Couldn't load this video", color = Color.White) }
                            else -> VideoPlayer(ready, playWhenReady = page == pager.currentPage, showControls = true, modifier = Modifier.fillMaxSize(), zoom = zoom)
                        }
                    }
                } else {
                    ZoomableImage(
                        model = m.url,
                        active = page == pager.currentPage,
                        onTap = { chrome = !chrome },
                        onZoomChange = { zoomed = it },
                        onDismiss = onDismiss,
                        onDragAway = { dragAway = it },
                    )
                }
            }
            if (showChrome && dragAway == 0f) {
                Box(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp)) { actions(pager.currentPage) }
                IconButton(onClick = onDismiss, modifier = Modifier.statusBarsPadding().padding(8.dp).align(Alignment.TopEnd)) {
                    Icon(Fa.Close, "Close", tint = Color.White)
                }
                if (media.size > 1) {
                    Text(
                        "${pager.currentPage + 1} / ${media.size}", color = Color.White,
                        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(20.dp),
                    )
                }
            }
        }
    }
}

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
