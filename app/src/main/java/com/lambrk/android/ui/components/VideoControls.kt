package com.lambrk.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.delay

private const val SEEK_STEP_MS = 10_000L
private const val HIDE_AFTER_MS = 3_000L
private val SPEEDS = listOf(1f, 1.25f, 1.5f, 2f, 0.5f)

/**
 * Minimal controls drawn over a video. Tap shows or hides them, double-tap a side to skip
 * 10 seconds, and one thin bar at the bottom scrubs. [paused] is what the viewer asked for.
 */
@Composable
fun VideoControls(
    player: Player,
    paused: Boolean,
    onPausedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(true) }
    var position by remember(player) { mutableLongStateOf(0L) }
    var duration by remember(player) { mutableLongStateOf(0L) }
    var buffered by remember(player) { mutableLongStateOf(0L) }
    var buffering by remember(player) { mutableStateOf(false) }
    var muted by remember(player) { mutableStateOf(player.volume == 0f) }
    var speed by remember(player) { mutableFloatStateOf(player.playbackParameters.speed) }
    /** Fraction under the finger while scrubbing. */
    var scrub by remember { mutableStateOf<Float?>(null) }
    /** "-10s" / "+10s" flash after a double-tap. */
    var skipped by remember { mutableStateOf<Pair<Long, Int>?>(null) }
    var taps by remember { mutableIntStateOf(0) }

    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L) // unknown is negative
            buffered = player.bufferedPosition.coerceAtLeast(0L)
            buffering = player.playbackState == Player.STATE_BUFFERING
            delay(200)
        }
    }
    LaunchedEffect(visible, paused, scrub == null) {
        if (visible && !paused && scrub == null) {
            delay(HIDE_AFTER_MS)
            visible = false
        }
    }
    LaunchedEffect(skipped) {
        if (skipped != null) {
            delay(600)
            skipped = null
        }
    }

    fun seekBy(delta: Long) {
        val target = (player.currentPosition + delta).coerceIn(0L, duration.coerceAtLeast(0L))
        player.seekTo(target)
        position = target
        skipped = delta to ++taps
    }

    Box(
        modifier
            .fillMaxSize()
            .pointerInput(player) {
                detectTapGestures(
                    onTap = { visible = !visible },
                    onDoubleTap = { offset -> seekBy(if (offset.x < size.width / 2) -SEEK_STEP_MS else SEEK_STEP_MS) },
                )
            },
    ) {
        skipped?.let { (delta, _) ->
            Text(
                if (delta < 0) "−10s" else "+10s",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(if (delta < 0) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 40.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        if (buffering) {
            CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.align(Alignment.Center).size(44.dp))
        }

        AnimatedVisibility(visible && !buffering, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.Center)) {
            Box(
                Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable { onPausedChange(!paused) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (paused) Fa.Play else Fa.Pause, if (paused) "Play" else "Pause", tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }

        AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 8.dp, top = 32.dp, bottom = 8.dp),
            ) {
                val total = duration.coerceAtLeast(1L)
                val played = scrub ?: (position.toFloat() / total).coerceIn(0f, 1f)
                SeekBar(
                    played = played,
                    buffered = (buffered.toFloat() / total).coerceIn(0f, 1f),
                    scrubbing = scrub != null,
                    onScrub = { scrub = it },
                    onSeek = { fraction ->
                        if (duration > 0) {
                            position = (fraction * duration).toLong()
                            player.seekTo(position)
                        }
                        scrub = null
                    },
                    modifier = Modifier.padding(end = 8.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${clock((played * duration).toLong())} / ${clock(duration)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        speed = SPEEDS[(SPEEDS.indexOf(speed) + 1) % SPEEDS.size]
                        player.setPlaybackSpeed(speed)
                    }) {
                        Text("${speed.toString().removeSuffix(".0")}×", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = {
                        muted = !muted
                        player.volume = if (muted) 0f else 1f
                    }) {
                        Icon(if (muted) Fa.VolumeOff else Fa.VolumeOn, if (muted) "Unmute" else "Mute", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

/** Thin progress line with a thumb that grows while dragged. The touch area is much taller than the line. */
@Composable
private fun SeekBar(
    played: Float,
    buffered: Float,
    scrubbing: Boolean,
    onScrub: (Float) -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val seek by rememberUpdatedState(onSeek)
    val scrubTo by rememberUpdatedState(onScrub)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) { detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                var fraction = 0f
                detectHorizontalDragGestures(
                    onDragStart = { fraction = (it.x / size.width).coerceIn(0f, 1f); scrubTo(fraction) },
                    onDragEnd = { seek(fraction) },
                    onDragCancel = { seek(fraction) },
                ) { change, _ ->
                    change.consume()
                    fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    scrubTo(fraction)
                }
            }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(played, 0f..1f)
                setProgress { seek(it.coerceIn(0f, 1f)); true }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val thickness = if (scrubbing) 6.dp else 3.dp
        val thumb = if (scrubbing) 16.dp else 10.dp
        val track = Modifier.height(thickness).clip(CircleShape)
        Box(track.fillMaxWidth().background(Color.White.copy(alpha = 0.25f)))
        Box(track.fillMaxWidth(buffered).background(Color.White.copy(alpha = 0.3f)))
        Box(track.fillMaxWidth(played).background(Color.White))
        Box(Modifier.offset(x = (maxWidth - thumb) * played).size(thumb).background(Color.White, CircleShape))
    }
}

private fun clock(ms: Long): String {
    val seconds = ms / 1000
    val h = seconds / 3600
    val m = seconds % 3600 / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
