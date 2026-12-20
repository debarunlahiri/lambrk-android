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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.lambrk.android.core.network.api.AnalyticsApi
import com.lambrk.android.core.network.api.AudienceDto
import com.lambrk.android.core.network.api.ContentDto
import com.lambrk.android.core.network.api.ReportDto
import com.lambrk.android.core.network.api.SliceDto
import java.util.Locale
import kotlin.math.roundToInt

data class AnalyticsState(
    val loading: Boolean = true,
    val error: String? = null,
    val report: ReportDto? = null,
    /** How far people watched; only on one video's page. */
    val video: VideoStatsDto? = null,
)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(savedState: SavedStateHandle, private val api: AnalyticsApi, private val videos: VideoApi) : ViewModel() {
    val postId = savedState.toRoute<AnalyticsRoute>().postId
    private val _state = MutableStateFlow(AnalyticsState())
    val state = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            val result = safeCall { if (postId.isEmpty()) api.report().require() else api.postReport(postId).require() }
            _state.value = result.fold(
                onSuccess = { report ->
                    val video = if (report.items.singleOrNull()?.kind == "VIDEO" && postId.isNotEmpty()) {
                        safeCall { videos.stats(postId).require() }.getOrNull()
                    } else null
                    AnalyticsState(loading = false, report = report, video = video)
                },
                onFailure = { AnalyticsState(loading = false, error = it.message) },
            )
        }
    }
}

private enum class Section(val label: String) { OVERVIEW("Overview"), AUDIENCE("Audience"), CONTENT("Content") }

private enum class Kind(val label: String, val key: String?) { ALL("All", null), POSTS("Posts", "POST"), VIDEOS("Videos", "VIDEO"), LOOPMIX("LoopMix", "LOOPMIX") }

/** How the creator's posts are doing and who sees them: all of them, or one. Only ever their own, only ever totals. */
@Composable
fun AnalyticsScreen(nav: AppNavigator, vm: AnalyticsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var section by rememberSaveable { mutableStateOf(Section.OVERVIEW) }
    var kind by rememberSaveable { mutableStateOf(Kind.ALL) }
    val one = vm.postId.isNotEmpty()
    Scaffold(topBar = { LambrkTopBar(if (one) "Post analytics" else "Analytics", onBack = nav::back) }) { padding ->
        val report = s.report
        when {
            s.loading -> LoadingState(Modifier.padding(padding))
            report == null -> ErrorState(s.error ?: "We couldn't load your analytics.", vm::load, Modifier.padding(padding))
            else -> LazyColumn(
                Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "tabs") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Section.entries.filter { !one || it != Section.CONTENT }.forEach { tab ->
                            PillChip(tab.label, tab == section, { section = tab })
                        }
                    }
                }
                when (section) {
                    Section.OVERVIEW -> {
                        if (one) report.items.firstOrNull()?.let { post -> item { PostHeader(post) } }
                        item { Hero(report.views, if (one) "views" else "views across ${report.items.size} ${if (report.items.size == 1) "post" else "posts"}") }
                        item {
                            Tiles(
                                Tile(Fa.Users, "People reached", compact(report.viewers)),
                                Tile(Fa.Clock, "Watch time", duration(report.watchMs)),
                            )
                        }
                        item {
                            Tiles(
                                Tile(Fa.ThumbsUp, "Likes", compact(report.likes)),
                                Tile(Fa.Comment, "Comments", compact(report.comments)),
                            )
                        }
                        item { Followers(report.audience) }
                        item { Trend(report.daily) }
                        s.video?.let { video -> watching(video) }
                    }
                    Section.AUDIENCE -> audience(report.audience, report.viewers)
                    Section.CONTENT -> {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Kind.entries.forEach { option -> PillChip(option.label, option == kind, { kind = option }) }
                            }
                        }
                        val shown = report.items.filter { kind.key == null || it.kind == kind.key }.sortedByDescending { it.views }
                        if (shown.isEmpty()) {
                            item { EmptyState("Nothing here yet", "Share something and its numbers will show here.", EmptyArt.Posts) }
                        } else {
                            val most = shown.maxOf { it.views }.coerceAtLeast(1)
                            items(shown, key = { it.id }) { post ->
                                ContentRow(post, post.views.toFloat() / most, Modifier.animateItem()) { nav.open(AnalyticsRoute(post.id)) }
                            }
                        }
                    }
                }
                item(key = "note") {
                    Text(
                        "Your own views aren't counted, and neither are people who aren't signed in. A video view counts after 10 seconds, or half of a shorter video. You see totals only, never who watched.",
                        color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

/** One video's extra numbers: how much of it people sat through. */
private fun LazyListScope.watching(video: VideoStatsDto) {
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
            val length = video.durationMs
            Meter(
                "Average watched",
                if (length > 0) duration(video.averageMs) + " of " + duration(length) else duration(video.averageMs),
                if (length > 0) video.averageMs.toFloat() / length else 0f,
            )
            Spacer(Modifier.height(14.dp))
            Meter("Watched to the end", "${video.finished} of ${video.viewers}", if (video.viewers > 0) video.finished.toFloat() / video.viewers else 0f)
        }
    }
}

private fun LazyListScope.audience(audience: AudienceDto, viewers: Int) {
    item { Followers(audience) }
    if (viewers > 0) item { Breakdown("Where they found it", Fa.Eye, audience.sources, ::sourceName) }
    if (!audience.enough) {
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Fa.Lock, null, tint = Lambrk.colors.muted, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Age, gender and places", fontWeight = FontWeight.Bold)
                        Text(
                            "Shown once ${audience.minimum} people have seen your posts, so no one can be picked out. $viewers so far.",
                            color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    } else {
        item { Breakdown("Countries", Fa.Globe, audience.countries, ::countryName) }
        item { Breakdown("Regions", Fa.MapPin, audience.regions, ::plainName) }
        item { Breakdown("Age", Fa.Users, audience.ages, ::plainName) }
        item { Breakdown("Gender", Fa.UserFriends, audience.genders, ::genderName) }
    }
}

private fun plainName(label: String) = when (label) {
    "UNKNOWN" -> "Not shared"
    "OTHER" -> "Other"
    else -> label
}

private fun countryName(code: String) =
    if (code.length == 2) Locale("", code).displayCountry.ifBlank { code } else plainName(code)

private fun genderName(label: String) = when (label) {
    "WOMAN" -> "Women"
    "MAN" -> "Men"
    "NONBINARY" -> "Non-binary"
    else -> plainName(label)
}

private fun sourceName(label: String) = when (label) {
    "HOME" -> "Home feed"
    "PROFILE" -> "Profiles"
    "SEARCH" -> "Search"
    "EXPLORE" -> "Explore"
    "COMMUNITY" -> "Communities"
    "LOOPMIX" -> "LoopMix"
    "POST" -> "Opened directly"
    "BOOKMARKS" -> "Saved posts"
    else -> "Elsewhere"
}

/** A bar that grows to [share] of the width when it appears. */
@Composable
private fun Bar(share: Float, color: Color = accentStart) {
    val grown = remember { Animatable(0f) }
    LaunchedEffect(share) { grown.animateTo(share.coerceIn(0f, 1f), tween(600, easing = FastOutSlowInEasing)) }
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Lambrk.colors.border)) {
        Box(Modifier.fillMaxWidth(grown.value).fillMaxHeight().clip(CircleShape).background(color))
    }
}

private val accentStart = Color(0xFF7C3AED)
private val accentEnd = Color(0xFFDB2777)

/** Shares of one question, largest first. */
@Composable
private fun Breakdown(title: String, icon: ImageVector, slices: List<SliceDto>, name: (String) -> String) {
    if (slices.isEmpty()) return
    val total = slices.sumOf { it.count }.coerceAtLeast(1)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, fontWeight = FontWeight.Bold)
        }
        slices.forEach { slice ->
            val share = slice.count.toFloat() / total
            Spacer(Modifier.height(12.dp))
            Row {
                Text(name(slice.label), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${(share * 100).roundToInt()}%", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(6.dp))
            Bar(share)
        }
    }
}

/** A ring split between people who follow the creator and people who don't. */
@Composable
private fun Followers(audience: AudienceDto) {
    val total = audience.followers + audience.nonFollowers
    val share = if (total > 0) audience.followers.toFloat() / total else 0f
    val swept = remember { Animatable(0f) }
    LaunchedEffect(share) { swept.animateTo(share, tween(700, easing = FastOutSlowInEasing)) }
    val track = Lambrk.colors.border
    Panel {
        Text("Followers and others", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize().padding(6.dp)) {
                    val width = Stroke(12.dp.toPx())
                    drawArc(if (total > 0) accentEnd else track, 0f, 360f, false, style = width)
                    drawArc(accentStart, -90f, 360f * swept.value, false, style = width)
                }
                Text(compact(total), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.width(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Legend(accentStart, "Followers", audience.followers, share)
                Legend(accentEnd, "Not following", audience.nonFollowers, if (total > 0) 1f - share else 0f)
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String, count: Int, share: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text("${compact(count)} · ${(share * 100).roundToInt()}%", color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun kindName(kind: String) = when (kind) {
    "VIDEO" -> "Video"
    "LOOPMIX" -> "LoopMix"
    else -> "Post"
}

@Composable
private fun ContentRow(post: ContentDto, ofMost: Float, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier) {
        Panel(onClick = onClick) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Thumbnail(post.thumbnailUrl, Modifier.size(64.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(post.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${kindName(post.kind)} · ${timeAgo(post.createdAt)} · ${compact(post.likes)} likes · ${compact(post.comments)} comments",
                        color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                    // Against the most seen of them.
                    Bar(ofMost)
                }
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(compact(post.views), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("views", color = Lambrk.colors.muted, style = MaterialTheme.typography.labelSmall)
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
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(accentStart, accentEnd)))
            .padding(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(compact(number), style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text(caption, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Fa.Eye, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(44.dp))
    }
}

private data class Tile(val icon: ImageVector, val label: String, val value: String)

@Composable
private fun Tiles(left: Tile, right: Tile) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(left, right).forEach { tile ->
            Box(Modifier.weight(1f)) {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(tile.icon, null, tint = Lambrk.colors.muted, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tile.label, color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(tile.value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Panel(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Lambrk.colors.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content,
    )
}

@Composable
private fun Meter(label: String, value: String, share: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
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
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(Lambrk.colors.border),
    )
}

@Composable
private fun PostHeader(post: ContentDto) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Thumbnail(post.thumbnailUrl, Modifier.size(56.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(post.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${kindName(post.kind)} · ${timeAgo(post.createdAt)}", color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
