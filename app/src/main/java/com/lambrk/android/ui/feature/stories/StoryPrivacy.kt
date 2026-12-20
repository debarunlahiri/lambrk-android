package com.lambrk.android.ui.feature.stories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.data.repository.StoryRepository
import com.lambrk.android.domain.model.StoryAuthor
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class StoryPrivacyState(
    /** Null until read. */
    val audience: String? = null,
    val closeFriends: List<StoryAuthor> = emptyList(),
    /** My followers, to add from; null while loading. */
    val followers: List<User>? = null,
    val note: String? = null,
)

@HiltViewModel
class StoryPrivacyViewModel @Inject constructor(
    private val stories: StoryRepository,
    private val users: UserRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(StoryPrivacyState())
    val state = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            stories.privacy()
                .onSuccess { (audience, friends) -> _state.update { it.copy(audience = audience, closeFriends = friends, note = null) } }
                .onFailure { e -> _state.update { it.copy(note = e.message) } }
        }
    }

    fun choose(audience: String) {
        val before = _state.value.audience
        _state.update { it.copy(audience = audience, note = null) }
        viewModelScope.launch {
            stories.setAudience(audience).onFailure { e -> _state.update { it.copy(audience = before, note = e.message ?: "Couldn't save") } }
        }
    }

    fun loadFollowers() {
        val me = auth.currentUser.value?.id ?: return
        viewModelScope.launch {
            val found = mutableListOf<User>()
            var page = 0
            do {
                val result = users.followers(me, page++).getOrNull() ?: break
                found += result.items
                _state.update { it.copy(followers = found.toList()) }
            } while (!result.isLast && page < 10)
            _state.update { it.copy(followers = found.toList()) }
        }
    }

    fun setCloseFriend(person: StoryAuthor, on: Boolean) {
        val before = _state.value.closeFriends
        _state.update { it.copy(closeFriends = if (on) listOf(person) + before else before.filterNot { f -> f.id == person.id }) }
        viewModelScope.launch {
            stories.setCloseFriend(person.id, on).onFailure { e -> _state.update { it.copy(closeFriends = before, note = e.message ?: "Couldn't save") } }
        }
    }
}

private val AUDIENCES = listOf(
    Triple("EVERYONE", "Everyone", "Anyone who can see your profile, following or not"),
    Triple("FOLLOWERS", "Followers", "Only people who follow you"),
    Triple("MUTUALS", "Mutuals", "Only people you follow who follow you back"),
    Triple("CLOSE_FRIENDS", "Close friends", "Only the people on your list"),
)

/** Who can watch my stories, and the close friends list. */
@Composable
fun StoryPrivacySettings(vm: StoryPrivacyViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    var editing by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Who can see your stories", fontWeight = FontWeight.Bold)
        AUDIENCES.forEach { (value, title, detail) ->
            Row(
                Modifier.fillMaxWidth().selectable(s.audience == value, enabled = s.audience != null, role = Role.RadioButton) { vm.choose(value) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = s.audience == value, onClick = null)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(title)
                    Text(detail, color = c.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        TextButton(onClick = { editing = true; vm.loadFollowers() }, enabled = s.audience != null) {
            Text("Close friends (${s.closeFriends.size})")
        }
        s.note?.let { Text(it, color = c.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clickable { vm.load() }) }
    }
    if (editing) CloseFriendsDialog(s, vm::setCloseFriend) { editing = false }
}

@Composable
private fun CloseFriendsDialog(s: StoryPrivacyState, onSet: (StoryAuthor, Boolean) -> Unit, onDismiss: () -> Unit) {
    val c = Lambrk.colors
    val chosen = s.closeFriends.mapTo(HashSet()) { it.id }
    // Those already on the list first, then the other followers.
    val others = s.followers.orEmpty()
        .map { StoryAuthor(it.id, it.username, it.displayName, it.avatarUrl) }
    val people = (s.closeFriends + others).distinctBy { it.id }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = c.background) {
            Column(Modifier.systemBarsPadding()) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Fa.Back, "Back", Modifier.size(20.dp)) }
                    Text("Close friends", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text("Only you can see this list. People aren't told when you add or remove them.", color = c.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
                LazyColumn(Modifier.fillMaxSize()) {
                    items(people, key = { it.id }) { person ->
                        val on = person.id in chosen
                        Row(Modifier.animateItem().fillMaxWidth().clickable { onSet(person, !on) }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(person.avatarUrl, person.initials, 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(person.displayName, fontWeight = FontWeight.Bold)
                                Text("@${person.username}", color = c.muted, style = MaterialTheme.typography.bodySmall)
                            }
                            Checkbox(checked = on, onCheckedChange = { onSet(person, it) })
                        }
                    }
                    if (s.followers == null) item { LoadingState() }
                    else if (people.isEmpty()) item { Text("Your followers will show here.", color = c.muted, modifier = Modifier.padding(24.dp)) }
                }
            }
        }
    }
}
