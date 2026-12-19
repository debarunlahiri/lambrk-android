package com.lambrk.android.ui.feature.watch

import com.lambrk.android.ui.navigation.VideoWatchRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.compose.ui.draw.clipToBounds
import androidx.activity.compose.BackHandler
import com.lambrk.android.ui.feature.post.PostDetailState
import com.lambrk.android.domain.model.Comment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import com.lambrk.android.ui.navigation.AnalyticsRoute
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material.icons.filled.Replay
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.gestures.detectTapGestures
import android.graphics.Rect
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.feature.post.CommentComposer
import com.lambrk.android.ui.feature.post.CommentItem
import com.lambrk.android.ui.feature.post.CommentSort
import com.lambrk.android.ui.feature.post.PostDetailViewModel
import com.lambrk.android.ui.feature.share.toShareItem
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.util.timeAgo
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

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

    /** Asked for from the floating window; acted on once the app is full size again. */
    var goFull by rememberSaveable { mutableStateOf(startFullScreen) }

    /** Pulled down into the mini player, which now does the playing. */
    var minimized by remember { mutableStateOf(false) }
    post?.let { TrackWatching(it.id, if (minimized) null else player) }
    // Only one video at a time: this page replaces whatever was in the mini player.
    LaunchedEffect(Unit) { miniVideo = null }
    var resumes by remember { mutableIntStateOf(0) }
    val pip = rememberPictureInPicture(player, bounds, enabled = !minimized) { goFull = true; resumes++ }
    val full = rememberFullscreen(player, pip.active)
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
    val entry by nav.controller.currentBackStackEntryAsState()
    LaunchedEffect(entry) {
        val there = entry?.destination ?: return@LaunchedEffect
        if (there.hasRoute<VideoWatchRoute>() || minimized) return@LaunchedEffect
        val current = player ?: return@LaunchedEffect
        val shown = post?.media?.getOrNull(mediaIndex)?.takeIf { it.isVideo } ?: post?.media?.firstOrNull { it.isVideo }
        if (post != null && shown != null && current.playWhenReady && current.playbackState != Player.STATE_ENDED) {
            miniVideo = MiniVideo(post.id, mediaIndex, shown.url, startAtMs = current.currentPosition.coerceAtLeast(0L), paused = false)
            minimized = true
        }
    }
    val minimize by rememberUpdatedState(
        {
            val shown = post?.media?.getOrNull(mediaIndex)?.takeIf { it.isVideo } ?: post?.media?.firstOrNull { it.isVideo }
            if (post != null && shown != null && !minimized) {
                miniVideo = MiniVideo(
                    post.id, mediaIndex, shown.url,
                    startAtMs = player?.currentPosition?.coerceAtLeast(0L) ?: vm.resumeAt,
                    paused = player?.playWhenReady == false,
                )
                minimized = true
                nav.closeVideos()
            }
        },
    )

    Scaffold(
        contentWindowInsets = if (full.active) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
    ) { padding ->
        Column(Modifier
            .padding(padding)
            .fillMaxSize()) {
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
                    // Ahead of the offset, so the finger isn't measured against the thing it moves.
                    .pointerInput(Unit) {
                        val enough = 80.dp.toPx()
                        detectVerticalDragGestures(
                            onDragEnd = {
                                val far = pulled >= enough
                                pulled = 0f
                                // Pulling down leaves full screen first, then shrinks to the mini player.
                                if (far) if (fullScreen.active) fullScreen.exit() else minimize()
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
                if (video != null) {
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
                        zoom = zoom,
                        stretched = stretched,
                        onToggleStretch = if (full.active) ({ stretched = !stretched }) else null,
                        startAtMs = vm.resumeAt,
                        onPlayer = { player = it },
                        onControlsShown = { controlsShown = it },
                        onPrevious = if (nav.hasPreviousVideo()) nav::back else null,
                        onNext = nextVideo?.let { next -> { watch(next.id, next.media.indexOfFirst { it.isVideo }) } },
                        modifier = Modifier.fillMaxSize(),
                    )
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
                        IconButton(onClick = { if (full.active) full.exit() else nav.closeVideos() }, modifier = Modifier.align(Alignment.TopStart)) {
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
                else -> LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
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

/** One related video: its picture from edge to edge, as in the home feed, with what it is underneath. */
@Composable
private fun RelatedRow(video: Post) {
    val watch = LocalWatchVideo.current
    val index = video.media.indexOfFirst { it.isVideo }
    if (index < 0) return
    val c = Lambrk.colors
    Column(Modifier.fillMaxWidth().clickable { watch(video.id, index) }.padding(bottom = 10.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
            // Fitted, as the feed does, so an upright video isn't cut down to a strip.
            AsyncImage(video.media[index].thumbnailUrl, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                Icon(Fa.Play, null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(video.author, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    video.title?.takeIf { it.isNotBlank() } ?: video.content.ifBlank { "Video" },
                    fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${video.author.displayName} · ${compact(video.viewCount)} views · ${timeAgo(video.createdAt)}",
                    color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Only the creator sees this: the way to the video's numbers. */
@Composable
private fun AnalyticsLink(onClick: () -> Unit) {
    val c = Lambrk.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).clip(RoundedCornerShape(16.dp)).background(c.surface)
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("View analytics", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Icon(Fa.ChevronRight, null, tint = c.muted, modifier = Modifier.size(14.dp))
    }
}

/** Shown over a finished video: watch it again, or go on to another. */
@Composable
private fun EndScreen(upNext: List<Post>, onReplay: () -> Unit) {
    val watch = LocalWatchVideo.current
    Column(
        // Swallows taps, so the controls underneath don't react.
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .pointerInput(Unit) { detectTapGestures { } },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TextButton(onClick = onReplay) {
            Icon(Icons.Filled.Replay, null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text("Replay", color = Color.White, fontWeight = FontWeight.Bold)
        }
        if (upNext.isNotEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(upNext, key = { it.id }) { next ->
                    val index = next.media.indexOfFirst { it.isVideo }
                    if (index >= 0) {
                        Column(Modifier
                            .width(140.dp)
                            .clickable { watch(next.id, index) }) {
                            AsyncImage(
                                next.media[index].thumbnailUrl, null, contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.DarkGray),
                            )
                            Text(
                                next.title?.takeIf { it.isNotBlank() } ?: next.content.ifBlank { "Video" },
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            Text(
                                next.author.displayName,
                                color = Color.LightGray,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** One of the best comments at a time, moving on every few seconds; a tap opens them all. */
@Composable
private fun CommentPill(count: Int, top: List<Comment>, onClick: () -> Unit) {
    val c = Lambrk.colors
    var turn by remember { mutableIntStateOf(0) }
    LaunchedEffect(top) {
        while (top.size > 1) {
            delay(4_000)
            turn++
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).clip(CircleShape).background(c.surface)
            .clickable(onClickLabel = "Open comments", onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (count > 0) compact(count) else "", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        if (count > 0) Spacer(Modifier.width(10.dp))
        AnimatedContent(
            targetState = top.getOrNull(if (top.isEmpty()) 0 else turn % top.size),
            transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
            label = "comment",
            modifier = Modifier.weight(1f),
        ) { comment ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (comment == null) {
                    Text(if (count > 0) "See comments" else "Add a comment…", color = c.muted, style = MaterialTheme.typography.bodyMedium)
                } else {
                    UserAvatar(comment.author, 24.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(comment.content, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(Fa.ChevronDown, null, tint = c.muted, modifier = Modifier.size(11.dp))
    }
}

/** All the comments, with the box to write one at the bottom. */
@Composable
private fun CommentsPanel(
    s: PostDetailState, me: String?, nav: AppNavigator, vm: PostDetailViewModel, commentBox: FocusRequester, onDismiss: () -> Unit,
) {
    val list = rememberLazyListState()
    list.OnNearEnd { vm.loadComments() }
    BackHandler(onBack = onDismiss)
    val close by rememberUpdatedState(onDismiss)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Pulling the header down closes it, as the ✕ and back do.
        Row(
            Modifier.fillMaxWidth().pointerInput(Unit) {
                var pulled = 0f
                detectVerticalDragGestures(onDragStart = { pulled = 0f }, onDragEnd = { if (pulled > 48.dp.toPx()) close() }) { change, amount ->
                    change.consume()
                    pulled += amount
                }
            }.padding(top = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(Modifier.weight(1f)) { SectionTitle("Comments (${s.post?.commentCount ?: 0})") }
            IconButton(onClick = onDismiss) { Icon(Fa.Close, "Close comments", modifier = Modifier.size(16.dp)) }
        }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CommentSort.entries.forEach { sort ->
                    FilterChip(selected = s.sort == sort, onClick = { vm.setSort(sort) }, label = { Text(sort.label) })
                }
            }
            LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 12.dp)) {
                if (s.comments.isEmpty() && !s.commentsLoading) {
                    item { EmptyState("Be the first to chime in", "No comments yet. Say something nice, smart or funny", EmptyArt.Comments) }
                }
                items(s.comments, key = { it.id }) { comment ->
                    CommentItem(comment, depth = 0, me = me, nav = nav, onReply = vm::replyTo, onVote = vm::voteComment, onDelete = vm::deleteComment)
                }
                if (s.commentsLoading) item { LoadingState() }
            }
            CommentComposer(s.draft, s.replyTo, s.sending, vm::onDraft, vm::sendComment, commentBox) { vm.replyTo(null) }
    }
}

/** Title and description; a tap opens and closes it. */
@Composable
private fun Details(post: Post) {
    val c = Lambrk.colors
    var open by rememberSaveable { mutableStateOf(false) }
    // A post with no title of its own is named by the start of its text.
    val title = post.title?.takeIf { it.isNotBlank() } ?: post.content.lineSequence().firstOrNull { it.isNotBlank() } ?: "Video"
    Column(Modifier
        .fillMaxWidth()
        .clickable { open = !open }
        .padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "${compact(post.viewCount)} views · ${timeAgo(post.createdAt)}  " + if (open) "Show less" else "…more",
            color = c.muted, style = MaterialTheme.typography.bodySmall,
        )
        if (open && post.content.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            ExpandableText(
                AnnotatedString(post.content),
                style = MaterialTheme.typography.bodyMedium,
                collapsible = false,
                linkColor = c.accent,
            )
        }
        if (open) VideoLabels(post)
    }
}

/** The category and tags, at the foot of the opened description. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoLabels(post: Post) {
    val c = Lambrk.colors
    post.categoryName?.let {
        Spacer(Modifier.height(12.dp))
        Text("Category: $it", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
    if (post.tags.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            post.tags.forEach {
                Text(
                    it, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(c.surface)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** Who posted it, how many follow them, and a button to follow or stop following. */
@Composable
private fun AuthorRow(author: User, profile: User?, me: String?, busy: Boolean, nav: AppNavigator, onFollow: () -> Unit) {
    val c = Lambrk.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { nav.user(author.username) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(author, 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    author.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (author.isVerified) {
                    Spacer(Modifier.width(4.dp)); VerifiedBadge()
                }
            }
            // Missing when the person keeps the number to themselves.
            profile?.followerCount?.let {
                Text(
                    "${compact(it)} ${if (it == 1) "follower" else "followers"}",
                    color = c.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (profile != null && profile.id != me && profile.canShowFollowButton) {
            Spacer(Modifier.width(10.dp))
            val followed = profile.isFollowedByMe || profile.followRequested
            Text(
                when {
                    profile.isFollowedByMe -> "Following"
                    profile.followRequested -> "Requested"
                    else -> "Follow"
                },
                color = if (followed) c.foreground else c.background,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (followed) c.surface else c.foreground)
                    .clickable(enabled = !busy, onClick = onFollow)
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
private fun Actions(post: Post, onVote: (Vote) -> Unit, onShare: () -> Unit, onSave: () -> Unit) {
    Row(Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        val liked = post.userVote == Vote.LIKE
        val disliked = post.userVote == Vote.DISLIKE
        Pill(if (liked) Fa.ThumbsUpSolid else Fa.ThumbsUp, compact(post.likeCount), "Like", liked) { onVote(Vote.LIKE) }
        Pill(if (disliked) Fa.ThumbsDownSolid else Fa.ThumbsDown, compact(post.dislikeCount), "Dislike", disliked) { onVote(Vote.DISLIKE) }
        Pill(Fa.ShareAlt, "Share", "Share", false, onShare)
        Pill(
            if (post.isBookmarked) Fa.BookmarkSolid else Fa.Bookmark,
            if (post.isBookmarked) "Saved" else "Save",
            "Save",
            post.isBookmarked,
            onSave,
        )
    }
}

@Composable
private fun Pill(icon: ImageVector, label: String, description: String, active: Boolean, onClick: () -> Unit) {
    val c = Lambrk.colors
    val tint = if (active) c.accent else c.foreground
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(c.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = tint, style = MaterialTheme.typography.labelMedium)
    }
}
