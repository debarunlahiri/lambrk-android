package com.lambrk.android.ui.screens.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lambrk.android.domain.model.Conversation
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.presence
import com.lambrk.android.ui.util.timeAgo
import com.lambrk.android.ui.viewmodels.messages.ConversationsViewModel
import com.lambrk.android.ui.viewmodels.shared.*
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(nav: AppNavigator, vm: ConversationsViewModel = hiltViewModel()) {
    val list by vm.conversations.collectAsStateWithLifecycle()
    val offline by vm.offline.collectAsStateWithLifecycle()
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    var newChat by rememberSaveable { mutableStateOf(false) }
    // Nobody to reply to yet: offer people to message straight away, once.
    var offered by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(s.emptyInbox) {
        if (s.emptyInbox && !offered) {
            offered = true; newChat = true
        }
    }
    // No socket yet: keep the inbox current while it is on screen.
    val owner = LocalLifecycleOwner.current
    val connected by vm.connected.collectAsStateWithLifecycle()
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.refresh(); delay(if (connected) 60_000 else 10_000)
            }
        }
    }
    // Typing is short-lived (a few seconds), so it is asked for more often than the list itself.
    val typing by vm.typing.collectAsStateWithLifecycle()
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // While the socket is up, typing arrives as a nudge; otherwise ask every couple of seconds.
            while (true) {
                vm.pollTyping(); delay(if (connected) 30_000 else 2_000)
            }
        }
    }
    CollectEvents(vm.events, nav)

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(InboxFilter.ALL) }
    val shown = list.filter { conv ->
        when (filter) {
            InboxFilter.ALL -> true
            InboxFilter.UNREAD -> conv.unreadCount > 0
            InboxFilter.GROUPS -> conv.isGroup
        } && (query.isBlank() || conv.title.contains(query.trim(), true) ||
            conv.members.any { it.username.contains(query.trim(), true) || it.displayName.contains(query.trim(), true) })
    }

    Scaffold(
        topBar = {
            LambrkTopBar("Messages")
        },
        floatingActionButton = {
            LambrkFab(onClick = { newChat = true }) { Icon(Fa.Plus, "New message", Modifier.size(20.dp)) }
        },
        // The root bottom bar already covers the navigation bar inset.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = s.loading && list.isNotEmpty(),
            onRefresh = vm::refresh,
            modifier = Modifier.padding(padding).fillMaxSize()
        ) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
                if (list.isNotEmpty()) {
                    item(key = "search") {
                        TextField(
                            value = query,
                            onValueChange = { query = it },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            placeholder = { Text("Search chats", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Fa.Search, null, Modifier.size(16.dp)) },
                            trailingIcon = {
                                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                                    Icon(
                                        Fa.Close,
                                        "Clear",
                                        Modifier.size(14.dp)
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
                                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                            ),
                        )
                    }
                    item(key = "filters") {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InboxFilter.entries.forEach { option -> PillChip(option.label, filter == option, { filter = option }) }
                        }
                    }
                }
                if (offline) item { OfflineNote() }
                when {
                    s.loading && list.isEmpty() -> item { LoadingState() }
                    s.error != null && list.isEmpty() -> item { ErrorState(s.error!!, vm::refresh) }
                    list.isEmpty() -> item {
                        EmptyState(
                            "Your inbox is chilling", "No chats yet. Find someone cool and slide into their DMs", EmptyArt.Messages,
                            actionLabel = "New message", onAction = { newChat = true },
                        )
                    }

                    shown.isEmpty() -> item { Text("No chats match.", color = c.muted, modifier = Modifier.padding(24.dp)) }
                    else -> items(shown, key = { it.conversationId }) { conv ->
                        Box(Modifier.animateItem()) {
                            ConversationRow(
                                conv,
                                typing[conv.conversationId].orEmpty()
                            ) { nav.conversation(conv.conversationId) }
                        }
                    }
                }
            }
        }
    }

    if (newChat) {
        NewMessageSheet(
            onDismiss = { newChat = false },
            onChat = { username -> newChat = false; nav.chat(username) },
            onGroupCreated = { id -> newChat = false; nav.conversation(id) },
        )
    }
}

/** Says that what follows is the copy on the phone. */
@Composable
internal fun OfflineNote() {
    Text(
        "Offline. Showing saved messages.", style = MaterialTheme.typography.labelMedium, color = Lambrk.colors.muted,
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

private enum class InboxFilter(val label: String) { ALL("All"), UNREAD("Unread"), GROUPS("Groups") }

@Composable
private fun ConversationRow(conv: Conversation, typing: List<String>, onClick: () -> Unit) {
    val openProfile = LocalOpenProfile.current
    val c = Lambrk.colors
    val unread = conv.unreadCount > 0
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (conv.isGroup) {
            GroupAvatar(conv.iconUrl, conv.members, conv.title, 56.dp)
        } else {
            Avatar(
                conv.members.firstOrNull()?.avatarUrl, conv.title.take(2).uppercase(), 56.dp,
                Modifier.onlineDot(conv.members.firstOrNull()?.online == true).clip(CircleShape)
                    .clickable(onClickLabel = "View profile") { conv.members.firstOrNull()?.let { openProfile(it.username) } },
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (conv.isGroup) conv.title else conv.members.firstOrNull()?.displayName ?: conv.title,
                style = MaterialTheme.typography.titleMedium, fontWeight = if (unread) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            val preview = conv.lastMessage?.let { if (conv.lastMessageMine) "You: $it" else it } ?: "Say hi"
            if (typing.isNotEmpty()) {
                // One to one: just "typing…". In a group: who, by first name.
                val who = typing.map { username ->
                    conv.members.firstOrNull { it.username == username }?.displayName?.substringBefore(' ') ?: username
                }
                val line = when {
                    !conv.isGroup -> "typing…"
                    who.size == 1 -> "${who[0]} is typing…"
                    who.size == 2 -> "${who[0]} and ${who[1]} are typing…"
                    else -> "${who[0]} and ${who.size - 1} others are typing…"
                }
                Text(
                    line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.success,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else Row(verticalAlignment = Alignment.CenterVertically) {
                val icon = when (conv.lastMessageType) {
                    MessageType.IMAGE -> Fa.Images
                    MessageType.GIF -> Fa.FileImage
                    MessageType.VIDEO -> Fa.Video
                    MessageType.FILE -> Fa.Folder
                    MessageType.LOCATION, MessageType.LIVE_LOCATION -> Fa.MapPin
                    MessageType.TEXT, null -> null
                }
                if (icon != null) {
                    Icon(icon, null, tint = if (unread) c.foreground else c.muted, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    preview, style = MaterialTheme.typography.bodyMedium, color = if (unread) c.foreground else c.muted,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            val other = conv.members.firstOrNull().takeUnless { conv.isGroup }
            presence(other?.online == true, other?.lastSeenAt)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (other?.online == true) c.success else c.muted,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(timeAgo(conv.lastMessageAt), color = if (unread) c.foreground else c.muted, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(6.dp))
            when {
                unread -> Badge(
                    containerColor = c.accent,
                    contentColor = c.onAccent
                ) { Text(if (conv.unreadCount > 99) "99+" else "${conv.unreadCount}") }

                conv.muted -> Text("Muted", color = c.muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
