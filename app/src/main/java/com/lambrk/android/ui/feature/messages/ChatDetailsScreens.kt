package com.lambrk.android.ui.feature.messages

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import com.lambrk.android.core.download.isDownloadable
import androidx.navigation.toRoute
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import com.lambrk.android.ui.feature.loopmix.ReportReasons
import com.lambrk.android.ui.util.parseInstant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.lambrk.android.domain.model.Community
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.Media
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.base.LocalSnackbar
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.fileSize
import com.lambrk.android.ui.util.presence

/** The screens behind a chat's header. They share the chat's view model, so changes show at once. */
fun NavGraphBuilder.chatDetailScreens(nav: AppNavigator) {
    composable<ChatDetailsRoute> { ChatDetailsScreen(nav, chatViewModel(nav)) }
    composable<ChatMembersRoute> { ChatMembersScreen(nav, chatViewModel(nav)) }
    composable<ChatAddMembersRoute> { ChatAddMembersScreen(nav, chatViewModel(nav)) }
    composable<ChatMediaRoute> { ChatMediaScreen(nav, chatViewModel(nav)) }
    composable<ChatRenameRoute> { ChatRenameScreen(nav, chatViewModel(nav)) }
    composable<ChatCommunityRoute> { ChatCommunityScreen(nav, chatViewModel(nav)) }
    composable<ChatReportRoute> { ChatReportScreen(nav, chatViewModel(nav)) }
    composable<ChatRequestsRoute> { ChatRequestsScreen(nav, chatViewModel(nav)) }
    composable<ChatLocationRoute> { LocationScreen(nav, chatViewModel(nav), it.toRoute<ChatLocationRoute>().messageId) }
    composable<com.lambrk.android.ui.navigation.ChatEncryptionRoute> { EncryptionScreen(nav) }
}

@Composable
private fun chatViewModel(nav: AppNavigator): ChatViewModel {
    val chat = remember { nav.controller.getBackStackEntry<ChatRoute>() }
    return hiltViewModel(chat)
}

/** Label and length in hours; null lasts until it is turned back on. */
private val MUTE_CHOICES = listOf("For 1 hour" to 1, "For 8 hours" to 8, "For 1 week" to 168, "Until I turn it back on" to null)

private fun mutedLine(until: String?): String {
    val ends = parseInstant(until) ?: return "Muted until you turn it back on."
    val at = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withZone(ZoneId.systemDefault()).format(ends)
    return "Muted until $at."
}

/** "Online" or when they were last seen, for the past day; older than that says nothing. */
private fun recentPresence(user: User): String? {
    val seen = parseInstant(user.lastSeenAt)
    val recent = seen != null && Duration.between(seen, Instant.now()).toHours() < 24
    return if (user.online || recent) presence(user.online, user.lastSeenAt) else null
}

/** Reads the group again while the page is showing, so who is around stays current. */
@Composable
private fun KeepPresenceFresh(vm: ChatViewModel) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.refreshGroup()
                delay(30_000)
            }
        }
    }
}

/** How many members the group's page lists before "See all". */
private const val MEMBER_PREVIEW = 3

@Composable
private fun ChatDetailsScreen(nav: AppNavigator, vm: ChatViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    KeepPresenceFresh(vm)
    // Leaving the group closes the chat along with its details.
    LaunchedEffect(s.left) { if (s.left) nav.controller.popBackStack<ChatRoute>(inclusive = true) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmUnlink by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmBlock by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.loadBlocked() }
    val person = s.members.firstOrNull()
    val me = vm.myUser
    val iAmAdmin = me != null && me.id in s.adminIds
    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::setIcon) }
    fun chooseIcon() = pickIcon.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    val picture = if (s.isGroup) s.iconUrl else person?.avatarUrl
    var viewingPicture by rememberSaveable { mutableStateOf(false) }

    Scaffold(topBar = { LambrkTopBar(if (s.isGroup) "Group info" else "Chat info", onBack = nav::back) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    // A tap shows the picture; a group with none offers to set one.
                    if (s.isGroup && picture == null) GroupAvatar(
                        null, s.members, s.title, 112.dp,
                        Modifier.clickable(enabled = !s.savingGroup, onClickLabel = "Change group icon") { chooseIcon() },
                    ) else Avatar(
                        picture, s.title.take(2).uppercase(), 112.dp,
                        Modifier
                            .onlineDot(!s.isGroup && person?.online == true)
                            .then(
                                if (picture != null) Modifier.clip(CircleShape).clickable(onClickLabel = "View picture") { viewingPicture = true }
                                else Modifier,
                            ),
                    )
                    if (s.savingGroup) CircularProgressIndicator(Modifier.size(36.dp), strokeWidth = 3.dp)
                    // The camera says the picture can be changed.
                    if (s.isGroup) Box(
                        Modifier.align(Alignment.BottomEnd).size(36.dp).clip(CircleShape).background(c.background).padding(3.dp)
                            .clip(CircleShape).background(c.foreground).clickable(enabled = !s.savingGroup) { chooseIcon() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Fa.Camera, "Change group icon", tint = c.background, modifier = Modifier.size(14.dp)) }
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .then(
                            if (s.isGroup) Modifier.clickable(onClickLabel = "Change group name") { nav.open(ChatRenameRoute) }
                            else Modifier.clickable(onClickLabel = "View profile") { nav.user(s.title) },
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (s.isGroup) s.title else person?.displayName ?: s.title,
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (s.isGroup) {
                        Spacer(Modifier.width(10.dp))
                        Icon(Fa.Pen, null, tint = c.muted, modifier = Modifier.size(14.dp))
                    }
                }
                Text(if (s.isGroup) "Group · ${s.members.size + 1} members" else "@${s.title}", color = c.muted, style = MaterialTheme.typography.bodyMedium)
                presence(!s.isGroup && person?.online == true, person?.lastSeenAt.takeUnless { s.isGroup })?.let {
                    Text(it, color = if (person?.online == true) c.success else c.muted, style = MaterialTheme.typography.bodySmall)
                }
            }

            s.conversationId?.let { id ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)
                        .clickable { nav.open(com.lambrk.android.ui.navigation.ChatEncryptionRoute(id)) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Fa.Lock, null, tint = if (s.encrypted) c.success else c.muted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("End-to-end encryption", fontWeight = FontWeight.SemiBold)
                        Text(if (s.encrypted) "On" else "Off", color = c.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Fa.ChevronRight, null, tint = c.muted, modifier = Modifier.size(14.dp))
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (s.isGroup && iAmAdmin) QuickAction(Fa.UserPlus, "Add", Modifier.weight(1f)) { nav.open(ChatAddMembersRoute) }
                if (!s.isGroup) QuickAction(Fa.User, "Profile", Modifier.weight(1f)) { nav.user(s.title) }
                Box(Modifier.weight(1f)) {
                    var choosing by remember { mutableStateOf(false) }
                    QuickAction(if (s.muted) Fa.BellSolid else Fa.Bell, if (s.muted) "Unmute" else "Mute", Modifier.fillMaxWidth(), active = s.muted) {
                        if (s.muted) vm.setMuted(false) else choosing = true
                    }
                    DropdownMenu(choosing, { choosing = false }) {
                        MUTE_CHOICES.forEach { (label, hours) ->
                            DropdownMenuItem(text = { Text(label) }, onClick = { choosing = false; vm.setMuted(true, hours) })
                        }
                    }
                }
                QuickAction(Fa.Images, "Media", Modifier.weight(1f)) { nav.open(ChatMediaRoute) }
            }
            if (s.muted) Text(mutedLine(s.mutedUntil), color = c.muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

            if (s.isGroup) Section {
                Text("Members", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp))
                // You first, then a few of the others; the rest are a tap away.
                if (me != null) UserRow(me.copy(displayName = "You", bio = null), onClick = { nav.user(me.username) }) {
                    RoleLabel(creator = me.id == s.createdById, admin = iAmAdmin)
                }
                s.members.take(MEMBER_PREVIEW).forEach { user ->
                    UserRow(user.copy(bio = null), onClick = { nav.user(user.username) }, status = recentPresence(user), online = user.online) {
                        RoleLabel(creator = user.id == s.createdById, admin = user.id in s.adminIds)
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.border)
                Row(
                    Modifier.fillMaxWidth().clickable { nav.open(ChatMembersRoute) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Managing members, and any vote on the creator, live on that page.
                    Text("See all ${s.members.size + 1} members", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Icon(Fa.ChevronRight, null, tint = c.muted, modifier = Modifier.size(12.dp))
                }
            }

            // Shown to admins while there is somewhere to ask from, or someone already waiting.
            if (iAmAdmin && (s.community != null || s.joinRequests > 0)) Section {
                Box(Modifier.padding(horizontal = 4.dp)) {
                    SheetRow(Fa.UserPlus, "Join requests", trailing = if (s.joinRequests > 0) "${s.joinRequests} waiting" else "None") { nav.open(ChatRequestsRoute) }
                }
            }

            val community = s.community
            // Anyone sees where the group is listed; only admins can change it.
            if (s.isGroup && (community != null || iAmAdmin)) Section {
                Box(Modifier.padding(horizontal = 4.dp)) {
                    if (community == null) SheetRow(Fa.Hashtag, "Add to a community") { nav.open(ChatCommunityRoute) }
                    else SheetRow(Fa.Hashtag, "c/${community.name}", trailing = "Community") { nav.community(community.name) }
                }
                if (community != null && iAmAdmin) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.border)
                    Box(Modifier.padding(horizontal = 4.dp)) { SheetRow(Fa.Close, "Remove from community") { confirmUnlink = true } }
                }
            }

            Section {
                Box(Modifier.padding(horizontal = 4.dp)) { SheetRow(Fa.Trash, "Clear chat", tint = c.error) { confirmClear = true } }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.border)
                if (!s.isGroup && person != null) {
                    val blocked = person.id in s.blocked
                    Box(Modifier.padding(horizontal = 4.dp)) {
                        SheetRow(Fa.Lock, if (blocked) "Unblock @${person.username}" else "Block @${person.username}", tint = c.error) {
                            if (blocked) vm.block(person, false) else confirmBlock = true
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.border)
                }
                Box(Modifier.padding(horizontal = 4.dp)) {
                    SheetRow(Fa.Shield, if (s.isGroup) "Report group" else "Report @${s.title}", tint = c.error) { nav.open(ChatReportRoute) }
                }
                if (s.isGroup) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.border)
                    Box(Modifier.padding(horizontal = 4.dp)) { SheetRow(Fa.SignOut, "Leave group", tint = c.error) { confirmLeave = true } }
                }
            }
        }
    }
    if (viewingPicture && picture != null) MediaViewer(listOf(Media(picture, null, false, false)), 0) { viewingPicture = false }
    if (confirmClear) ConfirmDialog("Clear this chat?", "The messages disappear for you. Other people still have them.", "Clear", { vm.clearHistory() }, { confirmClear = false })
    if (confirmUnlink) ConfirmDialog("Remove from community?", "It stops being listed there. Members stay in the group.", "Remove", { vm.setCommunity(null) }, { confirmUnlink = false })
    if (confirmBlock && person != null) ConfirmDialog(
        "Block @${person.username}?", "They won't be able to message you, and neither of you will see the other's posts. They aren't told.",
        "Block", { vm.block(person, true) }, { confirmBlock = false },
    )
    if (confirmLeave) ConfirmDialog("Leave group?", "You won't get its messages any more.", "Leave", { vm.leave() }, { confirmLeave = false })
}

/** A rounded card holding related rows. */
@Composable
private fun Section(content: @Composable ColumnScope.() -> Unit) {
    // Outlined, not filled: initials avatars use the surface colour and would vanish into a filled card.
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, Lambrk.colors.border, shape), content = content)
}

/** One of the tiles under the name. [active] fills it, to show the setting is on. */
@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, active: Boolean = false, onClick: () -> Unit) {
    val c = Lambrk.colors
    val content = if (active) c.background else c.foreground
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(if (active) c.foreground else c.surface)
            .clickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = content, modifier = Modifier.size(20.dp))
        Text(label, color = content, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun ChatMembersScreen(nav: AppNavigator, vm: ChatViewModel) {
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
            "Block @${user.username}?", "They won't be able to message you, and neither of you will see the other's posts. You both stay in this group.",
            "Block", { vm.block(user, true) }, { blocking = null },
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
        ConfirmDialog("Remove ${user.displayName}?", "They won't get this group's messages any more.", "Remove", { vm.removeMember(user.id) }, { removing = null })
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
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(18.dp)).background(c.surface).padding(16.dp)) {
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
                Text(if (mine) "Withdraw my vote" else "Vote to remove", color = if (mine) c.foreground else c.error, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RoleLabel(creator: Boolean, admin: Boolean) {
    if (!creator && !admin) return
    Text(
        if (creator) "Creator" else "Admin", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Lambrk.colors.foreground,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Lambrk.colors.foreground.copy(alpha = 0.1f)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun ChatAddMembersScreen(nav: AppNavigator, vm: ChatViewModel, picker: NewMessageViewModel = hiltViewModel()) {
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

@Composable
private fun ChatMediaScreen(nav: AppNavigator, vm: ChatViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    // Where in the pictures and videos the viewer is open, or null.
    var viewing by rememberSaveable { mutableStateOf<Int?>(null) }
    CollectEvents(vm.events, nav)
    LaunchedEffect(Unit) { vm.loadShared() }
    val saved by vm.savedFiles.collectAsStateWithLifecycle()
    val saving by vm.savingFiles.collectAsStateWithLifecycle()
    val progress by vm.downloadProgress.collectAsStateWithLifecycle()
    val download = rememberDownloader(vm::download)
    val gallery = s.shared.orEmpty().filter { it.type == MessageType.IMAGE || it.type == MessageType.GIF || it.type == MessageType.VIDEO }
    // A downloaded document goes to whatever can open it.
    LaunchedEffect(s.opened) {
        val (message, file) = s.opened ?: return@LaunchedEffect
        vm.openedShown()
        if (!openFile(context, file, message.mimeType)) {
            snackbar.showSnackbar("No app on this phone can open that file")
        }
    }

    Scaffold(topBar = { LambrkTopBar("Media and documents", onBack = nav::back) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
            val shared = s.shared
            if (shared == null) item { LoadingState() }
            else if (shared.isEmpty()) item { Text("Nothing has been shared yet.", color = c.muted, modifier = Modifier.padding(16.dp)) }
            else {
                val files = shared.filterNot { it in gallery }
                // Only what other people sent: your own files are already yours.
                val all = shared.filter { it.isDownloadable && it.senderUsername != vm.me }
                if (all.isNotEmpty()) item { DownloadFooter(all, saved, saving, c.foreground, download, progress) }
                items(gallery.chunked(3)) { line ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        line.forEach { m ->
                            val tile = Modifier.weight(1f).aspectRatio(1f).clickable { viewing = gallery.indexOf(m) }
                            Box(tile, contentAlignment = Alignment.Center) {
                                if (m.type == MessageType.VIDEO) {
                                    // Chat videos have no cover picture.
                                    Box(Modifier.fillMaxSize().background(c.surface), contentAlignment = Alignment.Center) {
                                        Icon(Fa.Play, "Video", tint = c.foreground, modifier = Modifier.size(28.dp))
                                    }
                                } else {
                                    AsyncImage(m.attachmentUrl, m.fileName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                                // Gone once the file is on the phone.
                                if (m.senderUsername != vm.me && m.id !in saved) {
                                    Box(
                                        Modifier.align(Alignment.BottomEnd).padding(6.dp).size(32.dp).background(c.background.copy(alpha = 0.85f), CircleShape)
                                            .clickable(onClickLabel = "Download") { download(listOf(m)) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (m.id in saving) CircularProgressIndicator(Modifier.size(14.dp), color = c.foreground, strokeWidth = 2.dp)
                                        else Icon(Fa.Download, "Download", tint = c.foreground, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                        repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                items(files, key = { it.id }) { m ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            SheetRow(
                                Fa.Folder,
                                m.fileName ?: "File",
                                trailing = fileSize(m.fileSize),
                            ) { vm.open(m) }
                        }
                        if (m.id in saving) CircularProgressIndicator(Modifier.padding(12.dp).size(16.dp), color = c.foreground, strokeWidth = 2.dp)
                        else if (m.senderUsername != vm.me && m.id !in saved) IconButton(onClick = { download(listOf(m)) }) { Icon(Fa.Download, "Download", Modifier.size(16.dp)) }
                    }
                }
            }
        }
    }
    viewing?.let { start ->
        if (start in gallery.indices) {
            MediaViewer(
                gallery.map { Media(it.attachmentUrl.orEmpty(), null, it.type == MessageType.VIDEO, it.type == MessageType.GIF) },
                start,
                onDismiss = { viewing = null },
                videoSource = { vm.videoFile(it.url) },
            )
        }
    }
}

@Composable
private fun ChatRenameScreen(nav: AppNavigator, vm: ChatViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(s.title) }
    Scaffold(topBar = { LambrkTopBar("Group name", onBack = nav::back) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(80) }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            AccentButton(
                "Save", { if (name.trim() != s.title) vm.rename(name); nav.back() },
                Modifier.fillMaxWidth(), enabled = name.isNotBlank() && !s.savingGroup,
            )
        }
    }
}

/** The communities the user is admin of, to list the group in one of them. */
@Composable
private fun ChatCommunityScreen(nav: AppNavigator, vm: ChatViewModel, picker: GroupCommunityViewModel = hiltViewModel()) {
    val found by picker.state.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<Community?>(null) }
    LaunchedEffect(Unit) { picker.load() }

    Scaffold(topBar = { LambrkTopBar("Add to a community", onBack = nav::back) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            val communities = found.communities
            when {
                found.error != null -> item { ErrorState(found.error!!, picker::load) }
                communities == null -> item { LoadingState() }
                communities.isEmpty() -> item { Text("You can add this group to a community you created. Create one first.", color = Lambrk.colors.muted, modifier = Modifier.padding(20.dp)) }
                else -> items(communities, key = { it.id }) { community ->
                    CommunityRow(community, onClick = { chosen = community })
                }
            }
        }
    }
    chosen?.let { community ->
        ConfirmDialog(
            "Add to c/${community.name}?",
            "Everyone who has joined c/${community.name} will see this group there and can ask to join it.",
            "Add",
            // Any problem is reported on the page we go back to.
            { vm.setCommunity(community.id); nav.back() }, { chosen = null }, destructive = false,
        )
    }
}

@Composable
private fun ChatReportScreen(nav: AppNavigator, vm: ChatViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<String?>(null) }
    var exit by remember { mutableStateOf(false) }
    var blockGroup by remember { mutableStateOf(false) }
    CollectEvents(vm.events, nav)
    // Leaving along with the report closes the chat too.
    LaunchedEffect(s.left) { if (s.left) nav.controller.popBackStack<ChatRoute>(inclusive = true) }

    Scaffold(topBar = { LambrkTopBar(if (s.isGroup) "Report group" else "Report chat", onBack = nav::back) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Text(
                "Why are you reporting this? Your report is anonymous. A child safety report from an encrypted chat also sends us its latest messages so we can act. If someone is in immediate danger, call local emergency services.",
                color = Lambrk.colors.muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp),
            )
            ReportReasons.forEach { reason -> SheetRow(Fa.Shield, reason) { chosen = reason } }
        }
    }
    chosen?.let { reason ->
        val group = s.isGroup
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text(if (group) "Report this group?" else "Report @${s.title}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (group) "The latest messages from this group are sent to Lambrk for review. No one in the group is told." else "The latest messages are sent to Lambrk for review. They aren't told.")
                    if (group) {
                        CheckRow("Block group", "Nobody can add you to it again", blockGroup) { blockGroup = it }
                        // Blocking a group means leaving it.
                        CheckRow("Leave group and delete chat", null, exit || blockGroup, enabled = !blockGroup) { exit = it }
                    } else CheckRow("Block and delete chat", null, exit) { exit = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    chosen = null
                    val block = if (group) blockGroup else exit
                    vm.report(reason, exit = group && exit, block = block)
                    // Leaving or blocking closes this page itself, once the report has gone through.
                    if (!exit && !block) nav.back()
                }) { Text(if (if (group) blockGroup else exit) "Report and block" else "Report", color = Lambrk.colors.error) }
            },
            dismissButton = { TextButton(onClick = { chosen = null }) { Text("Cancel") } },
        )
    }
}

/** A tick box with its words; a tap anywhere on the line ticks it. */
@Composable
private fun CheckRow(label: String, detail: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label)
            if (detail != null) Text(detail, color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** People asking to join from the community, for an admin to let in or turn down. */
@Composable
private fun ChatRequestsScreen(nav: AppNavigator, vm: ChatViewModel) {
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
                        Row(Modifier.fillMaxWidth().padding(start = 72.dp, end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { vm.answerRequest(user.id, true) }, enabled = !s.savingGroup, modifier = Modifier.weight(1f)) { Text("Approve") }
                            OutlinedButton(onClick = { vm.answerRequest(user.id, false) }, enabled = !s.savingGroup, modifier = Modifier.weight(1f)) { Text("Decline") }
                        }
                        HorizontalDivider(color = c.border)
                    }
                }
            }
        }
    }
}
