package com.lambrk.android.ui.components.messages

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.util.parseInstant
import com.lambrk.android.ui.viewmodels.shared.*

private const val ALBUM_MAX = 10

private const val ALBUM_GAP_SECONDS = 120L

private fun isPhoto(m: ChatMessage) = m.type == MessageType.IMAGE && !m.isDeleted && m.attachmentUrl != null && m.replyTo == null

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
internal fun groupAlbums(messages: List<ChatMessage>): Pair<Map<String, List<ChatMessage>>, Set<String>> {
    val heads = HashMap<String, List<ChatMessage>>()
    val hidden = HashSet<String>()
    var i = 0
    while (i < messages.size) {
        if (!isPhoto(messages[i])) {
            i++; continue
        }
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
internal fun PhotoGrid(
    photos: List<ChatMessage>, onOpen: (Int) -> Unit, onLongPress: () -> Unit,
    corner: @Composable (ChatMessage, Modifier) -> Unit,
) {
    val gap = 2.dp

    @Composable
    fun Tile(index: Int, modifier: Modifier, extra: Int = 0) {
        Box(modifier.combinedClickable(onClickLabel = "Open photo", onClick = { onOpen(index) }, onLongClick = onLongPress)) {
            AsyncImage(
                photos[index].attachmentUrl,
                photos[index].fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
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
