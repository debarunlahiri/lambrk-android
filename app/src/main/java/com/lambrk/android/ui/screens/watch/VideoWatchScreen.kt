package com.lambrk.android.ui.screens.watch

import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import coil3.compose.AsyncImage
import com.lambrk.android.core.media.PlaybackNotification
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.share.toShareItem
import com.lambrk.android.ui.components.watch.Actions
import com.lambrk.android.ui.components.watch.AnalyticsLink
import com.lambrk.android.ui.components.watch.AuthorRow
import com.lambrk.android.ui.components.watch.CommentPill
import com.lambrk.android.ui.components.watch.CommentsPanel
import com.lambrk.android.ui.components.watch.Details
import com.lambrk.android.ui.components.watch.EndScreen
import com.lambrk.android.ui.components.watch.MiniVideo
import com.lambrk.android.ui.components.watch.RelatedRow
import com.lambrk.android.ui.components.watch.arrivingVideo
import com.lambrk.android.ui.components.watch.miniVideo
import com.lambrk.android.ui.components.watch.movingFrom
import com.lambrk.android.ui.components.watch.videoTitle
import com.lambrk.android.ui.components.watch.rememberFullscreen
import com.lambrk.android.ui.components.watch.rememberPictureInPicture
import com.lambrk.android.ui.navigation.AnalyticsRoute
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.LambrkMotion
import com.lambrk.android.ui.navigation.VideoWatchRoute
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.post.PostDetailViewModel
import com.lambrk.android.ui.viewmodels.shared.*
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Videos opened since the app started. */
private val watchedThisRun = mutableSetOf<String>()

/** A post's video on its own page: player on top, then details, actions and comments. */
@Composable
fun VideoWatchScreen(nav: AppNavigator, mediaIndex: Int, startFullScreen: Boolean, vm: PostDetailViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val listState = rememberLazyListState()
    listState.OnNearEnd { vm.loadUpNext() }
    val commentBox = remember { FocusRequester() }
    var player by remember { mutableStateOf<Player?>(null) }
    var controlsShown by remember { mutableStateOf(true) }
    val share = LocalShareItem.current
    val post = s.post
    val watch = LocalWatchVideo.current
    remember(post?.id) { miniVideo?.takeIf { it.postId == post?.id }?.also { vm.resumeAt = it.positionMs } }
    // Next is the best suggestion not already watched in this run, so it doesn't bounce between two.
    LaunchedEffect(post?.id) { post?.let { watchedThisRun += it.id } }
    val nextVideo = s.upNext.firstOrNull { it.id !in watchedThisRun && it.media.any { m -> m.isVideo } }

    var ended by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        val playing = player
        val listener = object : Player.Listener {
            // Seeking back from the end clears it too.
            override fun onPlaybackStateChanged(playbackState: Int) {
                ended = playbackState == Player.STATE_ENDED
            }
        }
        ended = playing?.playbackState == Player.STATE_ENDED
        playing?.addListener(listener)
        onDispose { playing?.removeListener(listener) }
    }
    LaunchedEffect(post?.id) {
        if (post == null) return@LaunchedEffect
        vm.loadUpNext()
        vm.loadTopComments()
    }
    var showComments by rememberSaveable { mutableStateOf(false) }

    // Again on coming back, in case they were followed from their profile meanwhile.
    LaunchedEffect(post?.author?.username) { vm.loadAuthor() }

    LaunchedEffect(player) {
        val playing = player ?: return@LaunchedEffect
        // Remembered so that coming back to this page carries on from the same spot.
        while (true) {
            delay(500)
            vm.resumeAt = playing.currentPosition
        }
    }

    var bounds by remember { mutableStateOf<Rect?>(null) }

    // Opened from the mini player: the video grows from there, a still picture until it has arrived.
    val arrival = remember { arrivingVideo }
    val grown = remember { Animatable(if (arrival == null) 1f else 0f) }
    var showing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        grown.animateTo(1f, tween(LambrkMotion.MEDIUM, easing = LambrkMotion.Emphasized))
        arrivingVideo = null
    }

    /** Asked for from the floating window; acted on once the app is full size again. */
    var goFull by rememberSaveable { mutableStateOf(startFullScreen) }

    /** Pulled down into the mini player, which now does the playing. */
    var minimized by remember { mutableStateOf(false) }
    post?.let { TrackWatching(it.id, if (minimized) null else player) }
    // Only one video at a time: this page replaces whatever was in the mini player.
    LaunchedEffect(Unit) { miniVideo = null }
    var resumes by remember { mutableIntStateOf(0) }
    val entry by nav.controller.currentBackStackEntryAsState()
    // While one video's page gives way to another both are composed; only the one on top may float.
    val pageId = (LocalLifecycleOwner.current as? NavBackStackEntry)?.id
    val onTop = entry?.id == pageId
    val pip = rememberPictureInPicture(player, bounds, enabled = !minimized && onTop) { goFull = true; resumes++ }
    val full = rememberFullscreen(player, pip.active)
    var pauses by remember { mutableIntStateOf(0) }
    post?.let {
        PlaybackNotification(
            player, it.videoTitle(), it.author.displayName,
            (it.media.getOrNull(mediaIndex)?.takeIf { m -> m.isVideo } ?: it.media.firstOrNull { m -> m.isVideo })?.thumbnailUrl,
            onPlay = { resumes++ },
            onPause = { pauses++ },
            enabled = !minimized && onTop,
            onPrevious = if (nav.hasPreviousVideo()) nav::back else null,
            onNext = nextVideo?.let { next -> { watch(next.id, next.media.indexOfFirst { m -> m.isVideo }) } },
        )
    }
    val fullScreen by rememberUpdatedState(full)
    LaunchedEffect(goFull, pip.active) {
        if (goFull && !pip.active) {
            full.enter()
            goFull = false
        }
    }
    /** Nothing but the video: floating, or filling the screen. */
    val videoOnly = pip.active || full.active
    // Full screen only: pinched, dragged about or stretched. Leaving puts the picture back.
    val zoom = remember { ZoomState() }
    var stretched by remember { mutableStateOf(false) }
    LaunchedEffect(full.active) {
        if (!full.active) {
            zoom.reset()
            stretched = false
        }
    }
    // How far the video has been pulled down; far enough and it becomes the floating window.
    var pulled by remember { mutableFloatStateOf(0f) }
    // Leaving for another part of the app (back, ✕, a profile) takes a playing video along in the mini
    // player. Going to another video doesn't, and neither does leaving one that is paused or finished.
    LaunchedEffect(entry) {
        val there = entry?.destination ?: return@LaunchedEffect
        if (there.hasRoute<VideoWatchRoute>() || minimized) return@LaunchedEffect
        val current = player ?: return@LaunchedEffect
        val shown = post?.media?.getOrNull(mediaIndex)?.takeIf { it.isVideo } ?: post?.media?.firstOrNull { it.isVideo }
        if (post != null && shown != null && current.playWhenReady && current.playbackState != Player.STATE_ENDED) {
            miniVideo = MiniVideo(post.id, mediaIndex, shown.url, startAtMs = current.currentPosition.coerceAtLeast(0L), paused = false)
                .also {
                    it.title = post.videoTitle()
                    it.author = post.author.displayName
                    it.leaving(bounds, shown.thumbnailUrl)
                }
            minimized = true
        }
    }
    val minimize by rememberUpdatedState(
        { drop: Float ->
            val shown = post?.media?.getOrNull(mediaIndex)?.takeIf { it.isVideo } ?: post?.media?.firstOrNull { it.isVideo }
            if (post != null && shown != null && !minimized) {
                miniVideo = MiniVideo(
                    post.id, mediaIndex, shown.url,
                    startAtMs = player?.currentPosition?.coerceAtLeast(0L) ?: vm.resumeAt,
                    paused = player?.playWhenReady == false,
                ).also {
                    it.title = post.videoTitle()
                    it.author = post.author.displayName
                    it.leaving(bounds, shown.thumbnailUrl, drop)
                }
                minimized = true
                nav.closeVideos()
            }
        },
    )
    // ✕ and back: a playing video shrinks into the mini player, any other just closes.
    val leave = {
        val current = player
        if (current != null && current.playWhenReady && current.playbackState != Player.STATE_ENDED &&
            post?.media?.any { it.isVideo } == true
        ) minimize(0f) else nav.closeVideos()
    }
    // With another video underneath, back goes to that one as usual.
    BackHandler(enabled = onTop && !full.active && !showComments && !nav.hasPreviousVideo(), onBack = leave)

    Scaffold(
        contentWindowInsets = if (full.active) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            val video = post?.media?.getOrNull(mediaIndex)?.takeIf { it.isVideo } ?: post?.media?.firstOrNull { it.isVideo }
            Box(
                // Above what follows, so the seek bar hanging off its edge is drawn and touched first.
                Modifier
                    .zIndex(1f)
                    .fillMaxWidth()
                    // Floating or full screen, the video is all there is.
                    .then(if (videoOnly) Modifier.weight(1f) else Modifier.aspectRatio(16f / 9f))
                    .onGloballyPositioned {
                        val r = it.boundsInWindow()
                        if (!pip.active) bounds = Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
                    }
                    // After the measuring above, which is of where the video ends up.
                    .movingFrom(
                        arrival?.from,
                        bounds?.let {
                            androidx.compose.ui.geometry.Rect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat())
                        },
                    ) { grown.value }
                    // Ahead of the offset, so the finger isn't measured against the thing it moves.
                    .pointerInput(Unit) {
                        val enough = 80.dp.toPx()
                        detectVerticalDragGestures(
                            onDragEnd = {
                                val far = pulled >= enough
                                val drop = pulled
                                pulled = 0f
                                // Pulling down leaves full screen first, then shrinks to the mini player.
                                if (far) if (fullScreen.active) fullScreen.exit() else minimize(drop)
                            },
                            onDragCancel = { pulled = 0f },
                        ) { change, amount ->
                            change.consume()
                            pulled = (pulled + amount).coerceIn(0f, enough * 1.5f)
                        }
                    }
                    // Inside the pull-down, so a zoomed picture is dragged about instead.
                    .then(if (full.active) Modifier.pinchAndDrag(zoom) else Modifier)
                    .offset { IntOffset(0, pulled.roundToInt()) }
                    .background(Color.Black)
                    // Keeps the controls clear of a camera cutout when sideways.
                    .then(if (full.active) Modifier.displayCutoutPadding() else Modifier)
                    // The controls pad for the navigation bar, which is nowhere near this player.
                    .consumeWindowInsets(WindowInsets.navigationBars),
            ) {
                // A video surface can't be scaled on its way, so the player waits for the move to end.
                if (video != null && (arrival == null || grown.value == 1f)) {
                    VideoPlayer(
                        video.url,
                        playWhenReady = !minimized && !ended,
                        loop = false,
                        showControls = !pip.active, // Full screen has nothing below for the bar to overlap.
                        seekBarOnEdge = !full.active,
                        fullscreen = full.active,
                        onToggleFullscreen = full.toggle,
                        playWhilePaused = true,
                        resumeRequest = resumes,
                        pauseRequest = pauses,
                        zoom = zoom,
                        stretched = stretched,
                        onToggleStretch = if (full.active) ({ stretched = !stretched }) else null,
                        startAtMs = vm.resumeAt,
                        onPlayer = { player = it },
                        onControlsShown = { controlsShown = it },
                        onPrevious = if (nav.hasPreviousVideo()) nav::back else null,
                        onNext = nextVideo?.let { next -> { watch(next.id, next.media.indexOfFirst { it.isVideo }) } },
                        modifier = Modifier.fillMaxSize(),
                        onFirstFrame = { showing = true },
                    )
                }
                if (arrival != null && !showing) {
                    AsyncImage(arrival.thumbnailUrl, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                }
                if (ended && !pip.active) {
                    EndScreen(
                        s.upNext,
                        onReplay = {
                            player?.seekTo(0)
                            ended = false
                        },
                    )
                }
                // These come and go with the player's own controls; a finished video keeps them.
                androidx.compose.animation.AnimatedVisibility(
                    !pip.active && (controlsShown || ended || video == null),
                    enter = fadeIn(), exit = fadeOut(), modifier = Modifier.matchParentSize(),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        IconButton(
                            onClick = { if (full.active) full.exit() else leave() },
                            modifier = Modifier.align(Alignment.TopStart)
                        ) {
                            Icon(Fa.Close, "Close", tint = Color.White)
                        }
                        pip.enter?.let { enter ->
                            IconButton(onClick = enter, modifier = Modifier.align(Alignment.TopEnd)) {
                                Icon(Icons.Filled.PictureInPictureAlt, "Picture in picture", tint = Color.White)
                            }
                        }
                    }
                }
            }
            // Comments open over what is below the video, which stays in view and keeps playing.
            if (!videoOnly) Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().consumeWindowInsets(padding)) {
                when {
                    s.loading -> LoadingState()
                    post == null -> ErrorState(s.error ?: "Video not found", vm::load)
                    else -> LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item { Details(post) }
                        item { AuthorRow(post.author, s.author, me, s.following, nav, vm::toggleFollow) }
                        item {
                            Actions(
                                post,
                                onVote = { vm.vote(post, it) },
                                onShare = { share(post.toShareItem().copy(atMs = player?.currentPosition?.coerceAtLeast(0L) ?: 0L)) },
                                onSave = { vm.toggleBookmark(post) },
                            )
                            HorizontalDivider(color = Lambrk.colors.border)
                        }
                        if (post.author.id == me) item { AnalyticsLink { nav.open(AnalyticsRoute(post.id)) } }
                        item { CommentPill(post.commentCount, s.topComments) { showComments = true } }
                        if (s.upNext.isNotEmpty()) item { SectionTitle("Suggested videos") }
                        items(s.upNext, key = { "rel-" + it.id }) { RelatedRow(it) }
                        if (s.upNextLoading) item { LoadingState() }
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    showComments && post != null, enter = slideInVertically { it }, exit = slideOutVertically { it },
                ) {
                    CommentsPanel(s, me, nav, vm, commentBox) { showComments = false; vm.loadTopComments() }
                }
            }
        }
    }
}

/**
 * Two fingers zoom up to four times; once zoomed, one finger moves the picture. At normal size a
 * single finger is left alone, for taps and pulling down.
 */
internal fun Modifier.pinchAndDrag(zoom: ZoomState): Modifier = pointerInput(zoom) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var travelled = Offset.Zero
        do {
            val event = awaitPointerEvent()
            // The seek bar has it.
            if (event.changes.any { it.isConsumed }) break
            val pan = event.calculatePan()
            travelled += pan
            val pinching = event.changes.count { it.pressed } >= 2
            // A little slop, so taps on a zoomed picture still reach the controls.
            if (pinching || (zoom.zoomed && travelled.getDistance() > viewConfiguration.touchSlop)) {
                val scale = if (pinching) (zoom.scale * event.calculateZoom()).coerceIn(1f, 4f) else zoom.scale
                val x = size.width * (scale - 1f) / 2f
                val y = size.height * (scale - 1f) / 2f
                // The spot between the fingers stays put while the size changes.
                val from =
                    if (pinching) event.calculateCentroid(useCurrent = false) - Offset(size.width / 2f, size.height / 2f) else zoom.offset
                val moved = from - (from - zoom.offset) * (scale / zoom.scale) + pan
                zoom.offset = Offset(moved.x.coerceIn(-x, x), moved.y.coerceIn(-y, y))
                zoom.scale = scale
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            }
        } while (event.changes.any { it.pressed })
    }
}
