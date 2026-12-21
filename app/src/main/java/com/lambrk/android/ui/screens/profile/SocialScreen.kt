package com.lambrk.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.profile.SocialViewModel
import com.lambrk.android.ui.viewmodels.shared.*

@Composable
fun SocialScreen(nav: AppNavigator, vm: SocialViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val list = rememberLazyListState()
    list.OnNearEnd { vm.load() }
    Scaffold(topBar = { LambrkTopBar("@${vm.route.username}", onBack = nav::back) }) { padding ->
        Column(Modifier.padding(padding)) {
            TabRow(selectedTabIndex = s.tab, containerColor = Lambrk.colors.background) {
                listOf("Followers", "Following", "Friends").forEachIndexed { i, t ->
                    Tab(
                        s.tab == i,
                        { vm.selectTab(i) },
                        text = { Text(t) })
                }
            }
            SlidingTabContent(selectedIndex = s.tab) {
                LazyColumn(state = list, contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.fillMaxSize()) {
                    when {
                        s.loading -> item { LoadingState() }
                        s.error != null && s.users.isEmpty() -> item { ErrorState(s.error!!, { vm.load(reset = true) }) }
                        s.users.isEmpty() -> item {
                            EmptyState(
                                "It's a little lonely here",
                                "No one to show yet. Connections will pop up here",
                                EmptyArt.People
                            )
                        }

                        else -> items(s.users, key = { it.id }) { u ->
                            Box(Modifier.animateItem()) {
                                UserRow(
                                    u,
                                    { nav.user(u.username) })
                            }
                        }
                    }
                }
            }
        }
    }
}
