package com.lambrk.android.ui.screens.explore

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.Community
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.CreateCommunityRoute
import com.lambrk.android.ui.navigation.SearchRoute
import com.lambrk.android.ui.screens.search.searchResults
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.viewmodels.explore.DiscoverViewModel
import com.lambrk.android.ui.viewmodels.explore.ExploreViewModel
import com.lambrk.android.ui.viewmodels.search.searchTabs
import com.lambrk.android.ui.viewmodels.shared.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(nav: AppNavigator, vm: ExploreViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    Scaffold(
        topBar = {
            // The search box below is the way to search here.
            LambrkTopBar("Explore")
        },
        floatingActionButton = {
            LambrkExtendedFab("Community", onClick = { nav.open(CreateCommunityRoute) }) { Icon(Fa.Plus, null, Modifier.size(18.dp)) }
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = s.loading && s.trending.isNotEmpty(),
            onRefresh = vm::load,
            modifier = Modifier.padding(padding).fillMaxSize()
        ) {
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                item {
                    OutlinedTextField(
                        value = s.query,
                        onValueChange = vm::onQuery,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        placeholder = { Text("Search Lambrk", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Fa.Search, null) },
                        trailingIcon = { if (s.query.isNotEmpty()) IconButton(onClick = { vm.onQuery("") }) { Icon(Fa.Close, "Clear") } },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
                if (s.query.isNotBlank()) {
                    item {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            searchTabs.forEach { (key, label) -> PillChip(label, s.searchType == key, { vm.selectSearchType(key) }) }
                        }
                    }
                    val results = s.searchResults
                    when {
                        s.searching -> item { LoadingState() }
                        s.searchError != null -> item { ErrorState(s.searchError!!) }
                        results != null -> searchResults(results, s.query, nav, me, nav.postActions(vm))
                    }
                } else {
                    if (s.categories.isNotEmpty()) item {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PillChip("All", s.selectedCategory == null, { vm.selectCategory(null) })
                            s.categories.forEach { cat -> PillChip(cat.name, s.selectedCategory == cat.id, { vm.selectCategory(cat.id) }) }
                        }
                    }
                    if (s.recommended.isNotEmpty()) {
                        item { SectionTitle("Recommended for you") }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(s.recommended, key = { "r" + it.id }) { c -> CommunityTile(c) { nav.community(c.name) } }
                            }
                        }
                    }
                    item { SectionTitle("Trending communities") }
                    when {
                        s.loading && s.trending.isEmpty() -> item { LoadingState() }
                        s.error != null && s.trending.isEmpty() -> item { ErrorState(s.error!!, vm::load) }
                        s.visibleTrending.isEmpty() -> item {
                            EmptyState(
                                "Nothing trending yet",
                                "The next big thing could start with you. Check back soon",
                                EmptyArt.Explore
                            )
                        }

                        else -> items(s.visibleTrending, key = { it.id }) { c ->
                            Box(Modifier.animateItem()) {
                                CommunityRow(
                                    c,
                                    onClick = { nav.community(c.name) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommunityTile(c: Community, onClick: () -> Unit) {
    LambrkCard(Modifier.width(170.dp)) {
        Column(Modifier.padding(14.dp).fillMaxWidth()) {
            Avatar(c.iconUrl, c.name.take(1).uppercase(), 44.dp)
            Spacer(Modifier.height(8.dp))
            Text("c/${c.name}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${compact(c.memberCount)} members", color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onClick, contentPadding = PaddingValues(0.dp)) { Text("View") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(nav: AppNavigator, vm: DiscoverViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    Scaffold(topBar = { LambrkTopBar("Discover", onBack = nav::back) }) { padding ->
        PullToRefreshBox(
            isRefreshing = s.loading && s.forYou.isNotEmpty(),
            onRefresh = vm::load,
            modifier = Modifier.padding(padding).fillMaxSize()
        ) {
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                item { PageHeader("Discover", "something new", "Posts and communities picked for you") }
                item {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillChip("For you", s.tab == 0, { vm.selectTab(0) }, Fa.Sparkle)
                        PillChip("Trending", s.tab == 1, { vm.selectTab(1) }, Fa.TrendingUp)
                    }
                }
                if (s.communities.isNotEmpty()) item {
                    LazyRow(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(s.communities, key = { it.id }) { c -> PillChip("c/${c.name}", false, { nav.community(c.name) }) }
                    }
                }
                val posts = if (s.tab == 0) s.forYou else s.trending
                when {
                    s.loading && posts.isEmpty() -> item { LoadingState() }
                    s.error != null && posts.isEmpty() -> item { ErrorState(s.error!!, vm::load) }
                    posts.isEmpty() -> item {
                        EmptyState(
                            "Uncharted territory",
                            "Nothing to discover just yet. Fresh finds are on their way",
                            EmptyArt.Explore
                        )
                    }

                    else -> items(posts, key = { it.id }) { p -> PostCard(p, me, nav.postActions(vm), Modifier.animateItem()) }
                }
            }
        }
    }
}
