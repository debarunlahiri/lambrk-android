package com.lambrk.android.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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

/** And this far (as a share of the width) to count as a sideways swipe. */
private const val SWIPE_AT = 0.12f

/** How far the picture or video being viewed is zoomed, moved or dragged. */
@Stable
class ZoomState {
    var scale by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
    var dragY by mutableFloatStateOf(0f)
    val zoomed get() = scale > 1.01f

    fun reset() {
        scale = 1f
        offset = Offset.Zero
        dragY = 0f
    }
}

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
    val zoom = remember(model) { ZoomState() }
    ZoomableBox(zoom, active, onZoomChange, onDismiss, onDragAway, modifier, onTap = onTap) {
        AsyncImage(
            model = model,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().zoomed(zoom),
        )
    }
}

/** Draws whatever it is put on at the size and place [zoom] says. */
fun Modifier.zoomed(zoom: ZoomState): Modifier = graphicsLayer {
    scaleX = zoom.scale
    scaleY = zoom.scale
    translationX = zoom.offset.x
    translationY = zoom.offset.y + zoom.dragY
}

/**
 * The viewer's gestures around any content, which shows [zoom] itself (see [zoomed]).
 * Taps are handled only when [onTap] is given (then double-tap zooms too); otherwise they are left to
 * the content or [modifier]. [onSwipeSideways] is -1 for a swipe to the left, 1 to the right.
 */
@Composable
fun ZoomableBox(
    zoom: ZoomState,
    active: Boolean,
    onZoomChange: (zoomed: Boolean) -> Unit,
    onDismiss: () -> Unit,
    onDragAway: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onTap: (() -> Unit)? = null,
    onSwipeSideways: ((Int) -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var animation by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val tap by rememberUpdatedState(onTap)
    val dismiss by rememberUpdatedState(onDismiss)
    val zoomChanged by rememberUpdatedState(onZoomChange)
    val draggedAway by rememberUpdatedState(onDragAway)
    val swipe by rememberUpdatedState(onSwipeSideways)

    fun clamp(value: Offset, atScale: Float): Offset {
        val x = size.width * (atScale - 1f) / 2f
        val y = size.height * (atScale - 1f) / 2f
        return Offset(value.x.coerceIn(-x, x), value.y.coerceIn(-y, y))
    }

    fun setDrag(value: Float) {
        zoom.dragY = value
        draggedAway(if (size.height == 0) 0f else (abs(value) / size.height).coerceIn(0f, 1f))
    }

    fun animateTo(targetScale: Float, targetOffset: Offset) {
        val fromScale = zoom.scale
        val fromOffset = zoom.offset
        animation?.cancel()
        animation = scope.launch {
            animate(0f, 1f) { t, _ ->
                zoom.scale = fromScale + (targetScale - fromScale) * t
                zoom.offset = fromOffset + (targetOffset - fromOffset) * t
            }
        }
    }

    val zoomed = zoom.zoomed
    LaunchedEffect(zoomed, active) { if (active) zoomChanged(zoomed) }
    // Coming back to a page starts from the whole picture.
    LaunchedEffect(active) { if (!active) zoom.reset() }

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(zoom, onTap != null) {
                if (onTap == null) return@pointerInput
                detectTapGestures(
                    onTap = { tap?.invoke() },
                    onDoubleTap = { point ->
                        if (zoom.scale > 1.01f) {
                            animateTo(1f, Offset.Zero)
                        } else {
                            val fromCentre = Offset(size.width / 2f, size.height / 2f) - point
                            animateTo(DOUBLE_TAP_SCALE, clamp(fromCentre * (DOUBLE_TAP_SCALE - 1f), DOUBLE_TAP_SCALE))
                        }
                    },
                )
            }
            .pointerInput(zoom) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var travelled = Offset.Zero
                    var moving = false
                    var closing = false
                    var pinched = false
                    var sideways = false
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
                            val next = (zoom.scale * event.calculateZoom()).coerceIn(1f, MAX_SCALE)
                            // Keep the spot between the fingers where it is while the size changes.
                            zoom.offset = clamp(from - (from - zoom.offset) * (next / zoom.scale) + pan, next)
                            zoom.scale = next
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (zoom.scale > 1.01f) {
                            // A little slop, so a double-tap on a zoomed photo still registers.
                            if (!moving && travelled.getDistance() > viewConfiguration.touchSlop) moving = true
                            if (moving) {
                                zoom.offset = clamp(zoom.offset + pan, zoom.scale)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } else if (!pinched && fingers == 1) {
                            if (swipe != null && !closing && !sideways && abs(travelled.x) > viewConfiguration.touchSlop * 2 && abs(
                                    travelled.x
                                ) > abs(travelled.y) * 1.5f
                            ) {
                                sideways = true
                            }
                            if (sideways) event.changes.forEach { if (it.positionChanged()) it.consume() }
                            if (!closing && !sideways && abs(travelled.y) > viewConfiguration.touchSlop && abs(travelled.y) > abs(travelled.x) * 1.5f) {
                                closing = true
                            }
                            if (closing) {
                                setDrag(zoom.dragY + pan.y)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (zoom.scale < 1.05f && zoom.scale != 1f) animateTo(1f, Offset.Zero)
                    if (sideways && !pinched && abs(travelled.x) > size.width * SWIPE_AT) swipe?.invoke(if (travelled.x < 0) -1 else 1)
                    if (closing) {
                        if (abs(zoom.dragY) > size.height * DISMISS_AT) {
                            dismiss()
                        } else {
                            val from = zoom.dragY
                            scope.launch { animate(from, 0f) { value, _ -> setDrag(value) } }
                        }
                    }
                }
            },
    ) {
        content()
    }
}
