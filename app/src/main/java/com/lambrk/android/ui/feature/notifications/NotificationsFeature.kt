package com.lambrk.android.ui.feature.notifications

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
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
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import com.lambrk.android.ui.util.parseInstant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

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

    /** Opening the screen resets the badge, not the notifications: each stays unread until it is opened. */
    private fun markSeen() {
        realtime.clearNotifications()
        viewModelScope.launch { repo.markSeen() }
    }

    init {
        markSeen()
        load(reset = true)
        // Refresh when a new notification arrives over the socket (the count goes UP), and keep the badge at zero while this screen is open.
        viewModelScope.launch {
            var last = realtime.unreadNotifications.value
            realtime.unreadNotifications.drop(1).collect { count ->
                if (count > last) { load(reset = true, silent = true); markSeen() }
                last = count
            }
        }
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
            viewModelScope.launch { repo.markRead(n.id) }
        }
    }

    /** A row that stands for several notifications (many people liked the same thing). */
    fun open(group: List<AppNotification>) = group.forEach(::open)

    fun delete(group: List<AppNotification>) = group.forEach(::delete)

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
    "COMMENT_REPLY", "POST_MENTION", "COMMENT_MENTION", "GROUP_MENTION" -> Fa.Comment
    "POST_LIKE", "COMMENT_LIKE" -> Fa.Heart
    "USER_FOLLOW", "FOLLOW_REQUEST", "FOLLOW_APPROVED" -> Fa.UserPlus
    "POST_COMMENT" -> Fa.Comment
    "GROUP_ADDED", "GROUP_RENAMED", "GROUP_ICON", "GROUP_REMOVED", "GROUP_VOTE", "GROUP_JOIN_APPROVED" -> Fa.Users
    "GROUP_JOIN_REQUEST" -> Fa.UserPlus
    "GROUP_ADMIN", "GROUP_ADMIN_REMOVED" -> Fa.Shield
    "FRIEND_REQUEST", "FRIEND_REQUEST_ACCEPTED" -> Fa.UserFriends
    "COMMUNITY_INVITE" -> Fa.Hashtag
    "MODERATOR_ACTION", "CONTENT_MODERATION" -> Fa.Shield
    else -> Fa.Bell
}

private val LIKES = setOf("POST_LIKE", "COMMENT_LIKE")

/** Notifications shown as one row: many people liking the same post or comment, otherwise just one. Newest first. */
private data class NotifRow(val items: List<AppNotification>) {
    val head get() = items.first()
    val unread get() = items.any { !it.isRead }
    val actors get() = items.mapNotNull { it.actorUsername }.distinct()
}

private fun rows(list: List<AppNotification>): List<NotifRow> {
    val grouped = LinkedHashMap<String, MutableList<AppNotification>>()
    list.forEach { n ->
        val key = if (n.type in LIKES) "${n.type}|${n.relatedPostId}|${n.preview}" else n.id
        grouped.getOrPut(key) { mutableListOf() }.add(n)
    }
    return grouped.values.map { NotifRow(it) }
}

private fun sectionOf(raw: String): String {
    val then = parseInstant(raw)?.atZone(ZoneId.systemDefault())?.toLocalDate() ?: return "Earlier"
    val days = ChronoUnit.DAYS.between(then, LocalDate.now())
    return when {
        days <= 0 -> "Today"
        days < 7 -> "This week"
        days < 30 -> "This month"
        else -> "Earlier"
    }
}

/** "a, b and 3 others liked your comment: text" with the names in bold and the time muted. */
@Composable
private fun rowText(row: NotifRow): AnnotatedString {
    val c = Lambrk.colors
    val n = row.head
    val names = row.actors
    return buildAnnotatedString {
        if (row.items.size > 1 && n.type in LIKES && names.isNotEmpty()) {
            val others = names.size - 2
            val who = when {
                others > 0 -> names.take(2).joinToString(", ")
                names.size == 2 -> "${names[0]} and ${names[1]}"
                else -> names[0]
            }
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(who) }
            if (others > 0) append(" and ${if (others == 1) "1 other" else "$others others"}")
            append(" liked your ${if (n.type == "COMMENT_LIKE") "comment" else "post"}")
            n.preview?.let { append(": $it") }
        } else {
            // The message already says who did what ("name liked your post"); the heading ("New like") only repeats it.
            val text = n.message.ifBlank { n.title }
            val actor = n.actorUsername
            if (actor != null && text.startsWith(actor)) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(actor) }
                append(text.removePrefix(actor))
            } else append(text)
            n.preview?.let { append(": “$it”") }
        }
        append(" ")
        withStyle(SpanStyle(color = c.muted)) { append(timeAgo(n.createdAt)) }
    }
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
    if (confirmClear) ConfirmDialog("Clear all notifications?", "This removes every notification.", "Clear", vm::clearAll, { confirmClear = false })
}

/** One row, as on Instagram: faces with what they did, the words, the post's picture; swipe left for more / delete. */
@Composable
private fun NotificationRow(row: NotifRow, onClick: () -> Unit, onProfile: (String) -> Unit, onMarkRead: () -> Unit, onDelete: () -> Unit) {
    val c = Lambrk.colors
    val n = row.head
    var moreMenu by remember { mutableStateOf(false) }
    SwipeActions(
        onClick = onClick,
        onMore = { moreMenu = true },
        onDelete = onDelete,
        menu = {
            DropdownMenu(moreMenu, { moreMenu = false }) {
                if (row.unread) DropdownMenuItem(text = { Text("Mark as read") }, leadingIcon = { Icon(Fa.CheckDouble, null) }, onClick = { moreMenu = false; onMarkRead() })
                n.actorUsername?.let { actor ->
                    DropdownMenuItem(text = { Text("View @$actor") }, leadingIcon = { Icon(Fa.User, null) }, onClick = { moreMenu = false; onProfile(actor) })
                }
                DropdownMenuItem(text = { Text("Delete", color = c.error) }, leadingIcon = { Icon(Fa.Trash, null, tint = c.error) }, onClick = { moreMenu = false; onDelete() })
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth()
                .background(if (row.unread) c.accent.copy(alpha = 0.08f) else Color.Transparent)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Faces(row, onProfile)
            Spacer(Modifier.width(14.dp))
            Text(
                rowText(row), style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            n.imageUrl?.let {
                Spacer(Modifier.width(12.dp))
                AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
            }
        }
    }
}

/** One face, or two overlapping when several people did it, with a badge for what they did. */
@Composable
private fun Faces(row: NotifRow, onProfile: (String) -> Unit) {
    val c = Lambrk.colors
    val n = row.head
    val actors = row.items.filter { it.actorUsername != null }.distinctBy { it.actorUsername }
    Box(Modifier.size(56.dp)) {
        when {
            actors.isEmpty() -> Box(Modifier.size(48.dp).align(Alignment.Center).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) {
                Icon(iconFor(n.type), null, tint = c.accent, modifier = Modifier.size(20.dp))
            }
            actors.size == 1 -> Avatar(
                actors[0].actorAvatarUrl, actors[0].actorUsername!!.take(2).uppercase(), 52.dp,
                Modifier.align(Alignment.Center).clip(CircleShape).clickable(onClickLabel = "View profile") { onProfile(actors[0].actorUsername!!) },
            )
            else -> {
                Avatar(
                    actors[1].actorAvatarUrl, actors[1].actorUsername!!.take(2).uppercase(), 38.dp,
                    Modifier.align(Alignment.TopStart).clip(CircleShape).clickable(onClickLabel = "View profile") { onProfile(actors[1].actorUsername!!) },
                )
                Avatar(
                    actors[0].actorAvatarUrl, actors[0].actorUsername!!.take(2).uppercase(), 42.dp,
                    Modifier.align(Alignment.BottomEnd).border(2.dp, c.background, CircleShape).clip(CircleShape)
                        .clickable(onClickLabel = "View profile") { onProfile(actors[0].actorUsername!!) },
                )
            }
        }
        if (actors.isNotEmpty()) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(22.dp)
                    .background(if (n.type in LIKES) c.error else c.accent, CircleShape)
                    .border(2.dp, c.background, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(iconFor(n.type), null, tint = if (n.type in LIKES) Color.White else c.onAccent, modifier = Modifier.size(11.dp)) }
        }
    }
}

/** Slide the row left to reveal "more" and a red delete; a tap on an opened row closes it. */
@Composable
private fun SwipeActions(onClick: () -> Unit, onMore: () -> Unit, onDelete: () -> Unit, menu: @Composable () -> Unit, content: @Composable () -> Unit) {
    val c = Lambrk.colors
    val reveal = with(LocalDensity.current) { 144.dp.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.End) {
            Box(
                Modifier.width(72.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant).clickable { onMore() },
                contentAlignment = Alignment.Center,
            ) { Icon(Fa.MoreHoriz, "More", tint = Color.White, modifier = Modifier.size(20.dp)); menu() }
            Box(
                Modifier.width(72.dp).fillMaxHeight().background(c.error).clickable { onDelete() },
                contentAlignment = Alignment.Center,
            ) { Icon(Fa.Trash, "Delete", tint = Color.White, modifier = Modifier.size(22.dp)) }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .background(c.background)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta -> scope.launch { offset.snapTo((offset.value + delta).coerceIn(-reveal, 0f)) } },
                    onDragStopped = { velocity ->
                        scope.launch { offset.animateTo(if (offset.value < -reveal / 2 || velocity < -1500f) -reveal else 0f) }
                    },
                )
                .clickable { if (offset.value < -1f) scope.launch { offset.animateTo(0f) } else onClick() },
        ) { content() }
    }
}
