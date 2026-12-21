package com.lambrk.android.ui.screens.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.analytics.ContentRow
import com.lambrk.android.ui.components.analytics.Followers
import com.lambrk.android.ui.components.analytics.Hero
import com.lambrk.android.ui.components.analytics.PostHeader
import com.lambrk.android.ui.components.analytics.Tile
import com.lambrk.android.ui.components.analytics.Tiles
import com.lambrk.android.ui.components.analytics.Trend
import com.lambrk.android.ui.components.analytics.audience
import com.lambrk.android.ui.components.analytics.duration
import com.lambrk.android.ui.components.analytics.watching
import com.lambrk.android.ui.navigation.AnalyticsRoute
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.viewmodels.analytics.AnalyticsViewModel
import com.lambrk.android.ui.viewmodels.shared.*

private enum class Section(val label: String) { OVERVIEW("Overview"), AUDIENCE("Audience"), CONTENT("Content") }

private enum class Kind(val label: String, val key: String?) {
    ALL("All", null), POSTS("Posts", "POST"), VIDEOS("Videos", "VIDEO"), LOOPMIX(
        "LoopMix",
        "LOOPMIX"
    )
}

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
                        item {
                            Hero(
                                report.views,
                                if (one) "views" else "views across ${report.items.size} ${if (report.items.size == 1) "post" else "posts"}"
                            )
                        }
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
