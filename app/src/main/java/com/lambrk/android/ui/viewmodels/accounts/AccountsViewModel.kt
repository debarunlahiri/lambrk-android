package com.lambrk.android.ui.viewmodels.accounts

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.upload.UploadManager
import com.lambrk.android.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SwitchState(
    /** Account being signed in to right now. */
    val switchingId: String? = null,
    val error: String? = null,
    val done: Boolean = false,
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val auth: AuthRepository,
    uploads: UploadManager,
) : ViewModel() {
    val currentUser = auth.currentUser
    val accounts = auth.savedAccounts
    val savePrompt = auth.savePrompt.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    /** Uploads go out as the active account, so switching waits for them. */
    val uploads = uploads.active

    private val _state = MutableStateFlow(SwitchState())
    val state = _state.asStateFlow()

    fun switchTo(userId: String) {
        if (_state.value.switchingId != null) return
        _state.value = SwitchState(switchingId = userId)
        viewModelScope.launch {
            auth.switchAccount(userId)
                .onSuccess { _state.value = SwitchState(done = true) }
                .onFailure { e -> _state.value = SwitchState(error = e.message) }
        }
    }

    fun saveCurrent() = auth.saveCurrentAccount()
    fun declineSave() = auth.declineSaveAccount()
    fun remove(userId: String) {
        viewModelScope.launch { auth.removeAccount(userId) }
    }

    fun reset() = _state.update { SwitchState() }
}
