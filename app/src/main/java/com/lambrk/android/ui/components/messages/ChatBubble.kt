package com.lambrk.android.ui.components.messages

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import com.lambrk.android.core.download.isDownloadable
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.domain.model.WebPreview
import com.lambrk.android.domain.model.forwardedManyTimes
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.screens.messages.rememberSharing
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.fileSize
import com.lambrk.android.ui.viewmodels.shared.*
import java.io.File
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Bubble(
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
            Text(
                senderName,
                style = MaterialTheme.typography.labelSmall,
                color = c.muted,
                modifier = Modifier.padding(start = 12.dp, bottom = 3.dp)
            )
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
                    if (m.forwardedManyTimes) Icon(
                        Fa.ForwardArrow,
                        null,
                        tint = onBubble.copy(alpha = 0.6f),
                        modifier = Modifier.offset(x = (-5).dp).size(11.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (m.forwardedManyTimes) "Forwarded many times" else "Forwarded",
                        style = MaterialTheme.typography.labelSmall,
                        color = onBubble.copy(alpha = 0.6f)
                    )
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
                        Text(
                            "@${quoted.senderUsername}",
                            color = onBubble,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            quoted.text,
                            color = onBubble.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val icon = when (quoted.type) {
                        MessageType.VIDEO -> Fa.Play
                        MessageType.FILE -> Fa.Folder
                        MessageType.LOCATION, MessageType.LIVE_LOCATION -> Fa.MapPin
                        else -> null
                    }
                    if (quotedImage != null) {
                        AsyncImage(
                            quotedImage,
                            null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.padding(6.dp).size(48.dp).clip(RoundedCornerShape(8.dp))
                        )
                    } else if (icon != null) {
                        Box(
                            Modifier.padding(6.dp).size(48.dp).clip(RoundedCornerShape(8.dp)).background(onBubble.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center
                        ) {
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
                    AsyncImage(
                        m.attachmentUrl,
                        m.fileName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.width(250.dp).aspectRatio(ratio)
                    )
                }

                MessageType.VIDEO -> Box(
                    Modifier.width(250.dp).aspectRatio(16f / 10f).background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (opening) ProgressRing(openingProgress)
                    else Box(
                        Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Fa.Play, "Play video", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        "Video · ${fileSize(m.fileSize)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                    )
                }

                MessageType.FILE -> Row(Modifier.padding(12.dp).width(240.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(content.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (opening) ProgressRing(openingProgress, Modifier.size(42.dp))
                        else Icon(Fa.Folder, null, tint = content, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            m.fileName ?: "Document",
                            color = content,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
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

/** The picture of a shared post or profile that is being answered, if its card has loaded. */
internal fun linkPicture(messages: List<ChatMessage>, previews: Map<String, LinkPreview>, id: String): String? {
    val original = messages.firstOrNull { it.id == id && it.type == MessageType.TEXT } ?: return null
    val link = LambrkLink.find(original.content) ?: return null
    return when (val preview = previews[link.url]) {
        is LinkPreview.OfPost -> preview.post.media.firstOrNull()?.let { if (it.isVideo) it.thumbnailUrl else it.url }
        is LinkPreview.OfProfile -> preview.user.avatarUrl
        else -> null
    }
}

/** The words that stand for a message in a reply or on the clipboard. */
internal fun summary(m: ChatMessage, previews: Map<String, LinkPreview>): String = when (m.type) {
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

/** Drag a message to the right to answer it. */
@Composable
internal fun SwipeToReply(enabled: Boolean, onReply: () -> Unit, content: @Composable () -> Unit) {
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

/** A small Google map of the spot; tapping it opens the location screen. */
@Composable
private fun LocationCard(m: ChatMessage, mine: Boolean, content: Color, onStopLive: () -> Unit) {
    val live = m.type == MessageType.LIVE_LOCATION
    val active = rememberSharing(m)
    Column(Modifier.width(240.dp)) {
        Box(Modifier.fillMaxWidth().height(160.dp).background(content.copy(alpha = 0.08f))) {
            val lat = m.latitude
            val lon = m.longitude
            if (lat != null && lon != null) GoogleMap(
                lat,
                lon,
                m.senderAvatarUrl,
                m.senderUsername,
                Modifier.fillMaxSize(),
                status = if (active) movement(m) else null,
                speed = if (active) m.liveSpeed else null
            )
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
            if (active && mine) TextButton(onClick = onStopLive, contentPadding = PaddingValues(0.dp)) {
                Text(
                    "Stop sharing",
                    color = Lambrk.colors.error
                )
            }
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
