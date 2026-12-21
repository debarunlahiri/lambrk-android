package com.lambrk.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.profile.EmptyTab
import com.lambrk.android.ui.components.profile.PostTile
import com.lambrk.android.ui.components.profile.ProfileHeader
import com.lambrk.android.ui.components.profile.ProfileMenu
import com.lambrk.android.ui.components.profile.ProfileTabs
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.viewmodels.profile.ProfileViewModel
import com.lambrk.android.ui.viewmodels.shared.*

internal enum class ProfileTab(val label: String) { POSTS("Posts"), LOOPMIX("LoopMix"), MENTIONS("Mentions") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(nav: AppNavigator, showBack: Boolean, vm: ProfileViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val grid = rememberLazyGridState()
    var tab by rememberSaveable { mutableStateOf(ProfileTab.POSTS) }
    var menu by remember { mutableStateOf(false) }

    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose {}
    }

    // Load the next page near the end of the grid.
    LaunchedEffect(grid, tab) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index to grid.layoutInfo.totalItemsCount }
            .collect { (last, total) ->
                if (last != null && total > 0 && last >= total - 6) {
                    when (tab) {
                        ProfileTab.POSTS -> vm.loadPosts()
                        ProfileTab.LOOPMIX -> vm.loadLoopMixes()
                        ProfileTab.MENTIONS -> Unit
                    }
                }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            s.user?.username ?: "Profile",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (s.user?.isPrivate == true) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Fa.Lock, "Private account", Modifier.size(16.dp))
                        }
                    }
                },
                navigationIcon = {
                    if (showBack) IconButton(onClick = nav::back) { Icon(Fa.Back, "Back") }
                },
                actions = {
                    if (s.isMe) IconButton(onClick = { nav.open(SettingsRoute) }) { Icon(Fa.Menu, "Settings") }
                    else if (s.user != null) IconButton(onClick = { menu = true }) { Icon(Fa.More, "More options", Modifier.size(20.dp)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        val user = s.user
        if (user != null && !s.isMe) {
            ProfileMenu(
                user, open = menu, signedIn = me != null,
                onDismiss = { menu = false }, onSignIn = { nav.open(com.lambrk.android.ui.navigation.LoginRoute) }, onChanged = vm::load,
            )
        }
        when {
            s.loading -> LoadingState(Modifier.padding(padding))
            user == null -> ErrorState(s.error ?: "User not found", vm::load, Modifier.padding(padding))
            else -> PullToRefreshBox(
                isRefreshing = false,
                onRefresh = vm::load,
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = grid,
                    contentPadding = PaddingValues(bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ProfileHeader(user, s.isMe, s.busy, postCount = s.posts.size, morePosts = !s.last, nav = nav, vm = vm)
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ProfileTabs(tab) { tab = it }
                    }
                    val shown = when (tab) {
                        ProfileTab.POSTS -> s.posts.filterNot { it.isLoopMix }
                        ProfileTab.LOOPMIX -> s.loopMixes
                        ProfileTab.MENTIONS -> s.mentions.orEmpty()
                    }
                    val loading = when (tab) {
                        ProfileTab.POSTS -> s.loadingPosts
                        ProfileTab.LOOPMIX -> s.loadingLoops
                        ProfileTab.MENTIONS -> s.mentions == null
                    }
                    if (tab == ProfileTab.POSTS) {
                        // Full-width timeline rows, as in the feed; the other tabs stay as tiles.
                        items(shown, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { post ->
                            PostCard(post, me, nav.postActions(vm))
                        }
                    } else {
                        items(shown, key = { it.id }) { post -> PostTile(post) { nav.openPost(post) } }
                    }
                    if (loading) {
                        item(span = { GridItemSpan(maxLineSpan) }) { LoadingState() }
                    } else if (shown.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            if (!s.isMe && user.isPrivate && !user.isFollowedByMe) {
                                EmptyState("This account is private", "Follow to see their posts once they accept.", EmptyArt.Posts)
                            } else EmptyTab(tab, s.isMe)
                        }
                    }
                }
            }
        }
    }
}
