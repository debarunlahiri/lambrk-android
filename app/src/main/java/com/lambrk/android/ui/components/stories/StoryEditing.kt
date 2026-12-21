package com.lambrk.android.ui.components.stories

import android.net.Uri
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.lambrk.android.core.media.CropRect
import com.lambrk.android.domain.model.StoryFilter
import com.lambrk.android.domain.model.StoryLimits
import com.lambrk.android.ui.components.LightSystemBarIcons
import kotlin.math.abs

/**
 * The picture or video in a frame of its own shape, with whatever [crop] leaves out darkened.
 * [onCrop] makes the kept part movable: drag it, pinch to size it.
 */
@Composable
fun MediaFrame(
    media: Uri,
    isVideo: Boolean,
    filter: StoryFilter,
    aspect: Float,
    crop: CropRect?,
    startMs: Long,
    endMs: Long,
    onCrop: ((CropRect) -> Unit)? = null,
) {
    val current by rememberUpdatedState(crop)
    val change by rememberUpdatedState(onCrop)
    Box(Modifier.aspectRatio(aspect.coerceIn(0.2f, 5f))) {
        if (isVideo) StoryVideoPreview(media, filter, Modifier.fillMaxSize(), startMs, endMs)
        else StoryPhotoPreview(media, filter, Modifier.fillMaxSize())
        Canvas(
            Modifier.fillMaxSize().then(
                if (onCrop == null) Modifier
                else Modifier.systemGestureExclusion().pointerInput(Unit) {
                    val reach = 36.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val first = current ?: return@awaitEachGesture
                        // Which sides the finger took hold of; none means the whole frame moves.
                        val x = down.position.x
                        val y = down.position.y
                        val l = first.left * size.width
                        val t = first.top * size.height
                        val r = (first.left + first.width) * size.width
                        val b = (first.top + first.height) * size.height
                        val withinX = x > l - reach && x < r + reach
                        val withinY = y > t - reach && y < b + reach
                        val left = withinY && abs(x - l) < reach && abs(x - l) <= abs(x - r)
                        val right = !left && withinY && abs(x - r) < reach
                        val top = withinX && abs(y - t) < reach && abs(y - t) <= abs(y - b)
                        val bottom = !top && withinX && abs(y - b) < reach
                        var pinched = false
                        do {
                            val event = awaitPointerEvent()
                            val rect = current ?: break
                            val pan = event.calculatePan()
                            val dx = pan.x / size.width
                            val dy = pan.y / size.height
                            val next = if (event.changes.count { it.pressed } > 1) {
                                pinched = true
                                scaled(rect, event.calculateZoom(), dx, dy)
                            } else if (!pinched && (left || right || top || bottom)) {
                                var a = rect.left
                                var c = rect.top
                                var e = rect.left + rect.width
                                var f = rect.top + rect.height
                                if (left) a = (a + dx).coerceIn(0f, maxOf(0f, e - SMALLEST))
                                if (right) e = (e + dx).coerceIn(minOf(1f, a + SMALLEST), 1f)
                                if (top) c = (c + dy).coerceIn(0f, maxOf(0f, f - SMALLEST))
                                if (bottom) f = (f + dy).coerceIn(minOf(1f, c + SMALLEST), 1f)
                                CropRect(a, c, e - a, f - c)
                            } else {
                                scaled(rect, 1f, dx, dy)
                            }
                            change?.invoke(next)
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
            ),
        ) {
            val rect = crop ?: return@Canvas
            val x = rect.left * size.width
            val y = rect.top * size.height
            val w = rect.width * size.width
            val h = rect.height * size.height
            val shade = Color.Black.copy(alpha = 0.65f)
            drawRect(shade, size = Size(size.width, y))
            drawRect(shade, topLeft = Offset(0f, y + h), size = Size(size.width, size.height - y - h))
            drawRect(shade, topLeft = Offset(0f, y), size = Size(x, h))
            drawRect(shade, topLeft = Offset(x + w, y), size = Size(size.width - x - w, h))
            if (onCrop != null) {
                drawRect(Color.White, topLeft = Offset(x, y), size = Size(w, h), style = Stroke(1.5.dp.toPx()))
                val third = Color.White.copy(alpha = 0.35f)
                for (i in 1..2) {
                    drawLine(third, Offset(x + w * i / 3, y), Offset(x + w * i / 3, y + h), 1.dp.toPx())
                    drawLine(third, Offset(x, y + h * i / 3), Offset(x + w, y + h * i / 3), 1.dp.toPx())
                }
                // Anchor points: an L at each corner and a bar on each side, drawn just inside the frame.
                val thick = 5.dp.toPx()
                val arm = minOf(24.dp.toPx(), w / 3, h / 3)
                val half = thick / 2
                for ((cx, inX) in listOf(x + half to 1f, x + w - half to -1f)) {
                    for ((cy, inY) in listOf(y + half to 1f, y + h - half to -1f)) {
                        drawLine(Color.White, Offset(cx - inX * half, cy), Offset(cx + inX * arm, cy), thick)
                        drawLine(Color.White, Offset(cx, cy - inY * half), Offset(cx, cy + inY * arm), thick)
                    }
                    drawLine(Color.White, Offset(cx, y + h / 2 - arm / 2), Offset(cx, y + h / 2 + arm / 2), thick)
                }
                for (cy in listOf(y + half, y + h - half)) {
                    drawLine(Color.White, Offset(x + w / 2 - arm / 2, cy), Offset(x + w / 2 + arm / 2, cy), thick)
                }
            }
        }
    }
}

/**
 * The picked photo. It is decoded the way the upload decodes it (in ordinary memory, not on the graphics chip), and
 * left untouched unless a filter is chosen. A photo that can't be drawn says so instead of leaving the frame black.
 */
@Composable
private fun StoryPhotoPreview(media: Uri, filter: StoryFilter, modifier: Modifier) {
    val context = LocalContext.current
    var failed by remember(media) { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        AsyncImage(
            model = remember(media) { ImageRequest.Builder(context).data(media).allowHardware(false).build() },
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
            colorFilter = if (filter == StoryFilter.ORIGINAL) null else ColorFilter.colorMatrix(ColorMatrix(filter.colorMatrix())),
            onError = {
                failed = true
                Log.w("StoryPreview", "Couldn't draw the picked photo", it.result.throwable)
            },
        )
        if (failed) Text("Couldn't show a preview of this photo", color = Color.White)
    }
}

/** Wider than the strip at each side where Android reads a swipe as "back". */
private val EDGE_CLEARANCE = 40.dp

private val WHOLE = CropRect(0f, 0f, 1f, 1f)

/** No side of the kept part gets shorter than this share of the picture. */
private const val SMALLEST = 0.15f

/** [rect] sized about its middle and moved, keeping its shape and staying inside the picture. */
private fun scaled(rect: CropRect, zoom: Float, dx: Float, dy: Float): CropRect {
    val scale = zoom.coerceIn(minOf(1f, SMALLEST / minOf(rect.width, rect.height)), maxOf(1f, 1f / maxOf(rect.width, rect.height)))
    val width = (rect.width * scale).coerceAtMost(1f)
    val height = (rect.height * scale).coerceAtMost(1f)
    val left = (rect.left + (rect.width - width) / 2 + dx).coerceIn(0f, maxOf(0f, 1f - width))
    val top = (rect.top + (rect.height - height) / 2 + dy).coerceIn(0f, maxOf(0f, 1f - height))
    return CropRect(left, top, width, height)
}

/** The largest centred part of a picture of shape [aspect] that has the shape [wanted]. */
private fun centred(aspect: Float, wanted: Float): CropRect {
    val width = if (aspect > wanted) wanted / aspect else 1f
    val height = if (aspect > wanted) 1f else aspect / wanted
    return CropRect((1 - width) / 2, (1 - height) / 2, width, height)
}

private val SHAPES = listOf("9:16" to 9f / 16f, "4:5" to 4f / 5f, "1:1" to 1f, "16:9" to 16f / 9f)

@Composable
fun CropEditor(
    media: Uri,
    isVideo: Boolean,
    filter: StoryFilter,
    aspect: Float,
    crop: CropRect?,
    startMs: Long,
    endMs: Long,
    onDone: (CropRect?) -> Unit,
) {
    var rect by remember { mutableStateOf(crop ?: WHOLE) }
    LightSystemBarIcons()
    BackHandler { onDone(crop) }
    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        // The whole picture is no crop at all.
        EditorBar("Crop", onCancel = { onDone(crop) }, onDone = { onDone(rect.takeUnless { it == WHOLE }) })
        Box(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = EDGE_CLEARANCE, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            MediaFrame(media, isVideo, filter, aspect, rect, startMs, endMs, onCrop = { rect = it })
        }
        Text(
            "Drag a corner or side to crop, or the middle to move",
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Shape("Original", rect == WHOLE) { rect = WHOLE }
            SHAPES.forEach { (label, wanted) -> Shape(label, false) { rect = centred(aspect, wanted) } }
        }
    }
}

@Composable
private fun Shape(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick, label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.White.copy(alpha = 0.15f), labelColor = Color.White,
            selectedContainerColor = Color.White, selectedLabelColor = Color.Black,
        ),
    )
}

@Composable
fun TrimEditor(
    media: Uri,
    filter: StoryFilter,
    aspect: Float,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    onDone: (Long, Long) -> Unit,
) {
    var range by remember { mutableStateOf(startMs / 1000f..endMs / 1000f) }
    // What the player shows: updated when a handle is let go, not on every movement.
    var playing by remember { mutableStateOf(startMs to endMs) }
    val total = durationMs / 1000f
    val longest = StoryLimits.MAX_VIDEO_SECONDS.toFloat()
    LightSystemBarIcons()
    BackHandler { onDone(startMs, endMs) }

    Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        EditorBar(
            "Trim", onCancel = { onDone(startMs, endMs) },
            onDone = { onDone((range.start * 1000).toLong(), (range.endInclusive * 1000).toLong().coerceAtMost(durationMs)) },
        )
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            MediaFrame(media, true, filter, aspect, null, playing.first, playing.second)
        }
        // Well in from the sides: a handle at the edge would be taken for the back swipe.
        Column(Modifier.padding(horizontal = EDGE_CLEARANCE, vertical = 12.dp)) {
            Text(
                "${time(range.start)} – ${time(range.endInclusive)}  ·  ${time(range.endInclusive - range.start)} selected",
                color = Color.White, fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Drag the middle to move the whole section",
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.labelSmall
            )
            TrimBar(
                range = range,
                total = total.coerceAtLeast(1f),
                longest = longest,
                onChange = { range = it },
                onReleased = { playing = (range.start * 1000).toLong() to (range.endInclusive * 1000).toLong().coerceAtMost(durationMs) },
            )
            if (total > longest) Text(
                "Stories can be up to ${StoryLimits.MAX_VIDEO_SECONDS / 60} minutes",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/** The part of the video to post: drag an end to resize it, or its middle to slide all of it along. */
@Composable
private fun TrimBar(
    range: ClosedFloatingPointRange<Float>,
    total: Float,
    longest: Float,
    onChange: (ClosedFloatingPointRange<Float>) -> Unit,
    onReleased: () -> Unit,
) {
    val current by rememberUpdatedState(range)
    val change by rememberUpdatedState(onChange)
    val released by rememberUpdatedState(onReleased)
    Canvas(
        Modifier.fillMaxWidth().height(56.dp)
            .systemGestureExclusion()
            .semantics { contentDescription = "Trim. Drag the ends to resize, or the middle to move." }
            .pointerInput(total, longest) {
                val reach = 24.dp.toPx()
                val inset = HANDLE_WIDTH.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val track = size.width - 2 * inset
                    val first = current
                    val startX = inset + first.start / total * track
                    val endX = inset + first.endInclusive / total * track
                    // The handles reach outwards freely, but leave the middle of a short selection to move it.
                    val inward = minOf(reach, (endX - startX) / 3)
                    val x = down.position.x
                    val movingStart = x >= startX - reach && x <= startX + inward
                    val movingEnd = !movingStart && x >= endX - inward && x <= endX + reach
                    val movingAll = !movingStart && !movingEnd && x > startX && x < endX
                    if (!movingStart && !movingEnd && !movingAll) return@awaitEachGesture
                    down.consume()
                    var dragged = 0f
                    do {
                        val event = awaitPointerEvent()
                        dragged += event.calculatePan().x
                        val by = dragged / track * total
                        // Worked out from where the drag began, so it doesn't drift at the ends.
                        val next = when {
                            movingStart -> {
                                val start =
                                    (first.start + by).coerceIn(maxOf(0f, first.endInclusive - longest), maxOf(0f, first.endInclusive - 1f))
                                start..first.endInclusive
                            }

                            movingEnd -> {
                                val end =
                                    (first.endInclusive + by).coerceIn(minOf(total, first.start + 1f), minOf(total, first.start + longest))
                                first.start..end
                            }

                            else -> {
                                val length = first.endInclusive - first.start
                                val start = (first.start + by).coerceIn(0f, maxOf(0f, total - length))
                                start..(start + length)
                            }
                        }
                        change(next)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    released()
                }
            },
    ) {
        val inset = HANDLE_WIDTH.toPx()
        val track = size.width - 2 * inset
        val bar = 20.dp.toPx()
        val top = (size.height - bar) / 2
        val startX = inset + range.start / total * track
        val endX = inset + range.endInclusive / total * track
        drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(inset, top), Size(track, bar), CornerRadius(6.dp.toPx()))
        drawRect(Color.White, Offset(startX, top), Size(endX - startX, bar))
        for (handle in listOf(startX - inset, endX)) {
            drawRoundRect(Color.White, Offset(handle, 4.dp.toPx()), Size(inset, size.height - 8.dp.toPx()), CornerRadius(4.dp.toPx()))
        }
        // Grip lines: this part can be picked up and moved.
        val middle = (startX + endX) / 2
        if (endX - startX > 24.dp.toPx()) {
            for (step in -1..1) {
                val gx = middle + step * 5.dp.toPx()
                drawLine(Color.Black.copy(alpha = 0.45f), Offset(gx, top + 5.dp.toPx()), Offset(gx, top + bar - 5.dp.toPx()), 1.5.dp.toPx())
            }
        }
    }
}

private val HANDLE_WIDTH = 8.dp

private fun time(seconds: Float) = "%d:%02d".format(seconds.toInt() / 60, seconds.toInt() % 60)

@Composable
private fun EditorBar(title: String, onCancel: () -> Unit, onDone: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onCancel) { Text("Cancel", color = Color.White) }
        Spacer(Modifier.weight(1f))
        Text(title, color = Color.White, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onDone) { Text("Done", color = Color.White, fontWeight = FontWeight.Bold) }
    }
}
