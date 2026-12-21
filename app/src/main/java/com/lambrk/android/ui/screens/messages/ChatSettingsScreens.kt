package com.lambrk.android.ui.screens.messages

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.Community
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.loopmix.ReportReasons
import com.lambrk.android.ui.components.messages.SheetRow
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.messages.ChatViewModel
import com.lambrk.android.ui.viewmodels.messages.GroupCommunityViewModel
import com.lambrk.android.ui.viewmodels.shared.*

@Composable
internal fun ChatRenameScreen(nav: AppNavigator, vm: ChatViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(s.title) }
    Scaffold(topBar = { LambrkTopBar("Group name", onBack = nav::back) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(16.dp)) {
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(80) }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(16.dp))
            AccentButton(
                "Save", { if (name.trim() != s.title) vm.rename(name); nav.back() },
                Modifier.fillMaxWidth(), enabled = name.isNotBlank() && !s.savingGroup,
            )
        }
    }
}

/** The communities the user is admin of, to list the group in one of them. */
@Composable
internal fun ChatCommunityScreen(nav: AppNavigator, vm: ChatViewModel, picker: GroupCommunityViewModel = hiltViewModel()) {
    val found by picker.state.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<Community?>(null) }
    LaunchedEffect(Unit) { picker.load() }

    Scaffold(topBar = { LambrkTopBar("Add to a community", onBack = nav::back) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            val communities = found.communities
            when {
                found.error != null -> item { ErrorState(found.error!!, picker::load) }
                communities == null -> item { LoadingState() }
                communities.isEmpty() -> item {
                    Text(
                        "You can add this group to a community you created. Create one first.",
                        color = Lambrk.colors.muted,
                        modifier = Modifier.padding(20.dp)
                    )
                }

                else -> items(communities, key = { it.id }) { community ->
                    CommunityRow(community, onClick = { chosen = community })
                }
            }
        }
    }
    chosen?.let { community ->
        ConfirmDialog(
            "Add to c/${community.name}?",
            "Everyone who has joined c/${community.name} will see this group there and can ask to join it.",
            "Add",
            // Any problem is reported on the page we go back to.
            { vm.setCommunity(community.id); nav.back() }, { chosen = null }, destructive = false,
        )
    }
}

@Composable
internal fun ChatReportScreen(nav: AppNavigator, vm: ChatViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<String?>(null) }
    var exit by remember { mutableStateOf(false) }
    var blockGroup by remember { mutableStateOf(false) }
    CollectEvents(vm.events, nav)
    // Leaving along with the report closes the chat too.
    LaunchedEffect(s.left) { if (s.left) nav.controller.popBackStack<ChatRoute>(inclusive = true) }

    Scaffold(topBar = { LambrkTopBar(if (s.isGroup) "Report group" else "Report chat", onBack = nav::back) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            Text(
                "Why are you reporting this? Your report is anonymous. A child safety report from an encrypted chat also sends us its latest messages so we can act. If someone is in immediate danger, call local emergency services.",
                color = Lambrk.colors.muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp),
            )
            ReportReasons.forEach { reason -> SheetRow(Fa.Shield, reason) { chosen = reason } }
        }
    }
    chosen?.let { reason ->
        val group = s.isGroup
        AlertDialog(
            onDismissRequest = { chosen = null },
            title = { Text(if (group) "Report this group?" else "Report @${s.title}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (group) "The latest messages from this group are sent to Lambrk for review. No one in the group is told." else "The latest messages are sent to Lambrk for review. They aren't told.")
                    if (group) {
                        CheckRow("Block group", "Nobody can add you to it again", blockGroup) { blockGroup = it }
                        // Blocking a group means leaving it.
                        CheckRow("Leave group and delete chat", null, exit || blockGroup, enabled = !blockGroup) { exit = it }
                    } else CheckRow("Block and delete chat", null, exit) { exit = it }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        chosen = null
                        val block = if (group) blockGroup else exit
                        vm.report(reason, exit = group && exit, block = block)
                        // Leaving or blocking closes this page itself, once the report has gone through.
                        if (!exit && !block) nav.back()
                    }
                ) { Text(if (if (group) blockGroup else exit) "Report and block" else "Report", color = Lambrk.colors.error) }
            },
            dismissButton = { TextButton(onClick = { chosen = null }) { Text("Cancel") } },
        )
    }
}

/** A tick box with its words; a tap anywhere on the line ticks it. */
@Composable
private fun CheckRow(label: String, detail: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label)
            if (detail != null) Text(detail, color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
