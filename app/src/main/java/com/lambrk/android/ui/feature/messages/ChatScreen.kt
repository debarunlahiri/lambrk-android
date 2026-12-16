package com.lambrk.android.ui.feature.messages

import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import com.lambrk.android.core.config.AppConfig
import com.lambrk.android.core.location.DeviceLocation
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.Media
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.base.LocalSnackbar
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.feature.share.ForwardSheet
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.presence
import com.lambrk.android.ui.util.fileSize
import com.lambrk.android.ui.util.parseInstant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** What the document picker offers; the server accepts the same list. */
private val DOCUMENT_TYPES = arrayOf(
    "application/pdf", "text/plain", "text/csv", "application/rtf", "application/zip",
    "application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "application/vnd.oasis.opendocument.text", "audio/*",
)

@Composable
fun ChatScreen(nav: AppNavigator, vm: ChatViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    val me = vm.me
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    CollectEvents(vm.events, nav)
    val list = rememberLazyListState()
    list.OnNearEnd { vm.loadMore() }

    var toDelete by remember { mutableStateOf<ChatMessage?>(null) }
    var actionsFor by remember { mutableStateOf<ChatMessage?>(null) }
    var forwarding by remember { mutableStateOf<ChatMessage?>(null) }
    var highlighted by remember { mutableStateOf<String?>(null) }
    var showAttach by rememberSaveable { mutableStateOf(false) }
    var showDetails by rememberSaveable { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Media?>(null) }
    val name = if (s.isGroup || s.title.isBlank()) s.title else "@${s.title}"

    // Keep pinned to the newest message when one arrives.
    LaunchedEffect(s.messages.firstOrNull()?.id, s.typing.isNotEmpty()) { if (list.firstVisibleItemIndex <= 2) list.animateScrollToItem(0) }
    LaunchedEffect(s.left) { if (s.left) nav.back() }
    LaunchedEffect(s.jumpTo) {
        val target = s.jumpTo ?: return@LaunchedEffect
        val index = s.messages.indexOfFirst { it.id == target }
        // The typing bubble, when shown, is item 0.
        if (index >= 0) {
            list.animateScrollToItem(index + if (s.typing.isNotEmpty()) 1 else 0)
            highlighted = target
        }
        vm.jumped()
    }
    LaunchedEffect(highlighted) {
        if (highlighted != null) {
            delay(1_500)
            highlighted = null
        }
    }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { delay(2_500); vm.poll() }
        }
    }
    // A downloaded video plays in the app; a document goes to whatever can open it.
    LaunchedEffect(s.opened) {
        val (message, file) = s.opened ?: return@LaunchedEffect
        vm.openedShown()
        if (message.type == MessageType.VIDEO) {
            viewing = Media(Uri.fromFile(file).toString(), null, true, false)
        } else if (!openFile(context, file, message.mimeType)) {
            snackbar.showSnackbar("No app on this phone can open that file")
        }
    }

    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::sendFile) }
    val gifs = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let(vm::sendFile) }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::sendFile) }
    // The share duration waiting for the permission answer; -1 means "current location".
    var pendingShare by rememberSaveable { mutableStateOf<Int?>(null) }
    val location = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val minutes = pendingShare ?: return@rememberLauncherForActivityResult
        pendingShare = null
        if (granted.values.any { it }) vm.sendLocation(minutes.takeIf { it > 0 })
        else scope.launch { snackbar.showSnackbar("Allow location access to share where you are") }
    }
    fun shareLocation(minutes: Int?) {
        if (DeviceLocation.allowed(context)) {
            vm.sendLocation(minutes)
        } else {
            pendingShare = minutes ?: -1
            location.launch(DeviceLocation.PERMISSIONS)
        }
    }

    Scaffold(
        topBar = {
            Column(Modifier.background(c.background).statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = nav::back) { Icon(Fa.Back, "Back", Modifier.size(20.dp)) }
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(enabled = s.conversationId != null) { showDetails = true }.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val other = s.members.firstOrNull().takeUnless { s.isGroup }
                        Avatar(if (s.isGroup) s.iconUrl else other?.avatarUrl, s.title.take(2).uppercase(), 40.dp, Modifier.onlineDot(other?.online == true))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            // A person's name on top and their handle underneath.
                            val displayName = if (s.isGroup) "" else s.members.firstOrNull()?.displayName.orEmpty()
                            Text(displayName.ifBlank { name }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val subtitle = when {
                                s.typing.isNotEmpty() -> if (s.isGroup) typingLine(s) else "typing…"
                                s.isGroup -> "${s.members.size + 1} members"
                                else -> listOfNotNull(name.takeIf { displayName.isNotBlank() }, presence(other?.online == true, other?.lastSeenAt)).joinToString(" · ")
                            }
                            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    IconButton(onClick = { showDetails = true }, enabled = s.conversationId != null) { Icon(Fa.More, "Chat details", Modifier.size(18.dp)) }
                }
                HorizontalDivider(color = c.border)
            }
        },
        bottomBar = {
            Column(Modifier.background(c.background).navigationBarsPadding().imePadding()) {
                s.uploading?.let { progress ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Sending ${(progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = c.muted)
                        Spacer(Modifier.width(10.dp))
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f), color = c.foreground, trackColor = c.border, drawStopIndicator = {})
                    }
                }
                if (s.locating) Text("Finding your location…", style = MaterialTheme.typography.labelMedium, color = c.muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                s.replyingTo?.let {
                    val picture = if (it.type == MessageType.IMAGE || it.type == MessageType.GIF) it.attachmentUrl else linkPicture(s.messages, s.previews, it.id)
                    ContextBanner("Replying to @${it.senderUsername}", summary(it), vm::cancelReplyOrEdit, picture)
                }
                s.editing?.let { ContextBanner("Editing message", it.content, vm::cancelReplyOrEdit) }
                Composer(
                    draft = s.draft,
                    canSend = s.draft.isNotBlank() && !s.sending && s.conversationId != null,
                    enabled = s.conversationId != null,
                    onDraft = vm::onDraft,
                    onAttach = { showAttach = true },
                    onSend = vm::send,
                )
            }
        },
    ) { padding ->
        when {
            s.loading -> LoadingState(Modifier.padding(padding))
            s.error != null && s.messages.isEmpty() -> ErrorState(s.error!!, null, Modifier.padding(padding))
            s.messages.isEmpty() && s.typing.isEmpty() -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState("Say hi to $name", "Every great conversation starts with a hello.", EmptyArt.Messages)
            }
            else -> LazyColumn(
                state = list, reverseLayout = true, modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            ) {
                // "Seen" is said once, under the latest thing you wrote.
                val myLatest = s.messages.firstOrNull { it.senderUsername == me && !it.isDeleted }?.id
                // Item 0 of a reversed list is the bottom of the chat.
                if (s.typing.isNotEmpty()) item(key = "typing") {
                    // Faces say who is typing, however many there are.
                    val typists = s.typing.map { username -> username to s.members.firstOrNull { it.username == username }?.avatarUrl }
                    TypingBubble(typists, onProfile = nav::user)
                }
                // Newest first, so the older neighbour of index i is i + 1.
                itemsIndexed(s.messages, key = { _, m -> m.id }) { i, m ->
                    val older = s.messages.getOrNull(i + 1)
                    val newer = s.messages.getOrNull(i - 1)
                    // Messages from one person sit together until someone else writes or there's a pause.
                    val newTime = older == null || pauseBetween(older, m)
                    val startsRun = newTime || older?.senderUsername != m.senderUsername
                    val endsRun = newer == null || pauseBetween(m, newer) || newer.senderUsername != m.senderUsername
                    val flash by animateColorAsState(if (highlighted == m.id) c.foreground.copy(alpha = 0.12f) else Color.Transparent, label = "found")
                    Column(Modifier.fillMaxWidth().background(flash, RoundedCornerShape(16.dp))) {
                        if (newTime) TimeLabel(m.createdAt)
                        Spacer(Modifier.height(if (startsRun) 10.dp else 2.dp))
                        SwipeToReply(enabled = !m.isDeleted, onReply = { vm.reply(m) }) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            // Their face appears once, beside the last message of a run.
                            if (m.senderUsername != me) {
                                Box(Modifier.width(28.dp)) {
                                    if (endsRun) Avatar(
                                        m.senderAvatarUrl, m.senderUsername.take(1).uppercase(), 28.dp,
                                        Modifier.clip(CircleShape).clickable(onClickLabel = "View profile") { nav.user(m.senderUsername) },
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            Box(Modifier.weight(1f)) {
                            Bubble(
                                m = m,
                                mine = m.senderUsername == me,
                                senderName = if (s.isGroup && m.senderUsername != me && startsRun) {
                                    s.members.firstOrNull { it.username == m.senderUsername }?.firstName() ?: m.senderUsername
                                } else null,
                                startsRun = startsRun,
                                endsRun = endsRun,
                                opening = s.openingId == m.id,
                                onImage = { viewing = Media(m.attachmentUrl.orEmpty(), null, false, m.type == MessageType.GIF) },
                                onOpen = { vm.open(m) },
                                previews = s.previews,
                                onPreview = vm::preview,
                                onLink = { link ->
                                    when (val preview = s.previews[link.url]) {
                                        is LinkPreview.OfPost -> nav.openPost(preview.post)
                                        else -> if (link.isProfile) nav.user(link.value) else nav.post(link.value)
                                    }
                                },
                                onStopLive = { vm.stopLive(m) },
                                onLongPress = { actionsFor = m },
                                onReact = { vm.react(m, it) },
                                // If the answered message is on this phone and was a shared link, its card gives the picture.
                                quotedImage = m.replyTo?.let { quoted -> quoted.imageUrl ?: linkPicture(s.messages, s.previews, quoted.id) },
                                onQuote = { m.replyTo?.let { vm.jumpTo(it.id) } },
                            )
                            }
                        }
                        }
                        if (m.id == myLatest) {
                            val seen = if (s.isGroup) seenBy(s, m) else emptyList()
                            val label = when {
                                !s.isGroup -> "Seen".takeIf { m.isRead }
                                seen.isEmpty() -> null
                                seen.size == s.members.size -> "Seen by everyone"
                                else -> "Seen by " + seen.joinToString { it.firstName() }
                            }
                            if (label != null) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.End,
                                    modifier = Modifier.fillMaxWidth().padding(top = 3.dp, end = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAttach) {
        AttachSheet(
            onDismiss = { showAttach = false },
            onPhotos = { showAttach = false; photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
            onGif = { showAttach = false; gifs.launch("image/gif") },
            onDocument = { showAttach = false; documents.launch(DOCUMENT_TYPES) },
            onLocation = { minutes -> showAttach = false; shareLocation(minutes) },
        )
    }
    if (showDetails) ChatDetailsSheet(s, nav, vm, onDismiss = { showDetails = false }, onImage = { viewing = it })
    viewing?.let { media -> MediaViewer(listOf(media), 0) { viewing = null } }
    actionsFor?.let { m ->
        MessageActions(
            m = m,
            mine = m.senderUsername == me,
            onDismiss = { actionsFor = null },
            onReact = { vm.react(m, it) },
            onReply = { vm.reply(m) },
            onEdit = { vm.edit(m) },
            onCopy = { copyMessage(context, m) },
            onForward = { forwarding = m },
            onDeleteForMe = { vm.deleteForMe(m) },
            onDeleteForEveryone = { toDelete = m },
            seenBy = if (s.isGroup && m.senderUsername == me && !m.isDeleted) seenBy(s, m) else null,
        )
    }
    forwarding?.let { m -> ForwardSheet(m.id, onDismiss = { forwarding = null }) }
    toDelete?.let { m -> ConfirmDialog("Delete for everyone?", "It will be removed for everyone in this chat.", "Delete", { vm.delete(m) }, { toDelete = null }) }
}

@Composable
private fun Composer(
    draft: String,
    canSend: Boolean,
    enabled: Boolean,
    onDraft: (String) -> Unit,
    onAttach: () -> Unit,
    onSend: () -> Unit,
) {
    val c = Lambrk.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
        FilledIconButton(
            onClick = onAttach, enabled = enabled, modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = c.surface, contentColor = c.foreground),
        ) { Icon(Fa.Plus, "Attach", Modifier.size(18.dp)) }
        Spacer(Modifier.width(8.dp))
        TextField(
            value = draft, onValueChange = onDraft, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), placeholder = { Text("Message", maxLines = 1, overflow = TextOverflow.Ellipsis) }, maxLines = 5,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        Spacer(Modifier.width(8.dp))
        FilledIconButton(
            onClick = onSend, enabled = canSend, modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = c.foreground, contentColor = c.background),
        ) { Icon(Fa.Send, "Send", Modifier.size(18.dp)) }
    }
}

/** Three dots rising in turn, in a bubble like a received message. */
/** The other members who have read as far as [m]. */
private fun seenBy(s: ChatState, m: ChatMessage): List<User> {
    val sent = parseInstant(m.createdAt) ?: return emptyList()
    return s.members.filter { user -> parseInstant(s.readAt[user.id])?.let { !it.isBefore(sent) } == true }
}

private fun User.firstName() = displayName.trim().substringBefore(' ').ifBlank { username }

/** "Alex is typing…", for a group's header. */
private fun typingLine(s: ChatState): String {
    val names = s.typing.map { username -> s.members.firstOrNull { it.username == username }?.firstName() ?: username }
    return when (names.size) {
        1 -> "${names[0]} is typing…"
        2 -> "${names[0]} and ${names[1]} are typing…"
        else -> "${names.size} people are typing…"
    }
}

@Composable
private fun TypingBubble(typists: List<Pair<String, String?>>, onProfile: (String) -> Unit) {
    val c = Lambrk.colors
    val transition = rememberInfiniteTransition(label = "typing")
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
        // Overlapping, and no more than three: the dots stay where the messages are.
        Row(horizontalArrangement = Arrangement.spacedBy((-12).dp)) {
            typists.take(3).forEach { (username, avatar) ->
                Avatar(
                    avatar, username.take(1).uppercase(), 28.dp,
                    Modifier.clip(CircleShape).clickable(onClickLabel = "View profile") { onProfile(username) },
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp))
                .background(c.surface)
                .semantics { contentDescription = "Typing" }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            repeat(3) { i ->
                val lift by transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 0f,
                    animationSpec = infiniteRepeatable(
                        keyframes {
                            durationMillis = 1_100
                            0f at i * 150
                            1f at i * 150 + 250
                            0f at i * 150 + 500
                        },
                    ),
                    label = "dot$i",
                )
                Box(
                    Modifier
                        .graphicsLayer { translationY = -4.dp.toPx() * lift }
                        .size(8.dp)
                        .background(c.foreground.copy(alpha = 0.35f + 0.5f * lift), CircleShape),
                )
            }
        }
    }
}

@Composable
private fun TimeLabel(createdAt: String) {
    val date = day(createdAt) ?: return
    val today = LocalDate.now()
    val label = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE, d MMM" else "d MMM yyyy", Locale.getDefault()).format(date)
    }
    Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) {
        Text(
            "$label ${clockTime(createdAt)}", style = MaterialTheme.typography.labelSmall, color = Lambrk.colors.muted,
            modifier = Modifier.clip(CircleShape).background(Lambrk.colors.surface).padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

/** A new day, or a quarter of an hour of silence, gets its own time heading. */
private fun pauseBetween(older: ChatMessage, newer: ChatMessage): Boolean {
    val from = parseInstant(older.createdAt) ?: return false
    val to = parseInstant(newer.createdAt) ?: return false
    return day(older.createdAt) != day(newer.createdAt) || to.epochSecond - from.epochSecond >= 15 * 60
}

private fun day(raw: String?): LocalDate? = parseInstant(raw)?.atZone(ZoneId.systemDefault())?.toLocalDate()

private fun clockTime(raw: String?): String = parseInstant(raw)
    ?.let { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()).format(it) }
    .orEmpty()

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(
    m: ChatMessage,
    mine: Boolean,
    /** Set on the first message of someone's run in a group. */
    senderName: String?,
    startsRun: Boolean,
    endsRun: Boolean,
    opening: Boolean,
    onImage: () -> Unit,
    onOpen: () -> Unit,
    previews: Map<String, LinkPreview>,
    onPreview: (LambrkLink) -> Unit,
    onLink: (LambrkLink) -> Unit,
    onStopLive: () -> Unit,
    onLongPress: () -> Unit,
    onReact: (String) -> Unit,
    quotedImage: String?,
    onQuote: () -> Unit,
) {
    val c = Lambrk.colors
    val context = LocalContext.current
    val background = if (mine) c.foreground else c.surface
    val content = if (mine) c.background else c.foreground
    // The sender's side is squared where bubbles of one run meet, so they read as one block.
    val top = if (startsRun) 20.dp else 5.dp
    val bottom = if (endsRun) 20.dp else 5.dp
    val shape = RoundedCornerShape(
        topStart = if (mine) 20.dp else top, topEnd = if (mine) top else 20.dp,
        bottomStart = if (mine) 20.dp else bottom, bottomEnd = if (mine) bottom else 20.dp,
    )
    var showTime by rememberSaveable { mutableStateOf(false) }
    val picture = m.type == MessageType.IMAGE || m.type == MessageType.GIF

    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        if (senderName != null) {
            Text(senderName, style = MaterialTheme.typography.labelSmall, color = c.muted, modifier = Modifier.padding(start = 12.dp, bottom = 3.dp))
        }
        Column(
            Modifier
                .widthIn(max = 280.dp)
                .clip(shape)
                .background(if (picture) c.surface else background)
                .combinedClickable(
                    onClick = {
                        when (m.type) {
                            MessageType.IMAGE, MessageType.GIF -> onImage()
                            MessageType.VIDEO, MessageType.FILE -> onOpen()
                            MessageType.LOCATION, MessageType.LIVE_LOCATION -> openMap(context, m)
                            // A tap on plain words shows when they were sent.
                            MessageType.TEXT -> LambrkLink.find(m.content)?.let(onLink) ?: run { showTime = !showTime }
                        }
                    },
                    onLongClick = onLongPress,
                ),
        ) {
            val onBubble = if (picture) c.foreground else content
            if (m.forwarded) {
                Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Fa.ForwardArrow, null, tint = onBubble.copy(alpha = 0.6f), modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Forwarded", style = MaterialTheme.typography.labelSmall, color = onBubble.copy(alpha = 0.6f))
                }
            }
            m.replyTo?.let { quoted ->
                Row(
                    Modifier
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(onBubble.copy(alpha = 0.1f))
                        .combinedClickable(onClickLabel = "Go to message", onClick = onQuote, onLongClick = onLongPress)
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(onBubble.copy(alpha = 0.6f)))
                    Column(Modifier.weight(1f, fill = false).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text("@${quoted.senderUsername}", color = onBubble, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(quoted.text, color = onBubble.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    val icon = when (quoted.type) {
                        MessageType.VIDEO -> Fa.Play
                        MessageType.FILE -> Fa.Folder
                        MessageType.LOCATION, MessageType.LIVE_LOCATION -> Fa.MapPin
                        else -> null
                    }
                    if (quotedImage != null) {
                        AsyncImage(quotedImage, null, contentScale = ContentScale.Crop, modifier = Modifier.padding(6.dp).size(48.dp).clip(RoundedCornerShape(8.dp)))
                    } else if (icon != null) {
                        Box(Modifier.padding(6.dp).size(48.dp).clip(RoundedCornerShape(8.dp)).background(onBubble.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                            Icon(icon, null, tint = onBubble, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            when (m.type) {
                // GIFs animate on their own: the app's image loader decodes them.
                MessageType.IMAGE, MessageType.GIF -> {
                    val ratio = if (m.width > 0 && m.height > 0) (m.width.toFloat() / m.height).coerceIn(0.6f, 1.8f) else 1f
                    AsyncImage(m.attachmentUrl, m.fileName, contentScale = ContentScale.Crop, modifier = Modifier.width(250.dp).aspectRatio(ratio))
                }
                MessageType.VIDEO -> Box(Modifier.width(250.dp).aspectRatio(16f / 10f).background(Color.Black), contentAlignment = Alignment.Center) {
                    if (opening) CircularProgressIndicator(Modifier.size(32.dp), color = Color.White)
                    else Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                        Icon(Fa.Play, "Play video", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Text("Video · ${fileSize(m.fileSize)}", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
                }
                MessageType.FILE -> Row(Modifier.padding(12.dp).width(240.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(content.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        if (opening) CircularProgressIndicator(Modifier.size(20.dp), color = content, strokeWidth = 2.dp)
                        else Icon(Fa.Folder, null, tint = content, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(m.fileName ?: "Document", color = content, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(fileSize(m.fileSize), color = content.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                    }
                }
                MessageType.LOCATION, MessageType.LIVE_LOCATION -> LocationCard(m, mine, content, onStopLive)
                MessageType.TEXT -> {
                    val link = if (m.isDeleted) null else LambrkLink.find(m.content)
                    // The card stands for the link, so only the words around it are written out.
                    val words = if (link == null) m.content else m.content.replace(link.url, "").trim()
                    if (link != null) {
                        LaunchedEffect(link.url) { onPreview(link) }
                        LinkCard(link, previews[link.url] ?: LinkPreview.Loading, content)
                    }
                    if (words.isNotEmpty()) {
                        Text(
                            words,
                            color = if (m.isDeleted) content.copy(alpha = 0.6f) else content,
                            style = if (m.isDeleted) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }
        if (showTime || m.edited) {
            Text(
                listOfNotNull("Edited".takeIf { m.edited }, clockTime(m.createdAt).takeIf { showTime }).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall, color = c.muted,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (m.reactions.isNotEmpty()) {
            Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                m.reactions.forEach { reaction ->
                    Text(
                        "${reaction.emoji} ${reaction.count}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(c.surface)
                            .border(1.dp, if (reaction.mine) c.foreground else c.border, CircleShape)
                            .clickable { onReact(reaction.emoji) }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

// ─── Reply and actions ───

private val REACTIONS = listOf("❤️", "👍", "😂", "😮", "😢", "🙏")

/** The picture of a shared post or profile that is being answered, if its card has loaded. */
private fun linkPicture(messages: List<ChatMessage>, previews: Map<String, LinkPreview>, id: String): String? {
    val original = messages.firstOrNull { it.id == id && it.type == MessageType.TEXT } ?: return null
    val link = LambrkLink.find(original.content) ?: return null
    return when (val preview = previews[link.url]) {
        is LinkPreview.OfPost -> preview.post.media.firstOrNull()?.let { if (it.isVideo) it.thumbnailUrl else it.url }
        is LinkPreview.OfProfile -> preview.user.avatarUrl
        else -> null
    }
}

/** The words that stand for a message in a reply or on the clipboard. */
private fun summary(m: ChatMessage): String = when (m.type) {
    MessageType.TEXT -> LambrkLink.find(m.content)?.let { if (it.isProfile) "Shared a profile" else "Shared a post" } ?: m.content
    MessageType.IMAGE -> "Photo"
    MessageType.GIF -> "GIF"
    MessageType.VIDEO -> "Video"
    MessageType.FILE -> m.fileName ?: "Document"
    MessageType.LOCATION -> "Location"
    MessageType.LIVE_LOCATION -> "Live location"
}

private fun copyable(m: ChatMessage) = !m.isDeleted && (m.type == MessageType.TEXT || m.type == MessageType.LOCATION)

private fun copyMessage(context: Context, m: ChatMessage) {
    val text = if (m.type == MessageType.LOCATION) "https://maps.google.com/?q=${m.latitude},${m.longitude}" else m.content
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Message", text))
    // Android 13 and newer shows its own confirmation.
    if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

/** Drag a message to the right to answer it. */
@Composable
private fun SwipeToReply(enabled: Boolean, onReply: () -> Unit, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val reply by rememberUpdatedState(onReply)
    val c = Lambrk.colors
    Box(
        Modifier.fillMaxWidth().pointerInput(enabled) {
            if (!enabled) return@pointerInput
            val trigger = 56.dp.toPx()
            var armed = false
            detectHorizontalDragGestures(
                onDragStart = { armed = false },
                onDragEnd = {
                    if (armed) reply()
                    scope.launch { offset.animateTo(0f) }
                },
                onDragCancel = { scope.launch { offset.animateTo(0f) } },
            ) { change, amount ->
                val next = (offset.value + amount).coerceIn(0f, trigger * 1.3f)
                if (next > 0f) change.consume()
                if (!armed && next >= trigger) {
                    armed = true
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                } else if (next < trigger) {
                    armed = false
                }
                scope.launch { offset.snapTo(next) }
            }
        },
    ) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .graphicsLayer { alpha = (offset.value / 56.dp.toPx()).coerceIn(0f, 1f) }
                .size(32.dp)
                .background(c.surface, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Fa.Reply, null, Modifier.size(14.dp)) }
        Box(Modifier.graphicsLayer { translationX = offset.value }) { content() }
    }
}

/** What's being answered or edited, above the text field. */
@Composable
private fun ContextBanner(title: String, text: String, onCancel: () -> Unit, picture: String? = null) {
    val c = Lambrk.colors
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(34.dp).background(c.foreground, CircleShape))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (picture != null) AsyncImage(picture, null, contentScale = ContentScale.Crop, modifier = Modifier.padding(start = 8.dp).size(40.dp).clip(RoundedCornerShape(8.dp)))
        IconButton(onClick = onCancel) { Icon(Fa.Close, "Cancel", Modifier.size(14.dp)) }
    }
}

/** Long-press menu. Your own messages can be edited and removed for everyone; others' can be reacted to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageActions(
    m: ChatMessage,
    mine: Boolean,
    onDismiss: () -> Unit,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onForward: () -> Unit,
    onDeleteForMe: () -> Unit,
    onDeleteForEveryone: () -> Unit,
    /** Null when there's nothing to say about who has read it (not your message in a group). */
    seenBy: List<User>? = null,
) {
    val c = Lambrk.colors
    fun act(action: () -> Unit) {
        onDismiss()
        action()
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            if (!mine && !m.isDeleted) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    REACTIONS.forEach { emoji ->
                        val chosen = m.reactions.any { it.mine && it.emoji == emoji }
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (chosen) c.foreground.copy(alpha = 0.16f) else c.surface)
                                .clickable(onClickLabel = "React") { act { onReact(emoji) } },
                            contentAlignment = Alignment.Center,
                        ) { Text(emoji, style = MaterialTheme.typography.titleLarge) }
                    }
                }
            }
            Text(
                "Sent ${clockTime(m.createdAt)}", style = MaterialTheme.typography.bodySmall, color = c.muted,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
            if (seenBy != null) {
                Text(
                    if (seenBy.isEmpty()) "Not seen by anyone yet" else "Seen by " + seenBy.joinToString { it.displayName },
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            if (!m.isDeleted) SheetRow(Fa.Reply, "Reply") { act(onReply) }
            if (mine && !m.isDeleted && m.type == MessageType.TEXT) SheetRow(Fa.Pen, "Edit") { act(onEdit) }
            if (copyable(m)) SheetRow(Fa.Copy, "Copy") { act(onCopy) }
            if (!m.isDeleted) SheetRow(Fa.ForwardArrow, "Forward") { act(onForward) }
            SheetRow(Fa.Trash, if (mine) "Delete for me" else "Delete", tint = c.error) { act(onDeleteForMe) }
            if (mine && !m.isDeleted) SheetRow(Fa.TrashSolid, "Delete for everyone", tint = c.error) { act(onDeleteForEveryone) }
        }
    }
}

/** No map tiles: that would hand the place to a map company just by showing the chat. Tapping opens the maps app. */
@Composable
private fun LocationCard(m: ChatMessage, mine: Boolean, content: Color, onStopLive: () -> Unit) {
    val live = m.type == MessageType.LIVE_LOCATION
    val active = live && parseInstant(m.liveUntil)?.isAfter(Instant.now()) == true
    Column(Modifier.width(240.dp)) {
        Box(Modifier.fillMaxWidth().height(110.dp).background(content.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(84.dp).clip(CircleShape).background(content.copy(alpha = 0.06f)))
            Box(Modifier.size(48.dp).clip(CircleShape).background(content.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(Fa.MapPin, null, tint = content, modifier = Modifier.size(22.dp))
            }
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                when {
                    active -> "Live location"
                    live -> "Live location ended"
                    else -> "Location"
                },
                color = content, fontWeight = FontWeight.Bold,
            )
            val detail = if (active) "Until ${clockTime(m.liveUntil)} · updated ${clockTime(m.locationUpdatedAt)}"
            else String.format(Locale.US, "%.5f, %.5f", m.latitude ?: 0.0, m.longitude ?: 0.0)
            Text(detail, color = content.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
            Text("Open in Maps", color = content, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            if (active && mine) TextButton(onClick = onStopLive, contentPadding = PaddingValues(0.dp)) { Text("Stop sharing", color = Lambrk.colors.error) }
        }
    }
}

private fun openMap(context: Context, m: ChatMessage) {
    val lat = m.latitude ?: return
    val lon = m.longitude ?: return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon")))
    } catch (_: ActivityNotFoundException) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$lat,$lon"))) }
    }
}

private fun openFile(context: Context, file: File, mimeType: String?): Boolean = runCatching {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    context.startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
    )
}.isSuccess

// ─── Attach ───

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttachSheet(
    onDismiss: () -> Unit,
    onPhotos: () -> Unit,
    onGif: () -> Unit,
    onDocument: () -> Unit,
    /** Null sends the current spot; otherwise shares live for that many minutes. */
    onLocation: (Int?) -> Unit,
) {
    var location by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            if (!location) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    AttachTile(Fa.Images, "Photo / video", onPhotos)
                    AttachTile(Fa.FileImage, "GIF", onGif)
                    AttachTile(Fa.Folder, "Document", onDocument)
                    AttachTile(Fa.MapPin, "Location") { location = true }
                }
            } else {
                SheetRow(Fa.MapPin, "Send current location") { onLocation(null) }
                Text("Share live location", style = MaterialTheme.typography.labelMedium, color = Lambrk.colors.muted, modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp))
                SheetRow(Fa.MapPin, "For 15 minutes") { onLocation(15) }
                SheetRow(Fa.MapPin, "For 1 hour") { onLocation(60) }
                SheetRow(Fa.MapPin, "For 8 hours") { onLocation(480) }
            }
        }
    }
}

@Composable
private fun AttachTile(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = Lambrk.colors
    Column(
        Modifier.width(84.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(22.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, tint: Color = Lambrk.colors.foreground, trailing: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(16.dp))
        Text(title, color = tint, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
    }
}

// ─── Details ───

private enum class Details { MAIN, MEDIA, MEMBERS }

@Composable
private fun AdminLabel() {
    Text(
        "Admin", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Lambrk.colors.foreground,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Lambrk.colors.surface).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun RenameGroupDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Group name") },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(80) }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
        },
        confirmButton = {
            TextButton(onClick = { if (name.trim() != current) onSave(name); onDismiss() }, enabled = name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatDetailsSheet(
    s: ChatState,
    nav: AppNavigator,
    vm: ChatViewModel,
    onDismiss: () -> Unit,
    onImage: (Media) -> Unit,
) {
    val c = Lambrk.colors
    var page by remember { mutableStateOf(Details.MAIN) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    val person = s.members.firstOrNull()
    var renaming by remember { mutableStateOf(false) }
    var adminChange by remember { mutableStateOf<User?>(null) }
    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::setIcon) }
    fun chooseIcon() = pickIcon.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    val me = vm.myUser
    val iAmAdmin = me != null && me.id in s.adminIds

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            if (page == Details.MAIN) {
                Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        Avatar(
                            if (s.isGroup) s.iconUrl else person?.avatarUrl, s.title.take(2).uppercase(), 80.dp,
                            Modifier
                                .onlineDot(!s.isGroup && person?.online == true, MaterialTheme.colorScheme.surfaceContainerLow)
                                .then(if (s.isGroup) Modifier.clip(CircleShape).clickable(enabled = !s.savingGroup) { chooseIcon() } else Modifier),
                        )
                        if (s.savingGroup) CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(if (s.isGroup) s.title else person?.displayName ?: s.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (s.isGroup) "${s.members.size + 1} members" else "@${s.title}", color = c.muted)
                    presence(!s.isGroup && person?.online == true, person?.lastSeenAt.takeUnless { s.isGroup })?.let {
                        Text(it, color = if (person?.online == true) c.success else c.muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider(color = c.border)
                if (s.isGroup) {
                    SheetRow(Fa.Pen, "Change group name") { renaming = true }
                    SheetRow(Fa.Images, "Change group icon") { chooseIcon() }
                }
                if (s.isGroup) SheetRow(Fa.Users, "Members", trailing = "${s.members.size + 1}") { page = Details.MEMBERS }
                else SheetRow(Fa.User, "View profile") { onDismiss(); nav.user(s.title) }
                SheetRow(Fa.Images, "Media and documents") { page = Details.MEDIA; vm.loadShared() }
                SheetRow(if (s.muted) Fa.BellSolid else Fa.Bell, if (s.muted) "Unmute" else "Mute", trailing = if (s.muted) "Not counted in the badge" else null) { vm.setMuted(!s.muted) }
                SheetRow(Fa.Trash, "Clear chat", tint = c.error) { confirmClear = true }
                if (s.isGroup) SheetRow(Fa.SignOut, "Leave group", tint = c.error) { confirmLeave = true }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { page = Details.MAIN }) { Icon(Fa.Back, "Back", Modifier.size(18.dp)) }
                    Text(if (page == Details.MEDIA) "Media and documents" else "Members", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                    if (page == Details.MEMBERS) {
                        if (me != null) item {
                            UserRow(me.copy(displayName = "You", bio = null), onClick = { onDismiss(); nav.user(me.username) }) {
                                if (iAmAdmin) AdminLabel()
                            }
                        }
                        items(s.members.size) { i ->
                            val user = s.members[i]
                            val admin = user.id in s.adminIds
                            UserRow(user.copy(bio = null), onClick = { onDismiss(); nav.user(user.username) }) {
                                if (admin) AdminLabel()
                                // The creator's role can't be taken away.
                                if (iAmAdmin && user.id != s.createdById) {
                                    IconButton(onClick = { adminChange = user }, enabled = !s.savingGroup) {
                                        Icon(Fa.More, if (admin) "Remove as admin" else "Make admin", Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    } else {
                        val shared = s.shared
                        if (shared == null) item { LoadingState() }
                        else if (shared.isEmpty()) item { Text("Nothing has been shared yet.", color = c.muted, modifier = Modifier.padding(16.dp)) }
                        else {
                            val (pictures, files) = shared.partition { it.type == MessageType.IMAGE || it.type == MessageType.GIF }
                            items(pictures.chunked(3).size) { row ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    val line = pictures.chunked(3)[row]
                                    line.forEach { m ->
                                        AsyncImage(
                                            m.attachmentUrl, m.fileName, contentScale = ContentScale.Crop,
                                            modifier = Modifier.weight(1f).aspectRatio(1f).clickable {
                                                onDismiss()
                                                onImage(Media(m.attachmentUrl.orEmpty(), null, false, m.type == MessageType.GIF))
                                            },
                                        )
                                    }
                                    repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                            items(files.size) { i ->
                                val m = files[i]
                                SheetRow(
                                    if (m.type == MessageType.VIDEO) Fa.Play else Fa.Folder,
                                    m.fileName ?: "File",
                                    trailing = fileSize(m.fileSize),
                                ) { onDismiss(); vm.open(m) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) ConfirmDialog("Clear this chat?", "The messages disappear for you. Other people still have them.", "Clear", { vm.clearHistory() }, { confirmClear = false })
    adminChange?.let { user ->
        val admin = user.id in s.adminIds
        ConfirmDialog(
            if (admin) "Remove as admin?" else "Make admin?",
            if (admin) "${user.displayName} will no longer be able to manage admins." else "${user.displayName} will be able to make others admin.",
            if (admin) "Remove" else "Make admin",
            { vm.setAdmin(user.id, !admin) }, { adminChange = null }, destructive = admin,
        )
    }
    if (renaming) RenameGroupDialog(s.title, onSave = vm::rename, onDismiss = { renaming = false })
    if (confirmLeave) ConfirmDialog("Leave group?", "You won't get its messages any more.", "Leave", { onDismiss(); vm.leave() }, { confirmLeave = false })
}
