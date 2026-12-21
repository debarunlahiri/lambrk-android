package com.lambrk.android.ui.viewmodels.settings

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.PrivacySettings
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PrivacySettingsState(
    val privacy: PrivacySettings? = null,
    val loading: Boolean = true,
    val error: String? = null,
    val savingField: String? = null,
)

@HiltViewModel
class PrivacySettingsViewModel @Inject constructor(
    private val userRepository: UserRepository,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {
    private val _state = MutableStateFlow(PrivacySettingsState())
    val state: StateFlow<PrivacySettingsState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            userRepository.privacy()
                .onSuccess { p -> _state.update { it.copy(privacy = p, loading = false) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "Failed to load privacy settings") } }
        }
    }

    /** Field names match the web's UpdateUserPrivacySettings keys. */
    fun set(field: String, value: Boolean, optimistic: (PrivacySettings) -> PrivacySettings) {
        val before = _state.value.privacy ?: return
        _state.update { it.copy(privacy = optimistic(before), savingField = field) }
        viewModelScope.launch {
            userRepository.updatePrivacy(field, value)
                .onSuccess { p -> _state.update { it.copy(privacy = p, savingField = null) } }
                .onFailure { e ->
                    _state.update { it.copy(privacy = before, savingField = null) }; message(
                    e.message ?: "Failed to update privacy setting"
                )
                }
        }
    }
}
