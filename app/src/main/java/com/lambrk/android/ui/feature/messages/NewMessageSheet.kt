package com.lambrk.android.ui.feature.messages

import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.Contact
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.presence
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NewMessageState(
    /** Most interaction first. */
    val people: List<Contact> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    /** In the order picked. */
    val selected: List<User> = emptyList(),
    val creating: Boolean = false,
    /** Conversation id of a group that was just made. */
    val createdGroupId: String? = null,
)

@HiltViewModel
class NewMessageViewModel @Inject constructor(
    private val messages: MessageRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(NewMessageState())
    val state = _state.asStateFlow()

    fun load() {
        _state.value = NewMessageState()
        viewModelScope.launch {
            messages.people()
                .onSuccess { found -> _state.update { it.copy(people = found, loading = false) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message) } }
        }
    }

    fun toggle(user: User) = _state.update { s ->
        s.copy(
            selected = if (s.selected.any { it.id == user.id }) s.selected.filterNot { it.id == user.id } else s.selected + user,
            error = null,
        )
    }

    fun createGroup() {
        val members = _state.value.selected.map { it.username }
        if (members.size < 2 || _state.value.creating) return
        viewModelScope.launch {
            _state.update { it.copy(creating = true, error = null) }
            messages.createGroup(members)
                .onSuccess { group -> _state.update { it.copy(creating = false, createdGroupId = group.conversationId) } }
                .onFailure { e -> _state.update { it.copy(creating = false, error = e.message) } }
        }
    }
}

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
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), placeholder = { Text("Search people", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                                    Text(it, color = if (user.online) c.success else c.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (checked) c.foreground else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.5.dp, if (checked) c.foreground else c.muted),
                                modifier = Modifier.size(24.dp),
                            ) {
                                if (checked) Box(contentAlignment = Alignment.Center) { Icon(Fa.Check, null, Modifier.size(12.dp), tint = c.background) }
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
