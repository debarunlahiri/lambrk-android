package com.lambrk.android.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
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

private val SEEK_TOUCH_HEIGHT = 28.dp
private val EdgePlayed = Color(0xFFFF0033)
private const val SEEK_STEP_MS = 10_000L
private const val HIDE_AFTER_MS = 3_000L
private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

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
    /** The seek bar sits across the video's bottom edge, half below it, and never hides. */
    seekBarOnEdge: Boolean = false,
    fullscreen: Boolean = false,
    /** Shows the fullscreen button where this is given. */
    onToggleFullscreen: (() -> Unit)? = null,
    stretched: Boolean = false,
    /** Shows the stretch-to-fill button where this is given. */
    onToggleStretch: (() -> Unit)? = null,
    /** The buttons either side of play, for the video before and after; each shows only where given. */
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    /** Told when the controls show or hide, so buttons drawn around the video can go with them. */
    onControlsShown: (Boolean) -> Unit = {},
) {
    var visible by remember { mutableStateOf(true) }
    val shown by rememberUpdatedState(onControlsShown)
    LaunchedEffect(visible) { shown(visible) }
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
    var choosingSpeed by remember { mutableStateOf(false) }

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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                // An empty place keeps play in the middle when there is only one of the two.
                if (onPrevious != null || onNext != null) SkipButton(Icons.Filled.SkipPrevious, "Previous video", onPrevious)
                Box(
                    Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable { onPausedChange(!paused) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (paused) Fa.Play else Fa.Pause,
                        if (paused) "Play" else "Pause",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
                if (onPrevious != null || onNext != null) SkipButton(Icons.Filled.SkipNext, "Next video", onNext)
            }
        }

        val total = duration.coerceAtLeast(1L)
        val played = scrub ?: (position.toFloat() / total).coerceIn(0f, 1f)
        val seekBar = @Composable { barModifier: Modifier ->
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
                modifier = barModifier,
                // On the edge it lies over the page too, so white would vanish on a light theme.
                playedColor = if (seekBarOnEdge) EdgePlayed else Color.White,
                trackColor = if (seekBarOnEdge) Color.Gray else Color.White,
            )
        }

        // While scrubbing the time stays up, however long the finger rests.
        AnimatedVisibility(
            visible || scrub != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 8.dp, top = 32.dp, bottom = if (seekBarOnEdge) 14.dp else 8.dp),
            ) {
                if (!seekBarOnEdge) seekBar(Modifier.padding(end = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${clock((played * duration).toLong())} / ${clock(duration)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { choosingSpeed = true }) {
                        Text(speedLabel(speed), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    IconButton(
                        onClick = {
                            muted = !muted
                            player.volume = if (muted) 0f else 1f
                        }
                    ) {
                        Icon(
                            if (muted) Fa.VolumeOff else Fa.VolumeOn,
                            if (muted) "Unmute" else "Mute",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (onToggleStretch != null) {
                        IconButton(onClick = onToggleStretch) {
                            Icon(
                                Icons.Filled.AspectRatio,
                                if (stretched) "Fit to screen" else "Stretch to fill",
                                tint = if (stretched) EdgePlayed else Color.White
                            )
                        }
                    }
                    if (onToggleFullscreen != null) {
                        IconButton(onClick = onToggleFullscreen) {
                            Icon(
                                if (fullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                if (fullscreen) "Exit full screen" else "Full screen",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
        // Half of the touch area hangs below the video, so the line itself is on the edge.
        if (seekBarOnEdge) seekBar(Modifier.align(Alignment.BottomCenter).offset(y = SEEK_TOUCH_HEIGHT / 2))
    }

    // Outside the controls above, so it stays open when they hide.
    if (choosingSpeed) {
        SpeedSheet(speed, onPick = { speed = it; player.setPlaybackSpeed(it); choosingSpeed = false }) { choosingSpeed = false }
    }
}

@Composable
private fun SkipButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: (() -> Unit)?) {
    if (onClick == null) {
        Spacer(Modifier.size(48.dp))
        return
    }
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(28.dp)) }
}

private fun speedLabel(speed: Float) = "${speed.toString().removeSuffix(".0")}×"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeedSheet(current: Float, onPick: (Float) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(
                "Playback speed", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            SPEEDS.forEach { option ->
                Row(
                    Modifier.fillMaxWidth().selectable(selected = option == current) { onPick(option) }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = option == current, onClick = null)
                    Spacer(Modifier.width(16.dp))
                    Text(if (option == 1f) "Normal" else speedLabel(option), style = MaterialTheme.typography.bodyLarge)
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
    playedColor: Color = Color.White,
    trackColor: Color = Color.White,
) {
    val seek by rememberUpdatedState(onSeek)
    val scrubTo by rememberUpdatedState(onScrub)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(SEEK_TOUCH_HEIGHT)
            // At either end the thumb is where the system's back swipe starts.
            .systemGestureExclusion()
            // Follows the finger from the moment it lands, so a tap and a drag are one gesture.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var fraction = (down.position.x / size.width).coerceIn(0f, 1f)
                    scrubTo(fraction)
                    drag(down.id) { change ->
                        change.consume()
                        fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                        scrubTo(fraction)
                    }
                    seek(fraction)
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
        Box(track.fillMaxWidth().background(trackColor.copy(alpha = 0.25f)))
        Box(track.fillMaxWidth(buffered).background(trackColor.copy(alpha = 0.3f)))
        Box(track.fillMaxWidth(played).background(playedColor))
        Box(Modifier.offset(x = (maxWidth - thumb) * played).size(thumb).background(playedColor, CircleShape))
    }
}

internal fun clock(ms: Long): String {
    val seconds = ms / 1000
    val h = seconds / 3600
    val m = seconds % 3600 / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
