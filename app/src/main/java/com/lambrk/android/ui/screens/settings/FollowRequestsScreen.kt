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
import com.lambrk.android.ui.viewmodels.settings.FollowRequestsViewModel
import com.lambrk.android.ui.viewmodels.shared.*

/** People asking to follow a private account. */
@Composable
fun FollowRequestsScreen(nav: AppNavigator, vm: FollowRequestsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    LaunchedEffect(Unit) { vm.load() }

    Scaffold(topBar = { LambrkTopBar("Follow requests", onBack = nav::back) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            s.error?.let { error -> item { Text(error, color = c.error, modifier = Modifier.padding(16.dp)) } }
            val people = s.people
            when {
                people == null -> if (s.error == null) item { LoadingState() }
                people.isEmpty() -> item { Text("No one is waiting.", color = c.muted, modifier = Modifier.padding(20.dp)) }
                else -> items(people, key = { it.id }) { user ->
                    Column {
                        UserRow(user.copy(bio = null), onClick = { nav.user(user.username) })
                        Row(
                            Modifier.fillMaxWidth().padding(start = 72.dp, end = 16.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(onClick = { vm.answer(user.id, true) }, enabled = s.busy == null, modifier = Modifier.weight(1f)) {
                                Text(
                                    "Approve"
                                )
                            }
                            OutlinedButton(
                                onClick = { vm.answer(user.id, false) },
                                enabled = s.busy == null,
                                modifier = Modifier.weight(1f)
                            ) { Text("Decline") }
                        }
                        HorizontalDivider(color = c.border)
                    }
                }
            }
        }
    }
}
