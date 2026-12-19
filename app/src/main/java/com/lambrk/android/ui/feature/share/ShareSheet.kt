package com.lambrk.android.ui.feature.share

import com.lambrk.android.domain.model.forwardedManyTimes
import com.lambrk.android.domain.model.ChatMessage
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.ui.components.Avatar
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.LambrkSwitch
import com.lambrk.android.ui.components.clock
import com.lambrk.android.ui.components.LoadingState
import com.lambrk.android.ui.components.XLogo
import com.lambrk.android.ui.components.onlineDot
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.presence
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Brands
import compose.icons.fontawesomeicons.brands.FacebookF
import compose.icons.fontawesomeicons.brands.Whatsapp
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A person (by [username]) or a group chat (by [conversationId]) a post can be sent to. */
data class ShareTarget(
    val key: String,
    val title: String,
    val avatarUrl: String?,
    val username: String? = null,
    val conversationId: String? = null,
    val online: Boolean = false,
    val lastSeenAt: String? = null,
)

data class ShareState(
    val targets: List<ShareTarget> = emptyList(),
    val loading: Boolean = false,
    val selected: Set<String> = emptySet(),
    val sending: Boolean = false,
    val error: String? = null,
    val sent: Boolean = false,
)

@HiltViewModel
class ShareViewModel @Inject constructor(
    private val messages: MessageRepository,
    private val auth: AuthRepository,
    private val links: com.lambrk.android.core.links.LinkRecorder,
) : ViewModel() {
    fun record(item: ShareItem, channel: String) = links.shared(item.link, channel)
    private val _state = MutableStateFlow(ShareState())
    val state = _state.asStateFlow()
    val signedIn: Boolean get() = auth.currentUser.value != null

    fun load() {
        _state.value = ShareState(loading = signedIn)
        if (!signedIn) return
        viewModelScope.launch {
            val people = messages.people()
            val groups = messages.refreshConversations().getOrDefault(emptyList()).filter { it.isGroup }
            _state.update { s ->
                s.copy(
                    loading = false,
                    error = people.exceptionOrNull()?.message,
                    targets = groups.map { ShareTarget("g${it.conversationId}", it.title, it.iconUrl, conversationId = it.conversationId) } +
                        people.getOrDefault(emptyList()).map { ShareTarget("u${it.user.id}", it.user.displayName, it.user.avatarUrl, username = it.user.username, online = it.user.online, lastSeenAt = it.user.lastSeenAt) },
                )
            }
        }
    }

    /** With [onlyOne], picking a chat drops the one picked before. */
    fun toggle(key: String, onlyOne: Boolean = false) = _state.update { s ->
        val picked = when {
            key in s.selected -> s.selected - key
            onlyOne -> setOf(key)
            else -> s.selected + key
        }
        s.copy(selected = picked, error = null)
    }

    /** Copies chat messages to everyone picked. */
    fun forward(chosen: List<ChatMessage>) {
        val s = _state.value
        if (s.sending || s.selected.isEmpty()) return
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            var failure: String? = null
            val ids = s.targets.filter { it.key in s.selected }.mapNotNull { target ->
                target.conversationId ?: messages.open(target.username.orEmpty()).onFailure { failure = it.message }.getOrNull()?.conversationId
            }
            if (failure == null) messages.forward(chosen, ids).onFailure { failure = it.message }
            _state.update { it.copy(sending = false, error = failure, sent = failure == null) }
        }
    }

    /** Sends [text] to everyone picked. Those that fail stay selected so they can be retried. */
    fun send(text: String) {
        val s = _state.value
        if (s.sending || s.selected.isEmpty()) return
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            var failure: String? = null
            val delivered = mutableSetOf<String>()
            s.targets.filter { it.key in s.selected }.forEach { target ->
                val id = target.conversationId ?: messages.open(target.username.orEmpty()).onFailure { failure = it.message }.getOrNull()?.conversationId
                if (id != null) messages.send(id, text).onSuccess { delivered += target.key }.onFailure { failure = it.message }
            }
            _state.update { it.copy(sending = false, selected = it.selected - delivered, error = failure, sent = failure == null) }
        }
    }
}

/** Send a post or profile to people and groups in the app, or take its link elsewhere. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(item: ShareItem, onDismiss: () -> Unit, vm: ShareViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = Lambrk.colors
    var query by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var preparing by remember { mutableStateOf(false) }
    var fromTime by remember(item) { mutableStateOf(false) }
    val shared = item.atMs?.takeIf { fromTime }?.let { item.copy(link = "${item.link}?t=${it / 1000}") } ?: item

    LaunchedEffect(item.id) { vm.load() }
    LaunchedEffect(s.sent) {
        if (s.sent) {
            android.widget.Toast.makeText(context, "Sent", android.widget.Toast.LENGTH_SHORT).show()
            vm.load()
            onDismiss()
        }
    }

    val shown = s.targets.filter { query.isBlank() || it.title.contains(query.trim(), true) || it.username?.contains(query.trim(), true) == true }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(bottom = 12.dp)) {
            if (vm.signedIn) {
                TextField(
                    value = query, onValueChange = { query = it }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), placeholder = { Text("Send to…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Fa.Search, null, Modifier.size(16.dp)) },
                    singleLine = true, shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                when {
                    s.loading -> LoadingState(Modifier.height(220.dp))
                    shown.isEmpty() -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        Text(if (query.isBlank()) "No one to send to yet." else "No one matches that search.", color = c.muted)
                    }
                    else -> LazyVerticalGrid(
                        GridCells.Fixed(4),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(shown, key = { it.key }) { target -> TargetCell(target, target.key in s.selected) { vm.toggle(target.key) } }
                    }
                }
                s.error?.let { Text(it, color = c.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }
                HorizontalDivider(color = c.border)
            }

            item.atMs?.let { at ->
                Row(
                    Modifier.fillMaxWidth().toggleable(value = fromTime, role = Role.Switch) { fromTime = it }.padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Share with timestamp", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text("Start at ${clock(at)}", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    LambrkSwitch(fromTime, { fromTime = it })
                }
                Text(
                    shared.link, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            if (s.selected.isNotEmpty()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextField(
                        value = note, onValueChange = { note = it.take(500) }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), placeholder = { Text("Add a message", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        shape = RoundedCornerShape(16.dp), maxLines = 3, modifier = Modifier.fillMaxWidth(),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        ),
                    )
                    Button(
                        onClick = { vm.record(shared, "chat"); vm.send(listOf(note.trim(), shared.link).filter { it.isNotEmpty() }.joinToString("\n")) },
                        enabled = !s.sending, shape = CircleShape, modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) { Text(if (s.sending) "Sending…" else "Send (${s.selected.size})", fontWeight = FontWeight.SemiBold) }
                }
            } else {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 10.dp)) {
                    ShareAction("Copy link", Fa.Link, c.surface, c.foreground) { vm.record(shared, "copy"); copyLink(context, shared); onDismiss() }
                    ShareAction("WhatsApp", FontAwesomeIcons.Brands.Whatsapp, Color(0xFF25D366)) { vm.record(shared, "whatsapp"); shareToWhatsApp(context, shared); onDismiss() }
                    ShareAction(if (preparing) "Preparing…" else "WhatsApp Status", FontAwesomeIcons.Brands.Whatsapp, Color(0xFF128C7E)) {
                        if (!preparing) {
                            preparing = true
                            vm.record(shared, "whatsapp_status")
                            scope.launch { shareToWhatsAppStatus(context, shared); preparing = false; onDismiss() }
                        }
                    }
                    ShareAction("Facebook", FontAwesomeIcons.Brands.FacebookF, Color(0xFF1877F2)) { vm.record(shared, "facebook"); shareToFacebook(context, shared); onDismiss() }
                    // X's mark is black on light and white on dark, like the app itself.
                    ShareAction("X", XLogo, c.foreground, c.background) { vm.record(shared, "x"); shareToX(context, shared); onDismiss() }
                    ShareAction("More", Fa.ShareAlt, c.surface, c.foreground) { vm.record(shared, "more"); shareElsewhere(context, shared); onDismiss() }
                }
            }
        }
    }
}

@Composable
internal fun TargetCell(target: ShareTarget, selected: Boolean, onToggle: () -> Unit) {
    val c = Lambrk.colors
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).toggleable(value = selected, role = Role.Checkbox) { onToggle() }.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            if (target.conversationId != null) {
                Box(Modifier.size(58.dp).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) {
                    Icon(Fa.Users, null, Modifier.size(24.dp))
                }
            } else {
                Avatar(
                    target.avatarUrl, target.title.take(2).uppercase(), 58.dp,
                    // The tick takes this corner once picked.
                    Modifier.onlineDot(target.online && !selected, MaterialTheme.colorScheme.surfaceContainerLow),
                )
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.BottomEnd).size(22.dp).background(c.foreground, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Fa.Check, null, Modifier.size(11.dp), tint = c.background) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(target.title, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        presence(target.online, target.lastSeenAt)?.let {
            Text(
                // The cell is narrow: "1 day ago" rather than "Last seen 1 day ago".
                it.removePrefix("Last seen "), style = MaterialTheme.typography.labelSmall,
                color = if (target.online) c.success else c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
        }
    }
}

/** A round button for one destination; a null [icon] shows the letter X. */
@Composable
private fun ShareAction(label: String, icon: ImageVector, background: Color, tint: Color = Color.White, onClick: () -> Unit) {
    Column(
        Modifier.width(78.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = TextAlign.Center)
    }
}

/** Pick the people and groups a chat message goes on to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardSheet(messages: List<ChatMessage>, onDismiss: () -> Unit, vm: ShareViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val c = Lambrk.colors
    val onlyOne = messages.any { it.forwardedManyTimes }

    LaunchedEffect(messages.firstOrNull()?.id) { vm.load() }
    LaunchedEffect(s.sent) {
        if (s.sent) {
            android.widget.Toast.makeText(context, "Forwarded", android.widget.Toast.LENGTH_SHORT).show()
            vm.load()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text("Forward to", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
            if (onlyOne) Text("Forwarded many times, so it can go to one chat at a time.", color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            when {
                s.loading -> LoadingState(Modifier.height(220.dp))
                s.targets.isEmpty() -> Text("No one to forward to yet.", color = c.muted, modifier = Modifier.padding(20.dp))
                else -> LazyVerticalGrid(
                    GridCells.Fixed(4), modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(s.targets, key = { it.key }) { target -> TargetCell(target, target.key in s.selected) { vm.toggle(target.key, onlyOne) } }
                }
            }
            s.error?.let { Text(it, color = c.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }
            Button(
                onClick = { vm.forward(messages) }, enabled = s.selected.isNotEmpty() && !s.sending, shape = CircleShape,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(50.dp),
            ) { Text(if (s.sending) "Forwarding…" else "Forward", fontWeight = FontWeight.SemiBold) }
        }
    }
}
