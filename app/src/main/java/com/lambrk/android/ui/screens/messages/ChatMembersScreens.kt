package com.lambrk.android.ui.screens.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.loopmix.ReportReasons
import com.lambrk.android.ui.components.messages.SheetRow
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.messages.ChatViewModel
import com.lambrk.android.ui.viewmodels.messages.NewMessageViewModel
import com.lambrk.android.ui.viewmodels.shared.*

@Composable
internal fun ChatMembersScreen(nav: AppNavigator, vm: ChatViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    KeepPresenceFresh(vm)
    val me = vm.myUser
    val iAmAdmin = me != null && me.id in s.adminIds
    val creator = s.members.firstOrNull { it.id == s.createdById }
    var adminChange by remember { mutableStateOf<User?>(null) }
    var removing by remember { mutableStateOf<User?>(null) }
    var confirmVote by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf<User?>(null) }
    var reporting by remember { mutableStateOf<User?>(null) }
    LaunchedEffect(Unit) { vm.loadBlocked() }

    Scaffold(topBar = { LambrkTopBar("Members", onBack = nav::back) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (iAmAdmin) item {
                Box(Modifier.padding(horizontal = 12.dp)) { SheetRow(Fa.UserPlus, "Add members") { nav.open(ChatAddMembersRoute) } }
            }
            s.creatorVote?.let { vote ->
                val amCreator = me != null && me.id == s.createdById
                // The creator only hears about a vote once there is one.
                if (!amCreator || vote.count > 0) item {
                    CreatorVoteCard(
                        name = creator?.displayName, count = vote.count, needed = vote.needed, mine = vote.mine,
                        busy = s.savingGroup, amCreator = amCreator,
                        onVote = { confirmVote = true }, onWithdraw = { vm.voteToRemoveCreator(false) },
                    )
                }
            }
            if (me != null) item {
                UserRow(me.copy(displayName = "You", bio = null), onClick = { nav.user(me.username) }) {
                    RoleLabel(creator = me.id == s.createdById, admin = iAmAdmin)
                }
            }
            items(s.members, key = { it.id }) { user ->
                val admin = user.id in s.adminIds
                val isCreator = user.id == s.createdById
                UserRow(user.copy(bio = null), onClick = { nav.user(user.username) }, status = recentPresence(user), online = user.online) {
                    RoleLabel(creator = isCreator, admin = admin)
                    run {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menu = true }, enabled = !s.savingGroup) {
                                Icon(Fa.More, "Options for ${user.displayName}", Modifier.size(16.dp))
                            }
                            DropdownMenu(menu, { menu = false }) {
                                val blocked = user.id in s.blocked
                                DropdownMenuItem(
                                    text = { Text(if (blocked) "Unblock" else "Block") },
                                    leadingIcon = { Icon(Fa.Lock, null, Modifier.size(16.dp)) },
                                    onClick = { menu = false; if (blocked) vm.block(user, false) else blocking = user },
                                )
                                DropdownMenuItem(
                                    text = { Text("Report") },
                                    leadingIcon = { Icon(Fa.Shield, null, Modifier.size(16.dp)) },
                                    onClick = { menu = false; reporting = user },
                                )
                                // Nobody can demote or remove the creator from here; that takes the vote above.
                                if (iAmAdmin && !isCreator) {
                                    DropdownMenuItem(
                                        text = { Text(if (admin) "Remove as admin" else "Make admin") },
                                        leadingIcon = { Icon(Fa.Shield, null, Modifier.size(16.dp)) },
                                        onClick = { menu = false; adminChange = user },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Remove from group", color = Lambrk.colors.error) },
                                        leadingIcon = { Icon(Fa.Trash, null, Modifier.size(16.dp), tint = Lambrk.colors.error) },
                                        onClick = { menu = false; removing = user },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    blocking?.let { user ->
        ConfirmDialog(
            "Block @${user.username}?",
            "They won't be able to message you, and neither of you will see the other's posts. You both stay in this group.",
            "Block",
            { vm.block(user, true) },
            { blocking = null },
        )
    }
    reporting?.let { user ->
        AlertDialog(
            onDismissRequest = { reporting = null },
            title = { Text("Report @${user.username}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ReportReasons.forEach { reason -> SheetRow(Fa.Shield, reason) { vm.reportPerson(user, reason); reporting = null } }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { reporting = null }) { Text("Cancel") } },
        )
    }
    adminChange?.let { user ->
        val admin = user.id in s.adminIds
        ConfirmDialog(
            if (admin) "Remove as admin?" else "Make admin?",
            if (admin) "${user.displayName} will no longer be able to manage the group." else "${user.displayName} will be able to add and remove people.",
            if (admin) "Remove" else "Make admin",
            { vm.setAdmin(user.id, !admin) }, { adminChange = null }, destructive = admin,
        )
    }
    removing?.let { user ->
        ConfirmDialog(
            "Remove ${user.displayName}?",
            "They won't get this group's messages any more.",
            "Remove",
            { vm.removeMember(user.id) },
            { removing = null })
    }
    if (confirmVote) ConfirmDialog(
        "Vote to remove the creator?",
        "If enough members agree, ${creator?.displayName ?: "the creator"} is removed from the group.",
        "Vote", { vm.voteToRemoveCreator(true) }, { confirmVote = false },
    )
}

@Composable
private fun CreatorVoteCard(
    name: String?,
    count: Int,
    needed: Int,
    mine: Boolean,
    busy: Boolean,
    amCreator: Boolean,
    onVote: () -> Unit,
    onWithdraw: () -> Unit,
) {
    val c = Lambrk.colors
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(18.dp)).background(c.surface)
            .padding(16.dp)
    ) {
        Text(if (amCreator) "Vote to remove you" else "Remove the creator", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "$count of $needed votes needed" + if (amCreator || name == null) "" else " to remove $name",
            color = c.muted, style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { if (needed > 0) (count.toFloat() / needed).coerceIn(0f, 1f) else 0f },
            modifier = Modifier.fillMaxWidth(), color = c.foreground, trackColor = c.border, drawStopIndicator = {},
        )
        if (!amCreator) {
            TextButton(onClick = if (mine) onWithdraw else onVote, enabled = !busy) {
                Text(
                    if (mine) "Withdraw my vote" else "Vote to remove",
                    color = if (mine) c.foreground else c.error,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun RoleLabel(creator: Boolean, admin: Boolean) {
    if (!creator && !admin) return
    Text(
        if (creator) "Creator" else "Admin",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = Lambrk.colors.foreground,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Lambrk.colors.foreground.copy(alpha = 0.1f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
internal fun ChatAddMembersScreen(nav: AppNavigator, vm: ChatViewModel, picker: NewMessageViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val found by picker.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { picker.load() }
    val inGroup = s.members.mapTo(HashSet()) { it.id }
    val wanted = query.trim().removePrefix("@")
    val people = found.people.filter {
        it.user.id !in inGroup &&
            (wanted.isBlank() || it.user.username.contains(wanted, true) || it.user.displayName.contains(wanted, true))
    }
    val selected = found.selected.mapTo(HashSet()) { it.id }

    Scaffold(
        topBar = { LambrkTopBar("Add members", onBack = nav::back) },
        bottomBar = {
            Button(
                // Any problem is reported on the members screen we go back to.
                onClick = { vm.addMembers(found.selected.map { it.username }); nav.back() },
                enabled = found.selected.isNotEmpty() && !s.savingGroup,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(20.dp).height(52.dp),
            ) { Text(if (found.selected.isEmpty()) "Add" else "Add (${found.selected.size})", fontWeight = FontWeight.SemiBold) }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true, shape = RoundedCornerShape(16.dp),
                placeholder = { Text("Search people", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(Modifier.fillMaxSize()) {
                when {
                    found.loading -> item { LoadingState() }
                    found.error != null -> item { ErrorState(found.error!!, picker::load) }
                    people.isEmpty() -> item { Text("No one to add.", color = c.muted, modifier = Modifier.padding(20.dp)) }
                    else -> items(people, key = { it.user.id }) { contact ->
                        UserRow(contact.user.copy(bio = null), onClick = { picker.toggle(contact.user) }) {
                            Checkbox(checked = contact.user.id in selected, onCheckedChange = { picker.toggle(contact.user) })
                        }
                    }
                }
            }
        }
    }
}

/** People asking to join from the community, for an admin to let in or turn down. */
@Composable
internal fun ChatRequestsScreen(nav: AppNavigator, vm: ChatViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    LaunchedEffect(s.conversationId) { vm.loadRequests() }

    Scaffold(topBar = { LambrkTopBar("Join requests", onBack = nav::back) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            val waiting = s.requesters
            when {
                waiting == null -> item { LoadingState() }
                waiting.isEmpty() -> item { Text("No one is waiting.", color = c.muted, modifier = Modifier.padding(20.dp)) }
                else -> items(waiting, key = { it.id }) { user ->
                    Column {
                        UserRow(user.copy(bio = null), onClick = { nav.user(user.username) })
                        Row(
                            Modifier.fillMaxWidth().padding(start = 72.dp, end = 16.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { vm.answerRequest(user.id, true) },
                                enabled = !s.savingGroup,
                                modifier = Modifier.weight(1f)
                            ) { Text("Approve") }
                            OutlinedButton(
                                onClick = { vm.answerRequest(user.id, false) },
                                enabled = !s.savingGroup,
                                modifier = Modifier.weight(1f)
                            ) { Text("Decline") }
                        }
                        HorizontalDivider(color = c.border)
                    }
                }
            }
        }
    }
}
