package com.lambrk.android.ui.viewmodels.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.EmailVerification
import com.lambrk.android.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EmailPromptState(
    val codeSent: Boolean = false,
    val sentTo: String? = null,
    val email: String = "",
    val code: String = "",
    val busy: Boolean = false,
    val error: String? = null,
)

/**
 * Drives the "verify your email" sheet for a signed-in account that hasn't proved its email yet
 * (accounts from before verification existed have a few days to do it).
 */
@HiltViewModel
class EmailPromptViewModel @Inject constructor(
    private val auth: AuthRepository,
) : ViewModel() {
    val status: StateFlow<EmailVerification?> = auth.emailStatus
    private val _state = MutableStateFlow(EmailPromptState())
    val state: StateFlow<EmailPromptState> = _state.asStateFlow()

    init {
        // Learn where the account stands each time the app opens.
        viewModelScope.launch { if (auth.currentUser.value != null) auth.refreshMe() }
    }

    fun onEmail(value: String) = _state.update { it.copy(email = value.trim(), error = null) }

    fun onCode(value: String) {
        val digits = value.filter(Char::isDigit).take(6)
        _state.update { it.copy(code = digits, error = null) }
        if (digits.length == 6) confirm()
    }

    /** Emails a code to the typed address, or to the one on file. */
    fun send() {
        val s = _state.value
        val onFile = status.value?.email
        val target = if (onFile.isNullOrBlank()) s.email else null
        if (target != null && !target.contains('@')) {
            _state.update { it.copy(error = "Enter a valid email address") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            auth.requestEmailCode(target)
                .onSuccess { sent -> _state.update { it.copy(busy = false, codeSent = true, sentTo = sent.email, code = "") } }
                .onFailure { e -> _state.update { it.copy(busy = false, error = e.message) } }
        }
    }

    private fun confirm() {
        val s = _state.value
        if (s.busy || s.code.length != 6) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            auth.confirmEmailCode(s.code)
                .onFailure { e -> _state.update { it.copy(busy = false, code = "", error = e.message) } }
            // On success the status turns "verified" and the sheet goes away by itself.
        }
    }

    fun confirmNow() = confirm()

    fun changeAddress() = _state.update { it.copy(codeSent = false, code = "", error = null) }
}
