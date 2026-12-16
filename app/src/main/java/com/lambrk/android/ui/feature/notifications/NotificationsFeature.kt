package com.lambrk.android.ui.feature.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.realtime.RealtimeManager
import com.lambrk.android.domain.model.AppNotification
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.NotificationRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.timeAgo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NotificationsState(
    val items: List<AppNotification> = emptyList(),
    val unreadOnly: Boolean = false,
    val page: Int = 0,
    val last: Boolean = false,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val repo: NotificationRepository,
    private val realtime: RealtimeManager,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    private val _state = MutableStateFlow(NotificationsState())
    val state: StateFlow<NotificationsState> = _state.asStateFlow()

    init {
        load(reset = true)
        // Refresh when a new notification arrives over the socket.
        viewModelScope.launch { realtime.unreadNotifications.drop(1).collect { load(reset = true, silent = true) } }
    }

    fun setUnreadOnly(v: Boolean) { _state.update { it.copy(unreadOnly = v) }; load(reset = true) }

    fun load(reset: Boolean = false, silent: Boolean = false) {
        val s = _state.value
        if (!reset && (s.last || s.loading)) return
        val page = if (reset) 0 else s.page + 1
        viewModelScope.launch {
            _state.update { it.copy(loading = !silent && it.items.isEmpty(), refreshing = reset && !silent && it.items.isNotEmpty(), error = null) }
            repo.list(page, s.unreadOnly)
                .onSuccess { p -> _state.update { it.copy(items = if (reset) p.items else it.items + p.items, page = page, last = p.isLast, loading = false, refreshing = false) } }
                .onFailure { e -> _state.update { it.copy(loading = false, refreshing = false, error = e.message) } }
        }
    }

    fun open(n: AppNotification) {
        if (!n.isRead) {
            _state.update { s -> s.copy(items = s.items.map { if (it.id == n.id) it.copy(isRead = true) else it }) }
            realtime.decrementNotifications()
            viewModelScope.launch { repo.markRead(n.id) }
        }
    }

    fun markAllRead() {
        viewModelScope.launch {
            repo.markAllRead().onSuccess {
                _state.update { s -> s.copy(items = s.items.map { it.copy(isRead = true) }) }
                realtime.clearNotifications()
            }.onFailure { message(it.message ?: "Couldn't mark as read") }
        }
    }

    fun delete(n: AppNotification) {
        _state.update { s -> s.copy(items = s.items.filterNot { it.id == n.id }) }
        if (!n.isRead) realtime.decrementNotifications()
        viewModelScope.launch { repo.delete(n.id).onFailure { message(it.message ?: "Couldn't delete") } }
    }

    fun clearAll() {
        viewModelScope.launch {
            repo.deleteAll().onSuccess { _state.update { it.copy(items = emptyList()) }; realtime.clearNotifications() }
                .onFailure { message(it.message ?: "Couldn't clear notifications") }
        }
    }
}

private fun iconFor(type: String): ImageVector = when (type) {
    "COMMENT_REPLY", "POST_MENTION", "COMMENT_MENTION" -> Fa.Comment
    "POST_LIKE", "COMMENT_LIKE" -> Fa.ThumbsUp
    "USER_FOLLOW" -> Fa.UserPlus
    "POST_COMMENT" -> Fa.Comment
    "GROUP_ADDED", "GROUP_RENAMED", "GROUP_ICON" -> Fa.Users
    "GROUP_ADMIN", "GROUP_ADMIN_REMOVED" -> Fa.Shield
    "FRIEND_REQUEST", "FRIEND_REQUEST_ACCEPTED" -> Fa.UserFriends
    "COMMUNITY_INVITE" -> Fa.Hashtag
    "MODERATOR_ACTION", "CONTENT_MODERATION" -> Fa.Shield
    else -> Fa.Bell
}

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

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = nav::back) { Icon(Fa.Back, "Back") }
            PageHeader("Your", "Notifications", "Stay up to date with your activity", Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }) { Icon(Fa.More, "More") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Mark all as read") }, leadingIcon = { Icon(Fa.CheckDouble, null) }, onClick = { menu = false; vm.markAllRead() })
                    DropdownMenuItem(text = { Text("Clear all", color = c.error) }, leadingIcon = { Icon(Fa.Trash, null, tint = c.error) }, onClick = { menu = false; confirmClear = true })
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
                    s.items.isEmpty() -> item { EmptyState("You're all caught up!", "No new notifications. Go enjoy your day, we'll ping you when something happens.", EmptyArt.Notifications) }
                    else -> items(s.items, key = { it.id }) { n ->
                        Row(
                            Modifier.fillMaxWidth()
                                .background(if (n.isRead) c.background else c.accent.copy(alpha = 0.06f))
                                .clickable {
                                    vm.open(n)
                                    val conversationId = n.conversationId
                                    when {
                                        conversationId != null -> nav.conversation(conversationId)
                                        n.relatedPostId != null -> nav.post(n.relatedPostId)
                                        n.relatedUsername != null -> nav.user(n.relatedUsername)
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            val actor = n.actorUsername
                            if (actor == null) {
                                Box(Modifier.size(44.dp).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) {
                                    Icon(iconFor(n.type), null, tint = c.accent, modifier = Modifier.size(20.dp))
                                }
                            } else {
                                // Their photo (tap for the profile), marked with what they did.
                                Box(Modifier.size(48.dp).clickable(onClickLabel = "View @$actor") { vm.open(n); nav.user(actor) }) {
                                    Avatar(n.actorAvatarUrl, actor.take(2).uppercase(), 44.dp)
                                    Box(
                                        Modifier.align(Alignment.BottomEnd).size(22.dp)
                                            .background(c.accent, CircleShape)
                                            .border(2.dp, c.background, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(iconFor(n.type), null, tint = c.onAccent, modifier = Modifier.size(11.dp)) }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(n.title.ifBlank { n.message }, fontWeight = if (n.isRead) FontWeight.Normal else FontWeight.Bold)
                                if (n.title.isNotBlank() && n.message.isNotBlank()) Text(n.message, color = c.muted, style = MaterialTheme.typography.bodyMedium)
                                n.preview?.let { Text("“$it”", color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 2) }
                                Text(timeAgo(n.createdAt), color = c.muted, style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(onClick = { vm.delete(n) }, modifier = Modifier.size(32.dp)) {
                                Icon(Fa.Close, "Delete", tint = c.muted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) ConfirmDialog("Clear all notifications?", "This removes every notification.", "Clear", vm::clearAll, { confirmClear = false })
}
