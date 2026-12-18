package com.lambrk.android.ui.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.EmailVerification
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerifyEmailPrompt(userId: String, vm: EmailPromptViewModel = hiltViewModel()) {
    val status by vm.status.collectAsStateWithLifecycle()
    val s by vm.state.collectAsStateWithLifecycle()
    var later by rememberSaveable(userId) { mutableStateOf(false) }
    val current = status ?: return
    if (current.verified || later) return

    ModalBottomSheet(
        onDismissRequest = { later = true },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Verify your email", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            val days = current.daysLeft
            Text(
                if (days != null && days > 0) {
                    "You have $days ${if (days == 1) "day" else "days"} left. After that you won't be able to sign in until your email is verified."
                } else "Confirm your email to keep using your account.",
                style = MaterialTheme.typography.bodyMedium,
                color = Lambrk.colors.muted,
            )

            if (!s.codeSent) {
                if (current.email.isNullOrBlank()) {
                    OutlinedTextField(
                        value = s.email,
                        onValueChange = vm::onEmail,
                        label = { Text("Email") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.send() }),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text("We'll send a code to ${current.email}.", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Text("We sent a code to ${s.sentTo ?: current.email}.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = s.code,
                    onValueChange = vm::onCode,
                    label = { Text("6-digit code") },
                    singleLine = true,
                    isError = s.error != null,
                    textStyle = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 8.sp, textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { vm.confirmNow() }),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            s.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            Button(
                onClick = { if (s.codeSent) vm.confirmNow() else vm.send() },
                enabled = !s.busy && (if (s.codeSent) s.code.length == 6 else current.email != null || s.email.isNotBlank()),
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (s.busy) CircularProgressIndicator(Modifier.padding(2.dp), strokeWidth = 2.dp)
                else Text(if (s.codeSent) "Verify" else "Send code")
            }
            if (s.codeSent) {
                TextButton(onClick = vm::send, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) { Text("Send a new code") }
            }
            TextButton(onClick = { later = true }, modifier = Modifier.fillMaxWidth()) { Text("Later") }
        }
    }
}
