package com.lambrk.android.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val MAX_SCALE = 5f
private const val DOUBLE_TAP_SCALE = 2.5f

/** Drag this far (as a share of the height) to close. */
private const val DISMISS_AT = 0.15f

/**
 * A full-screen photo with gestures.
 * One finger: tap (show or hide the chrome), double-tap (zoom in on that spot, or back out),
 * drag to look around when zoomed, swipe up or down to close when not.
 * Two fingers: pinch to zoom and move together.
 * Sideways swipes are left alone at normal size, so a pager can still page.
 */
@Composable
fun ZoomableImage(
    model: Any?,
    active: Boolean,
    onTap: () -> Unit,
    onZoomChange: (zoomed: Boolean) -> Unit,
    onDismiss: () -> Unit,
    /** 0 at rest, towards 1 as the photo is dragged away; fades the background. */
    onDragAway: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember(model) { mutableFloatStateOf(1f) }
    var offset by remember(model) { mutableStateOf(Offset.Zero) }
    var dragY by remember(model) { mutableFloatStateOf(0f) }
    var animation by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val tap by rememberUpdatedState(onTap)
    val dismiss by rememberUpdatedState(onDismiss)
    val zoomChanged by rememberUpdatedState(onZoomChange)
    val draggedAway by rememberUpdatedState(onDragAway)

    fun clamp(value: Offset, atScale: Float): Offset {
        val x = size.width * (atScale - 1f) / 2f
        val y = size.height * (atScale - 1f) / 2f
        return Offset(value.x.coerceIn(-x, x), value.y.coerceIn(-y, y))
    }

    fun setDrag(value: Float) {
        dragY = value
        draggedAway(if (size.height == 0) 0f else (abs(value) / size.height).coerceIn(0f, 1f))
    }

    fun animateTo(targetScale: Float, targetOffset: Offset) {
        val fromScale = scale
        val fromOffset = offset
        animation?.cancel()
        animation = scope.launch {
            animate(0f, 1f) { t, _ ->
                scale = fromScale + (targetScale - fromScale) * t
                offset = fromOffset + (targetOffset - fromOffset) * t
            }
        }
    }

    val zoomed = scale > 1.01f
    LaunchedEffect(zoomed, active) { if (active) zoomChanged(zoomed) }
    // Coming back to a photo starts from the whole picture.
    LaunchedEffect(active) {
        if (!active) {
            scale = 1f
            offset = Offset.Zero
            dragY = 0f
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(model) {
                detectTapGestures(
                    onTap = { tap() },
                    onDoubleTap = { point ->
                        if (scale > 1.01f) {
                            animateTo(1f, Offset.Zero)
                        } else {
                            val fromCentre = Offset(size.width / 2f, size.height / 2f) - point
                            animateTo(DOUBLE_TAP_SCALE, clamp(fromCentre * (DOUBLE_TAP_SCALE - 1f), DOUBLE_TAP_SCALE))
                        }
                    },
                )
            }
            .pointerInput(model) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var travelled = Offset.Zero
                    var moving = false
                    var closing = false
                    var pinched = false
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) break
                        val fingers = event.changes.count { it.pressed }
                        val pan = event.calculatePan()
                        travelled += pan
                        if (fingers >= 2) {
                            pinched = true
                            animation?.cancel()
                            setDrag(0f)
                            closing = false
                            val centre = Offset(size.width / 2f, size.height / 2f)
                            val from = event.calculateCentroid(useCurrent = false) - centre
                            val next = (scale * event.calculateZoom()).coerceIn(1f, MAX_SCALE)
                            // Keep the spot between the fingers where it is while the size changes.
                            offset = clamp(from - (from - offset) * (next / scale) + pan, next)
                            scale = next
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (scale > 1.01f) {
                            // A little slop, so a double-tap on a zoomed photo still registers.
                            if (!moving && travelled.getDistance() > viewConfiguration.touchSlop) moving = true
                            if (moving) {
                                offset = clamp(offset + pan, scale)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } else if (!pinched && fingers == 1) {
                            if (!closing && abs(travelled.y) > viewConfiguration.touchSlop && abs(travelled.y) > abs(travelled.x) * 1.5f) {
                                closing = true
                            }
                            if (closing) {
                                setDrag(dragY + pan.y)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (scale < 1.05f && scale != 1f) animateTo(1f, Offset.Zero)
                    if (closing) {
                        if (abs(dragY) > size.height * DISMISS_AT) {
                            dismiss()
                        } else {
                            val from = dragY
                            scope.launch { animate(from, 0f) { value, _ -> setDrag(value) } }
                        }
                    }
                }
            },
    ) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y + dragY
                },
        )
    }
}
