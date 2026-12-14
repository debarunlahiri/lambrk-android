package com.lambrk.android.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.datastore.ThemeMode
import com.lambrk.android.core.datastore.ThemeStore
import com.lambrk.android.domain.model.PrivacySettings
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.feature.accounts.AccountSheet
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsState(
    val privacy: PrivacySettings? = null,
    val privacyLoading: Boolean = true,
    val privacyError: String? = null,
    val savingField: String? = null,
    val signedOut: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userRepository: UserRepository,
    authRepository: AuthRepository,
    private val themeStore: ThemeStore,
) : BaseViewModel(authRepository) {

    val themeMode: StateFlow<ThemeMode> = themeStore.mode
    fun setTheme(mode: ThemeMode) = themeStore.set(mode)

    val user: StateFlow<User?> = authRepository.currentUser
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init { loadPrivacy() }

    fun loadPrivacy() {
        viewModelScope.launch {
            _state.update { it.copy(privacyLoading = true, privacyError = null) }
            userRepository.privacy()
                .onSuccess { p -> _state.update { it.copy(privacy = p, privacyLoading = false) } }
                .onFailure { e -> _state.update { it.copy(privacyLoading = false, privacyError = e.message ?: "Failed to load privacy settings") } }
        }
    }

    /** Field names match the web's UpdateUserPrivacySettings keys. */
    fun setPrivacy(field: String, value: Boolean, optimistic: (PrivacySettings) -> PrivacySettings) {
        val before = _state.value.privacy ?: return
        _state.update { it.copy(privacy = optimistic(before), savingField = field) }
        viewModelScope.launch {
            userRepository.updatePrivacy(field, value)
                .onSuccess { p -> _state.update { it.copy(privacy = p, savingField = null) } }
                .onFailure { e -> _state.update { it.copy(privacy = before, savingField = null) }; message(e.message ?: "Failed to update privacy setting") }
        }
    }

    fun signOut() { viewModelScope.launch { authRepository.logout(); _state.update { it.copy(signedOut = true) } } }

    fun deleteAccount() {
        viewModelScope.launch {
            userRepository.deleteAccount()
                .onSuccess { authRepository.logout(forget = true); _state.update { it.copy(signedOut = true) } }
                .onFailure { message(it.message ?: "Couldn't delete account") }
        }
    }
}

@Composable
fun SettingsScreen(nav: AppNavigator, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val user by vm.user.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    LaunchedEffect(s.signedOut) { if (s.signedOut) nav.resetToHome() }
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()

    Scaffold(topBar = { LambrkTopBar("Settings", onBack = nav::back) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 4.dp, bottom = 40.dp),
        ) {
            user?.let { u ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(c.surface)
                        .clickable { showAccounts = true }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    UserAvatar(u, 60.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(u.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("@${u.username}", color = c.muted, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(2.dp))
                        Text("Switch or manage accounts", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                    Icon(Fa.ChevronRight, null, tint = c.muted, modifier = Modifier.size(16.dp))
                }
            }

            Group("Account") {
                SettingsRow(Fa.User, "Edit profile", "Name, bio, photos", onClick = { nav.open(EditProfileRoute) })
                SettingsRow(Fa.Folder, "My files", "Uploaded images and videos", onClick = { nav.open(FilesRoute) })
                SettingsRow(Fa.Bookmark, "Bookmarks", "Saved posts", onClick = { nav.open(BookmarksRoute) })
            }

            val p = s.privacy
            when {
                s.privacyLoading -> { SectionLabel("Privacy"); LoadingState(Modifier.height(120.dp)) }
                p == null -> { SectionLabel("Privacy"); ErrorState(s.privacyError ?: "Failed to load privacy settings", vm::loadPrivacy) }
                else -> {
                    val on = s.savingField == null
                    Group("Privacy") {
                        SettingsSwitch(Fa.Lock, "Private account", "Only approved followers see your activity", p.privateAccount, on) { v -> vm.setPrivacy("privateAccount", v) { it.copy(privateAccount = v) } }
                        SettingsSwitch(Fa.Message, "Message button", "Show it on your profile", p.messageButtonEnabled, on) { v -> vm.setPrivacy("messageButtonEnabled", v) { it.copy(messageButtonEnabled = v) } }
                    }
                    Group("Followers and following") {
                        SettingsSwitch(Fa.EyeSlash, "Hide follower count", null, p.hideFollowerCount, on) { v -> vm.setPrivacy("hideFollowerCount", v) { it.copy(hideFollowerCount = v) } }
                        SettingsSwitch(Fa.Users, "Hide followers list", null, p.hideFollowerList, on) { v -> vm.setPrivacy("hideFollowerList", v) { it.copy(hideFollowerList = v) } }
                        SettingsSwitch(Fa.EyeSlash, "Hide following count", null, p.hideFollowingCount, on) { v -> vm.setPrivacy("hideFollowingCount", v) { it.copy(hideFollowingCount = v) } }
                        SettingsSwitch(Fa.UserFriends, "Hide following list", null, p.hideFollowingList, on) { v -> vm.setPrivacy("hideFollowingList", v) { it.copy(hideFollowingList = v) } }
                        SettingsSwitch(Fa.UserPlus, "Hide follow button", "Nobody can follow you", p.hideFollowButton, on) { v -> vm.setPrivacy("hideFollowButton", v) { it.copy(hideFollowButton = v) } }
                        SettingsSwitch(Fa.UserPlus, "Hide add friend button", "No friend requests", p.hideAddFriendButton, on) { v -> vm.setPrivacy("hideAddFriendButton", v) { it.copy(hideAddFriendButton = v) } }
                        SettingsSwitch(Fa.Swap, "Hide from mutual lists", "Leave mutual follower and friend lists", p.hideFromMutualList, on) { v -> vm.setPrivacy("hideFromMutualList", v) { it.copy(hideFromMutualList = v) } }
                    }
                }
            }

            Group("Appearance") {
                SettingsRow(Fa.Palette, "Theme", null, trailingText = themeMode.label, onClick = { showTheme = true })
            }

            Group("Session") {
                SettingsRow(Fa.SignOut, "Sign out", null, onClick = { confirmSignOut = true })
            }

            // Kept well away from Sign out so it can't be tapped by accident.
            Spacer(Modifier.height(72.dp))
            Group("Danger zone") {
                SettingsRow(Fa.TrashSolid, "Delete account", "Permanently delete your account and data", danger = true, onClick = { confirmDelete = true })
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (showAccounts) {
        AccountSheet(
            onDismiss = { showAccounts = false },
            onViewProfile = { showAccounts = false; nav.open(ProfileRoute) },
            onSignInAs = { username -> showAccounts = false; nav.signIn(username) },
            onSignOut = { showAccounts = false; confirmSignOut = true },
        )
    }
    if (showTheme) {
        AlertDialog(
            onDismissRequest = { showTheme = false },
            title = { Text("Theme", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    ThemeMode.entries.forEach { option ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { vm.setTheme(option); showTheme = false }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = themeMode == option,
                                onClick = { vm.setTheme(option); showTheme = false },
                                colors = RadioButtonDefaults.colors(selectedColor = c.accent, unselectedColor = c.muted),
                            )
                            Column(Modifier.padding(start = 4.dp)) {
                                Text(option.label, fontWeight = FontWeight.SemiBold)
                                Text(option.hint, color = c.muted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTheme = false }) { Text("Close") } },
        )
    }
    if (confirmSignOut) ConfirmDialog("Sign out", "Are you sure you want to sign out? A saved login stays on this device until you remove it.", "Sign out", vm::signOut, { confirmSignOut = false })
    if (confirmDelete) ConfirmDialog("Delete account?", "This permanently deletes your account and all your data. This can't be undone.", "Delete", vm::deleteAccount, { confirmDelete = false })
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = Lambrk.colors.muted,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 6.dp, top = 24.dp, bottom = 8.dp),
    )
}

/** A titled, rounded group of rows with hairline dividers between them. */
@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = Lambrk.colors
    val shape = RoundedCornerShape(20.dp)
    SectionLabel(title)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, c.border, shape),
    ) {
        // Every row draws a hairline on its top edge; shifting the column up 1dp hides the first row's.
        Column(Modifier.offset(y = (-1).dp), content = content)
    }
}

/** Hairline along the row's top edge, inset to line up with the text (not the icon tile). */
private fun Modifier.topHairline(color: Color): Modifier = drawBehind {
    val inset = 66.dp.toPx()
    drawLine(color, Offset(inset, 0.5.dp.toPx()), Offset(size.width, 0.5.dp.toPx()), strokeWidth = 1.dp.toPx())
}

/** Fixed-size icon tile so every row's text starts at the same x. */
@Composable
private fun IconTile(icon: ImageVector, danger: Boolean) {
    val c = Lambrk.colors
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (danger) c.error.copy(alpha = 0.12f) else c.surface),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (danger) c.error else c.foreground, modifier = Modifier.size(17.dp)) }
}

@Composable
private fun RowText(title: String, subtitle: String?, danger: Boolean, modifier: Modifier = Modifier) {
    val c = Lambrk.colors
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = if (danger) c.error else c.foreground)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted)
    }
}

@Composable
private fun ColumnScope.SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    trailingText: String? = null,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val c = Lambrk.colors
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .topHairline(c.border)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, danger)
        Spacer(Modifier.width(14.dp))
        RowText(title, subtitle, danger, Modifier.weight(1f))
        if (trailingText != null) Text(trailingText, style = MaterialTheme.typography.bodyMedium, color = c.muted)
        else if (onClick != null && !danger) Icon(Fa.ChevronRight, null, tint = c.muted, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun ColumnScope.SettingsSwitch(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .topHairline(Lambrk.colors.border)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, danger = false)
        Spacer(Modifier.width(14.dp))
        RowText(title, subtitle, danger = false, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        LambrkSwitch(checked, onChange, enabled = enabled)
    }
}
