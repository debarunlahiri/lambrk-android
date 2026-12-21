package com.lambrk.android.ui.components.notifications

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.AppNotification
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.parseInstant
import com.lambrk.android.ui.util.timeAgo
import com.lambrk.android.ui.viewmodels.shared.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

private fun iconFor(type: String): ImageVector = when (type) {
    "COMMENT_REPLY", "POST_MENTION", "COMMENT_MENTION", "GROUP_MENTION" -> Fa.Comment
    "POST_LIKE", "COMMENT_LIKE" -> Fa.Heart
    "USER_FOLLOW", "FOLLOW_REQUEST", "FOLLOW_APPROVED" -> Fa.UserPlus
    "POST_COMMENT" -> Fa.Comment
    "GROUP_ADDED", "GROUP_RENAMED", "GROUP_ICON", "GROUP_REMOVED", "GROUP_VOTE", "GROUP_JOIN_APPROVED" -> Fa.Users
    "GROUP_JOIN_REQUEST" -> Fa.UserPlus
    "GROUP_ADMIN", "GROUP_ADMIN_REMOVED" -> Fa.Shield
    "FRIEND_REQUEST", "FRIEND_REQUEST_ACCEPTED" -> Fa.UserFriends
    "COMMUNITY_INVITE" -> Fa.Hashtag
    "MODERATOR_ACTION", "CONTENT_MODERATION" -> Fa.Shield
    else -> Fa.Bell
}

private val LIKES = setOf("POST_LIKE", "COMMENT_LIKE")

/** Notifications shown as one row: many people liking the same post or comment, otherwise just one. Newest first. */
internal data class NotifRow(val items: List<AppNotification>) {
    val head get() = items.first()
    val unread get() = items.any { !it.isRead }
    val actors get() = items.mapNotNull { it.actorUsername }.distinct()
}

internal fun rows(list: List<AppNotification>): List<NotifRow> {
    val grouped = LinkedHashMap<String, MutableList<AppNotification>>()
    list.forEach { n ->
        val key = if (n.type in LIKES) "${n.type}|${n.relatedPostId}|${n.preview}" else n.id
        grouped.getOrPut(key) { mutableListOf() }.add(n)
    }
    return grouped.values.map { NotifRow(it) }
}

internal fun sectionOf(raw: String): String {
    val then = parseInstant(raw)?.atZone(ZoneId.systemDefault())?.toLocalDate() ?: return "Earlier"
    val days = ChronoUnit.DAYS.between(then, LocalDate.now())
    return when {
        days <= 0 -> "Today"
        days < 7 -> "This week"
        days < 30 -> "This month"
        else -> "Earlier"
    }
}

/** "a, b and 3 others liked your comment: text" with the names in bold and the time muted. */
@Composable
private fun rowText(row: NotifRow): AnnotatedString {
    val c = Lambrk.colors
    val n = row.head
    val names = row.actors
    return buildAnnotatedString {
        if (row.items.size > 1 && n.type in LIKES && names.isNotEmpty()) {
            val others = names.size - 2
            val who = when {
                others > 0 -> names.take(2).joinToString(", ")
                names.size == 2 -> "${names[0]} and ${names[1]}"
                else -> names[0]
            }
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(who) }
            if (others > 0) append(" and ${if (others == 1) "1 other" else "$others others"}")
            append(" liked your ${if (n.type == "COMMENT_LIKE") "comment" else "post"}")
            n.preview?.let { append(": $it") }
        } else {
            // The message already says who did what ("name liked your post"); the heading ("New like") only repeats it.
            val text = n.message.ifBlank { n.title }
            val actor = n.actorUsername
            if (actor != null && text.startsWith(actor)) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(actor) }
                append(text.removePrefix(actor))
            } else append(text)
            n.preview?.let { append(": “$it”") }
        }
        append(" ")
        withStyle(SpanStyle(color = c.muted)) { append(timeAgo(n.createdAt)) }
    }
}

/** One row, as on Instagram: faces with what they did, the words, the post's picture; swipe left for more / delete. */
@Composable
internal fun NotificationRow(
    row: NotifRow,
    onClick: () -> Unit,
    onProfile: (String) -> Unit,
    onMarkRead: () -> Unit,
    onDelete: () -> Unit
) {
    val c = Lambrk.colors
    val n = row.head
    var moreMenu by remember { mutableStateOf(false) }
    SwipeActions(
        onClick = onClick,
        onMore = { moreMenu = true },
        onDelete = onDelete,
        menu = {
            DropdownMenu(moreMenu, { moreMenu = false }) {
                if (row.unread) DropdownMenuItem(
                    text = { Text("Mark as read") },
                    leadingIcon = { Icon(Fa.CheckDouble, null) },
                    onClick = { moreMenu = false; onMarkRead() })
                n.actorUsername?.let { actor ->
                    DropdownMenuItem(
                        text = { Text("View @$actor") },
                        leadingIcon = { Icon(Fa.User, null) },
                        onClick = { moreMenu = false; onProfile(actor) })
                }
                DropdownMenuItem(
                    text = { Text("Delete", color = c.error) },
                    leadingIcon = { Icon(Fa.Trash, null, tint = c.error) },
                    onClick = { moreMenu = false; onDelete() })
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth()
                .background(if (row.unread) c.accent.copy(alpha = 0.08f) else Color.Transparent)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Faces(row, onProfile)
            Spacer(Modifier.width(14.dp))
            Text(
                rowText(row), style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            n.imageUrl?.let {
                Spacer(Modifier.width(12.dp))
                AsyncImage(it, null, contentScale = ContentScale.Crop, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
            }
        }
    }
}

/** One face, or two overlapping when several people did it, with a badge for what they did. */
@Composable
private fun Faces(row: NotifRow, onProfile: (String) -> Unit) {
    val c = Lambrk.colors
    val n = row.head
    val actors = row.items.filter { it.actorUsername != null }.distinctBy { it.actorUsername }
    Box(Modifier.size(56.dp)) {
        when {
            actors.isEmpty() -> Box(
                Modifier.size(48.dp).align(Alignment.Center).clip(CircleShape).background(c.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(iconFor(n.type), null, tint = c.accent, modifier = Modifier.size(20.dp))
            }

            actors.size == 1 -> Avatar(
                actors[0].actorAvatarUrl, actors[0].actorUsername!!.take(2).uppercase(), 52.dp,
                Modifier.align(Alignment.Center).clip(CircleShape)
                    .clickable(onClickLabel = "View profile") { onProfile(actors[0].actorUsername!!) },
            )

            else -> {
                Avatar(
                    actors[1].actorAvatarUrl, actors[1].actorUsername!!.take(2).uppercase(), 38.dp,
                    Modifier.align(Alignment.TopStart).clip(CircleShape)
                        .clickable(onClickLabel = "View profile") { onProfile(actors[1].actorUsername!!) },
                )
                Avatar(
                    actors[0].actorAvatarUrl, actors[0].actorUsername!!.take(2).uppercase(), 42.dp,
                    Modifier.align(Alignment.BottomEnd).border(2.dp, c.background, CircleShape).clip(CircleShape)
                        .clickable(onClickLabel = "View profile") { onProfile(actors[0].actorUsername!!) },
                )
            }
        }
        if (actors.isNotEmpty()) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(22.dp)
                    .background(if (n.type in LIKES) c.error else c.accent, CircleShape)
                    .border(2.dp, c.background, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(iconFor(n.type), null, tint = if (n.type in LIKES) Color.White else c.onAccent, modifier = Modifier.size(11.dp)) }
        }
    }
}

/** Slide the row left to reveal "more" and a red delete; a tap on an opened row closes it. */
@Composable
private fun SwipeActions(
    onClick: () -> Unit,
    onMore: () -> Unit,
    onDelete: () -> Unit,
    menu: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val c = Lambrk.colors
    val reveal = with(LocalDensity.current) { 144.dp.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Row(Modifier.matchParentSize(), horizontalArrangement = Arrangement.End) {
            Box(
                Modifier.width(72.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant).clickable { onMore() },
                contentAlignment = Alignment.Center,
            ) { Icon(Fa.MoreHoriz, "More", tint = Color.White, modifier = Modifier.size(20.dp)); menu() }
            Box(
                Modifier.width(72.dp).fillMaxHeight().background(c.error).clickable { onDelete() },
                contentAlignment = Alignment.Center,
            ) { Icon(Fa.Trash, "Delete", tint = Color.White, modifier = Modifier.size(22.dp)) }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .background(c.background)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            offset.snapTo(
                                (offset.value + delta).coerceIn(
                                    -reveal,
                                    0f
                                )
                            )
                        }
                    },
                    onDragStopped = { velocity ->
                        scope.launch { offset.animateTo(if (offset.value < -reveal / 2 || velocity < -1500f) -reveal else 0f) }
                    },
                )
                .clickable { if (offset.value < -1f) scope.launch { offset.animateTo(0f) } else onClick() },
        ) { content() }
    }
}
