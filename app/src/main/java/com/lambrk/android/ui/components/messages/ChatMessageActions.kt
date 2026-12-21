package com.lambrk.android.ui.components.messages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.shared.*

// ─── Reply and actions ───

private val REACTIONS = listOf("❤️", "👍", "😂", "😮", "😢", "🙏")

private fun copyable(m: ChatMessage) = !m.isDeleted && (m.type == MessageType.TEXT || m.type == MessageType.LOCATION)

internal fun copyMessage(context: Context, m: ChatMessage) {
    val text = if (m.type == MessageType.LOCATION) "https://maps.google.com/?q=${m.latitude},${m.longitude}" else m.content
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Message", text))
    // Android 13 and newer shows its own confirmation.
    if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

/** Long-press menu. Your own messages can be edited and removed for everyone; others' can be reacted to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageActions(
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
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 20.dp)
        ) {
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
            if (downloads.isNotEmpty()) SheetRow(
                Fa.Download,
                if (downloads.size > 1) "Download all (${downloads.size})" else "Download"
            ) { act { onDownload(downloads) } }
            if (!m.isDeleted) SheetRow(Fa.ForwardArrow, "Forward") { act(onForward) }
            if (!m.isDeleted) SheetRow(Fa.Check, "Select") { act(onSelect) }
            SheetRow(Fa.Trash, if (mine) "Delete for me" else "Delete", tint = c.error) { act(onDeleteForMe) }
            if (mine && !m.isDeleted) SheetRow(Fa.TrashSolid, "Delete for everyone", tint = c.error) { act(onDeleteForEveryone) }
        }
    }
}

internal const val MAX_FORWARD = 30

/** The round tick beside each message while picking some to forward. */
@Composable
internal fun SelectionMark(ticked: Boolean) {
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
