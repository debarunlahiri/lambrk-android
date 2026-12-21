package com.lambrk.android.ui

import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.lambrk.android.core.realtime.RealtimeManager
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RootViewModel @Inject constructor(
    authRepository: AuthRepository,
    realtime: RealtimeManager,
    val views: com.lambrk.android.core.analytics.ViewTracker,
    val uploads: com.lambrk.android.core.upload.UploadManager,
    private val updates: com.lambrk.android.core.update.AppUpdates,
) : ViewModel() {
    val update = updates.available

    /** "Later" holds until the app is next started. */
    var updatePutOff by mutableStateOf(false)
    fun checkForUpdate() {
        viewModelScope.launch { updates.check() }
    }

    val user: StateFlow<User?> = authRepository.currentUser
    val unreadNotifications: StateFlow<Int> = realtime.unreadNotifications
    val unreadMessages: StateFlow<Int> = realtime.unreadMessages
}
