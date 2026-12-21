package com.lambrk.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lambrk.android.domain.model.Media

/** Full-screen swipeable viewer (ImagePreviewModal on the web). */
@Composable
fun MediaViewer(
    media: List<Media>,
    startIndex: Int,
    /** For videos the player can't stream: where to play one from once fetched, null if that failed. */
    videoSource: (suspend (Media) -> String?)? = null,
    /** Buttons for the page on show, at the top left. */
    actions: @Composable (page: Int) -> Unit = {},
    onDismiss: () -> Unit,
) {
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
                    // Its own taps drive the controls; pinch and swipe-to-close work as on a photo.
                    val zoom = remember(m.url) { ZoomState() }
                    ZoomableBox(
                        zoom,
                        active = page == pager.currentPage,
                        onZoomChange = { zoomed = it },
                        onDismiss = onDismiss,
                        onDragAway = { dragAway = it },
                    ) {
                        // Null while it's being fetched, empty if it couldn't be.
                        val source by produceState(if (videoSource == null) m.url else null, m.url) {
                            if (videoSource != null) value = videoSource(m).orEmpty()
                        }
                        val ready = source
                        when {
                            ready == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    color = Color.White
                                )
                            }

                            ready.isEmpty() -> Box(
                                Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) { Text("Couldn't load this video", color = Color.White) }

                            else -> VideoPlayer(
                                ready,
                                playWhenReady = page == pager.currentPage,
                                showControls = true,
                                modifier = Modifier.fillMaxSize(),
                                zoom = zoom
                            )
                        }
                    }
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
                Box(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp)) { actions(pager.currentPage) }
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
