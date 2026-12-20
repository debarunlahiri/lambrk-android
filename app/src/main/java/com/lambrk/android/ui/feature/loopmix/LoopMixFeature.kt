package com.lambrk.android.ui.feature.loopmix

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.media3.common.Player
import com.lambrk.android.core.datastore.LoopMixPrefs
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.base.PostsViewModel
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.saveable.rememberSaveable
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.LightSystemBarIcons
import com.lambrk.android.ui.components.UserAvatar
import com.lambrk.android.ui.components.LocalSharePost
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.ComposeKind
import com.lambrk.android.ui.navigation.ComposeRoute
import com.lambrk.android.ui.theme.LikeRed
import com.lambrk.android.ui.util.compact
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ─── State ───

data class LoopMixState(
    val type: String = "ALL",
    val posts: List<Post> = emptyList(),
    val page: Int = 0,
    val last: Boolean = false,
    val loading: Boolean = true,
    val error: String? = null,
    val refreshing: Boolean = false,
    /** Goes up with each finished pull-to-refresh, to send the pager back to the top. */
    val refreshes: Int = 0,
)

private val filters = listOf("ALL" to "For you", "NEW" to "Latest")

@HiltViewModel
class LoopMixViewModel @Inject constructor(
    postRepository: PostRepository,
    authRepository: AuthRepository,
    savedStateHandle: SavedStateHandle,
    private val prefs: LoopMixPrefs,
) : PostsViewModel(postRepository, authRepository) {

    /** Set when opened as [com.lambrk.android.ui.navigation.LoopMixPlayerRoute]: this clip plays first. */
    val startPostId: String? = savedStateHandle.get<String>("postId")
    private var pinned: Post? = null

    private val _state = MutableStateFlow(LoopMixState())
    val state: StateFlow<LoopMixState> = _state.asStateFlow()
    private var loadJob: Job? = null

    val autoScroll: StateFlow<Boolean> = prefs.autoScroll

    fun toggleAutoScroll() = prefs.setAutoScroll(!prefs.autoScroll.value)

    init {
        val start = startPostId
        if (start == null) {
            load(reset = true)
        } else {
            _state.update { LoopMixState() }
            viewModelScope.launch {
                postRepository.getPost(start)
                    .onSuccess { p ->
                        pinned = p
                        _state.update { it.copy(posts = listOf(p), loading = false) }
                    }
                    .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
                load(reset = true)
            }
        }
    }

    fun setType(type: String) {
        if (type == _state.value.type) return
        _state.update { LoopMixState(type = type) }
        load(reset = true)
    }

    fun retry() {
        _state.update { it.copy(loading = true, error = null) }
        load(reset = true)
    }

    /** Pull down on the first clip: a newly ranked and shuffled feed. */
    fun refresh() {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true) }
        load(reset = true)
    }

    fun load(reset: Boolean = false) {
        val s = _state.value
        // Starting over drops whatever page was still on its way.
        if (reset) loadJob?.cancel() else if (loadJob?.isActive == true || s.last) return
        val page = if (reset) 0 else s.page + 1
        loadJob = viewModelScope.launch {
            postRepository.mediaPosts(s.type, page)
                .onSuccess { p ->
                    val fresh = p.items.filter { it.media.isNotEmpty() }
                    _state.update {
                        it.copy(
                            // The clip the player was opened on always stays first.
                            posts = ((if (reset) listOfNotNull(pinned) else it.posts) + fresh).distinctBy { x -> x.id },
                            page = page,
                            last = p.isLast,
                            loading = false,
                            error = null,
                            refreshing = false,
                            refreshes = if (it.refreshing) it.refreshes + 1 else it.refreshes,
                        )
                    }
                }
                .onFailure { e ->
                    // A failed refresh keeps the clips already there, so say why nothing changed.
                    if (_state.value.refreshing) message(e.message ?: "Couldn't refresh")
                    _state.update { it.copy(loading = false, refreshing = false, error = e.message) }
                }
        }
    }

    fun onPageShown(index: Int) {
        if (index >= _state.value.posts.size - 3) load()
    }

    /** The viewer moved off a clip after watching this much of it. */
    fun onWatched(postId: String, watchedMs: Long, durationMs: Long?) {
        if (!isLoggedIn) return
        // NonCancellable: the last clip is reported while the screen is closing.
        viewModelScope.launch(NonCancellable) { postRepository.recordWatch(postId, watchedMs, durationMs) }
    }

    override fun hide(post: Post) {
        super.hide(post)
        if (isLoggedIn) viewModelScope.launch { postRepository.notInterested(post.id) }
    }

    fun commentAdded(postId: String) = _state.update { s ->
        s.copy(posts = s.posts.map { if (it.id == postId) it.copy(commentCount = it.commentCount + 1) else it })
    }

    /** Double-tap like: only ever likes, never un-likes (same as Reels). */
    fun doubleTapLike(post: Post) {
        if (post.userVote != Vote.LIKE) vote(post, Vote.LIKE)
    }

    override fun replacePost(post: Post) {
        if (pinned?.id == post.id) pinned = post
        _state.update { s -> s.copy(posts = s.posts.map { if (it.id == post.id) post else it }) }
    }

    override fun removePost(postId: String) {
        if (pinned?.id == postId) pinned = null
        _state.update { s -> s.copy(posts = s.posts.filterNot { it.id == postId }) }
    }
}

// ─── Screen ───

private const val PHOTO_MS = 5_000L

private val OverlayShadow = Shadow(color = Color.Black.copy(alpha = 0.5f), blurRadius = 8f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoopMixScreen(nav: AppNavigator, vm: LoopMixViewModel = hiltViewModel()) {
    val standalone = vm.startPostId != null
    LightSystemBarIcons()
    val s by vm.state.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val pager = rememberPagerState { s.posts.size }
    var muted by remember { mutableStateOf(false) }
    val autoScroll by vm.autoScroll.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var commentsFor by remember { mutableStateOf<Post?>(null) }
    var moreFor by remember { mutableStateOf<Post?>(null) }
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    LaunchedEffect(pager.currentPage, s.posts.size) { vm.onPageShown(pager.currentPage) }
    val seen = com.lambrk.android.ui.components.LocalPostSeen.current
    val showing = s.posts.getOrNull(pager.currentPage)?.id
    LaunchedEffect(showing) {
        if (showing != null) {
            kotlinx.coroutines.delay(1_000)
            seen(showing)
        }
    }
    // Back to the first loop when the filter changes.
    LaunchedEffect(s.type) { if (s.posts.isNotEmpty()) pager.scrollToPage(0) }
    // And after a refresh, but not merely on coming back to this screen.
    var seenRefreshes by rememberSaveable { mutableIntStateOf(s.refreshes) }
    LaunchedEffect(s.refreshes) {
        if (s.refreshes != seenRefreshes) {
            seenRefreshes = s.refreshes
            pager.scrollToPage(0)
        }
    }
    val pull = rememberPullToRefreshState()

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            s.loading && s.posts.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            s.posts.isEmpty() && s.error != null -> LoopMessage(
                icon = Fa.Refresh,
                title = "Couldn't load LoopMix",
                subtitle = s.error ?: "",
                action = "Try again",
                onAction = vm::retry,
                modifier = Modifier.align(Alignment.Center),
            )
            s.posts.isEmpty() -> LoopMessage(
                icon = Fa.PlayCircle,
                title = "No loops yet",
                subtitle = "Be the first to share something here",
                action = "Create a LoopMix",
                onAction = { nav.open(ComposeRoute(ComposeKind.LOOPMIX)) },
                modifier = Modifier.align(Alignment.Center),
            )
            else -> PullToRefreshBox(
                isRefreshing = s.refreshing,
                onRefresh = vm::refresh,
                state = pull,
                modifier = Modifier.fillMaxSize(),
                // Below the top bar, which is drawn over the clips.
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pull,
                        isRefreshing = s.refreshing,
                        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp),
                    )
                },
            ) {
                VerticalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    key = { s.posts[it].id },
                ) { page ->
                    ReelItem(
                        post = s.posts[page],
                        active = page == pager.currentPage,
                        muted = muted,
                        nav = nav,
                        onVote = vm::vote,
                        onDoubleTapLike = vm::doubleTapLike,
                        onBookmark = vm::toggleBookmark,
                        onComments = { commentsFor = it },
                        onMore = { moreFor = it },
                        // Not while a sheet is open: it belongs to the clip behind it.
                        autoScroll = autoScroll && commentsFor == null && moreFor == null,
                        onFinished = {
                            val next = page + 1
                            val canMove = next < pager.pageCount && !pager.isScrollInProgress
                            if (canMove) scope.launch { pager.animateScrollToPage(next) }
                            canMove
                        },
                        onWatched = vm::onWatched,
                    )
                }
            }
        }

        LoopTopBar(
            type = s.type,
            onType = vm::setType,
            onBack = if (standalone) nav::back else null,
            onCreate = { nav.open(ComposeRoute(ComposeKind.LOOPMIX)) },
            muted = muted,
            onToggleMute = { muted = !muted },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }

    moreFor?.let { p ->
        val live = s.posts.firstOrNull { it.id == p.id } ?: p
        ReelMoreSheet(
            post = live,
            isMine = me != null && live.author.id == me,
            viewerId = me,
            onDismiss = { moreFor = null },
            onBookmark = { vm.toggleBookmark(live) },
            onOpenProfile = { nav.user(live.author.username) },
            onOpenPost = { nav.post(live.id) },
            onNotInterested = { vm.hide(live) },
            onReport = { reason -> vm.report(live, reason) },
            onDelete = { vm.delete(live) },
            autoScroll = autoScroll,
            onToggleAutoScroll = vm::toggleAutoScroll,
        )
    }

    commentsFor?.let { p ->
        val live = s.posts.firstOrNull { it.id == p.id } ?: p
        ReelCommentsSheet(
            postId = p.id,
            commentCount = live.commentCount,
            nav = nav,
            onDismiss = { commentsFor = null },
            onCommented = { vm.commentAdded(p.id) },
        )
    }
}

@Composable
private fun LoopTopBar(
    type: String,
    onType: (String) -> Unit,
    onCreate: () -> Unit,
    muted: Boolean,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)))
            .statusBarsPadding()
            .padding(horizontal = 4.dp)
            .padding(bottom = 20.dp),
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(Fa.Back, "Back", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        // The two feeds side by side, like the tabs on Home.
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            filters.forEach { (key, label) ->
                val selected = key == type
                Column(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .selectable(selected = selected, role = Role.Tab) { onType(key) }
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        label,
                        color = Color.White.copy(alpha = if (selected) 1f else 0.6f),
                        style = MaterialTheme.typography.titleMedium.copy(shadow = OverlayShadow),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.width(20.dp).height(3.dp).clip(CircleShape).background(if (selected) Color.White else Color.Transparent))
                }
            }
        }
        Row(Modifier.align(Alignment.CenterEnd)) {
            IconButton(onClick = onToggleMute) {
                Icon(if (muted) Fa.VolumeOff else Fa.VolumeOn, if (muted) "Unmute" else "Mute", tint = Color.White, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onCreate) {
                Icon(Fa.Camera, "Create a LoopMix", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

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
private fun ReelItem(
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

@Composable
private fun ReelCaption(post: Post, nav: AppNavigator, modifier: Modifier = Modifier) {
    var expanded by remember(post.id) { mutableStateOf(false) }
    val shadowed = TextStyle(shadow = OverlayShadow)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .border(1.5.dp, Color.White, CircleShape)
                    .clickable { nav.user(post.author.username) },
            ) { UserAvatar(post.author, 34.dp) }
            Spacer(Modifier.width(10.dp))
            Text(
                post.author.username,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleSmall.merge(shadowed),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clickable { nav.user(post.author.username) },
            )
            post.community?.let { community ->
                Spacer(Modifier.width(10.dp))
                Text(
                    "c/${community.name}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .clickable { nav.community(community.name) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        if (post.content.isNotBlank()) {
            Text(
                post.content,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium.merge(shadowed),
                maxLines = if (expanded) 8 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { expanded = !expanded },
            )
        }
    }
}

@Composable
private fun RailAction(
    icon: ImageVector,
    label: String?,
    description: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = {
                scope.launch {
                    press.animateTo(0.8f, tween(70))
                    press.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                }
                onClick()
            },
            modifier = Modifier.scale(press.value),
        ) { Icon(icon, description, tint = tint, modifier = Modifier.size(22.dp)) }
        if (label != null) {
            Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium.copy(shadow = OverlayShadow), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LoopMessage(
    icon: ImageVector,
    title: String,
    subtitle: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(44.dp)) }
        Spacer(Modifier.height(20.dp))
        Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))
        if (action == "Try again") {
            OutlinedButton(onClick = onAction, shape = CircleShape) { Text(action, color = Color.White) }
        } else {
            Button(
                onClick = onAction,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) { Text(action, fontWeight = FontWeight.SemiBold) }
        }
    }
}
