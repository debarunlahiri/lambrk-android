package com.lambrk.android.ui.screens.messages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.presence
import com.lambrk.android.ui.viewmodels.messages.NewMessageViewModel
import com.lambrk.android.ui.viewmodels.shared.*

/** Pick who to message. One person opens a chat; two or more start a group with them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMessageSheet(
    onDismiss: () -> Unit,
    onChat: (username: String) -> Unit,
    onGroupCreated: (conversationId: String) -> Unit,
    vm: NewMessageViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val c = Lambrk.colors

    // Fresh lists and an empty selection each time the sheet opens.
    LaunchedEffect(Unit) { vm.load() }
    LaunchedEffect(s.createdGroupId) { s.createdGroupId?.let { vm.load(); onGroupCreated(it) } }

    val wanted = query.trim().removePrefix("@")
    val people = s.people.filter {
        wanted.isBlank() || it.user.username.contains(wanted, true) || it.user.displayName.contains(wanted, true)
    }
    val selectedIds = s.selected.mapTo(HashSet()) { it.id }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).navigationBarsPadding().imePadding()) {
            Text(
                "New message",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                placeholder = { Text("Search people", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            )
            if (s.selected.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    s.selected.forEach { user ->
                        InputChip(
                            selected = true,
                            onClick = { vm.toggle(user) },
                            label = { Text("@${user.username}") },
                            trailingIcon = { Text("×") },
                        )
                    }
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(vertical = 8.dp)) {
                when {
                    s.loading -> item { LoadingState() }
                    people.isEmpty() -> item {
                        Text(
                            if (query.isNotBlank()) "No one matches that search." else "Follow some people and they'll show up here.",
                            color = c.muted,
                            modifier = Modifier.padding(20.dp),
                        )
                    }

                    else -> items(people, key = { it.user.id }) { contact ->
                        val user = contact.user
                        val checked = user.id in selectedIds
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .toggleable(value = checked, role = Role.Checkbox) { vm.toggle(user) }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            UserAvatar(user, 44.dp, Modifier.onlineDot(user.online, MaterialTheme.colorScheme.surfaceContainerLow))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(user.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull("@${user.username}", contact.relation).joinToString(" · "),
                                    color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                                )
                                presence(user.online, user.lastSeenAt)?.let {
                                    Text(
                                        it,
                                        color = if (user.online) c.success else c.muted,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (checked) c.foreground else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.5.dp, if (checked) c.foreground else c.muted),
                                modifier = Modifier.size(24.dp),
                            ) {
                                if (checked) Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Fa.Check,
                                        null,
                                        Modifier.size(12.dp),
                                        tint = c.background
                                    )
                                }
                            }
                        }
                    }
                }
            }

            s.error?.let { Text(it, color = c.error, modifier = Modifier.padding(horizontal = 20.dp)) }
            Button(
                onClick = { if (s.selected.size == 1) onChat(s.selected.first().username) else vm.createGroup() },
                enabled = s.selected.isNotEmpty() && !s.creating,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().padding(20.dp).height(52.dp),
            ) {
                Text(
                    when {
                        s.selected.size > 1 -> "Create group (${s.selected.size})"
                        else -> "Chat"
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
