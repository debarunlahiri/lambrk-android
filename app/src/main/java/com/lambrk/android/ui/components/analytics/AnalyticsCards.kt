package com.lambrk.android.ui.components.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import coil3.compose.AsyncImage
import com.lambrk.android.core.network.api.ContentDto
import com.lambrk.android.core.network.api.DayDto
import com.lambrk.android.data.remote.absoluteUrl
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.util.timeAgo
import com.lambrk.android.ui.viewmodels.shared.*
import java.util.Locale

private fun kindName(kind: String) = when (kind) {
    "VIDEO" -> "Video"
    "LOOPMIX" -> "LoopMix"
    else -> "Post"
}

@Composable
internal fun ContentRow(post: ContentDto, ofMost: Float, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier) {
        Panel(onClick = onClick) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Thumbnail(post.thumbnailUrl, Modifier.size(64.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(post.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${kindName(post.kind)} · ${timeAgo(post.createdAt)} · ${compact(post.likes)} likes · ${compact(post.comments)} comments",
                        color = Lambrk.colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
internal fun Trend(days: List<DayDto>) {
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

internal fun duration(ms: Long): String {
    val seconds = ms / 1000
    return when {
        seconds >= 3600 -> "${seconds / 3600}h ${seconds % 3600 / 60}m"
        seconds >= 60 -> "${seconds / 60}m ${seconds % 60}s"
        else -> "${seconds}s"
    }
}

@Composable
internal fun Hero(number: Int, caption: String) {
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

internal data class Tile(val icon: ImageVector, val label: String, val value: String)

@Composable
internal fun Tiles(left: Tile, right: Tile) {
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
internal fun Panel(onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Lambrk.colors.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp),
        content = content,
    )
}

@Composable
internal fun Meter(label: String, value: String, share: Float) {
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
internal fun PostHeader(post: ContentDto) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Thumbnail(post.thumbnailUrl, Modifier.size(56.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                post.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${kindName(post.kind)} · ${timeAgo(post.createdAt)}",
                color = Lambrk.colors.muted,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
