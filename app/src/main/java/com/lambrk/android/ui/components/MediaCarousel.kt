package com.lambrk.android.ui.components

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.lambrk.android.domain.model.Media
import com.lambrk.android.ui.theme.Lambrk

/**
 * A post's media edge to edge, as on X and Instagram. Several items swipe sideways in a pager with a
 * counter and dots. The frame takes the first item's shape, kept between 4:5 and 1.91:1.
 */
/** The tallest a post's media frame may be in a feed. */
private val MEDIA_MAX_HEIGHT = 420.dp

@Composable
fun MediaCarousel(
    media: List<Media>,
    modifier: Modifier = Modifier,
    /** Where a tapped video goes, given its place in [media]; without it, the full-screen viewer. */
    onOpenVideo: ((Int) -> Unit)? = null,
) {
    if (media.isEmpty()) return
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var ratio by rememberSaveable(media[0].url) { mutableFloatStateOf(4f / 3f) }
    val pager = rememberPagerState { media.size }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Tall media is capped at MEDIA_MAX_HEIGHT: the frame gets wider than the media's own shape and crops.
        // A plain layout modifier, not BoxWithConstraints: subcomposition per post is costly in a scrolling feed.
        Box(
            Modifier.fillMaxWidth().layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = minOf((width / ratio).roundToInt(), MEDIA_MAX_HEIGHT.roundToPx())
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) { placeable.place(0, 0) }
            },
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { it }) { page ->
                MediaTile(
                    // The full-screen viewer has its own sound, so the one underneath stops.
                    media[page], Modifier.fillMaxSize(), mayPlay = viewerIndex == null,
                    onSize = { width, height -> if (page == 0) ratio = (width / height).coerceIn(0.8f, 1.91f) },
                ) {
                    if (onOpenVideo != null && media[page].isVideo) onOpenVideo(page) else viewerIndex = page
                }
            }
            if (media.size > 1) {
                Text(
                    "${pager.currentPage + 1}/${media.size}", color = Color.White, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp)
                        .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        if (media.size > 1) PagerDots(pager, Modifier.padding(top = 2.dp))
    }
    viewerIndex?.let { start -> MediaViewer(media, start) { viewerIndex = null } }
}

/**
 * A short buzz. Driven directly because Compose's lighter haptics are silent on many phones.
 */
private fun Vibrator.buzz(millis: Long) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        @Suppress("DEPRECATION")
        vibrate(millis)
    }
}

/** Dots under a pager. Holding them and dragging sideways runs through the pages, as on Instagram. */
@Composable
private fun PagerDots(pager: PagerState, modifier: Modifier = Modifier) {
    val c = Lambrk.colors
    val scope = rememberCoroutineScope()
    val vibrator = LocalContext.current.getSystemService(Vibrator::class.java)
    var scrubbing by remember { mutableStateOf(false) }

    Box(
        modifier
            .pointerInput(pager) {
                // How far the finger travels for one page.
                val step = 16.dp.toPx()
                var startPage = 0
                var target = 0
                var travelled = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        scrubbing = true
                        startPage = pager.currentPage
                        target = startPage
                        travelled = 0f
                        vibrator.buzz(35)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        travelled += amount.x
                        val page = (startPage + (travelled / step).roundToInt()).coerceIn(0, pager.pageCount - 1)
                        if (page != target) {
                            target = page
                            vibrator.buzz(18)
                            scope.launch { pager.scrollToPage(page) }
                        }
                    },
                    onDragEnd = { scrubbing = false },
                    onDragCancel = { scrubbing = false },
                )
            }
            // Much bigger than the dots themselves, so they are easy to catch.
            .padding(horizontal = 24.dp, vertical = 4.dp),
    ) {
        Row(
            Modifier
                .clip(CircleShape)
                .background(if (scrubbing) c.surface else Color.Transparent)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(pager.pageCount) { i ->
                val color = if (i == pager.currentPage) c.accent else c.muted.copy(alpha = 0.4f)
                Box(Modifier.size(if (scrubbing) 8.dp else 6.dp).clip(CircleShape).background(color))
            }
        }
    }
}
