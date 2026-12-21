package com.lambrk.android.ui.screens.stories

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.*
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.StoryViewerRoute
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.shared.*
import com.lambrk.android.ui.viewmodels.stories.StoryViewerState
import com.lambrk.android.ui.viewmodels.stories.StoryViewerViewModel
import kotlinx.coroutines.launch

// ─── Tray on Home ───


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

            else -> Player(
                s,
                vm,
                onProfile = nav::user,
                onFinish = ::finish,
                onClose = nav::back,
                onAdd = { nav.controller.popBackStack(); nav.open(com.lambrk.android.ui.navigation.ComposeRoute(com.lambrk.android.ui.navigation.ComposeKind.STORY)) })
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
private fun Player(
    s: StoryViewerState,
    vm: StoryViewerViewModel,
    onProfile: (String) -> Unit,
    onFinish: () -> Unit,
    onClose: () -> Unit,
    onAdd: () -> Unit
) {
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
    val total = if (story.isVideo) (story.durationMs ?: DEFAULT_VIDEO_MS).coerceIn(
        1_000,
        com.lambrk.android.domain.model.StoryLimits.MAX_VIDEO_MS.toInt()
    ) else IMAGE_MS

    LaunchedEffect(story.id) { vm.seen(story) }
    LaunchedEffect(story.id, paused) {
        if (paused) return@LaunchedEffect
        progress.animateTo(1f, tween(((1f - progress.value) * total).toInt().coerceAtLeast(1), easing = LinearEasing))
        if (index < stories.lastIndex) index += 1 else onFinish()
    }

    // Swiped away: carry on from where the finger left it, off the screen, then close with a fade (see StoryDismissal).
    val scope = rememberCoroutineScope()
    val screenHeight =
        with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp.toPx() }
    var leaving by remember { mutableStateOf(false) }
    fun swipeAway() {
        if (leaving) return
        leaving = true
        scope.launch {
            val from = zoom.dragY
            val to = if (from < 0f) -screenHeight else screenHeight
            androidx.compose.animation.core.animate(
                from,
                to,
                animationSpec = tween(180, easing = androidx.compose.animation.core.FastOutLinearInEasing)
            ) { v, _ -> zoom.dragY = v }
            com.lambrk.android.ui.navigation.StoryDismissal.byGesture = true
            onClose()
        }
    }

    fun back() {
        if (index > 0) index -= 1 else onClose()
    }

    fun forward() {
        if (index < stories.lastIndex) index += 1 else onFinish()
    }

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
        if (story.isVideo) VideoPlayer(
            story.mediaUrl,
            playWhenReady = !paused,
            modifier = Modifier.fillMaxSize(),
            loop = false,
            zoom = zoom,
            inList = true
        )
        else AsyncImage(story.mediaUrl, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().zoomed(zoom))

        // Out of the way while the picture is being looked at.
        if (!inspecting) {
            // Progress bars + header
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    stories.forEachIndexed { i, _ ->
                        LinearProgressIndicator(
                            progress = {
                                when {
                                    i < index -> 1f; i == index -> progress.value; else -> 0f
                                }
                            },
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
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                story.caption?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        color = Color.White,
                        modifier = Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .padding(12.dp),
                    )
                }
                if (s.isMe) {
                    Row(
                        Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable { vm.loadViewers(story) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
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
