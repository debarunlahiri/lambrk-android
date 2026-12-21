package com.lambrk.android.ui.screens.bookmarks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.viewmodels.bookmarks.BookmarksViewModel
import com.lambrk.android.ui.viewmodels.shared.*
import kotlinx.coroutines.flow.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(nav: AppNavigator, vm: BookmarksViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val list = rememberLazyListState()
    list.OnNearEnd { vm.load() }
    Scaffold(topBar = { LambrkTopBar("Bookmarks", onBack = nav::back) }) { padding ->
        PullToRefreshBox(
            isRefreshing = s.refreshing,
            onRefresh = { vm.load(reset = true) },
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            LazyColumn(state = list, contentPadding = PaddingValues(bottom = 96.dp)) {
                when {
                    s.loading -> item { LoadingState() }
                    s.error != null && s.posts.isEmpty() -> item { ErrorState(s.error!!, { vm.load(reset = true) }) }
                    s.posts.isEmpty() -> item {
                        EmptyState(
                            "Nothing saved yet",
                            "Tap the bookmark on any post to keep it here for later",
                            EmptyArt.Bookmarks,
                        )
                    }

                    else -> items(s.posts, key = { it.id }) { p -> PostCard(p, me, nav.postActions(vm), Modifier.animateItem()) }
                }
            }
        }
    }
}
