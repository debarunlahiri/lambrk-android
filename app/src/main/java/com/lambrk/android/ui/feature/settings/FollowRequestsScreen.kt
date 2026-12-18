package com.lambrk.android.ui.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** [people] is null while loading. */
data class FollowRequestsState(val people: List<User>? = null, val error: String? = null, val busy: String? = null)

@HiltViewModel
class FollowRequestsViewModel @Inject constructor(
    private val users: UserRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(FollowRequestsState())
    val state = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(error = null) }
            users.followRequests()
                .onSuccess { found -> _state.update { it.copy(people = found) } }
                .onFailure { e -> _state.update { it.copy(error = e.message ?: "Couldn't load requests") } }
        }
    }

    fun answer(userId: String, approve: Boolean) {
        if (_state.value.busy != null) return
        viewModelScope.launch {
            _state.update { it.copy(busy = userId, error = null) }
            users.answerFollowRequest(userId, approve)
                .onSuccess { _state.update { s -> s.copy(busy = null, people = s.people?.filterNot { it.id == userId }) } }
                .onFailure { e -> _state.update { it.copy(busy = null, error = e.message) } }
        }
    }
}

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
                        Row(Modifier.fillMaxWidth().padding(start = 72.dp, end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { vm.answer(user.id, true) }, enabled = s.busy == null, modifier = Modifier.weight(1f)) { Text("Approve") }
                            OutlinedButton(onClick = { vm.answer(user.id, false) }, enabled = s.busy == null, modifier = Modifier.weight(1f)) { Text("Decline") }
                        }
                        HorizontalDivider(color = c.border)
                    }
                }
            }
        }
    }
}
