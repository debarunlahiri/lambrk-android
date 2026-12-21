package com.lambrk.android.ui.components.messages

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.fileSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A photo, video, GIF or document picked for a chat, with what will be written under it. */
data class Attachment(val uri: Uri, val mime: String, val name: String, val size: Long, val caption: String = "")

/** An attachment on its way; [progress] runs from 0 to 1. */
data class Outgoing(val key: Int, val file: Attachment, val progress: Float = 0f)

private val Attachment.isImage get() = mime.startsWith("image/")
private val Attachment.isVideo get() = mime.startsWith("video/")

/** Still photos sent together are shown as one album. */
val Attachment.isAlbumPhoto get() = isImage && mime != "image/gif"

private const val MAX_CAPTION = 1000

private fun describe(context: Context, uri: Uri): Attachment {
    var name = uri.lastPathSegment ?: "file"
    var size = -1L
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getString(0)?.let { name = it }
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
    }
    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: "application/octet-stream"
    return Attachment(uri, mime, name, size)
}

/** A still of a video, or null until it is read. */
@Composable
private fun rememberFrame(uri: Uri): ImageBitmap? {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val reader = MediaMetadataRetriever()
                try {
                    reader.setDataSource(context, uri)
                    val frame = if (Build.VERSION.SDK_INT >= 27) {
                        reader.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 512, 512)
                    } else reader.getFrameAtTime(0)
                    frame?.asImageBitmap()
                } finally {
                    reader.release()
                }
            }.getOrNull()
        }
    }.value
}

/** A small square picture of an attachment: the photo, a video's first frame, or a document icon. */
@Composable
private fun Thumbnail(file: Attachment, modifier: Modifier) {
    Box(modifier.background(Color.Gray.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
        when {
            file.isImage -> AsyncImage(file.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            file.isVideo -> rememberFrame(file.uri)?.let {
                Image(
                    it,
                    null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }

            else -> Icon(Fa.Folder, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * Shown between picking and sending: each file full size, with a caption of its own. Nothing is uploaded until
 * Send is pressed.
 */
@Composable
internal fun AttachmentPreview(
    uris: List<Uri>,
    sendingTo: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSend: (List<Attachment>) -> Unit
) {
    val context = LocalContext.current
    val files by produceState<List<Attachment>?>(null, uris) { value = withContext(Dispatchers.IO) { uris.map { describe(context, it) } } }
    var captions by rememberSaveable(uris.map { it.toString() }) { mutableStateOf(ArrayList(uris.map { "" })) }
    var removed by rememberSaveable(uris.map { it.toString() }) { mutableStateOf(ArrayList<Int>()) }
    // Positions in [uris] of what is still going to be sent.
    val kept = uris.indices.filter { it !in removed }
    val pager = rememberPagerState { kept.size }
    val scope = rememberCoroutineScope()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Fa.Close, "Cancel", tint = Color.White) }
                Text(
                    "Send to $sendingTo",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (kept.size > 1) Text(
                    "${pager.currentPage + 1}/${kept.size}",
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
            val ready = files
            if (ready == null) {
                Box(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator(color = Color.White) }
                return@Column
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { kept[it] }) { page ->
                FullPreview(ready[kept[page]], active = page == pager.currentPage)
            }
            val at = kept.getOrNull(pager.currentPage) ?: return@Column
            if (kept.size > 1) {
                LazyRow(
                    Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(kept) { page, index ->
                        val shape = RoundedCornerShape(10.dp)
                        Box(Modifier.size(56.dp).clip(shape).clickable { scope.launch { pager.animateScrollToPage(page) } }) {
                            Thumbnail(ready[index], Modifier.matchParentSize())
                            if (index == at) Box(Modifier.matchParentSize().border(2.dp, Color.White, shape))
                        }
                    }
                }
                TextButton(onClick = { removed = ArrayList(removed + at) }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Remove this one", color = Color.White.copy(alpha = 0.8f))
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.Bottom) {
                OutlinedTextField(
                    value = captions[at],
                    onValueChange = { text -> captions = ArrayList(captions).also { it[at] = text.take(MAX_CAPTION) } },
                    placeholder = { Text("Add a caption...", color = Color.White.copy(alpha = 0.6f)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = Color.White,
                        focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                    ),
                )
                Spacer(Modifier.width(10.dp))
                FilledIconButton(
                    onClick = { onSend(kept.map { ready[it].copy(caption = captions[it]) }) },
                    enabled = !busy,
                    modifier = Modifier.size(52.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color.Black),
                ) { Icon(Fa.Send, "Send", Modifier.size(20.dp)) }
            }
            if (busy) Text(
                "Wait for the current upload to finish",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun FullPreview(file: Attachment, active: Boolean) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            file.isImage -> AsyncImage(file.uri, file.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            file.isVideo -> if (active) VideoPreview(file.uri) else Thumbnail(file, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            else -> Column(
                Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Fa.Folder, null, tint = Color.White, modifier = Modifier.size(64.dp))
                Text(file.name, color = Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
                if (file.size >= 0) Text(
                    fileSize(file.size),
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

/** The picked video, paused until played. */
@Composable
private fun VideoPreview(uri: Uri) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply { setMediaItem(MediaItem.fromUri(uri)); prepare() }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(factory = { PlayerView(it) }, update = { it.player = player }, modifier = Modifier.fillMaxSize())
}

/** A ring that fills as [progress] goes from 0 to 1, with the percentage inside. */
@Composable
internal fun ProgressRing(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.size(56.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { progress },
            modifier = Modifier.size(48.dp),
            color = Color.White,
            trackColor = Color.White.copy(alpha = 0.25f),
            strokeWidth = 3.dp
        )
        Text("${(progress * 100).toInt()}%", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

/**
 * Files still uploading, where their messages will appear: several photos as one grid with one percentage
 * for all of them, anything else one bubble each.
 */
@Composable
internal fun OutgoingBubbles(outgoing: List<Outgoing>) {
    val c = Lambrk.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (outgoing.size > 1 && outgoing.all { it.file.isAlbumPhoto }) {
            val overall = outgoing.sumOf { it.progress.toDouble() }.toFloat() / outgoing.size
            Box(Modifier.width(250.dp).clip(shape), contentAlignment = Alignment.Center) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    outgoing.take(4).chunked(2).forEachIndexed { row, pair ->
                        Row(Modifier.fillMaxWidth().height(124.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            pair.forEachIndexed { i, item ->
                                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                    Thumbnail(item.file, Modifier.matchParentSize())
                                    if (row * 2 + i == 3 && outgoing.size > 4) {
                                        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f)))
                                        Text(
                                            "+${outgoing.size - 4}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                ProgressRing(overall)
            }
        } else {
            outgoing.forEach { item ->
                Column(Modifier.width(250.dp).clip(shape).background(c.surface)) {
                    if (item.file.isImage || item.file.isVideo) {
                        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f), contentAlignment = Alignment.Center) {
                            Thumbnail(item.file, Modifier.matchParentSize())
                            ProgressRing(item.progress)
                        }
                    } else {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            ProgressRing(item.progress)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                item.file.name,
                                color = c.foreground,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    if (item.file.caption.isNotBlank()) {
                        Text(
                            item.file.caption,
                            color = c.foreground,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }
        }
    }
}
