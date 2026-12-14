package com.lambrk.android.ui.components

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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

/** Grid like the web PostCard: 1 → full width, 2 → side by side, 3+ → first wide + rest. */
@Composable
fun MediaGrid(media: List<Media>, modifier: Modifier = Modifier) {
    if (media.isEmpty()) return
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    val shape = RoundedCornerShape(18.dp)
    Column(modifier.clip(shape), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        when (media.size) {
            1 -> MediaTile(media[0], Modifier.fillMaxWidth().heightIn(max = 420.dp).aspectRatio(4f / 3f)) { viewerIndex = 0 }
            2 -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                media.forEachIndexed { i, m -> MediaTile(m, Modifier.weight(1f).aspectRatio(1f)) { viewerIndex = i } }
            }
            else -> {
                MediaTile(media[0], Modifier.fillMaxWidth().aspectRatio(16f / 9f)) { viewerIndex = 0 }
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    media.drop(1).take(3).forEachIndexed { i, m ->
                        Box(Modifier.weight(1f).aspectRatio(1f)) {
                            MediaTile(m, Modifier.fillMaxSize()) { viewerIndex = i + 1 }
                            if (i == 2 && media.size > 4) {
                                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                                    Text("+${media.size - 4}", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    viewerIndex?.let { start -> MediaViewer(media, start) { viewerIndex = null } }
}

@Composable
private fun MediaTile(media: Media, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.background(Lambrk.colors.surface).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = if (media.isVideo) media.thumbnailUrl ?: media.url else media.url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        if (media.isVideo) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                Icon(Fa.Play, "Play", tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
    }
}

/** Full-screen swipeable viewer (ImagePreviewModal on the web). */
@Composable
fun MediaViewer(media: List<Media>, startIndex: Int, onDismiss: () -> Unit) {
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
                    VideoPlayer(m.url, playWhenReady = page == pager.currentPage, showControls = true, modifier = Modifier.fillMaxSize())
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
) {
    val context = LocalContext.current
    val player = remember(url) {
        com.lambrk.android.core.media.VideoCache.player(context).apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            prepare()
        }
    }
    // What the person chose with the controls; swiping back to a paused video keeps it paused.
    var paused by remember(url) { mutableStateOf(false) }
    com.lambrk.android.core.media.KeepPlaying(player, wanted = playWhenReady && !paused)
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        onDispose {
            player.release()
        }
    }

    Box(modifier) {
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            PlayerView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                useController = false // controls are drawn in Compose, see VideoControls
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                this.player = player
            }
        },
        update = { it.player = player },
    )
    if (showControls) VideoControls(player, paused, onPausedChange = { paused = it })
    }
}
