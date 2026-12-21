package com.lambrk.android.ui.components.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.ChatRoute
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.messages.ChatState
import com.lambrk.android.ui.viewmodels.messages.ChatViewModel
import com.lambrk.android.ui.viewmodels.shared.*

@Composable
internal fun Composer(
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
                UserRow(
                    user.copy(bio = null),
                    onClick = {
                        val cursor = field.selection.start
                        val start = cursor - wanted!!.length - 1
                        val name = "@${user.username} "
                        val text = field.text.replaceRange(start, cursor, name)
                        field = TextFieldValue(text, TextRange(start + name.length))
                        onDraft(text)
                    }
                )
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
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            placeholder = { Text("Message", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            maxLines = 5,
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
internal fun boldMentions(text: String, onClick: ((String) -> Unit)? = null): AnnotatedString = buildAnnotatedString {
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
internal fun MentionActions(username: String, s: ChatState, nav: AppNavigator, vm: ChatViewModel, onDismiss: () -> Unit) {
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
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 20.dp)
        ) {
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
        ConfirmDialog(
            "Remove ${member.displayName}?",
            "They won't get this group's messages any more.",
            "Remove",
            { act { vm.removeMember(member.id) } },
            { removing = false })
    }
}

/** An "@" at the start or after a space, and what has been typed of the name so far. */
private val MENTION = Regex("""(?<![A-Za-z0-9_])@([\p{L}0-9_]*)$""")

/** What's being answered or edited, above the text field. */
@Composable
internal fun ContextBanner(title: String, text: String, onCancel: () -> Unit, picture: String? = null) {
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
        if (picture != null) AsyncImage(
            picture,
            null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.padding(start = 8.dp).size(40.dp).clip(RoundedCornerShape(8.dp))
        )
        IconButton(onClick = onCancel) { Icon(Fa.Close, "Cancel", Modifier.size(14.dp)) }
    }
}
