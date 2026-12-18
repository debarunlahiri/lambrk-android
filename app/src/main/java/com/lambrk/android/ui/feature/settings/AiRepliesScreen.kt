package com.lambrk.android.ui.feature.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.AiUsage
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AiRepliesState(val usage: AiUsage? = null, val loading: Boolean = true, val error: String? = null)

@HiltViewModel
class AiRepliesViewModel @Inject constructor(
    private val repo: MessageRepository,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {
    private val _state = MutableStateFlow(AiRepliesState())
    val state: StateFlow<AiRepliesState> = _state.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            repo.aiUsage()
                .onSuccess { u -> _state.update { it.copy(usage = u, loading = false) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "Couldn't load AI replies") } }
        }
    }

    fun setEnabled(enabled: Boolean) {
        val before = _state.value.usage ?: return
        _state.update { it.copy(usage = before.copy(enabled = enabled)) }
        viewModelScope.launch {
            repo.setAiReplies(enabled)
                .onSuccess { u -> _state.update { it.copy(usage = u) } }
                .onFailure { e -> _state.update { it.copy(usage = before) }; message(e.message ?: "Couldn't change AI replies") }
        }
    }
}

/** The AI suggested replies options: what they are, an on/off switch, and this month's usage. */
@Composable
fun AiRepliesScreen(nav: AppNavigator, vm: AiRepliesViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)

    Scaffold(topBar = { LambrkTopBar("AI suggested replies", onBack = nav::back) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val usage = s.usage
            when {
                usage == null && s.loading -> LoadingState(Modifier.height(160.dp))
                usage == null -> ErrorState(s.error ?: "Couldn't load AI replies", vm::load)
                else -> {
                    Group("Settings") {
                        SettingsSwitch(
                            Fa.Sparkle, "Use AI suggested replies",
                            if (usage.enabled) "On" else "Off. Chats show no suggestions, notifications use basic replies",
                            usage.enabled, true,
                        ) { vm.setEnabled(it) }
                    }
                    Group("This month") { AiUsageRow(usage) }
                }
            }

            Text("What it does", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Info("Writes replies for you", "When someone sends you a message, AI reads it, with a few earlier messages from that chat, and writes three short replies you can send with one tap. They are in the same language as the message, including Hindi, Hinglish and others.")
            Info("In your chats", "In one-to-one chats the replies appear above the message box. They hide while you type and come back when a new message arrives. They are not shown in groups.")
            Info("In notifications", "The reply buttons under a message notification use the same AI replies, so you can answer without opening the app.")
            Info("Your messages", "Only the text of the message you received, and a few earlier messages from that chat, are sent to an AI service to write the replies. Nothing else about you is sent.")
            Info("Monthly limit", "Each account gets 200 AI replies a month, counted each time AI writes replies for a message you received. The count starts over on the 1st of every month.")
            Info("When AI replies are off or used up", "If you turn them off, chats show no suggestions and notifications use basic replies. If you reach the limit, chats and notifications both switch to basic replies, which are simple suggestions written on your phone without AI, until the month ends.")
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Info(title: String, body: String) {
    val c = Lambrk.colors
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, c.border, shape).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = c.muted)
    }
}
