package com.lambrk.android.ui.viewmodels.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.Restriction
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
                    _state.update { s ->
                        s.copy(
                            rows = s.rows?.filterNot { it.user.id == row.user.id && it.kind == row.kind },
                            error = null
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(error = e.message) } }
        }
    }
}
