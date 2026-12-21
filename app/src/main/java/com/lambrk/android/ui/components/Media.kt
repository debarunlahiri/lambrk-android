package com.lambrk.android.ui.components

import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.Media
import com.lambrk.android.ui.theme.Lambrk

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
internal fun MediaTile(media: Media, modifier: Modifier, mayPlay: Boolean, onSize: (Float, Float) -> Unit, onClick: () -> Unit) {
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
