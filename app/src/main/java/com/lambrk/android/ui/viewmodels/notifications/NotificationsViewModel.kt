package com.lambrk.android.ui.viewmodels.notifications

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.realtime.RealtimeManager
import com.lambrk.android.domain.model.AppNotification
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.NotificationRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.viewmodels.shared.*
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class NotificationsState(
    val items: List<AppNotification> = emptyList(),
    val unreadOnly: Boolean = false,
    val page: Int = 0,
    val last: Boolean = false,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class NotificationsViewModel @Inject constructor(
    private val repo: NotificationRepository,
    private val realtime: RealtimeManager,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    private val _state = MutableStateFlow(NotificationsState())
    val state: StateFlow<NotificationsState> = _state.asStateFlow()

    /** Opening the screen resets the badge, not the notifications: each stays unread until it is opened. */
    private fun markSeen() {
        realtime.clearNotifications()
        viewModelScope.launch { repo.markSeen() }
    }

    init {
        markSeen()
        load(reset = true)
        // Refresh when a new notification arrives over the socket (the count goes UP), and keep the badge at zero while this screen is open.
        viewModelScope.launch {
            var last = realtime.unreadNotifications.value
            realtime.unreadNotifications.drop(1).collect { count ->
                if (count > last) {
                    load(reset = true, silent = true); markSeen()
                }
                last = count
            }
        }
    }

    fun setUnreadOnly(v: Boolean) {
        _state.update { it.copy(unreadOnly = v) }; load(reset = true)
    }

    fun load(reset: Boolean = false, silent: Boolean = false) {
        val s = _state.value
        if (!reset && (s.last || s.loading)) return
        val page = if (reset) 0 else s.page + 1
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = !silent && it.items.isEmpty(),
                    refreshing = reset && !silent && it.items.isNotEmpty(),
                    error = null
                )
            }
            repo.list(page, s.unreadOnly)
                .onSuccess { p ->
                    _state.update {
                        it.copy(
                            items = if (reset) p.items else it.items + p.items,
                            page = page,
                            last = p.isLast,
                            loading = false,
                            refreshing = false
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, refreshing = false, error = e.message) } }
        }
    }

    fun open(n: AppNotification) {
        if (!n.isRead) {
            _state.update { s -> s.copy(items = s.items.map { if (it.id == n.id) it.copy(isRead = true) else it }) }
            viewModelScope.launch { repo.markRead(n.id) }
        }
    }

    /** A row that stands for several notifications (many people liked the same thing). */
    fun open(group: List<AppNotification>) = group.forEach(::open)

    fun delete(group: List<AppNotification>) = group.forEach(::delete)

    fun markAllRead() {
        viewModelScope.launch {
            repo.markAllRead().onSuccess {
                _state.update { s -> s.copy(items = s.items.map { it.copy(isRead = true) }) }
                realtime.clearNotifications()
            }.onFailure { message(it.message ?: "Couldn't mark as read") }
        }
    }

    fun delete(n: AppNotification) {
        _state.update { s -> s.copy(items = s.items.filterNot { it.id == n.id }) }
        viewModelScope.launch { repo.delete(n.id).onFailure { message(it.message ?: "Couldn't delete") } }
    }

    fun clearAll() {
        viewModelScope.launch {
            repo.deleteAll().onSuccess { _state.update { it.copy(items = emptyList()) }; realtime.clearNotifications() }
                .onFailure { message(it.message ?: "Couldn't clear notifications") }
        }
    }
}
