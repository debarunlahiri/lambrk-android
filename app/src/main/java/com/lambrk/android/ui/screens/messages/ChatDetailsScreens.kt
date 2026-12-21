package com.lambrk.android.ui.screens.messages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.lambrk.android.domain.model.Media
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.messages.SheetRow
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.parseInstant
import com.lambrk.android.ui.util.presence
import com.lambrk.android.ui.viewmodels.messages.ChatViewModel
import com.lambrk.android.ui.viewmodels.shared.*
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.delay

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
internal fun recentPresence(user: User): String? {
    val seen = parseInstant(user.lastSeenAt)
    val recent = seen != null && Duration.between(seen, Instant.now()).toHours() < 24
    return if (user.online || recent) presence(user.online, user.lastSeenAt) else null
}

/** Reads the group again while the page is showing, so who is around stays current. */
@Composable
internal fun KeepPresenceFresh(vm: ChatViewModel) {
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
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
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
                                if (picture != null) Modifier.clip(CircleShape)
                                    .clickable(onClickLabel = "View picture") { viewingPicture = true }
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
                Text(
                    if (s.isGroup) "Group · ${s.members.size + 1} members" else "@${s.title}",
                    color = c.muted,
                    style = MaterialTheme.typography.bodyMedium
                )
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
                    QuickAction(
                        if (s.muted) Fa.BellSolid else Fa.Bell,
                        if (s.muted) "Unmute" else "Mute",
                        Modifier.fillMaxWidth(),
                        active = s.muted
                    ) {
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
            if (s.muted) Text(
                mutedLine(s.mutedUntil),
                color = c.muted,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            if (s.isGroup) Section {
                Text("Members", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp))
                // You first, then a few of the others; the rest are a tap away.
                if (me != null) UserRow(me.copy(displayName = "You", bio = null), onClick = { nav.user(me.username) }) {
                    RoleLabel(creator = me.id == s.createdById, admin = iAmAdmin)
                }
                s.members.take(MEMBER_PREVIEW).forEach { user ->
                    UserRow(
                        user.copy(bio = null),
                        onClick = { nav.user(user.username) },
                        status = recentPresence(user),
                        online = user.online
                    ) {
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
                    SheetRow(
                        Fa.UserPlus,
                        "Join requests",
                        trailing = if (s.joinRequests > 0) "${s.joinRequests} waiting" else "None"
                    ) { nav.open(ChatRequestsRoute) }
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
                    SheetRow(
                        Fa.Shield,
                        if (s.isGroup) "Report group" else "Report @${s.title}",
                        tint = c.error
                    ) { nav.open(ChatReportRoute) }
                }
                if (s.isGroup) {
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = c.border)
                    Box(Modifier.padding(horizontal = 4.dp)) { SheetRow(Fa.SignOut, "Leave group", tint = c.error) { confirmLeave = true } }
                }
            }
        }
    }
    if (viewingPicture && picture != null) MediaViewer(listOf(Media(picture, null, false, false)), 0) { viewingPicture = false }
    if (confirmClear) ConfirmDialog(
        "Clear this chat?",
        "The messages disappear for you. Other people still have them.",
        "Clear",
        { vm.clearHistory() },
        { confirmClear = false })
    if (confirmUnlink) ConfirmDialog(
        "Remove from community?",
        "It stops being listed there. Members stay in the group.",
        "Remove",
        { vm.setCommunity(null) },
        { confirmUnlink = false })
    if (confirmBlock && person != null) ConfirmDialog(
        "Block @${person.username}?", "They won't be able to message you, and neither of you will see the other's posts. They aren't told.",
        "Block", { vm.block(person, true) }, { confirmBlock = false },
    )
    if (confirmLeave) ConfirmDialog(
        "Leave group?",
        "You won't get its messages any more.",
        "Leave",
        { vm.leave() },
        { confirmLeave = false })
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
