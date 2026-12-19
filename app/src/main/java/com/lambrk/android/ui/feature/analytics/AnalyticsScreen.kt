package com.lambrk.android.ui.feature.analytics

import com.lambrk.android.core.network.api.DayDto
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil3.compose.AsyncImage
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.AnalyticsDto
import com.lambrk.android.core.network.api.VideoApi
import com.lambrk.android.core.network.api.VideoStatsDto
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.data.remote.absoluteUrl
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AnalyticsRoute
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.util.timeAgo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AnalyticsState(
    val loading: Boolean = true,
    val error: String? = null,
    /** All my videos together; null on one video's page. */
    val overview: AnalyticsDto? = null,
    val video: VideoStatsDto? = null,
)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(savedState: SavedStateHandle, private val api: VideoApi) : ViewModel() {
    val postId = savedState.toRoute<AnalyticsRoute>().postId
    private val _state = MutableStateFlow(AnalyticsState())
    val state = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val result = if (postId.isEmpty()) {
                safeCall { api.analytics().require() }.map { AnalyticsState(loading = false, overview = it) }
            } else {
                safeCall { api.stats(postId).require() }.map { AnalyticsState(loading = false, video = it) }
            }
            _state.value = result.getOrElse { AnalyticsState(loading = false, error = it.message) }
        }
    }
}

/** How the creator's videos are doing: all of them, or one. Only ever their own. */
@Composable
fun AnalyticsScreen(nav: AppNavigator, vm: AnalyticsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { LambrkTopBar(if (vm.postId.isEmpty()) "Video analytics" else "Analytics", onBack = nav::back) }) { padding ->
        val overview = s.overview
        val video = s.video
        when {
            s.loading -> LoadingState(Modifier.padding(padding))
            overview == null && video == null -> ErrorState(s.error ?: "We couldn't load your analytics.", vm::load, Modifier.padding(padding))
            else -> LazyColumn(
                Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (video != null) {
                    item { VideoHeader(video.title, video.thumbnailUrl) }
                    item { Hero(video.views, "views") }
                    item {
                        Tiles(
                            Tile(Icons.Filled.Schedule, "Watch time", duration(video.watchMs)),
                            Tile(Icons.Filled.Group, "Viewers", compact(video.viewers)),
                        )
                    }
                    item {
                        Tiles(
                            Tile(Icons.Filled.ThumbUp, "Likes", compact(video.likes)),
                            Tile(Icons.Filled.ChatBubble, "Comments", compact(video.comments)),
                        )
                    }
                    item { Trend(video.daily) }
                    if (video.retention.size > 1) {
                        item {
                            Panel {
                                Text("How far people watched", fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(12.dp))
                                RetentionCurve(video.retention) { share -> duration((video.durationMs * share).toLong()) }
                            }
                        }
                    }
                    item {
                        Panel {
                            Text("Engagement", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(14.dp))
                            val length = video.durationMs
                            Meter(
                                Icons.Filled.Timer, "Average watched",
                                if (length > 0) duration(video.averageMs) + " of " + duration(length) else duration(video.averageMs),
                                if (length > 0) video.averageMs.toFloat() / length else 0f,
                            )
                            Spacer(Modifier.height(14.dp))
                            Meter(
                                Icons.Filled.CheckCircle, "Watched to the end",
                                "${video.finished} of ${video.viewers}",
                                if (video.viewers > 0) video.finished.toFloat() / video.viewers else 0f,
                            )
                        }
                    }
                } else if (overview != null) {
                    item { Hero(overview.views, "views across ${overview.videos.size} ${if (overview.videos.size == 1) "video" else "videos"}") }
                    item {
                        Tiles(
                            Tile(Icons.Filled.Schedule, "Watch time", duration(overview.watchMs)),
                            Tile(Icons.Filled.Group, "Viewers", compact(overview.viewers)),
                        )
                    }
                    item {
                        Tiles(
                            Tile(Icons.Filled.ThumbUp, "Likes", compact(overview.likes)),
                            Tile(Icons.Filled.ChatBubble, "Comments", compact(overview.comments)),
                        )
                    }
                    if (overview.videos.isNotEmpty()) item { Trend(overview.daily) }
                    if (overview.videos.isEmpty()) {
                        item { EmptyState("No videos yet", "Upload a video and its numbers will show here.", EmptyArt.Posts) }
                    } else {
                        item { Text("Your videos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                        val most = overview.videos.maxOf { it.views }.coerceAtLeast(1)
                        items(overview.videos, key = { it.id }) { v ->
                            Panel(onClick = { nav.open(AnalyticsRoute(v.id)) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Thumbnail(v.thumbnailUrl, Modifier.width(104.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(v.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${compact(v.views)} views · ${duration(v.watchMs)} · ${timeAgo(v.createdAt)}",
                                            color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                        // Against the most watched of them.
                                        Bar(v.views.toFloat() / most)
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Text(
                        "Your own views aren't counted. A view counts after 10 seconds, or half of a shorter video. You see totals only, never who watched.",
                        color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

private enum class Metric(val label: String, val of: (DayDto) -> Float) {
    VIEWS("Views", { it.views.toFloat() }),
    WATCH("Watch time", { it.watchMs.toFloat() }),
    LIKES("Likes", { it.likes.toFloat() }),
    COMMENTS("Comments", { it.comments.toFloat() }),
}

/** The last two weeks, one measure at a time: they don't share a scale. */
@Composable
private fun Trend(days: List<DayDto>) {
    if (days.isEmpty()) return
    var metric by rememberSaveable { mutableStateOf(Metric.VIEWS) }
    Panel {
        Text("Last ${days.size} days", fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Metric.entries.forEach { m -> FilterChip(selected = m == metric, onClick = { metric = m }, label = { Text(m.label) }) }
        }
        val labels = remember(days) { days.map { dayLabel(it.date) } }
        val values = remember(days, metric) { days.map(metric.of) }
        DailyBars(
            values, labels,
            format = { if (metric == Metric.WATCH) duration(it.toLong()) else compact(it.toInt()) },
            description = "${metric.label} per day",
        )
    }
}

private fun dayLabel(date: String): String = runCatching {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val parsed = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { timeZone = utc }.parse(date)!!
    java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).apply { timeZone = utc }.format(parsed)
}.getOrDefault(date)

private fun duration(ms: Long): String {
    val seconds = ms / 1000
    return when {
        seconds >= 3600 -> "${seconds / 3600}h ${seconds % 3600 / 60}m"
        seconds >= 60 -> "${seconds / 60}m ${seconds % 60}s"
        else -> "${seconds}s"
    }
}

@Composable
private fun Hero(number: Int, caption: String) {
    val c = Lambrk.colors
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFFDB2777))))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Visibility, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(6.dp))
        Text(compact(number), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Text(caption, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
    }
}

private data class Tile(val icon: ImageVector, val label: String, val value: String)

@Composable
private fun Tiles(left: Tile, right: Tile) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(left, right).forEach { tile ->
            Box(Modifier.weight(1f)) {
                Panel {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(Lambrk.colors.background), contentAlignment = Alignment.Center) {
                        Icon(tile.icon, null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(tile.value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(tile.label, color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun Panel(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Lambrk.colors.surface).border(1.dp, Lambrk.colors.border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        content = content,
    )
}

@Composable
private fun Bar(share: Float) {
    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Lambrk.colors.border)) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFF7C3AED), Color(0xFFDB2777)))))
    }
}

@Composable
private fun Meter(icon: ImageVector, label: String, value: String, share: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Lambrk.colors.muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text("${(share.coerceIn(0f, 1f) * 100).toInt()}%", fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(6.dp))
    Bar(share)
    Spacer(Modifier.height(4.dp))
    Text(value, color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Thumbnail(url: String?, modifier: Modifier) {
    AsyncImage(
        absoluteUrl(url), null, contentScale = ContentScale.Crop,
        modifier = modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Lambrk.colors.border),
    )
}

@Composable
private fun VideoHeader(title: String, thumbnailUrl: String?) {
    Column {
        Thumbnail(thumbnailUrl, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
