package com.lambrk.android.ui.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.common.AppException
import com.lambrk.android.domain.model.AccountSetup
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Result of a finished sign-in; [needsSetup] is true for a brand-new account. */
data class AuthDone(val needsSetup: Boolean)

/** Live state of the username typed on the sign-up form. */
sealed interface UsernameStatus {
    data object Idle : UsernameStatus
    data object Checking : UsernameStatus
    data object Available : UsernameStatus
    data class Unavailable(val message: String, val suggestion: String? = null) : UsernameStatus
}

/** The "enter the code we emailed you" step, shown in place of the forms. */
data class VerifyUi(
    /** Username or email to send to the server along with the code. */
    val identifier: String,
    /** Masked address the code went to; null when the account has none and one must be added first. */
    val email: String?,
    val code: String = "",
    val newEmail: String = "",
    val busy: Boolean = false,
    /** Seconds until another code may be asked for. */
    val resendIn: Int = 0,
    val info: String? = null,
    val error: String? = null,
    /** Set after a code for an old account was accepted: sign in again with the password. */
    val verified: Boolean = false,
)

data class AuthUiState(
    val username: String = "",
    val password: String = "",
    val regEmail: String = "",
    val regPassword: String = "",
    val verify: VerifyUi? = null,
    /** Sign-up step 1 (about you) and step 2 (username). */
    val step: Int = 0,
    val name: String = "",
    val bio: String = "",
    val regUsername: String = "",
    val usernameStatus: UsernameStatus = UsernameStatus.Idle,
    val loading: Boolean = false,
    val googleLoading: Boolean = false,
    val error: String? = null,
    val fieldErrors: Map<String, String> = emptyMap(),
    val done: AuthDone? = null,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    fun onUsername(value: String) = _state.update { it.copy(username = value, error = null) }

    fun onPassword(value: String) = _state.update { it.copy(password = value, error = null) }

    fun clearError() = _state.update { it.copy(error = null, fieldErrors = emptyMap()) }

    fun login() {
        val s = _state.value
        if (s.username.isBlank() || s.password.isBlank()) {
            _state.update { it.copy(error = "Enter your email or username, and your password") }
            return
        }
        submit { authRepository.login(s.username.trim(), s.password) }
    }

    fun onName(value: String) = _state.update { it.copy(name = value.take(50), error = null) }

    fun onBio(value: String) = _state.update { it.copy(bio = value.take(160), error = null) }

    /** Step 1 -> 2: needs a name; the username is pre-filled from it and checked right away. */
    fun nextStep() {
        val s = _state.value
        if (s.name.isBlank()) {
            _state.update { it.copy(error = "Tell us your name to continue") }
            return
        }
        _state.update { it.copy(step = 1, error = null) }
        if (s.regUsername.isBlank()) onRegUsername(suggestFrom(s.name)) else onRegUsername(s.regUsername)
    }

    fun previousStep() {
        checkJob?.cancel()
        _state.update { it.copy(step = 0, error = null) }
    }

    /** Checks the username on the server after a short pause in typing. */
    fun onRegUsername(value: String) {
        val v = value.trim().take(30)
        checkJob?.cancel()
        if (v.isEmpty()) {
            _state.update { it.copy(regUsername = v, usernameStatus = UsernameStatus.Idle, error = null) }
            return
        }
        if (!USERNAME.matches(v)) {
            _state.update { it.copy(regUsername = v, error = null, usernameStatus = UsernameStatus.Unavailable("Use 3-30 letters, numbers or underscores")) }
            return
        }
        _state.update { it.copy(regUsername = v, usernameStatus = UsernameStatus.Checking, error = null) }
        checkJob = viewModelScope.launch {
            delay(400)
            authRepository.checkUsername(v)
                .onSuccess { r ->
                    if (_state.value.regUsername != v) return@onSuccess
                    _state.update {
                        it.copy(usernameStatus = if (r.available) UsernameStatus.Available else UsernameStatus.Unavailable(r.message ?: "That username is already taken", r.suggestion))
                    }
                }
                .onFailure { e ->
                    if (_state.value.regUsername == v) _state.update { it.copy(usernameStatus = UsernameStatus.Idle, error = e.message) }
                }
        }
    }

    fun onRegEmail(value: String) = _state.update { it.copy(regEmail = value.trim().take(254), error = null) }

    fun onRegPassword(value: String) = _state.update { it.copy(regPassword = value, error = null) }

    /** Creates the account; the server emails a code and the verify step takes over. */
    fun register() {
        val s = _state.value
        if (s.usernameStatus != UsernameStatus.Available) return
        val error = when {
            !EMAIL.matches(s.regEmail) -> "Enter a valid email address"
            s.regPassword.length < 8 -> "Password must be at least 8 characters"
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(error = error) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null, fieldErrors = emptyMap()) }
            authRepository.register(s.regUsername, s.regEmail, s.regPassword, s.name.trim())
                .onSuccess { sent ->
                    _state.update {
                        it.copy(loading = false, verify = VerifyUi(s.regUsername, sent.email, resendIn = sent.resendInSeconds))
                    }
                    countDown()
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            loading = false,
                            // A username taken between the check and the submit.
                            usernameStatus = if (e.message?.contains("username", ignoreCase = true) == true && e.message?.contains("taken", ignoreCase = true) == true) {
                                UsernameStatus.Unavailable(e.message ?: "That username is already taken")
                            } else it.usernameStatus,
                            error = e.message,
                        )
                    }
                }
        }
    }

    // ─── Verify step ───

    fun onCode(value: String) {
        val digits = value.filter(Char::isDigit).take(6)
        _state.update { s -> s.verify?.let { s.copy(verify = it.copy(code = digits, error = null)) } ?: s }
        if (digits.length == 6) verifyCode()
    }

    fun onNewEmail(value: String) = _state.update { s -> s.verify?.let { s.copy(verify = it.copy(newEmail = value.trim(), error = null)) } ?: s }

    private fun patchVerify(change: (VerifyUi) -> VerifyUi) = _state.update { s -> s.verify?.let { s.copy(verify = change(it)) } ?: s }

    fun verifyCode() {
        val v = _state.value.verify ?: return
        if (v.busy || v.code.length != 6) return
        viewModelScope.launch {
            patchVerify { it.copy(busy = true, error = null) }
            authRepository.verifyEmail(v.identifier, v.code)
                .onSuccess { signedIn ->
                    if (signedIn) {
                        _state.update { it.copy(done = AuthDone(needsSetup = false)) }
                    } else {
                        // An existing account: the code proved the email, the password signs it in.
                        patchVerify { it.copy(busy = false, verified = true, info = "Email verified. Sign in to continue.") }
                    }
                }
                .onFailure { e -> patchVerify { it.copy(busy = false, code = "", error = e.message) } }
        }
    }

    /** Asks for another code, or, for an account with no email yet, sends the first one to the address typed. */
    fun sendCode() {
        val s = _state.value
        val v = s.verify ?: return
        if (v.busy || v.resendIn > 0) return
        viewModelScope.launch {
            patchVerify { it.copy(busy = true, error = null, info = null) }
            val result = if (v.email == null) {
                if (!EMAIL.matches(v.newEmail)) {
                    patchVerify { it.copy(busy = false, error = "Enter a valid email address") }
                    return@launch
                }
                authRepository.addEmail(v.identifier, s.password, v.newEmail)
            } else authRepository.resendCode(v.identifier)
            result
                .onSuccess { sent ->
                    patchVerify { it.copy(busy = false, email = sent.email ?: it.email, code = "", resendIn = sent.resendInSeconds, info = "We sent a new code.") }
                    countDown()
                }
                .onFailure { e ->
                    val wait = (e as? AppException)?.extras?.get("retryAfterSeconds")?.toIntOrNull() ?: 0
                    patchVerify { it.copy(busy = false, error = e.message, resendIn = maxOf(it.resendIn, wait)) }
                    if (wait > 0) countDown()
                }
        }
    }

    /** Back to the forms. */
    fun leaveVerify() {
        timerJob?.cancel()
        _state.update { it.copy(verify = null, error = null) }
    }

    private var timerJob: Job? = null

    private fun countDown() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                val left = _state.value.verify?.resendIn ?: break
                if (left <= 0) break
                patchVerify { it.copy(resendIn = it.resendIn - 1) }
            }
        }
    }

    private var checkJob: Job? = null

    /** "Debarun Lahiri" -> "debarun_lahiri" (at least 3 characters). */
    private fun suggestFrom(name: String): String {
        val base = name.trim().lowercase().replace(Regex("\\s+"), "_").replace(Regex("[^a-z0-9_]"), "").trim('_').take(24)
        return if (base.length >= 3) base else (base + "user").take(24)
    }

    fun onGoogleStarted() = _state.update { it.copy(googleLoading = true, error = null) }

    fun onGoogleResult(result: GoogleSignInResult) {
        when (result) {
            is GoogleSignInResult.Success -> submit(google = true) { authRepository.signInWithGoogle(result.idToken) }
            is GoogleSignInResult.Failure -> _state.update { it.copy(googleLoading = false, error = result.message) }
            GoogleSignInResult.Cancelled -> _state.update { it.copy(googleLoading = false) }
        }
    }

    /** Called once the UI has reacted to [AuthUiState.done]. */
    fun consumeDone() {
        _state.value = AuthUiState()
    }

    private fun submit(google: Boolean = false, call: suspend () -> Result<User>) {
        viewModelScope.launch {
            _state.update { it.copy(loading = !google, googleLoading = google, error = null, fieldErrors = emptyMap()) }
            call()
                .onSuccess {
                    val setup = authRepository.pendingSetup.value != null
                    _state.update { it.copy(loading = false, googleLoading = false, done = AuthDone(setup)) }
                }
                .onFailure { e ->
                    val needsEmail = (e as? AppException)?.code == "EMAIL_NOT_VERIFIED"
                    if (needsEmail) {
                        val extras = (e as AppException).extras
                        val hasEmail = extras["hasEmail"] == "true"
                        _state.update {
                            it.copy(
                                loading = false,
                                googleLoading = false,
                                error = null,
                                verify = VerifyUi(
                                    identifier = extras["username"] ?: it.username.trim(),
                                    email = if (hasEmail) extras["email"] else null,
                                    resendIn = if (extras["codeSent"] == "true") 60 else 0,
                                    info = e.message,
                                ),
                            )
                        }
                        countDown()
                        return@onFailure
                    }
                    _state.update {
                        it.copy(
                            loading = false,
                            googleLoading = false,
                            // A username taken between the check and the submit.
                            usernameStatus = if (it.step == 1 && e.message?.contains("taken", ignoreCase = true) == true) {
                                UsernameStatus.Unavailable(e.message ?: "That username is already taken")
                            } else it.usernameStatus,
                            error = e.message,
                            fieldErrors = (e as? AppException)?.fieldErrors.orEmpty(),
                        )
                    }
                }
        }
    }

    private companion object {
        val USERNAME = Regex("^[A-Za-z0-9_]{3,30}$")
        val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    }
}

data class SetupUiState(
    val setup: AccountSetup? = null,
    val password: String = "",
    val confirm: String = "",
    val saving: Boolean = false,
    val error: String? = null,
    val finished: Boolean = false,
)

@HiltViewModel
class SetupViewModel @Inject constructor(
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SetupUiState(setup = authRepository.pendingSetup.value))
    val state: StateFlow<SetupUiState> = _state.asStateFlow()

    fun onPassword(value: String) = _state.update { it.copy(password = value, error = null) }

    fun onConfirm(value: String) = _state.update { it.copy(confirm = value, error = null) }

    /** Saves the optional new password, then clears the pending setup. */
    fun finish() {
        val s = _state.value
        if (s.password.isEmpty()) return complete()
        val error = when {
            s.password.length < 8 -> "Password must be at least 8 characters"
            s.password != s.confirm -> "Passwords don't match"
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(error = error) }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }
            authRepository.changeUsernamePassword(currentPassword = null, newPassword = s.password)
                .onSuccess { complete() }
                .onFailure { e -> _state.update { it.copy(saving = false, error = e.message) } }
        }
    }

    private fun complete() {
        authRepository.finishSetup()
        _state.update { it.copy(saving = false, finished = true) }
    }
}
