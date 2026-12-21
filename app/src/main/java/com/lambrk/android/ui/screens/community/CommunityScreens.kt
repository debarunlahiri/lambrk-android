package com.lambrk.android.ui.screens.community

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.community.GroupOptionsSheet
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.ComposeRoute
import com.lambrk.android.ui.navigation.EditCommunityRoute
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.util.joinedDate
import com.lambrk.android.ui.viewmodels.community.CommunityViewModel
import com.lambrk.android.ui.viewmodels.shared.*

@Composable
fun CommunityScreen(nav: AppNavigator, vm: CommunityViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    val listState = rememberLazyListState()
    listState.OnNearEnd { vm.loadPosts() }

    val isAdmin = me != null && s.community?.creatorId == me
    var unlisting by remember { mutableStateOf<com.lambrk.android.domain.model.CommunityGroup?>(null) }
    LaunchedEffect(Unit) { vm.refreshDetails() }
    var optionsFor by remember { mutableStateOf<com.lambrk.android.domain.model.CommunityGroup?>(null) }
    optionsFor?.let { group ->
        GroupOptionsSheet(
            group, isAdmin,
            onDismiss = { optionsFor = null },
            onOpen = { vm.openGroup(group) },
            onRemove = { unlisting = group },
        )
    }
    unlisting?.let { group ->
        ConfirmDialog(
            "Remove ${group.title}?",
            "It stops being listed in this community. Its members stay in it.",
            "Remove",
            { vm.removeGroup(group.id) },
            { unlisting = null })
    }

    Scaffold(
        topBar = { LambrkTopBar(s.community?.let { "c/${it.name}" } ?: "Community", onBack = nav::back) },
        floatingActionButton = {
            // Only for people who may post here: the admin, or members when posting isn't restricted.
            val target = s.community?.takeIf { isAdmin || (it.isSubscribed && !it.isRestricted) }
            if (target != null) {
                LambrkExtendedFab("Add post", onClick = { nav.open(ComposeRoute(communityId = target.id)) }) {
                    Icon(Fa.Plus, null, Modifier.size(18.dp))
                }
            }
        },
    ) { padding ->
        val community = s.community
        when {
            s.loading -> LoadingState(Modifier.padding(padding))
            community == null -> ErrorState(s.error ?: "Community not found", vm::load, Modifier.padding(padding))
            else -> LazyColumn(state = listState, modifier = Modifier.padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
                item {
                    Column {
                        Box(Modifier.fillMaxWidth().height(130.dp).background(c.fill)) {
                            if (community.headerUrl != null) AsyncImage(
                                community.headerUrl,
                                null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                        Row(Modifier.padding(horizontal = 16.dp).offset(y = (-28).dp), verticalAlignment = Alignment.Top) {
                            Avatar(community.iconUrl, community.name.take(1).uppercase(), 72.dp)
                            Spacer(Modifier.weight(1f))
                            // Pushed down past the 28dp the row overlaps the banner, leaving a gap under it.
                            Box(Modifier.padding(top = 36.dp)) {
                                // The creator is the admin: always joined, so they get Edit instead of Join/Leave.
                                CommunityButton(
                                    community.name, community.isSubscribed, isAdmin,
                                    onToggle = vm::toggleJoin, onAdmin = { nav.open(EditCommunityRoute(community.name)) },
                                    adminLabel = "Edit community", enabled = !s.joining,
                                )
                            }
                        }
                        Column(Modifier.padding(horizontal = 16.dp).offset(y = (-16).dp)) {
                            Text(community.title, style = MaterialTheme.typography.headlineMedium)
                            Text(if (isAdmin) "c/${community.name} · You're the admin" else "c/${community.name}", color = c.muted)
                            community.description?.let { Spacer(Modifier.height(8.dp)); Text(it) }
                            val labels = listOfNotNull(
                                "18+".takeIf { community.isOver18 },
                                "Only the admin can post".takeIf { community.isRestricted })
                            if (labels.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(labels.joinToString(" · "), color = c.muted, style = MaterialTheme.typography.labelMedium)
                            }
                            community.sidebarText?.takeIf { it.isNotBlank() }?.let {
                                Spacer(Modifier.height(12.dp))
                                Text("Rules", fontWeight = FontWeight.Bold)
                                Text(it)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "${compact(community.memberCount)} members · ${compact(community.activeUserCount)} online" +
                                    (community.createdAt?.let { " · Created ${joinedDate(it)}" } ?: ""),
                                color = c.muted, style = MaterialTheme.typography.bodySmall,
                            )
                            if (community.categories.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    community.categories.take(4).forEach { cat -> PillChip(cat.name, false, {}) }
                                }
                            }
                        }
                    }
                }
                if (s.groups.isNotEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        HorizontalDivider(color = c.border)
                        Text("Groups", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
                        s.groups.forEach { group ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Avatar(group.iconUrl, group.title.take(2).uppercase(), 44.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(group.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${group.memberCount} members", color = c.muted, style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { vm.openGroup(group) }) {
                                    Text(
                                        if (group.isMember) "Open" else if (group.requested) "Requested" else "Ask to join",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                IconButton(onClick = { optionsFor = group }) {
                                    Icon(Fa.More, "Options for ${group.title}", Modifier.size(16.dp), tint = c.muted)
                                }
                            }
                        }
                        HorizontalDivider(color = c.border)
                    }
                }
                if (s.posts.isEmpty() && !s.loadingMore) item {
                    EmptyState(
                        "Fresh community vibes",
                        "No posts yet. Be the first to post in c/${community.name}",
                        EmptyArt.Posts
                    )
                }
                items(s.posts, key = { it.id }) { p -> PostCard(p, me, nav.postActions(vm), Modifier.animateItem()) }
                if (s.loadingMore) item { LoadingState() }
            }
        }
    }
}
