package com.lambrk.android.ui.components.analytics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lambrk.android.core.network.api.AudienceDto
import com.lambrk.android.core.network.api.SliceDto
import com.lambrk.android.core.network.api.VideoStatsDto
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.viewmodels.shared.*
import java.util.Locale
import kotlin.math.roundToInt

/** One video's extra numbers: how much of it people sat through. */
internal fun LazyListScope.watching(video: VideoStatsDto) {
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
            Meter(
                "Watched to the end",
                "${video.finished} of ${video.viewers}",
                if (video.viewers > 0) video.finished.toFloat() / video.viewers else 0f
            )
        }
    }
}

internal fun LazyListScope.audience(audience: AudienceDto, viewers: Int) {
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
internal fun Bar(share: Float, color: Color = accentStart) {
    val grown = remember { Animatable(0f) }
    LaunchedEffect(share) { grown.animateTo(share.coerceIn(0f, 1f), tween(600, easing = FastOutSlowInEasing)) }
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Lambrk.colors.border)) {
        Box(Modifier.fillMaxWidth(grown.value).fillMaxHeight().clip(CircleShape).background(color))
    }
}

internal val accentStart = Color(0xFF7C3AED)

internal val accentEnd = Color(0xFFDB2777)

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
                Text(
                    name(slice.label),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text("${(share * 100).roundToInt()}%", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(6.dp))
            Bar(share)
        }
    }
}

/** A ring split between people who follow the creator and people who don't. */
@Composable
internal fun Followers(audience: AudienceDto) {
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
            Text(
                "${compact(count)} · ${(share * 100).roundToInt()}%",
                color = Lambrk.colors.muted,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
