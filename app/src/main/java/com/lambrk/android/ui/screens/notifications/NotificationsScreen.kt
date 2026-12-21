package com.lambrk.android.ui.screens.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.notifications.NotifRow
import com.lambrk.android.ui.components.notifications.NotificationRow
import com.lambrk.android.ui.components.notifications.rows
import com.lambrk.android.ui.components.notifications.sectionOf
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.notifications.NotificationsViewModel
import com.lambrk.android.ui.viewmodels.shared.*
import kotlinx.coroutines.flow.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(nav: AppNavigator, vm: NotificationsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    val list = rememberLazyListState()
    list.OnNearEnd { vm.load() }
    var menu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val grouped = remember(s.items) { rows(s.items) }

    fun open(row: NotifRow) {
        val n = row.head
        vm.open(row.items)
        val conversationId = n.conversationId
        when {
            // Answered on its own page.
            n.type == "FOLLOW_REQUEST" -> nav.open(com.lambrk.android.ui.navigation.FollowRequestsRoute)
            conversationId != null -> nav.conversation(conversationId)
            n.relatedPostId != null -> nav.post(n.relatedPostId)
            n.relatedUsername != null -> nav.user(n.relatedUsername)
        }
    }

    // Opaque, so the screen underneath doesn't show through while this one slides in.
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
            IconButton(onClick = nav::back) { Icon(Fa.Back, "Back") }
            Text("Notifications", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }) { Icon(Fa.More, "More") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Mark all as read") },
                        leadingIcon = { Icon(Fa.CheckDouble, null) },
                        onClick = { menu = false; vm.markAllRead() })
                    DropdownMenuItem(
                        text = { Text("Clear all", color = c.error) },
                        leadingIcon = { Icon(Fa.Trash, null, tint = c.error) },
                        onClick = { menu = false; confirmClear = true })
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillChip("All", !s.unreadOnly, { vm.setUnreadOnly(false) })
            PillChip("Unread", s.unreadOnly, { vm.setUnreadOnly(true) })
        }
        Spacer(Modifier.height(8.dp))
        PullToRefreshBox(isRefreshing = s.refreshing, onRefresh = { vm.load(reset = true) }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(state = list, contentPadding = PaddingValues(bottom = 96.dp)) {
                when {
                    s.loading -> item { LoadingState() }
                    s.error != null && s.items.isEmpty() -> item { ErrorState(s.error!!, { vm.load(reset = true) }) }
                    s.items.isEmpty() -> item {
                        EmptyState(
                            "You're all caught up!",
                            "No new notifications. Go enjoy your day, we'll ping you when something happens.",
                            EmptyArt.Notifications
                        )
                    }

                    else -> {
                        var section: String? = null
                        grouped.forEach { row ->
                            val name = sectionOf(row.head.createdAt)
                            if (name != section) {
                                section = name
                                item(key = "section-$name") {
                                    Text(
                                        name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
                                    )
                                }
                            }
                            item(key = row.head.id) {
                                NotificationRow(
                                    row,
                                    onClick = { open(row) },
                                    onProfile = { actor -> vm.open(row.items); nav.user(actor) },
                                    onMarkRead = { vm.open(row.items) },
                                    onDelete = { vm.delete(row.items) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) ConfirmDialog(
        "Clear all notifications?",
        "This removes every notification.",
        "Clear",
        vm::clearAll,
        { confirmClear = false })
}
