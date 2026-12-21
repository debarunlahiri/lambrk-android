package com.lambrk.android.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.lambrk.android.core.update.AppUpdate
import com.lambrk.android.core.update.AppUpdates

/** A required update can't be put off: the dialog stays until the app is updated. */
@Composable
fun UpdateDialog(update: AppUpdate, onLater: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = { if (!update.required) onLater() },
        title = { Text(if (update.required) "Update required" else "Update available") },
        text = {
            val lead = if (update.required) "Update to version ${update.versionName} to keep using Lambrk."
            else "Lambrk ${update.versionName} is ready."
            Text(listOf(lead, update.notes).filter { it.isNotBlank() }.joinToString("\n\n"))
        },
        confirmButton = { TextButton(onClick = { AppUpdates.open(context, update.url) }) { Text("Update") } },
        dismissButton = if (update.required) null else {
            { TextButton(onClick = onLater) { Text("Later") } }
        },
    )
}
