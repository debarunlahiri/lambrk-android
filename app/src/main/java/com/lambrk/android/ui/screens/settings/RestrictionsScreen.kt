package com.lambrk.android.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.settings.RestrictionsViewModel
import com.lambrk.android.ui.viewmodels.shared.*

/** Everyone hidden, muted, restricted or blocked, each with a way back. */
@Composable
fun RestrictionsScreen(nav: AppNavigator, vm: RestrictionsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    LaunchedEffect(Unit) { vm.load() }

    Scaffold(topBar = { LambrkTopBar("Limited accounts", onBack = nav::back) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            s.error?.let { error -> item { Text(error, color = c.error, modifier = Modifier.padding(16.dp)) } }
            val rows = s.rows
            when {
                rows == null -> if (s.error == null) item { LoadingState() }
                rows.isEmpty() -> item { Text("You haven't limited anyone.", color = c.muted, modifier = Modifier.padding(20.dp)) }
                else -> items(rows, key = { it.kind + it.user.id }) { row ->
                    val (now, undo) = when (row.kind) {
                        "block" -> "Blocked" to "Unblock"
                        "mute" -> "Muted" to "Unmute"
                        "restrict" -> "Restricted" to "Unrestrict"
                        else -> "Posts hidden" to "Show"
                    }
                    UserRow(row.user.copy(bio = null), onClick = { nav.user(row.user.username) }, status = now) {
                        TextButton(onClick = { vm.undo(row) }) { Text(undo) }
                    }
                }
            }
        }
    }
}
