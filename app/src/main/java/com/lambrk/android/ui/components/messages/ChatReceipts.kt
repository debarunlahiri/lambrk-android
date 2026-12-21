package com.lambrk.android.ui.components.messages

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.parseInstant
import com.lambrk.android.ui.viewmodels.messages.ChatState
import com.lambrk.android.ui.viewmodels.shared.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Three dots rising in turn, in a bubble like a received message. */
/** The other members who have read as far as [m]. */
internal fun seenBy(s: ChatState, m: ChatMessage): List<User> {
    val sent = parseInstant(m.createdAt) ?: return emptyList()
    return s.members.filter { user -> parseInstant(s.readAt[user.id])?.let { !it.isBefore(sent) } == true }
}

/** How far a message of yours has got with one person. */
internal enum class ReceiptStatus(val label: String) { SEEN("Seen"), RECEIVED("Received"), SENT("Sent") }

internal data class Receipt(val user: User, val status: ReceiptStatus)

/** Every other member's receipt for [m], those who have seen it first. */
internal fun receipts(s: ChatState, m: ChatMessage): List<Receipt> {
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
internal fun ReceiptCard(receipts: List<Receipt>) {
    val openProfile = LocalOpenProfile.current
    val c = Lambrk.colors
    val shape = RoundedCornerShape(20.dp)
    // Outlined, so that initials avatars stay visible inside it.
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp).clip(shape).border(1.dp, c.border, shape)) {
        receipts.forEachIndexed { i, (user, status) ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = c.border)
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "View profile") { openProfile(user.username) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UserAvatar(user, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(user.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "@${user.username}",
                        color = c.muted,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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

internal fun User.firstName() = displayName.trim().substringBefore(' ').ifBlank { username }

/** "Alex is typing…", for a group's header. */
internal fun typingLine(s: ChatState): String {
    val names = s.typing.map { username -> s.members.firstOrNull { it.username == username }?.firstName() ?: username }
    return when (names.size) {
        1 -> "${names[0]} is typing…"
        2 -> "${names[0]} and ${names[1]} are typing…"
        else -> "${names.size} people are typing…"
    }
}

@Composable
internal fun TypingBubble(typists: List<Pair<String, String?>>, onProfile: (String) -> Unit) {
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
internal fun TimeLabel(createdAt: String) {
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
internal fun pauseBetween(older: ChatMessage, newer: ChatMessage): Boolean {
    val from = parseInstant(older.createdAt) ?: return false
    val to = parseInstant(newer.createdAt) ?: return false
    return day(older.createdAt) != day(newer.createdAt) || to.epochSecond - from.epochSecond >= 15 * 60
}

private fun day(raw: String?): LocalDate? = parseInstant(raw)?.atZone(ZoneId.systemDefault())?.toLocalDate()

internal fun clockTime(raw: String?): String = parseInstant(raw)
    ?.let { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()).format(it) }
    .orEmpty()
