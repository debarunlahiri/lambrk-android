package com.lambrk.android.ui.components.stories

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.StoryAuthor
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.shared.*
import com.lambrk.android.ui.viewmodels.stories.StoryPrivacyState
import com.lambrk.android.ui.viewmodels.stories.StoryPrivacyViewModel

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
                Modifier.fillMaxWidth()
                    .selectable(s.audience == value, enabled = s.audience != null, role = Role.RadioButton) { vm.choose(value) }
                    .padding(vertical = 8.dp),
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
                Text(
                    "Only you can see this list. People aren't told when you add or remove them.",
                    color = c.muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                LazyColumn(Modifier.fillMaxSize()) {
                    items(people, key = { it.id }) { person ->
                        val on = person.id in chosen
                        Row(Modifier.animateItem().fillMaxWidth().clickable { onSet(person, !on) }
                            .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    else if (people.isEmpty()) item {
                        Text(
                            "Your followers will show here.",
                            color = c.muted,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
            }
        }
    }
}
