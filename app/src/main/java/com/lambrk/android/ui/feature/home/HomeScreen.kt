package com.lambrk.android.ui.feature.home

import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.EmptyArt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.FeedType
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.CreateOptionsSheet
import com.lambrk.android.ui.components.EmptyState
import com.lambrk.android.ui.components.ErrorState
import com.lambrk.android.ui.components.BrandText
import com.lambrk.android.ui.components.LoadingState
import com.lambrk.android.ui.components.PageHeader
import com.lambrk.android.ui.components.PostActions
import com.lambrk.android.ui.components.PostCard
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.MessagesRoute
import com.lambrk.android.ui.navigation.ComposeKind
import com.lambrk.android.ui.navigation.ComposeRoute
import com.lambrk.android.ui.theme.Lambrk
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class FeedTab(val type: FeedType, val label: String)

private val tabs = listOf(
    FeedTab(FeedType.BEST, "Best"),
    FeedTab(FeedType.HOT, "Hot"),
    FeedTab(FeedType.NEW, "New"),
    FeedTab(FeedType.TOP, "Top"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    nav: AppNavigator,
    unreadMessages: Int,
    isLoggedIn: Boolean,
    user: com.lambrk.android.domain.model.User?,
    onOpenDrawer: () -> Unit,
    vm: FeedViewModel = hiltViewModel(),
    draftsVm: com.lambrk.android.ui.feature.drafts.DraftsViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { vm.start(FeedType.BEST) }
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val scope = rememberCoroutineScope()
    var showCreate by rememberSaveable { mutableStateOf(false) }
    val pager = rememberPagerState(initialPage = tabs.indexOfFirst { it.type == s.tab }.coerceAtLeast(0)) { tabs.size }

    // Swiping (or tapping a pill) settles on a page → that becomes the selected feed.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { vm.selectTab(tabs[it].type) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                // The drawer is still a swipe from the left edge.
                title = { BrandText("Lambrk", MaterialTheme.typography.headlineSmall) },
                actions = {
                    // Signed-out users get the sign-in sheet.
                    IconButton(onClick = { if (isLoggedIn) showCreate = true else nav.login() }) {
                        Icon(Fa.Plus, "Create post", Modifier.size(22.dp))
                    }
                    if (isLoggedIn) {
                        // The badge sits outside the button: IconButton clips its content to a circle.
                        BadgedBox(
                            badge = {
                                if (unreadMessages > 0) {
                                    Badge(Modifier.offset(x = (-12).dp, y = 10.dp)) { Text(if (unreadMessages > 99) "99+" else "$unreadMessages") }
                                }
                            },
                        ) {
                            IconButton(onClick = { nav.open(MessagesRoute) }) {
                                Icon(Fa.Message, "Messages", Modifier.size(22.dp))
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            FeedTabRow(pager) { index -> scope.launch { pager.animateScrollToPage(index) } }
            HorizontalPager(
                state = pager,
                beyondViewportPageCount = 1,
                key = { tabs[it].type },
                modifier = Modifier.fillMaxSize(),
            ) { index ->
                val type = tabs[index].type
                val page = s.page(type)
                LaunchedEffect(type) { vm.ensureLoaded(type) }
                PullToRefreshBox(
                    isRefreshing = page.refreshing,
                    onRefresh = { vm.refresh(type) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (user != null) item(key = "stories") {
                            Column {
                                Spacer(Modifier.height(12.dp))
                                com.lambrk.android.ui.feature.stories.StoryTray(user, nav, onAdd = { nav.open(ComposeRoute(ComposeKind.STORY)) })
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(color = Lambrk.colors.border)
                            }
                        }
                        feedBody(page, me, nav.postActions(vm), onRetry = { vm.refresh(type) })
                    }
                }
            }
        }
    }

    if (showCreate) {
        val draftCount by draftsVm.drafts.collectAsStateWithLifecycle()
        CreateOptionsSheet(
            onDismiss = { showCreate = false },
            draftCount = draftCount.size,
            onSelect = { kind -> if (kind == ComposeKind.DRAFTS) nav.open(com.lambrk.android.ui.navigation.DraftsRoute) else nav.open(ComposeRoute(kind)) },
        )
    }
}

/** Plain text tabs; the underline follows the pager while swiping. */
@Composable
private fun FeedTabRow(pager: PagerState, onSelect: (Int) -> Unit) {
    val c = Lambrk.colors
    Column {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val tabWidth = maxWidth / tabs.size
            Row {
                tabs.forEachIndexed { index, tab ->
                    val selected = pager.currentPage == index
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .selectable(selected = selected, role = Role.Tab) { onSelect(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            tab.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) c.foreground else c.muted,
                        )
                    }
                }
            }
            val indicator = 28.dp
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset {
                        val position = pager.currentPage + pager.currentPageOffsetFraction
                        IntOffset((tabWidth.toPx() * position + (tabWidth - indicator).toPx() / 2).roundToInt(), 0)
                    }
                    .width(indicator)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(c.foreground),
            )
        }
        HorizontalDivider(color = c.border)
    }
}

/** Shared list body for feed-style screens (loading / error / empty / posts). */
fun LazyListScope.feedBody(
    page: FeedPage,
    me: String?,
    actions: PostActions,
    onRetry: () -> Unit,
) {
    when {
        page.posts.isEmpty() && !page.loadedOnce -> item { LoadingState() }
        page.posts.isEmpty() && page.error != null -> item { ErrorState(page.error, onRetry) }
        page.posts.isEmpty() -> item { EmptyState("It's quiet in here… for now", "Your feed is a blank canvas. Drop the first post and get the conversation rolling", EmptyArt.Posts) }
        else -> {
            if (page.error != null) {
                item {
                    Text(
                        "Showing saved posts: ${page.error}",
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
            items(page.posts, key = { it.id }) { post ->
                PostCard(post, me, actions)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HotScreen(nav: AppNavigator, vm: FeedViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { vm.start(FeedType.HOT) }
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val page = s.current
    PullToRefreshBox(
        isRefreshing = page.refreshing,
        onRefresh = vm::refresh,
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
    ) {
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PageHeader("What's", "Hot", "Trending posts across Lambrk right now", Modifier.weight(1f))
                    Icon(
                        Fa.Fire,
                        null,
                        tint = Lambrk.colors.accent,
                        modifier = Modifier.padding(end = 20.dp).size(28.dp),
                    )
                }
            }
            feedBody(page, me, nav.postActions(vm), onRetry = vm::refresh)
        }
    }
}
