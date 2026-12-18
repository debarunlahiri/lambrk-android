package com.lambrk.android.ui.feature.community

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.domain.model.Contact
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.CommunityGroupRoute
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CommunityGroupState(
    val title: String,
    val people: List<Contact> = emptyList(),
    val loading: Boolean = true,
    /** Usernames picked to start the group with. */
    val selected: Set<String> = emptySet(),
    val creating: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
)

@HiltViewModel
class CommunityGroupViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val messages: MessageRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<CommunityGroupRoute>()
    private val _state = MutableStateFlow(CommunityGroupState(route.title.take(80)))
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            messages.people()
                .onSuccess { found -> _state.update { it.copy(people = found, loading = false) } }
                // The group can still be made without anyone picked.
                .onFailure { _state.update { it.copy(loading = false) } }
        }
    }

    fun rename(title: String) = _state.update { it.copy(title = title.take(80), error = null) }

    fun toggle(username: String) = _state.update {
        it.copy(selected = if (username in it.selected) it.selected - username else it.selected + username, error = null)
    }

    fun create() {
        val s = _state.value
        if (s.title.isBlank() || s.creating) return
        viewModelScope.launch {
            _state.update { it.copy(creating = true, error = null) }
            messages.createGroup(s.selected.toList(), s.title.trim(), route.communityId)
                .onSuccess { _state.update { it.copy(creating = false, done = true) } }
                .onFailure { e -> _state.update { it.copy(creating = false, error = e.message) } }
        }
    }
}

/** The step after creating a community: name its group chat and, if wanted, start it with some people. */
@Composable
fun CommunityGroupScreen(nav: AppNavigator, vm: CommunityGroupViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    LaunchedEffect(s.done) { if (s.done) nav.back() }

    Scaffold(
        topBar = { LambrkTopBar("Group chat", onBack = nav::back) },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                s.error?.let { Text(it, color = c.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp)) }
                Button(
                    onClick = vm::create, enabled = s.title.isNotBlank() && !s.creating, shape = CircleShape,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Create group chat", fontWeight = FontWeight.SemiBold) }
                TextButton(onClick = nav::back, enabled = !s.creating, modifier = Modifier.fillMaxWidth()) { Text("Skip for now") }
            }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            item {
                OutlinedTextField(
                    value = s.title, onValueChange = vm::rename, label = { Text("Group name") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(16.dp),
                )
            }
            item {
                Text(
                    "Add people now, or let the community's members ask to join.",
                    color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (s.loading) item { LoadingState() }
            items(s.people, key = { it.user.id }) { contact ->
                val user = contact.user
                UserRow(user.copy(bio = null), onClick = { vm.toggle(user.username) }) {
                    Checkbox(checked = user.username in s.selected, onCheckedChange = { vm.toggle(user.username) })
                }
            }
        }
    }
}
