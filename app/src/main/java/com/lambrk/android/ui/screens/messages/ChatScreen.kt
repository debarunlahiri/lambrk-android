package com.lambrk.android.ui.screens.messages

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lambrk.android.core.download.isDownloadable
import com.lambrk.android.core.push.Notifications
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.Media
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.base.LocalSnackbar
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.messages.AttachSheet
import com.lambrk.android.ui.components.messages.AttachmentPreview
import com.lambrk.android.ui.components.messages.Bubble
import com.lambrk.android.ui.components.messages.CATCH_UP_FROM
import com.lambrk.android.ui.components.messages.CatchUpCard
import com.lambrk.android.ui.components.messages.Composer
import com.lambrk.android.ui.components.messages.ContextBanner
import com.lambrk.android.ui.components.messages.DOCUMENT_TYPES
import com.lambrk.android.ui.components.messages.LinkPreview
import com.lambrk.android.ui.components.messages.MAX_FORWARD
import com.lambrk.android.ui.components.messages.MAX_PICKED
import com.lambrk.android.ui.components.messages.MentionActions
import com.lambrk.android.ui.components.messages.MessageActions
import com.lambrk.android.ui.components.messages.OutgoingBubbles
import com.lambrk.android.ui.components.messages.PhotoDownload
import com.lambrk.android.ui.components.messages.SelectionMark
import com.lambrk.android.ui.components.messages.SwipeToReply
import com.lambrk.android.ui.components.messages.TimeLabel
import com.lambrk.android.ui.components.messages.TypingBubble
import com.lambrk.android.ui.components.messages.copyMessage
import com.lambrk.android.ui.components.messages.firstName
import com.lambrk.android.ui.components.messages.groupAlbums
import com.lambrk.android.ui.components.messages.linkPicture
import com.lambrk.android.ui.components.messages.openFile
import com.lambrk.android.ui.components.messages.pauseBetween
import com.lambrk.android.ui.components.messages.receipts
import com.lambrk.android.ui.components.messages.rememberDownloader
import com.lambrk.android.ui.components.messages.seenBy
import com.lambrk.android.ui.components.messages.summary
import com.lambrk.android.ui.components.messages.typingLine
import com.lambrk.android.ui.components.share.ForwardSheet
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.ChatDetailsRoute
import com.lambrk.android.ui.navigation.ChatLocationRoute
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.presence
import com.lambrk.android.ui.viewmodels.messages.ChatViewModel
import com.lambrk.android.ui.viewmodels.shared.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
            while (true) {
                delay(if (connected) 20_000 else 2_500); vm.poll()
            }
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
    fun preview(uris: List<Uri>) {
        picked = ArrayList(uris.map { it.toString() })
    }

    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PICKED)) { uris -> preview(uris) }
    val gifs = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let { preview(listOf(it)) } }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { preview(listOf(it)) } }
    Scaffold(
        topBar = {
            Column(Modifier.background(c.background).statusBarsPadding()) {
                if (selected.isNotEmpty()) Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { selected = emptySet() }) { Icon(Fa.Close, "Cancel selection", Modifier.size(18.dp)) }
                    Text(
                        "${selected.size} selected",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                }
                else Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                            Text(
                                displayName.ifBlank { name },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = when {
                                s.typing.isNotEmpty() -> if (s.isGroup) typingLine(s) else "typing…"
                                s.isGroup -> "${s.members.size + 1} members"
                                else -> presence(other?.online == true, other?.lastSeenAt).orEmpty()
                            }
                            if (subtitle.isNotBlank()) Text(
                                subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(onClick = { nav.open(ChatDetailsRoute) }, enabled = s.conversationId != null) {
                        Icon(
                            Fa.More,
                            "Chat details",
                            Modifier.size(18.dp)
                        )
                    }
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
                if (s.locating) Text(
                    "Finding your location…",
                    style = MaterialTheme.typography.labelMedium,
                    color = c.muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
                if (aiFeatures.catchup && s.unreadAtOpen >= CATCH_UP_FROM && !s.catchUpDismissed) {
                    CatchUpCard(s.unreadAtOpen, s.catchUp, s.catchUpLoading, onAsk = vm::loadCatchUp, onDismiss = vm::dismissCatchUp)
                }
                s.replyingTo?.let {
                    val picture = if (it.type == MessageType.IMAGE || it.type == MessageType.GIF) it.attachmentUrl else linkPicture(
                        s.messages,
                        s.previews,
                        it.id
                    )
                    // Answering an album: it says how many photos, the newest one stands in as the picture.
                    val photos = albums.first[it.id]?.size
                    ContextBanner(
                        "Replying to @${it.senderUsername}",
                        if (photos != null) "$photos photos" else summary(it, s.previews),
                        vm::cancelReplyOrEdit,
                        picture
                    )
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
            s.messages.isEmpty() && s.typing.isEmpty() && s.outgoing.isEmpty() -> Box(
                Modifier.padding(padding).fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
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
                    val flash by animateColorAsState(
                        if (highlighted == m.id) c.foreground.copy(alpha = 0.12f) else Color.Transparent,
                        label = "found"
                    )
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
                                                drawRect(
                                                    c.foreground.copy(alpha = 0.08f),
                                                    Offset(-edge, 0f),
                                                    Size(size.width + edge * 2, size.height)
                                                )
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
                                                Modifier.clip(CircleShape)
                                                    .clickable(onClickLabel = "View profile") { nav.user(m.senderUsername) },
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
                                            onImage = {
                                                viewing = Media(m.attachmentUrl.orEmpty(), null, false, m.type == MessageType.GIF)
                                            },
                                            album = album,
                                            onAlbum = { index ->
                                                viewingAlbum =
                                                    album.orEmpty().map { Media(it.attachmentUrl.orEmpty(), null, false, false) } to index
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
                                            quotedImage = m.replyTo?.let { quoted ->
                                                quoted.imageUrl ?: linkPicture(
                                                    s.messages,
                                                    s.previews,
                                                    quoted.id
                                                )
                                            },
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
    viewingAlbum?.let { (items, start) ->
        MediaViewer(
            items,
            start,
            actions = { page -> items.getOrNull(page)?.let { saveButton(it)() } }) { viewingAlbum = null }
    }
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
            downloads = (albums.first[m.id]
                ?: listOf(m)).filter { it.isDownloadable && it.senderUsername != vm.me && it.id !in savedFiles },
            onDownload = download,
            onDeleteForMe = { vm.deleteForMe(m) },
            onDeleteForEveryone = { toDelete = m },
            receipts = if (m.senderUsername == me && !m.isDeleted) receipts(s, m) else emptyList(),
        )
    }
    mentioned?.let { username -> MentionActions(username, s, nav, vm, onDismiss = { mentioned = null }) }
    forwarding?.let { chosen -> ForwardSheet(chosen, onDismiss = { forwarding = null; selected = emptySet() }) }
    toDelete?.let { m ->
        ConfirmDialog(
            "Delete for everyone?",
            "It will be removed for everyone in this chat.",
            "Delete",
            { vm.delete(m) },
            { toDelete = null })
    }
}
