package com.lambrk.android.ui.feature.stories

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.lambrk.android.data.repository.StoryRepository
import com.lambrk.android.domain.model.*
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.StoryViewerRoute
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ─── Tray on Home ───

@HiltViewModel
class StoryTrayViewModel @Inject constructor(
    private val stories: StoryRepository,
    private val auth: AuthRepository,
    uploads: com.lambrk.android.core.upload.UploadManager,
) : ViewModel() {
    private val _items = MutableStateFlow<List<StoryTrayItem>>(emptyList())
    val items: StateFlow<List<StoryTrayItem>> = _items.asStateFlow()

    init {
        // A story just posted gets its ring straight away, without leaving Home.
        viewModelScope.launch {
            uploads.events.collect { if (it is com.lambrk.android.core.upload.UploadEvent.Published && it.storyUserId != null) refresh() }
        }
    }

    fun refresh() {
        if (auth.currentUser.value == null) { _items.value = emptyList(); return }
        viewModelScope.launch { stories.tray().onSuccess { _items.value = it } }
    }
}

/** Instagram-style row: "Your story" first, then people you follow with an unseen ring. */
@Composable
fun StoryTray(me: User?, nav: AppNavigator, onAdd: () -> Unit, vm: StoryTrayViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    if (me == null) return
    val mine = items.firstOrNull { it.author.id == me.id }
    val others = items.filter { it.author.id != me.id }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "me") {
            StoryBubble(
                label = "Your story",
                initials = me.initials,
                avatarUrl = me.avatarUrl,
                ring = when {
                    mine == null -> RingStyle.NONE
                    mine.hasUnseen -> RingStyle.UNSEEN
                    else -> RingStyle.SEEN
                },
                showPlus = true,
                onClick = { if (mine != null) nav.open(StoryViewerRoute(me.id)) else onAdd() },
                onPlusClick = onAdd,
            )
        }
        items(others, key = { it.author.id }) { item ->
            StoryBubble(
                label = item.author.username,
                initials = item.author.initials,
                avatarUrl = item.author.avatarUrl,
                ring = if (item.hasUnseen) RingStyle.UNSEEN else RingStyle.SEEN,
                showPlus = false,
                onClick = { nav.open(StoryViewerRoute(item.author.id)) },
            )
        }
    }
}

private enum class RingStyle { NONE, SEEN, UNSEEN }

/** The ring round a story you haven't watched; it ends on its first colour so there is no seam. */
private val NewStoryRing = Brush.sweepGradient(
    listOf(Color(0xFFFEDA75), Color(0xFFFA7E1E), Color(0xFFD62976), Color(0xFF962FBF), Color(0xFF4F5BD5), Color(0xFFD62976), Color(0xFFFEDA75)),
)

@Composable
private fun StoryBubble(
    label: String,
    initials: String,
    avatarUrl: String?,
    ring: RingStyle,
    showPlus: Boolean,
    onClick: () -> Unit,
    onPlusClick: () -> Unit = onClick,
) {
    val c = Lambrk.colors
    Column(
        // No rounded clip here: its corners cut the first and last letters off the name.
        Modifier.width(76.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
            val ringModifier = when (ring) {
                RingStyle.UNSEEN -> Modifier.border(3.dp, NewStoryRing, CircleShape)
                RingStyle.SEEN -> Modifier.border(2.dp, c.border, CircleShape)
                RingStyle.NONE -> Modifier
            }
            Box(Modifier.fillMaxSize().then(ringModifier).padding(5.dp)) { Avatar(avatarUrl, initials, 58.dp) }
            if (showPlus) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .background(c.accent, CircleShape)
                        .border(2.dp, c.background, CircleShape)
                        .clickable(onClick = onPlusClick),
                    contentAlignment = Alignment.Center,
                ) { Icon(Fa.Plus, "Add story", tint = c.onAccent, modifier = Modifier.size(11.dp)) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = c.foreground, modifier = Modifier.padding(horizontal = 2.dp))
    }
}

// ─── Viewer ───

data class StoryViewerState(
    val loading: Boolean = true,
    val stories: List<Story> = emptyList(),
    val author: StoryAuthor? = null,
    val isMe: Boolean = false,
    val nextUserId: String? = null,
    val error: String? = null,
    val viewers: List<StoryViewer>? = null,
)

@HiltViewModel
class StoryViewerViewModel @Inject constructor(
    savedState: androidx.lifecycle.SavedStateHandle,
    private val stories: StoryRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    private val userId: String = savedState.get<String>("userId").orEmpty()
    private val _state = MutableStateFlow(StoryViewerState())
    val state: StateFlow<StoryViewerState> = _state.asStateFlow()

    init { load() }

    private fun load() {
        viewModelScope.launch {
            val tray = stories.lastTray
            val me = auth.currentUser.value
            val idx = tray.indexOfFirst { it.author.id == userId }
            // Next person: prefer those with unseen stories, in tray order.
            val next = if (idx >= 0) tray.drop(idx + 1).firstOrNull { it.author.id != me?.id }?.author?.id else null
            stories.userStories(userId)
                .onSuccess { list ->
                    val author = tray.firstOrNull { it.author.id == userId }?.author
                        ?: me?.takeIf { it.id == userId }?.let { StoryAuthor(it.id, it.username, it.displayName) }
                        ?: stories.authorOf(userId)
                    _state.update { it.copy(loading = false, stories = list, author = author, isMe = me?.id == userId, nextUserId = next) }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun seen(story: Story) {
        if (story.seen) return
        viewModelScope.launch { stories.markViewed(story.id) }
    }

    fun loadViewers(story: Story) {
        _state.update { it.copy(viewers = emptyList()) }
        viewModelScope.launch { stories.viewers(story.id).onSuccess { v -> _state.update { it.copy(viewers = v) } } }
    }

    fun closeViewers() = _state.update { it.copy(viewers = null) }

    fun delete(story: Story, onDone: (remaining: Int) -> Unit) {
        viewModelScope.launch {
            stories.delete(story.id).onSuccess {
                val left = _state.value.stories.filterNot { it.id == story.id }
                _state.update { it.copy(stories = left) }
                onDone(left.size)
            }
        }
    }
}

private const val IMAGE_MS = 5_000
private const val DEFAULT_VIDEO_MS = 15_000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryViewerScreen(nav: AppNavigator, vm: StoryViewerViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    LightSystemBarIcons()
    LaunchedEffect(Unit) { com.lambrk.android.ui.navigation.StoryDismissal.byGesture = false }

    fun finish() {
        val next = s.nextUserId
        if (next != null) nav.controller.navigate(StoryViewerRoute(next)) { popUpTo<StoryViewerRoute> { inclusive = true } }
        else nav.back()
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            s.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            s.stories.isEmpty() -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(s.error ?: "No stories right now", color = Color.White)
                TextButton(onClick = nav::back) { Text("Close", color = Color.White) }
            }
            else -> Player(s, vm, onProfile = nav::user, onFinish = ::finish, onClose = nav::back, onAdd = { nav.controller.popBackStack(); nav.open(com.lambrk.android.ui.navigation.ComposeRoute(com.lambrk.android.ui.navigation.ComposeKind.STORY)) })
        }
    }

    s.viewers?.let { viewers ->
        ModalBottomSheet(onDismissRequest = vm::closeViewers) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
                Text("Viewed by ${viewers.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                if (viewers.isEmpty()) Text("No views yet", color = Lambrk.colors.muted)
                viewers.forEach { v ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickable(onClickLabel = "View profile") { vm.closeViewers(); nav.user(v.author.username) }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(v.author.avatarUrl, v.author.initials, 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(v.author.displayName, fontWeight = FontWeight.SemiBold)
                            Text("@${v.author.username}", color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Player(s: StoryViewerState, vm: StoryViewerViewModel, onProfile: (String) -> Unit, onFinish: () -> Unit, onClose: () -> Unit, onAdd: () -> Unit) {
    val stories = s.stories
    var index by rememberSaveable { mutableIntStateOf(stories.indexOfFirst { !it.seen }.coerceAtLeast(0)) }
    if (index > stories.lastIndex) index = stories.lastIndex.coerceAtLeast(0)
    var holding by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val sheetOpen = s.viewers != null
    var menuOpen by remember { mutableStateOf(false) }
    val story = stories[index]
    val zoom = remember(story.id) { ZoomState() }
    var dragAway by remember(story.id) { mutableFloatStateOf(0f) }
    // Looking closely or swiping it away stops the clock.
    val inspecting = zoom.zoomed || dragAway > 0f
    val paused = holding || confirmDelete || sheetOpen || menuOpen || inspecting
    val progress = remember(story.id) { Animatable(0f) }
    val total = if (story.isVideo) (story.durationMs ?: DEFAULT_VIDEO_MS).coerceIn(1_000, com.lambrk.android.domain.model.StoryLimits.MAX_VIDEO_MS.toInt()) else IMAGE_MS

    LaunchedEffect(story.id) { vm.seen(story) }
    LaunchedEffect(story.id, paused) {
        if (paused) return@LaunchedEffect
        progress.animateTo(1f, tween(((1f - progress.value) * total).toInt().coerceAtLeast(1), easing = LinearEasing))
        if (index < stories.lastIndex) index += 1 else onFinish()
    }

    // Swiped away: carry on from where the finger left it, off the screen, then close with a fade (see StoryDismissal).
    val scope = rememberCoroutineScope()
    val screenHeight = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.toPx() }
    var leaving by remember { mutableStateOf(false) }
    fun swipeAway() {
        if (leaving) return
        leaving = true
        scope.launch {
            val from = zoom.dragY
            val to = if (from < 0f) -screenHeight else screenHeight
            androidx.compose.animation.core.animate(from, to, animationSpec = tween(180, easing = androidx.compose.animation.core.FastOutLinearInEasing)) { v, _ -> zoom.dragY = v }
            com.lambrk.android.ui.navigation.StoryDismissal.byGesture = true
            onClose()
        }
    }

    fun back() { if (index > 0) index -= 1 else onClose() }
    fun forward() { if (index < stories.lastIndex) index += 1 else onFinish() }

    ZoomableBox(
        zoom,
        active = true,
        onZoomChange = {},
        onDismiss = ::swipeAway,
        onDragAway = { dragAway = it },
        onSwipeSideways = { direction -> if (direction < 0) forward() else back() },
        modifier = Modifier
            // Fades as it is pulled away, so it doesn't leave a hard black edge behind.
            .graphicsLayer { alpha = (1f - (kotlin.math.abs(zoom.dragY) / screenHeight) * 1.4f).coerceIn(0f, 1f) }
            .pointerInput(story.id, stories.size) {
                detectTapGestures(
                    onPress = { holding = true; tryAwaitRelease(); holding = false },
                    onTap = { offset ->
                        // A tap on a zoomed story only puts it back.
                        if (zoom.zoomed) zoom.reset()
                        else if (offset.x < size.width / 3f) back() else forward()
                    },
                )
            },
    ) {
        if (story.isVideo) VideoPlayer(story.mediaUrl, playWhenReady = !paused, modifier = Modifier.fillMaxSize(), loop = false, zoom = zoom, inList = true)
        else AsyncImage(story.mediaUrl, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().zoomed(zoom))

        // Out of the way while the picture is being looked at.
        if (!inspecting) {
        // Progress bars + header
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                stories.forEachIndexed { i, _ ->
                    LinearProgressIndicator(
                        progress = { when { i < index -> 1f; i == index -> progress.value; else -> 0f } },
                        modifier = Modifier.weight(1f).height(3.dp).clip(CircleShape),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.35f),
                        drawStopIndicator = {},
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                s.author?.let {
                    Row(
                        Modifier.clip(CircleShape).clickable(onClickLabel = "View profile") { onProfile(it.username) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Avatar(it.avatarUrl, it.initials, 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(it.displayName, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(ago(story.createdAt), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.weight(1f))
                if (s.isMe) Box {
                    IconButton(onClick = { menuOpen = true }) { Icon(Fa.More, "More", tint = Color.White) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Add to your story") },
                            leadingIcon = { Icon(Fa.Plus, null, Modifier.size(18.dp)) },
                            onClick = { menuOpen = false; onAdd() },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete story", color = Lambrk.colors.error) },
                            leadingIcon = { Icon(Fa.TrashSolid, null, Modifier.size(18.dp), tint = Lambrk.colors.error) },
                            onClick = { menuOpen = false; confirmDelete = true },
                        )
                    }
                }
                IconButton(onClick = onClose) { Icon(Fa.Close, "Close", tint = Color.White) }
            }
        }

        // Caption and (for your own story) view count
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            story.caption?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it, color = Color.White, modifier = Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(14.dp)).padding(12.dp),
                )
            }
            if (s.isMe) {
                Row(
                    Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable { vm.loadViewers(story) }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Fa.Eye, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("${story.viewCount ?: 0} views", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            "Delete story?", "This removes it for everyone.", "Delete",
            onConfirm = {
                confirmDelete = false
                vm.delete(story) { left -> if (left == 0) onClose() }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

private fun ago(iso: String?): String {
    val t = runCatching { java.time.Instant.parse(iso) }.getOrNull() ?: return ""
    val min = java.time.Duration.between(t, java.time.Instant.now()).toMinutes().coerceAtLeast(0)
    return when {
        min < 1 -> "now"
        min < 60 -> "${min}m"
        else -> "${min / 60}h"
    }
}
