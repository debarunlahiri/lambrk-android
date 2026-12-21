package com.lambrk.android.ui.screens.loopmix

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.Post
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.LightSystemBarIcons
import com.lambrk.android.ui.components.loopmix.LoopMessage
import com.lambrk.android.ui.components.loopmix.LoopTopBar
import com.lambrk.android.ui.components.loopmix.ReelCommentsSheet
import com.lambrk.android.ui.components.loopmix.ReelItem
import com.lambrk.android.ui.components.loopmix.ReelMoreSheet
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.ComposeKind
import com.lambrk.android.ui.navigation.ComposeRoute
import com.lambrk.android.ui.viewmodels.loopmix.LoopMixViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ─── State ───


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoopMixScreen(nav: AppNavigator, vm: LoopMixViewModel = hiltViewModel()) {
    val standalone = vm.startPostId != null
    LightSystemBarIcons()
    val s by vm.state.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val pager = rememberPagerState { s.posts.size }
    var muted by remember { mutableStateOf(false) }
    val autoScroll by vm.autoScroll.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var commentsFor by remember { mutableStateOf<Post?>(null) }
    var moreFor by remember { mutableStateOf<Post?>(null) }
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    LaunchedEffect(pager.currentPage, s.posts.size) { vm.onPageShown(pager.currentPage) }
    val seen = com.lambrk.android.ui.components.LocalPostSeen.current
    val showing = s.posts.getOrNull(pager.currentPage)?.id
    LaunchedEffect(showing) {
        if (showing != null) {
            kotlinx.coroutines.delay(1_000)
            seen(showing)
        }
    }
    // Back to the first loop when the filter changes.
    LaunchedEffect(s.type) { if (s.posts.isNotEmpty()) pager.scrollToPage(0) }
    // And after a refresh, but not merely on coming back to this screen.
    var seenRefreshes by rememberSaveable { mutableIntStateOf(s.refreshes) }
    LaunchedEffect(s.refreshes) {
        if (s.refreshes != seenRefreshes) {
            seenRefreshes = s.refreshes
            pager.scrollToPage(0)
        }
    }
    val pull = rememberPullToRefreshState()

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            s.loading && s.posts.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            s.posts.isEmpty() && s.error != null -> LoopMessage(
                icon = Fa.Refresh,
                title = "Couldn't load LoopMix",
                subtitle = s.error ?: "",
                action = "Try again",
                onAction = vm::retry,
                modifier = Modifier.align(Alignment.Center),
            )

            s.posts.isEmpty() -> LoopMessage(
                icon = Fa.PlayCircle,
                title = "No loops yet",
                subtitle = "Be the first to share something here",
                action = "Create a LoopMix",
                onAction = { nav.open(ComposeRoute(ComposeKind.LOOPMIX)) },
                modifier = Modifier.align(Alignment.Center),
            )

            else -> PullToRefreshBox(
                isRefreshing = s.refreshing,
                onRefresh = vm::refresh,
                state = pull,
                modifier = Modifier.fillMaxSize(),
                // Below the top bar, which is drawn over the clips.
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pull,
                        isRefreshing = s.refreshing,
                        modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp),
                    )
                },
            ) {
                VerticalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    key = { s.posts[it].id },
                ) { page ->
                    ReelItem(
                        post = s.posts[page],
                        active = page == pager.currentPage,
                        muted = muted,
                        nav = nav,
                        onVote = vm::vote,
                        onDoubleTapLike = vm::doubleTapLike,
                        onBookmark = vm::toggleBookmark,
                        onComments = { commentsFor = it },
                        onMore = { moreFor = it },
                        // Not while a sheet is open: it belongs to the clip behind it.
                        autoScroll = autoScroll && commentsFor == null && moreFor == null,
                        onFinished = {
                            val next = page + 1
                            val canMove = next < pager.pageCount && !pager.isScrollInProgress
                            if (canMove) scope.launch { pager.animateScrollToPage(next) }
                            canMove
                        },
                        onWatched = vm::onWatched,
                    )
                }
            }
        }

        LoopTopBar(
            type = s.type,
            onType = vm::setType,
            onBack = if (standalone) nav::back else null,
            onCreate = { nav.open(ComposeRoute(ComposeKind.LOOPMIX)) },
            muted = muted,
            onToggleMute = { muted = !muted },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }

    moreFor?.let { p ->
        val live = s.posts.firstOrNull { it.id == p.id } ?: p
        ReelMoreSheet(
            post = live,
            isMine = me != null && live.author.id == me,
            viewerId = me,
            onDismiss = { moreFor = null },
            onBookmark = { vm.toggleBookmark(live) },
            onOpenProfile = { nav.user(live.author.username) },
            onOpenPost = { nav.post(live.id) },
            onNotInterested = { vm.hide(live) },
            onReport = { reason -> vm.report(live, reason) },
            onDelete = { vm.delete(live) },
            autoScroll = autoScroll,
            onToggleAutoScroll = vm::toggleAutoScroll,
        )
    }

    commentsFor?.let { p ->
        val live = s.posts.firstOrNull { it.id == p.id } ?: p
        ReelCommentsSheet(
            postId = p.id,
            commentCount = live.commentCount,
            nav = nav,
            onDismiss = { commentsFor = null },
            onCommented = { vm.commentAdded(p.id) },
        )
    }
}
