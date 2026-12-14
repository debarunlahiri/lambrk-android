package com.lambrk.android.ui.feature.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.upload.UploadManager
import com.lambrk.android.domain.model.SavedAccount
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.ui.components.ConfirmDialog
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.UserAvatar
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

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
    fun remove(userId: String) { viewModelScope.launch { auth.removeAccount(userId) } }
    fun reset() = _state.update { SwitchState() }
}

/** "Save login info?", asked after signing in to an account that isn't saved yet. */
@Composable
fun SaveLoginDialog(user: User, onSave: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        // Tapping outside must not count as an answer.
        onDismissRequest = {},
        title = { Text("Save login info?") },
        text = { Text("Sign in to @${user.username} with one tap on this device next time. Your password isn't stored.") },
        confirmButton = { TextButton(onClick = onSave) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDecline) { Text("Not now") } },
    )
}

/**
 * Account switcher: switch between saved logins, add another, and manage what is kept on this device.
 * [onSignInAs] opens the sign-in sheet; a null username means a new account.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSheet(
    onDismiss: () -> Unit,
    onViewProfile: () -> Unit,
    onSignInAs: (username: String?) -> Unit,
    onSignOut: () -> Unit,
    vm: AccountsViewModel = hiltViewModel(),
) {
    val current by vm.currentUser.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val uploads by vm.uploads.collectAsStateWithLifecycle()
    var managing by remember { mutableStateOf(false) }
    var toRemove by remember { mutableStateOf<SavedAccount?>(null) }
    var askBeforeAdding by remember { mutableStateOf(false) }
    val c = Lambrk.colors

    val user = current ?: return
    val activeSaved = accounts.firstOrNull { it.user.id == user.id }
    val others = accounts.filterNot { it.user.id == user.id }
    val busy = uploads.isNotEmpty() || state.switchingId != null

    DisposableEffect(Unit) { onDispose { vm.reset() } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Accounts", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (accounts.isNotEmpty()) TextButton(onClick = { managing = !managing }) { Text(if (managing) "Done" else "Manage") }
            }

            AccountRow(
                user = user,
                subtitle = "@${user.username}" + if (activeSaved != null) " · Login saved" else "",
                selected = true,
            ) {
                if (managing && activeSaved != null) RemoveButton { toRemove = activeSaved }
                else Icon(Fa.Check, "Current account", Modifier.size(16.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onViewProfile, modifier = Modifier.weight(1f)) { Text("View profile") }
                if (activeSaved == null) OutlinedButton(onClick = vm::saveCurrent, modifier = Modifier.weight(1f)) { Text("Save login") }
            }

            others.forEach { account ->
                AccountRow(
                    user = account.user,
                    subtitle = if (account.needsSignIn) "Sign in again" else "@${account.user.username}",
                    enabled = !busy && !managing,
                    onClick = {
                        if (account.needsSignIn) onSignInAs(account.user.username) else vm.switchTo(account.user.id)
                    },
                ) {
                    when {
                        state.switchingId == account.user.id -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        managing -> RemoveButton { toRemove = account }
                        else -> Icon(Fa.ChevronRight, null, Modifier.size(14.dp), tint = c.muted)
                    }
                }
            }

            state.error?.let { Text(it, color = c.error, style = MaterialTheme.typography.bodyMedium) }
            if (uploads.isNotEmpty()) {
                Text("You can switch accounts once your upload finishes.", color = c.muted, style = MaterialTheme.typography.bodySmall)
            }

            HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 4.dp))
            ActionRow(Fa.UserPlus, "Add account", "Sign in or create another one", enabled = !busy) {
                if (activeSaved == null) askBeforeAdding = true else onSignInAs(null)
            }
            ActionRow(Fa.SignOut, "Sign out", "Of @${user.username}", enabled = !busy, onClick = onSignOut)
        }
    }

    toRemove?.let { account ->
        val active = account.user.id == user.id
        ConfirmDialog(
            title = "Remove saved login?",
            message = if (active) {
                "You stay signed in, but you'll need your password after signing out."
            } else {
                "You'll need to sign in to @${account.user.username} again. The account itself isn't deleted."
            },
            confirm = "Remove",
            onConfirm = { vm.remove(account.user.id) },
            onDismiss = { toRemove = null },
        )
    }

    if (askBeforeAdding) {
        AlertDialog(
            onDismissRequest = { askBeforeAdding = false },
            title = { Text("Save login first?") },
            text = { Text("Save @${user.username} to switch back with one tap. Otherwise it is signed out of this device.") },
            confirmButton = {
                TextButton(onClick = { askBeforeAdding = false; vm.saveCurrent(); onSignInAs(null) }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { askBeforeAdding = false; vm.declineSave(); onSignInAs(null) }) { Text("Don't save") }
            },
        )
    }
}

@Composable
fun AccountRow(
    user: User,
    subtitle: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    val c = Lambrk.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (selected) c.foreground else c.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
                .heightIn(min = 68.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(user, 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(user.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            trailing()
        }
    }
}

@Composable
private fun RemoveButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Fa.TrashSolid, "Remove saved login", Modifier.size(16.dp), tint = Lambrk.colors.error) }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, subtitle: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Lambrk.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(c.surface, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(17.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = c.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
