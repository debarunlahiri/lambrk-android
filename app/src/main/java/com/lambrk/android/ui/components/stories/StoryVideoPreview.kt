package com.lambrk.android.ui.components.stories

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.lambrk.android.core.media.videoEffect
import com.lambrk.android.domain.model.StoryFilter

/**
 * Muted looping preview that shows the video with the chosen filter, using the same effect as the export. With no
 * filter it plays plainly, as a posted story does: the effects pipeline leaves the picture black on some phones.
 */
@OptIn(UnstableApi::class)
@Composable
fun StoryVideoPreview(uri: Uri, filter: StoryFilter, modifier: Modifier = Modifier, startMs: Long = 0, endMs: Long = 0) {
    val context = LocalContext.current
    val filtered = filter != StoryFilter.ORIGINAL
    var failed by remember(uri) { mutableStateOf(false) }
    val player = remember(uri, startMs, endMs, filtered) {
        ExoPlayer.Builder(context).build().apply {
            // Only the part that will be posted is played.
            val media = MediaItem.Builder().setUri(uri)
            if (endMs > startMs) {
                media.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build()
                )
            }
            setMediaItem(media.build())
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            // Effects must be set before prepare() for later filter changes to apply.
            if (filtered) setVideoEffects(listOf(filter.videoEffect()))
            addListener(
                object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        failed = true
                        Log.w("StoryPreview", "Couldn't play the picked video", error)
                    }
                }
            )
            prepare()
            play()
        }
    }
    LaunchedEffect(player, filter) { if (filtered) player.setVideoEffects(listOf(filter.videoEffect())) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { player.pause() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { player.play() }
    DisposableEffect(player) { onDispose { player.release() } }

    AndroidView(
        modifier = modifier,
        factory = { PlayerView(it).apply { useController = false } },
        update = { it.player = player },
    )
    if (failed) Text("Couldn't show a preview of this video", color = Color.White, modifier = Modifier.padding(16.dp))
}
