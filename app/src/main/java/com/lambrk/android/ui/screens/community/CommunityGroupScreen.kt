package com.lambrk.android.ui.screens.community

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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.community.CommunityGroupViewModel
import com.lambrk.android.ui.viewmodels.shared.*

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
                s.error?.let {
                    Text(
                        it,
                        color = c.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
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
                    color = c.muted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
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
