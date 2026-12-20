package com.lambrk.android.ui.feature.messages

import com.lambrk.android.core.download.isDownloadable
import com.lambrk.android.domain.model.forwardedManyTimes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.activity.compose.BackHandler
import androidx.core.app.NotificationManagerCompat
import com.lambrk.android.core.push.Notifications
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import com.lambrk.android.ui.navigation.ChatRoute
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.platform.LocalUriHandler
import com.lambrk.android.domain.model.WebPreview
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.foundation.horizontalScroll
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
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.Media
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.base.LocalSnackbar
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.feature.share.ForwardSheet
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.ChatDetailsRoute
import com.lambrk.android.ui.navigation.ChatLocationRoute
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
    /** Waiting for chats to be picked, oldest first. */
    var forwarding by remember { mutableStateOf<List<ChatMessage>?>(null) }
    /** Message ids ticked for forwarding together; empty when not selecting. */
    var selected by remember { mutableStateOf(emptySet<String>()) }
    /** The username tapped in a message. */
    var mentioned by remember { mutableStateOf<String?>(null) }
    var highlighted by remember { mutableStateOf<String?>(null) }
    var showAttach by rememberSaveable { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<Media?>(null) }
    val albums = remember(s.messages) { groupAlbums(s.messages) }
    // An album is ticked and forwarded as a whole.
    fun idsOf(m: ChatMessage) = albums.first[m.id]?.map { it.id }?.toSet() ?: setOf(m.id)
    fun toggle(m: ChatMessage) {
        val ids = idsOf(m)
        when {
            m.id in selected -> selected = selected - ids
            selected.size + ids.size <= MAX_FORWARD -> selected = selected + ids
            else -> Toast.makeText(context, "You can forward up to $MAX_FORWARD messages at once", Toast.LENGTH_SHORT).show()
        }
    }
    BackHandler(enabled = selected.isNotEmpty()) { selected = emptySet() }
    // A new newest message asks for fresh replies (one-to-one chats; the view model skips groups and your own messages).
    val newestMessage = s.messages.firstOrNull()
    LaunchedEffect(newestMessage?.id, s.conversationId, s.loading) { if (!s.loading) vm.suggestFor(newestMessage) }
    // Photos sent together open as one swipeable set: the list and where to start.
    var viewingAlbum by remember { mutableStateOf<Pair<List<Media>, Int>?>(null) }
    val name = if (s.isGroup || s.title.isBlank()) s.title else "@${s.title}"

    // Keep pinned to the newest message when one arrives.
    LaunchedEffect(s.messages.firstOrNull()?.id, s.typing.isNotEmpty()) { if (list.firstVisibleItemIndex <= 2) list.animateScrollToItem(0) }
    // Its notification has been answered by opening it.
    LaunchedEffect(s.outgoing.isNotEmpty()) { if (s.outgoing.isNotEmpty()) list.animateScrollToItem(0) }
    LaunchedEffect(s.conversationId) {
        s.conversationId?.let { NotificationManagerCompat.from(context).cancel(Notifications.chatId(it)) }
    }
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
    val connected by vm.connected.collectAsStateWithLifecycle()
    val offline by vm.offline.collectAsStateWithLifecycle()
    val savedFiles by vm.savedFiles.collectAsStateWithLifecycle()
    val savingFiles by vm.savingFiles.collectAsStateWithLifecycle()
    val downloadProgress by vm.downloadProgress.collectAsStateWithLifecycle()
    val download = rememberDownloader(vm::download)
    val aiFeatures by vm.aiFeatures.collectAsStateWithLifecycle()
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Changes arrive as nudges from the socket; this only catches what one missed, or all of it while offline.
            while (true) { delay(if (connected) 20_000 else 2_500); vm.poll() }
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

    // Picked and waiting on the preview for captions; nothing is uploaded until Send.
    var picked by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    fun preview(uris: List<Uri>) { picked = ArrayList(uris.map { it.toString() }) }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICKED)) { uris -> preview(uris) }
    val gifs = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let { preview(listOf(it)) } }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { preview(listOf(it)) } }
    Scaffold(
        topBar = {
            Column(Modifier.background(c.background).statusBarsPadding()) {
                if (selected.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selected = emptySet() }) { Icon(Fa.Close, "Cancel selection", Modifier.size(18.dp)) }
                    Text("${selected.size} selected", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
                }
                else Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = nav::back) { Icon(Fa.Back, "Back", Modifier.size(20.dp)) }
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(enabled = s.conversationId != null) {
                            // A person's header opens their profile; a group's opens the group. The menu beside it has the chat's details.
                            val person = s.members.firstOrNull().takeUnless { s.isGroup }
                            if (person != null) nav.user(person.username) else nav.open(ChatDetailsRoute)
                        }.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val other = s.members.firstOrNull().takeUnless { s.isGroup }
                        if (s.isGroup) GroupAvatar(s.iconUrl, s.members, s.title, 40.dp)
                        else Avatar(other?.avatarUrl, s.title.take(2).uppercase(), 40.dp, Modifier.onlineDot(other?.online == true))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            // A person's name on top and when they were around underneath.
                            val displayName = if (s.isGroup) "" else s.members.firstOrNull()?.displayName.orEmpty()
                            Text(displayName.ifBlank { name }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val subtitle = when {
                                s.typing.isNotEmpty() -> if (s.isGroup) typingLine(s) else "typing…"
                                s.isGroup -> "${s.members.size + 1} members"
                                else -> presence(other?.online == true, other?.lastSeenAt).orEmpty()
                            }
                            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    IconButton(onClick = { nav.open(ChatDetailsRoute) }, enabled = s.conversationId != null) { Icon(Fa.More, "Chat details", Modifier.size(18.dp)) }
                }
                HorizontalDivider(color = c.border)
            }
        },
        bottomBar = {
            if (selected.isNotEmpty()) Column(Modifier.background(c.background).navigationBarsPadding()) {
                HorizontalDivider(color = c.border)
                Button(
                    onClick = { forwarding = s.messages.filter { it.id in selected && !it.isDeleted }.reversed() },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(50.dp),
                ) {
                    Icon(Fa.ForwardArrow, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Forward", fontWeight = FontWeight.SemiBold)
                }
            }
            else Column(Modifier.background(c.background).navigationBarsPadding().imePadding()) {
                if (offline) OfflineNote()
                if (s.locating) Text("Finding your location…", style = MaterialTheme.typography.labelMedium, color = c.muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                if (aiFeatures.catchup && s.unreadAtOpen >= CATCH_UP_FROM && !s.catchUpDismissed) {
                    CatchUpCard(s.unreadAtOpen, s.catchUp, s.catchUpLoading, onAsk = vm::loadCatchUp, onDismiss = vm::dismissCatchUp)
                }
                s.replyingTo?.let {
                    val picture = if (it.type == MessageType.IMAGE || it.type == MessageType.GIF) it.attachmentUrl else linkPicture(s.messages, s.previews, it.id)
                    // Answering an album: it says how many photos, the newest one stands in as the picture.
                    val photos = albums.first[it.id]?.size
                    ContextBanner("Replying to @${it.senderUsername}", if (photos != null) "$photos photos" else summary(it, s.previews), vm::cancelReplyOrEdit, picture)
                }
                s.editing?.let { ContextBanner("Editing message", it.content, vm::cancelReplyOrEdit) }
                // Replies to the newest message, one-to-one only: hidden while typing or when answering/editing.
                if (!s.isGroup && !s.suggestionsHidden && s.suggestions.isNotEmpty() && s.draft.isBlank() && s.editing == null && s.replyingTo == null &&
                    s.suggestionsFor == s.messages.firstOrNull()?.id
                ) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        s.suggestions.forEach { reply ->
                            Text(
                                reply, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                                modifier = Modifier.clip(CircleShape).background(c.surface).border(1.dp, c.border, CircleShape)
                                    .clickable { vm.sendSuggestion(reply) }.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                Composer(
                    draft = s.draft,
                    canSend = s.draft.isNotBlank() && !s.sending && s.conversationId != null,
                    mentionable = if (s.isGroup) s.members else emptyList(),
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
            s.messages.isEmpty() && s.typing.isEmpty() && s.outgoing.isEmpty() -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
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
                if (s.outgoing.isNotEmpty()) item(key = "outgoing") { OutgoingBubbles(s.outgoing) }
                // Newest first, so the older neighbour of index i is i + 1.
                itemsIndexed(s.messages, key = { _, m -> m.id }) { i, m ->
                    // Photos sent together are one album, drawn by its newest message; the rest take no room.
                    if (m.id in albums.second) return@itemsIndexed
                    val album = albums.first[m.id]
                    val older = s.messages.getOrNull(i + (album?.size ?: 1))
                    val newer = s.messages.getOrNull(i - 1)
                    // Messages from one person sit together until someone else writes or there's a pause.
                    val newTime = older == null || pauseBetween(older, m)
                    val startsRun = newTime || older?.senderUsername != m.senderUsername
                    val endsRun = newer == null || pauseBetween(m, newer) || newer.senderUsername != m.senderUsername
                    val flash by animateColorAsState(if (highlighted == m.id) c.foreground.copy(alpha = 0.12f) else Color.Transparent, label = "found")
                    val ticked = m.id in selected
                    Box(Modifier.animateItem().fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().background(flash, RoundedCornerShape(16.dp))) {
                        if (newTime) TimeLabel(m.createdAt)
                        Spacer(Modifier.height(if (startsRun) 10.dp else 2.dp))
                        SwipeToReply(enabled = !m.isDeleted, onReply = { vm.reply(m) }) {
                        Row(
                            Modifier.fillMaxWidth()
                                // A flat band from edge to edge, so ticked neighbours read as one selection.
                                .drawBehind {
                                    if (ticked) {
                                        val edge = 12.dp.toPx()
                                        drawRect(c.foreground.copy(alpha = 0.08f), Offset(-edge, 0f), Size(size.width + edge * 2, size.height))
                                    }
                                }
                                .padding(vertical = if (selected.isNotEmpty()) 4.dp else 0.dp),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            AnimatedVisibility(selected.isNotEmpty() && !m.isDeleted, Modifier.align(Alignment.CenterVertically)) {
                                SelectionMark(ticked)
                            }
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
                                album = album,
                                onAlbum = { index ->
                                    viewingAlbum = album.orEmpty().map { Media(it.attachmentUrl.orEmpty(), null, false, false) } to index
                                },
                                onOpen = { vm.open(m) },
                                previews = s.previews,
                                onPreview = vm::preview,
                                webPreviews = s.webPreviews,
                                onWebPreview = vm::previewWeb,
                                onMention = { mentioned = it },
                                onLink = { link ->
                                    when (val preview = s.previews[link.url]) {
                                        is LinkPreview.OfPost -> nav.openPost(preview.post)
                                        else -> if (link.isProfile) nav.user(link.value) else nav.post(link.value)
                                    }
                                },
                                onStopLive = { vm.stopLive(m) },
                                onLocation = { nav.open(ChatLocationRoute(m.id)) },
                                onLongPress = { actionsFor = m },
                                saved = savedFiles,
                                saving = savingFiles,
                                downloading = downloadProgress,
                                openingProgress = s.openingProgress,
                                onDownload = download,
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
                    // While selecting, a tap anywhere on the row ticks it instead of opening what's there.
                    if (selected.isNotEmpty() && !m.isDeleted) {
                        Box(
                            Modifier.matchParentSize().toggleable(value = ticked, role = Role.Checkbox, onValueChange = { toggle(m) }),
                        )
                    }
                    }
                }
            }
        }
    }

    if (picked.isNotEmpty()) {
        val other = s.members.firstOrNull().takeUnless { s.isGroup }
        AttachmentPreview(
            uris = remember(picked) { picked.map { Uri.parse(it) } },
            sendingTo = other?.displayName?.ifBlank { null } ?: s.title,
            busy = s.outgoing.isNotEmpty(),
            onDismiss = { picked = ArrayList() },
            onSend = { files -> picked = ArrayList(); vm.sendFiles(files) },
        )
    }
    if (showAttach) {
        AttachSheet(
            onDismiss = { showAttach = false },
            onPhotos = { showAttach = false; photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
            onGif = { showAttach = false; gifs.launch("image/gif") },
            onDocument = { showAttach = false; documents.launch(DOCUMENT_TYPES) },
            onLocation = { showAttach = false; nav.open(ChatLocationRoute()) },
        )
    }
    // In the full-screen view too, so that photos behind a "+N" can be saved one at a time.
    fun saveButton(media: Media): @Composable () -> Unit = {
        s.messages.firstOrNull { it.attachmentUrl == media.url && it.senderUsername != me && it.isDownloadable }?.let {
            PhotoDownload(it, savedFiles, savingFiles, downloadProgress, download)
        }
    }
    viewing?.let { media -> MediaViewer(listOf(media), 0, actions = { saveButton(media)() }) { viewing = null } }
    viewingAlbum?.let { (items, start) -> MediaViewer(items, start, actions = { page -> items.getOrNull(page)?.let { saveButton(it)() } }) { viewingAlbum = null } }
    actionsFor?.let { m ->
        MessageActions(
            m = m,
            mine = m.senderUsername == me,
            onDismiss = { actionsFor = null },
            onReact = { vm.react(m, it) },
            onReply = { vm.reply(m) },
            onEdit = { vm.edit(m) },
            onCopy = { copyMessage(context, m) },
            onForward = { forwarding = albums.first[m.id] ?: listOf(m) },
            onSelect = { toggle(m) },
            downloads = (albums.first[m.id] ?: listOf(m)).filter { it.isDownloadable && it.senderUsername != vm.me && it.id !in savedFiles },
            onDownload = download,
            onDeleteForMe = { vm.deleteForMe(m) },
            onDeleteForEveryone = { toDelete = m },
            receipts = if (m.senderUsername == me && !m.isDeleted) receipts(s, m) else emptyList(),
        )
    }
    mentioned?.let { username -> MentionActions(username, s, nav, vm, onDismiss = { mentioned = null }) }
    forwarding?.let { chosen -> ForwardSheet(chosen, onDismiss = { forwarding = null; selected = emptySet() }) }
    toDelete?.let { m -> ConfirmDialog("Delete for everyone?", "It will be removed for everyone in this chat.", "Delete", { vm.delete(m) }, { toDelete = null }) }
}

@Composable
private fun Composer(
    draft: String,
    canSend: Boolean,
    /** The group members an "@" can name; empty in a one-to-one chat. */
    mentionable: List<User>,
    enabled: Boolean,
    onDraft: (String) -> Unit,
    onAttach: () -> Unit,
    onSend: () -> Unit,
) {
    val c = Lambrk.colors
    // The cursor is held here too, so that it can be put after a name picked from the list.
    var field by remember { mutableStateOf(TextFieldValue(draft, TextRange(draft.length))) }
    if (field.text != draft) field = TextFieldValue(draft, TextRange(draft.length))

    // The "@…" being typed just before the cursor, if any.
    val mention = if (field.selection.collapsed) MENTION.find(field.text.take(field.selection.start)) else null
    val wanted = mention?.groupValues?.get(1)
    val matches = if (wanted == null) emptyList() else mentionable.filter {
        it.username.contains(wanted, ignoreCase = true) || it.displayName.contains(wanted, ignoreCase = true)
    }
    if (matches.isNotEmpty()) {
        HorizontalDivider(color = c.border)
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
            items(matches, key = { it.id }) { user ->
                UserRow(user.copy(bio = null), onClick = {
                    val cursor = field.selection.start
                    val start = cursor - wanted!!.length - 1
                    val name = "@${user.username} "
                    val text = field.text.replaceRange(start, cursor, name)
                    field = TextFieldValue(text, TextRange(start + name.length))
                    onDraft(text)
                })
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
        FilledIconButton(
            onClick = onAttach, enabled = enabled, modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = c.surface, contentColor = c.foreground),
        ) { Icon(Fa.Plus, "Attach", Modifier.size(18.dp)) }
        Spacer(Modifier.width(8.dp))
        TextField(
            value = field,
            visualTransformation = BoldMentions,
            onValueChange = { next ->
                val typed = next.text != field.text
                field = next
                // Moving the cursor alone isn't typing.
                if (typed) onDraft(next.text)
            }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), placeholder = { Text("Message", maxLines = 1, overflow = TextOverflow.Ellipsis) }, maxLines = 5,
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

/** A whole @username, as the server reads one. */
private val MENTIONED = Regex("""(?<![A-Za-z0-9_])@[A-Za-z0-9_]{3,30}""")

/** The text with each @username in bold. */
private fun boldMentions(text: String, onClick: ((String) -> Unit)? = null): AnnotatedString = buildAnnotatedString {
    append(text)
    val bold = SpanStyle(fontWeight = FontWeight.Bold)
    MENTIONED.findAll(text).forEach { found ->
        val end = found.range.last + 1
        if (onClick == null) addStyle(bold, found.range.first, end)
        else {
            val username = found.value.drop(1)
            addLink(LinkAnnotation.Clickable(username, TextLinkStyles(bold)) { onClick(username) }, found.range.first, end)
        }
    }
}

/** The same in the box being typed in; no characters change, so the cursor positions don't either. */
private val BoldMentions = VisualTransformation { TransformedText(boldMentions(it.text), OffsetMapping.Identity) }

/** What can be done with someone named in a message. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MentionActions(username: String, s: ChatState, nav: AppNavigator, vm: ChatViewModel, onDismiss: () -> Unit) {
    val c = Lambrk.colors
    val me = vm.myUser
    val isMe = me?.username.equals(username, ignoreCase = true)
    val member = s.members.firstOrNull { it.username.equals(username, ignoreCase = true) }
    val iAmAdmin = s.isGroup && me != null && me.id in s.adminIds
    var removing by remember { mutableStateOf(false) }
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
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            val person = if (isMe) me else member
            if (person != null) UserRow(person.copy(bio = null), onClick = { act { nav.user(person.username) } })
            else Text("@$username", fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
            SheetRow(Fa.User, "View profile") { act { nav.user(username) } }
            if (!isMe) {
                // Already in their own chat in a one-to-one with them.
                if (s.isGroup || member == null) {
                    // Not single-top: that would keep this chat's view model for the new one.
                    SheetRow(Fa.Comment, "Send message") { act { nav.controller.navigate(ChatRoute(username)) } }
                }
                SheetRow(Fa.Reply, "Mention in a reply") {
                    act { vm.onDraft(listOf(s.draft.trimEnd(), "@$username ").filter { it.isNotEmpty() }.joinToString(" ")) }
                }
            }
            if (iAmAdmin && !isMe) {
                if (member == null) {
                    SheetRow(Fa.UserPlus, "Add to group") { act { vm.addMembers(listOf(username)) } }
                } else if (member.id != s.createdById) {
                    // The creator can't be demoted or removed from here; that takes a vote.
                    val admin = member.id in s.adminIds
                    SheetRow(Fa.Shield, if (admin) "Remove as admin" else "Make admin") { act { vm.setAdmin(member.id, !admin) } }
                    SheetRow(Fa.Trash, "Remove from group", tint = c.error) { removing = true }
                }
            }
        }
    }
    if (removing && member != null) {
        ConfirmDialog("Remove ${member.displayName}?", "They won't get this group's messages any more.", "Remove", { act { vm.removeMember(member.id) } }, { removing = false })
    }
}

/** An "@" at the start or after a space, and what has been typed of the name so far. */
private val MENTION = Regex("""(?<![A-Za-z0-9_])@([\p{L}0-9_]*)$""")

/** Three dots rising in turn, in a bubble like a received message. */
/** The other members who have read as far as [m]. */
private fun seenBy(s: ChatState, m: ChatMessage): List<User> {
    val sent = parseInstant(m.createdAt) ?: return emptyList()
    return s.members.filter { user -> parseInstant(s.readAt[user.id])?.let { !it.isBefore(sent) } == true }
}

/** How far a message of yours has got with one person. */
private enum class ReceiptStatus(val label: String) { SEEN("Seen"), RECEIVED("Received"), SENT("Sent") }

private data class Receipt(val user: User, val status: ReceiptStatus)

/** Every other member's receipt for [m], those who have seen it first. */
private fun receipts(s: ChatState, m: ChatMessage): List<Receipt> {
    val sent = parseInstant(m.createdAt) ?: return emptyList()
    fun reached(at: String?) = parseInstant(at)?.let { !it.isBefore(sent) } == true
    return s.members.map { user ->
        val status = when {
            reached(s.readAt[user.id]) -> ReceiptStatus.SEEN
            reached(s.deliveredAt[user.id]) -> ReceiptStatus.RECEIVED
            else -> ReceiptStatus.SENT
        }
        Receipt(user, status)
    }.sortedBy { it.status }
}

@Composable
private fun ReceiptCard(receipts: List<Receipt>) {
    val openProfile = LocalOpenProfile.current
    val c = Lambrk.colors
    val shape = RoundedCornerShape(20.dp)
    // Outlined, so that initials avatars stay visible inside it.
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp).clip(shape).border(1.dp, c.border, shape)) {
        receipts.forEachIndexed { i, (user, status) ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = c.border)
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "View profile") { openProfile(user.username) }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UserAvatar(user, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(user.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("@${user.username}", color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                val tint = if (status == ReceiptStatus.SEEN) c.accent else c.muted
                Icon(if (status == ReceiptStatus.SENT) Fa.Check else Fa.CheckDouble, null, tint = tint, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
                Text(status.label, color = tint, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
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

internal fun clockTime(raw: String?): String = parseInstant(raw)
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
    /** Set on the newest photo of photos sent together (oldest first); the bubble draws them all as a grid. */
    album: List<ChatMessage>?,
    onAlbum: (Int) -> Unit,
    onOpen: () -> Unit,
    previews: Map<String, LinkPreview>,
    onPreview: (LambrkLink) -> Unit,
    webPreviews: Map<String, WebPreview?>,
    onWebPreview: (String) -> Unit,
    onMention: (String) -> Unit,
    onLink: (LambrkLink) -> Unit,
    onStopLive: () -> Unit,
    onLocation: () -> Unit,
    onLongPress: () -> Unit,
    saved: Set<String>,
    saving: Set<String>,
    downloading: Map<String, Float>,
    openingProgress: Float,
    onDownload: (List<ChatMessage>) -> Unit,
    onReact: (String) -> Unit,
    quotedImage: String?,
    onQuote: () -> Unit,
) {
    val c = Lambrk.colors
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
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
                            MessageType.LOCATION, MessageType.LIVE_LOCATION -> onLocation()
                            // A tap on plain words shows when they were sent.
                            MessageType.TEXT -> LambrkLink.find(m.content)?.let(onLink)
                                ?: findWebLink(m.content)?.takeUnless { m.isDeleted }?.let { runCatching { uriHandler.openUri(it) }; Unit }
                                ?: run { showTime = !showTime }
                        }
                    },
                    onLongClick = onLongPress,
                ),
        ) {
            val onBubble = if (picture) c.foreground else content
            if (m.forwarded) {
                Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Fa.ForwardArrow, null, tint = onBubble.copy(alpha = 0.6f), modifier = Modifier.size(11.dp))
                    // A second arrow, overlapping the first.
                    if (m.forwardedManyTimes) Icon(Fa.ForwardArrow, null, tint = onBubble.copy(alpha = 0.6f), modifier = Modifier.offset(x = (-5).dp).size(11.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (m.forwardedManyTimes) "Forwarded many times" else "Forwarded", style = MaterialTheme.typography.labelSmall, color = onBubble.copy(alpha = 0.6f))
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
                MessageType.IMAGE, MessageType.GIF -> if (album != null) {
                    PhotoGrid(album, onAlbum, onLongPress) { photo, modifier ->
                        // What you sent yourself is already yours.
                        if (!mine && photo.isDownloadable) PhotoDownload(photo, saved, saving, downloading, onDownload, modifier)
                    }
                } else {
                    val ratio = if (m.width > 0 && m.height > 0) (m.width.toFloat() / m.height).coerceIn(0.6f, 1.8f) else 1f
                    AsyncImage(m.attachmentUrl, m.fileName, contentScale = ContentScale.Crop, modifier = Modifier.width(250.dp).aspectRatio(ratio))
                }
                MessageType.VIDEO -> Box(Modifier.width(250.dp).aspectRatio(16f / 10f).background(Color.Black), contentAlignment = Alignment.Center) {
                    if (opening) ProgressRing(openingProgress)
                    else Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                        Icon(Fa.Play, "Play video", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Text("Video · ${fileSize(m.fileSize)}", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomStart).padding(10.dp))
                }
                MessageType.FILE -> Row(Modifier.padding(12.dp).width(240.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(content.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        if (opening) ProgressRing(openingProgress, Modifier.size(42.dp))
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
                    // Lambrk's own links have the card above; any other link gets one of its own under the words.
                    val web = if (link != null || m.isDeleted) null else findWebLink(m.content)
                    if (web != null) LaunchedEffect(web) { onWebPreview(web) }
                    if (words.isNotEmpty()) {
                        ExpandableText(
                            boldMentions(words, onMention),
                            color = if (m.isDeleted) content.copy(alpha = 0.6f) else content,
                            style = if (m.isDeleted) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            collapsedLines = 10,
                            collapsible = !m.isDeleted,
                            linkColor = if (m.isDeleted) null else content,
                        )
                    }
                    if (web != null) {
                        webPreviews[web]?.let { found ->
                            WebLinkCard(found, content, onClick = { runCatching { uriHandler.openUri(web) } }, onLongClick = onLongPress)
                        }
                    }
                }
            }
            // Captions; an album shows those of all its photos, oldest first.
            if (!m.isDeleted && (picture || m.type == MessageType.VIDEO || m.type == MessageType.FILE)) {
                val captions = (album ?: listOf(m)).map { it.content.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
                if (captions.isNotEmpty()) {
                    ExpandableText(
                        boldMentions(captions, onMention), color = onBubble, style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.widthIn(max = 250.dp).padding(horizontal = 14.dp, vertical = 9.dp),
                        collapsedLines = 10, collapsible = true, linkColor = onBubble,
                    )
                }
            }
            // An album is saved as one. What you sent yourself is already yours, so it isn't offered.
            val files = if (mine) emptyList() else (album ?: listOf(m)).filter { it.isDownloadable }
            if (files.isNotEmpty()) DownloadFooter(files, saved, saving, onBubble, onDownload, downloading)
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
private fun summary(m: ChatMessage, previews: Map<String, LinkPreview>): String = when (m.type) {
    // Lambrk's own links are named; the card under the message has already said what kind of post it is.
    MessageType.TEXT -> LambrkLink.find(m.content)?.let { link ->
        val post = (previews[link.url] as? LinkPreview.OfPost)?.post
        when {
            link.isProfile -> "Sent a profile"
            post?.isLoopMix == true -> "Sent a LoopMix"
            post?.media?.any { it.isVideo } == true -> "Sent a video"
            else -> "Sent a post"
        }
    } ?: m.content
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
    onSelect: () -> Unit,
    downloads: List<ChatMessage>,
    onDownload: (List<ChatMessage>) -> Unit,
    onDeleteForMe: () -> Unit,
    onDeleteForEveryone: () -> Unit,
    /** Empty for anyone else's message: there's nothing to report about it. */
    receipts: List<Receipt> = emptyList(),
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
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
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
            if (receipts.isNotEmpty()) ReceiptCard(receipts)
            if (!m.isDeleted) SheetRow(Fa.Reply, "Reply") { act(onReply) }
            if (mine && !m.isDeleted && m.type == MessageType.TEXT) SheetRow(Fa.Pen, "Edit") { act(onEdit) }
            if (copyable(m)) SheetRow(Fa.Copy, "Copy") { act(onCopy) }
            if (downloads.isNotEmpty()) SheetRow(Fa.Download, if (downloads.size > 1) "Download all (${downloads.size})" else "Download") { act { onDownload(downloads) } }
            if (!m.isDeleted) SheetRow(Fa.ForwardArrow, "Forward") { act(onForward) }
            if (!m.isDeleted) SheetRow(Fa.Check, "Select") { act(onSelect) }
            SheetRow(Fa.Trash, if (mine) "Delete for me" else "Delete", tint = c.error) { act(onDeleteForMe) }
            if (mine && !m.isDeleted) SheetRow(Fa.TrashSolid, "Delete for everyone", tint = c.error) { act(onDeleteForEveryone) }
        }
    }
}

/** A small Google map of the spot; tapping it opens the location screen. */
@Composable
private fun LocationCard(m: ChatMessage, mine: Boolean, content: Color, onStopLive: () -> Unit) {
    val live = m.type == MessageType.LIVE_LOCATION
    val active = rememberSharing(m)
    Column(Modifier.width(240.dp)) {
        Box(Modifier.fillMaxWidth().height(160.dp).background(content.copy(alpha = 0.08f))) {
            val lat = m.latitude
            val lon = m.longitude
            if (lat != null && lon != null) GoogleMap(lat, lon, m.senderAvatarUrl, m.senderUsername, Modifier.fillMaxSize(), status = if (active) movement(m) else null, speed = if (active) m.liveSpeed else null)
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
            val detail = when {
                active -> "Until ${clockTime(m.liveUntil)} · updated ${clockTime(m.locationUpdatedAt)}"
                live -> "Last shared at ${clockTime(m.locationUpdatedAt)}"
                else -> String.format(Locale.US, "%.5f, %.5f", m.latitude ?: 0.0, m.longitude ?: 0.0)
            }
            Text(detail, color = content.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
            Text("View location", color = content, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
            if (active && mine) TextButton(onClick = onStopLive, contentPadding = PaddingValues(0.dp)) { Text("Stop sharing", color = Lambrk.colors.error) }
        }
    }
}

internal fun openFile(context: Context, file: File, mimeType: String?): Boolean = runCatching {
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
    onLocation: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                AttachTile(Fa.Images, "Photo / video", onPhotos)
                AttachTile(Fa.FileImage, "GIF", onGif)
                AttachTile(Fa.Folder, "Document", onDocument)
                AttachTile(Fa.MapPin, "Location", onLocation)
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
internal fun SheetRow(icon: ImageVector, title: String, tint: Color = Lambrk.colors.foreground, trailing: String? = null, onClick: () -> Unit) {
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



// ─── Photos sent together ───

/** Most photos or videos that can be picked for one send. */
private const val MAX_PICKED = 10
private const val ALBUM_MAX = 10
private const val ALBUM_GAP_SECONDS = 120L

private fun isPhoto(m: ChatMessage) = m.type == MessageType.IMAGE && !m.isDeleted && m.attachmentUrl != null && m.replyTo == null

private const val MAX_FORWARD = 30

/** The round tick beside each message while picking some to forward. */
@Composable
private fun SelectionMark(ticked: Boolean) {
    val c = Lambrk.colors
    Box(
        Modifier.padding(end = 12.dp).size(22.dp).clip(CircleShape)
            .background(if (ticked) c.foreground else Color.Transparent)
            .border(1.5.dp, if (ticked) c.foreground else c.muted, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (ticked) Icon(Fa.Check, null, tint = c.background, modifier = Modifier.size(12.dp))
    }
}

private fun sentTogether(older: ChatMessage, newer: ChatMessage): Boolean {
    if (!isPhoto(older) || older.senderUsername != newer.senderUsername) return false
    val from = parseInstant(older.createdAt) ?: return false
    val to = parseInstant(newer.createdAt) ?: return false
    return to.epochSecond - from.epochSecond <= ALBUM_GAP_SECONDS
}

/**
 * Runs of photos from one person, sent close together, become albums (like WhatsApp). [messages] is newest first.
 * Returns each album's newest message id -> its photos oldest first, and the ids of the other photos, which are hidden.
 */
private fun groupAlbums(messages: List<ChatMessage>): Pair<Map<String, List<ChatMessage>>, Set<String>> {
    val heads = HashMap<String, List<ChatMessage>>()
    val hidden = HashSet<String>()
    var i = 0
    while (i < messages.size) {
        if (!isPhoto(messages[i])) { i++; continue }
        var j = i
        while (j + 1 < messages.size && j - i + 1 < ALBUM_MAX && sentTogether(messages[j + 1], messages[j])) j++
        if (j > i) {
            heads[messages[i].id] = messages.subList(i, j + 1).reversed()
            for (k in i + 1..j) hidden += messages[k].id
        }
        i = j + 1
    }
    return heads to hidden
}

/** 2 photos side by side, 3 with one wide on top, 4 or more as a square of four ("+N" on the last). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoGrid(
    photos: List<ChatMessage>, onOpen: (Int) -> Unit, onLongPress: () -> Unit,
    corner: @Composable (ChatMessage, Modifier) -> Unit,
) {
    val gap = 2.dp
    @Composable
    fun Tile(index: Int, modifier: Modifier, extra: Int = 0) {
        Box(modifier.combinedClickable(onClickLabel = "Open photo", onClick = { onOpen(index) }, onLongClick = onLongPress)) {
            AsyncImage(photos[index].attachmentUrl, photos[index].fileName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (extra > 0) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                    Text("+$extra", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            }
            corner(photos[index], Modifier.align(Alignment.BottomEnd))
        }
    }
    when (photos.size) {
        2 -> Row(Modifier.width(250.dp).height(165.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
            Tile(0, Modifier.weight(1f).fillMaxHeight())
            Tile(1, Modifier.weight(1f).fillMaxHeight())
        }
        3 -> Column(Modifier.width(250.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
            Tile(0, Modifier.fillMaxWidth().height(150.dp))
            Row(Modifier.fillMaxWidth().height(110.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Tile(1, Modifier.weight(1f).fillMaxHeight())
                Tile(2, Modifier.weight(1f).fillMaxHeight())
            }
        }
        else -> Column(Modifier.width(250.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
            Row(Modifier.fillMaxWidth().height(124.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Tile(0, Modifier.weight(1f).fillMaxHeight())
                Tile(1, Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.fillMaxWidth().height(124.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Tile(2, Modifier.weight(1f).fillMaxHeight())
                Tile(3, Modifier.weight(1f).fillMaxHeight(), extra = photos.size - 4)
            }
        }
    }
}

/** Fewer unread than this and there is nothing worth summarizing. */
private const val CATCH_UP_FROM = 8

/** "N unread messages: What did I miss?", which turns into a one-line summary once asked for. */
@Composable
private fun CatchUpCard(count: Int, summary: String?, loading: Boolean, onAsk: () -> Unit, onDismiss: () -> Unit) {
    val c = Lambrk.colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clip(shape).background(c.surface).border(1.dp, c.border, shape)
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Fa.Sparkle, null, tint = c.accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodyMedium)
            } else {
                Text("$count unread messages", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                if (loading) Text("Reading what you missed…", style = MaterialTheme.typography.labelMedium, color = c.muted)
                else Text("What did I miss?", style = MaterialTheme.typography.labelLarge, color = c.accent, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onAsk))
            }
        }
        if (loading) CircularProgressIndicator(Modifier.size(18.dp).padding(end = 0.dp), strokeWidth = 2.dp)
        IconButton(onClick = onDismiss) { Icon(Fa.Close, "Dismiss", tint = c.muted, modifier = Modifier.size(14.dp)) }
    }
}
