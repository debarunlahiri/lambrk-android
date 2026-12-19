package com.lambrk.android.ui.feature.safety

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.api.AgeApi
import com.lambrk.android.core.network.api.SafetyReportRequest
import com.lambrk.android.core.network.api.SetBirthDateRequest
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.ui.components.BirthDateField
import com.lambrk.android.ui.components.MINIMUM_AGE
import com.lambrk.android.ui.components.isAdult
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Remembers on this phone that someone under age tried, so they can't simply pick another date. */
object AgeBlock {
    private fun prefs(context: Context) = context.getSharedPreferences("lambrk_age", Context.MODE_PRIVATE)
    fun isBlocked(context: Context) = prefs(context).getLong("until", 0) > System.currentTimeMillis()
    fun block(context: Context) = prefs(context).edit().putLong("until", System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000).apply()
    const val MESSAGE = "Sorry, you can't create a Lambrk account."
}

data class AgeState(
    /** The signed-in account hasn't given a date of birth yet. */
    val needed: Boolean = false,
    val dateOfBirth: String = "",
    /** False once the time to correct it has passed. */
    val canChange: Boolean = true,
    /** The last day it can be corrected, YYYY-MM-DD. */
    val changeUntil: String? = null,
    val closed: Boolean = false,
    val busy: Boolean = false,
    val note: String? = null,
)

@HiltViewModel
class AgeViewModel @Inject constructor(
    private val api: AgeApi,
    private val auth: AuthRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val _state = MutableStateFlow(AgeState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            auth.currentUser.map { it?.id }.distinctUntilChanged().collectLatest { id ->
                _state.update { AgeState(closed = it.closed) }
                if (id != null) safeCall { api.age().require() }.onSuccess { age ->
                    _state.update {
                        it.copy(needed = age.dateOfBirth == null, dateOfBirth = age.dateOfBirth.orEmpty(), canChange = age.canChange, changeUntil = age.changeUntil?.take(10))
                    }
                }
            }
        }
    }

    fun choose(date: String) = _state.update { it.copy(dateOfBirth = date, note = null) }

    fun save() {
        val date = _state.value.dateOfBirth
        if (date.isEmpty() || _state.value.busy) return
        _state.update { it.copy(busy = true, note = null) }
        viewModelScope.launch {
            // Under age closes the account: the server does that, then this phone signs out.
            safeCall { api.setBirthDate(SetBirthDateRequest(date)).require() }
                .onSuccess { age ->
                    _state.update { it.copy(busy = false, needed = false, note = "Saved", canChange = age.canChange, changeUntil = age.changeUntil?.take(10)) }
                }
                .onFailure { e ->
                    if (!isAdult(date) && _state.value.canChange) {
                        AgeBlock.block(context)
                        _state.update { AgeState(closed = true) }
                        auth.logout(forget = true)
                    } else {
                        _state.update { it.copy(busy = false, note = e.message) }
                    }
                }
        }
    }

    fun dismissClosed() = _state.update { it.copy(closed = false) }

    fun report(about: String, details: String, done: (String) -> Unit) {
        viewModelScope.launch {
            safeCall { api.report(SafetyReportRequest(details, about)) }
                .onSuccess { done("Thank you. Our team will review this urgently.") }
                .onFailure { done(it.message ?: "We couldn't send your report. Please try again.") }
        }
    }
}

/** Nothing else can be done until an adult's date of birth is on the account. */
@Composable
fun AgeGate(vm: AgeViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    if (s.closed) {
        AlertDialog(
            onDismissRequest = vm::dismissClosed,
            title = { Text("Account closed", fontWeight = FontWeight.Bold) },
            text = { Text("You must be at least $MINIMUM_AGE to use Lambrk.") },
            confirmButton = { TextButton(onClick = vm::dismissClosed) { Text("OK") } },
        )
        return
    }
    if (!s.needed) return
    Dialog(onDismissRequest = {}, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text("Your date of birth", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("We need it to keep Lambrk safe. It is private and never shown on your profile.", color = Lambrk.colors.muted, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                BirthDateField(s.dateOfBirth, vm::choose)
                s.note?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Lambrk.colors.error) }
                Spacer(Modifier.height(24.dp))
                Button(onClick = vm::save, enabled = s.dateOfBirth.isNotEmpty() && !s.busy, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Continue") }
            }
        }
    }
}
