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
import com.lambrk.android.domain.model.Restriction
import com.lambrk.android.domain.repository.AuthRepository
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

/** [rows] is null while loading. */
data class RestrictionsState(val rows: List<Restriction>? = null, val error: String? = null)

@HiltViewModel
class RestrictionsViewModel @Inject constructor(
    private val users: UserRepository,
    private val auth: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(RestrictionsState())
    val state = _state.asStateFlow()

    fun load() {
        viewModelScope.launch {
            users.restrictions()
                .onSuccess { found -> _state.value = RestrictionsState(found) }
                .onFailure { e -> _state.update { it.copy(error = e.message ?: "Couldn't load") } }
        }
    }

    fun undo(row: Restriction) {
        viewModelScope.launch {
            users.restrict(row.user.id, row.kind, false)
                .onSuccess {
                    Dismissed.author(auth.currentUser.value?.id, row.user.id, false)
                    _state.update { s -> s.copy(rows = s.rows?.filterNot { it.user.id == row.user.id && it.kind == row.kind }, error = null) }
                }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
        }
    }
}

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
