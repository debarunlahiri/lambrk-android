package com.lambrk.android.ui.viewmodels.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.datastore.DarkShade
import com.lambrk.android.core.datastore.ThemeMode
import com.lambrk.android.core.datastore.ThemeStore
import com.lambrk.android.core.datastore.VideoPrefs
import com.lambrk.android.domain.model.AiUsage
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.MessageRepository
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class SettingsState(
    val aiUsage: AiUsage? = null,
    val signedOut: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val messageRepository: MessageRepository,
    authRepository: AuthRepository,
    private val themeStore: ThemeStore,
    private val videoPrefs: VideoPrefs,
) : BaseViewModel(authRepository) {

    val autoplay: StateFlow<Boolean> = videoPrefs.autoplay
    fun setAutoplay(on: Boolean) = videoPrefs.setAutoplay(on)

    val themeMode: StateFlow<ThemeMode> = themeStore.mode
    fun setTheme(mode: ThemeMode) = themeStore.set(mode)
    val darkShade: StateFlow<DarkShade> = themeStore.shade
    fun setDarkShade(shade: DarkShade) = themeStore.setShade(shade)

    val user: StateFlow<User?> = authRepository.currentUser

    /** The email this account signed in with, and whether it has been verified. */
    val emailStatus = authRepository.emailStatus
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        loadAiUsage()
    }

    fun loadAiUsage() {
        viewModelScope.launch { messageRepository.aiUsage().onSuccess { u -> _state.update { it.copy(aiUsage = u) } } }
    }

    fun signOut() {
        viewModelScope.launch { authRepository.logout(); _state.update { it.copy(signedOut = true) } }
    }

    fun deleteAccount() {
        viewModelScope.launch {
            userRepository.deleteAccount()
                .onSuccess { authRepository.logout(forget = true); _state.update { it.copy(signedOut = true) } }
                .onFailure { message(it.message ?: "Couldn't delete account") }
        }
    }
}
