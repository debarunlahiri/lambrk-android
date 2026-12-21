package com.lambrk.android.ui.screens.safety

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.components.BirthDateField
import com.lambrk.android.ui.components.MINIMUM_AGE
import com.lambrk.android.ui.components.isAdult
import com.lambrk.android.ui.viewmodels.safety.AgeViewModel

/** See and correct the date of birth on the account. */
@Composable
fun BirthDateDialog(vm: AgeViewModel, onDismiss: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Date of birth", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Private: only used to check your age.")
                if (s.canChange) {
                    BirthDateField(s.dateOfBirth, vm::choose)
                    Text(
                        s.changeUntil?.let { "You can correct it until $it." } ?: "You can correct it for 30 days after adding it.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Text(s.dateOfBirth, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "It can no longer be changed. If it's wrong, email contact@lambrk.com.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                s.note?.let { Text(it) }
            }
        },
        confirmButton = {
            if (s.canChange) {
                TextButton(
                    onClick = { if (isAdult(s.dateOfBirth)) vm.save() else confirm = true },
                    enabled = s.dateOfBirth.isNotEmpty() && !s.busy
                ) { Text("Save") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
    // A slip of the finger must not close an account.
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Check this date") },
        text = { Text("It says you are under $MINIMUM_AGE. Saving it will permanently close your account.") },
        confirmButton = { TextButton(onClick = { confirm = false; vm.save() }) { Text("It's correct") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Go back") } },
    )
}

/** Tell us about a risk to a child, whether or not it is a post or a chat. */
@Composable
fun ChildSafetyReportDialog(vm: AgeViewModel, onDismiss: () -> Unit) {
    var about by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report a child safety concern", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val done = result
                if (done != null) {
                    Text(done)
                } else {
                    Text("If a child is in immediate danger, call 112, or Childline on 1098 in India.")
                    OutlinedTextField(
                        about,
                        { about = it.take(200) },
                        label = { Text("Username or link (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        details,
                        { details = it.take(2000) },
                        label = { Text("What happened?") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (result == null) {
                TextButton(
                    onClick = { sending = true; vm.report(about, details) { result = it; sending = false } },
                    enabled = details.trim().length >= 10 && !sending,
                ) { Text("Send report") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (result == null) "Cancel" else "Close") } },
    )
}
