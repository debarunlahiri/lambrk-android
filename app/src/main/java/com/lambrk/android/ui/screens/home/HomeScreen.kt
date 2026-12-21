package com.lambrk.android.ui.screens.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.FeedType
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.BrandText
import com.lambrk.android.ui.components.CreateOptionsSheet
import com.lambrk.android.ui.components.EmptyArt
import com.lambrk.android.ui.components.EmptyState
import com.lambrk.android.ui.components.ErrorState
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.LoadingState
import com.lambrk.android.ui.components.PageHeader
import com.lambrk.android.ui.components.PostActions
import com.lambrk.android.ui.components.PostCard
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.ComposeKind
import com.lambrk.android.ui.navigation.ComposeRoute
import com.lambrk.android.ui.navigation.NotificationsRoute
import com.lambrk.android.ui.navigation.barMotion
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.home.FeedPage
import com.lambrk.android.ui.viewmodels.home.FeedViewModel
import kotlinx.coroutines.launch

private data class FeedTab(val type: FeedType, val label: String, val hint: String, val icon: ImageVector)

private val tabs = listOf(
    FeedTab(FeedType.BEST, "Best", "What's worth your time", Fa.Sparkle),
    FeedTab(FeedType.HOT, "Hot", "Getting attention right now", Fa.Fire),
    FeedTab(FeedType.NEW, "New", "Latest posts first", Fa.Clock),
    FeedTab(FeedType.TOP, "Top", "Highest rated", Fa.TrendingUp),
)

/** How far the feed moves one way before the bars react, so a small wobble doesn't flicker them. */
private const val HIDE_AFTER_PX = 48f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    nav: AppNavigator,
    unreadNotifications: Int,
    isLoggedIn: Boolean,
    user: com.lambrk.android.domain.model.User?,
    onOpenDrawer: () -> Unit,
    barsHidden: Boolean,
    onBarsHidden: (Boolean) -> Unit,
    vm: FeedViewModel = hiltViewModel(),
    draftsVm: com.lambrk.android.ui.viewmodels.drafts.DraftsViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { vm.start(FeedType.BEST) }
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val scope = rememberCoroutineScope()
    var showCreate by rememberSaveable { mutableStateOf(false) }
    val pager = rememberPagerState(initialPage = tabs.indexOfFirst { it.type == s.tab }.coerceAtLeast(0)) { tabs.size }

    // The page picked from the dropdown becomes the selected feed.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { vm.selectTab(tabs[it].type) }
    }

    // Scrolling into the feed hides the header and the bottom bar; scrolling back brings them.
    val setHidden by rememberUpdatedState(onBarsHidden)
    val hideOnScroll = remember {
        object : NestedScrollConnection {
            private var travelled = 0f

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Only movement the list made counts, so a short list keeps its bars.
                if (consumed.y * travelled < 0f) travelled = 0f
                travelled += consumed.y
                if (travelled < -HIDE_AFTER_PX) setHidden(true)
                // Pulling past the top brings them back as well.
                if (travelled > HIDE_AFTER_PX || available.y > 0f) setHidden(false)
                return Offset.Zero
            }
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(hideOnScroll),
        topBar = {
            // The status bar keeps its space when the header goes.
            Column(Modifier.statusBarsPadding()) {
                AnimatedVisibility(!barsHidden, enter = expandVertically(barMotion()), exit = shrinkVertically(barMotion())) {
                    TopAppBar(
                        windowInsets = WindowInsets(0),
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
                                        if (unreadNotifications > 0) {
                                            Badge(
                                                Modifier.offset(
                                                    x = (-12).dp,
                                                    y = 10.dp
                                                )
                                            ) { Text(if (unreadNotifications > 99) "99+" else "$unreadNotifications") }
                                        }
                                    },
                                ) {
                                    IconButton(onClick = { nav.open(NotificationsRoute) }) {
                                        Icon(Fa.Bell, "Alerts", Modifier.size(22.dp))
                                    }
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    )
                }
            }
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            AnimatedVisibility(!barsHidden, enter = expandVertically(barMotion()), exit = shrinkVertically(barMotion())) {
                FeedPicker(pager) { index -> scope.launch { pager.scrollToPage(index) } }
            }
            HorizontalPager(
                state = pager,
                // Feeds change from the picker only, so a sideways swipe belongs to a post's media.
                userScrollEnabled = false,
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
                                com.lambrk.android.ui.components.stories.StoryTray(
                                    user,
                                    nav,
                                    onAdd = { nav.open(ComposeRoute(ComposeKind.STORY)) })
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
            onSelect = { kind ->
                if (kind == ComposeKind.DRAFTS) nav.open(com.lambrk.android.ui.navigation.DraftsRoute) else nav.open(
                    ComposeRoute(kind)
                )
            },
        )
    }
}

/** The feed in view, as a pill that opens the other orders. */
@Composable
private fun FeedPicker(pager: PagerState, onSelect: (Int) -> Unit) {
    val c = Lambrk.colors
    var open by remember { mutableStateOf(false) }
    val current = tabs[pager.currentPage]
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")

    Column {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(c.surface)
                    .border(1.dp, c.border, CircleShape)
                    .clickable(role = Role.DropdownList, onClickLabel = "Change feed") { open = true }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(current.icon, null, Modifier.size(15.dp), tint = c.accent)
                Spacer(Modifier.width(8.dp))
                Text(current.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Icon(Fa.ChevronDown, null, Modifier.size(11.dp).rotate(turn), tint = c.muted)
            }
            DropdownMenu(
                expanded = open,
                onDismissRequest = { open = false },
                offset = DpOffset(0.dp, 6.dp),
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.width(250.dp),
            ) {
                tabs.forEachIndexed { index, tab ->
                    val selected = pager.currentPage == index
                    DropdownMenuItem(
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) c.accent.copy(alpha = 0.12f) else Color.Transparent)
                            .semantics { this.selected = selected },
                        leadingIcon = { Icon(tab.icon, null, Modifier.size(18.dp), tint = if (selected) c.accent else c.muted) },
                        text = {
                            Column(Modifier.padding(vertical = 8.dp)) {
                                Text(
                                    tab.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                                Text(tab.hint, style = MaterialTheme.typography.bodySmall, color = c.muted)
                            }
                        },
                        trailingIcon = { if (selected) Icon(Fa.Check, null, Modifier.size(14.dp), tint = c.accent) },
                        onClick = { open = false; onSelect(index) },
                    )
                }
            }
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
        page.posts.isEmpty() -> item {
            EmptyState(
                "It's quiet in here… for now",
                "Your feed is a blank canvas. Drop the first post and get the conversation rolling",
                EmptyArt.Posts
            )
        }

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
                PostCard(post, me, actions, Modifier.animateItem())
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
