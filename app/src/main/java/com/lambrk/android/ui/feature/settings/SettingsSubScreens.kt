package com.lambrk.android.ui.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.PrivacySettings
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Profile, files, bookmarks and the accounts you have limited. */
@Composable
fun AccountSettingsScreen(nav: AppNavigator) {
    Scaffold(topBar = { LambrkTopBar("Account", onBack = nav::back) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Group("Account") {
                SettingsRow(Fa.User, "Edit profile", "Name, bio, photos", onClick = { nav.open(EditProfileRoute) })
                SettingsRow(Fa.Folder, "My files", "Uploaded images and videos", onClick = { nav.open(FilesRoute) })
                SettingsRow(Fa.Bookmark, "Bookmarks", "Saved posts", onClick = { nav.open(BookmarksRoute) })
                SettingsRow(Fa.EyeSlash, "Limited accounts", "Hidden, muted, restricted and blocked", onClick = { nav.open(RestrictionsRoute) })
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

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

    init { load() }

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
                .onFailure { e -> _state.update { it.copy(privacy = before, savingField = null) }; message(e.message ?: "Failed to update privacy setting") }
        }
    }
}

/** Who can see you and reach you; the followers and following options are one step further in. */
@Composable
fun PrivacySettingsScreen(nav: AppNavigator, vm: PrivacySettingsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    Scaffold(topBar = { LambrkTopBar("Privacy", onBack = nav::back) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            val p = s.privacy
            when {
                p == null && s.loading -> LoadingState(Modifier.height(160.dp))
                p == null -> ErrorState(s.error ?: "Failed to load privacy settings", vm::load)
                else -> {
                    val on = s.savingField == null
                    Group("Privacy") {
                        SettingsSwitch(Fa.Lock, "Private account", "Only approved followers see your activity", p.privateAccount, on) { v -> vm.set("privateAccount", v) { it.copy(privateAccount = v) } }
                        SettingsSwitch(Fa.Message, "Message button", "Show it on your profile", p.messageButtonEnabled, on) { v -> vm.set("messageButtonEnabled", v) { it.copy(messageButtonEnabled = v) } }
                        SettingsRow(Fa.Users, "Followers and following", "Requests, counts, lists and the follow button", onClick = { nav.open(FollowSettingsRoute) })
                        SettingsRow(Fa.Lock, "Restricted and blocked", "Accounts you've limited", onClick = { nav.open(RestrictionsRoute) })
                    }
                    Spacer(Modifier.height(20.dp))
                    com.lambrk.android.ui.feature.analytics.AboutYouSettings()
                    Spacer(Modifier.height(20.dp))
                    com.lambrk.android.ui.feature.stories.StoryPrivacySettings()
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Follow requests, and who can see or do what with your followers and following. */
@Composable
fun FollowSettingsScreen(nav: AppNavigator, vm: PrivacySettingsViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    Scaffold(topBar = { LambrkTopBar("Followers and following", onBack = nav::back) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            val p = s.privacy
            when {
                p == null && s.loading -> LoadingState(Modifier.height(160.dp))
                p == null -> ErrorState(s.error ?: "Failed to load privacy settings", vm::load)
                else -> {
                    val on = s.savingField == null
                    Group("Followers and following") {
                        SettingsRow(Fa.UserPlus, "Follow requests", "People waiting to follow you", onClick = { nav.open(FollowRequestsRoute) })
                        SettingsSwitch(Fa.EyeSlash, "Hide follower count", null, p.hideFollowerCount, on) { v -> vm.set("hideFollowerCount", v) { it.copy(hideFollowerCount = v) } }
                        SettingsSwitch(Fa.Users, "Hide followers list", null, p.hideFollowerList, on) { v -> vm.set("hideFollowerList", v) { it.copy(hideFollowerList = v) } }
                        SettingsSwitch(Fa.EyeSlash, "Hide following count", null, p.hideFollowingCount, on) { v -> vm.set("hideFollowingCount", v) { it.copy(hideFollowingCount = v) } }
                        SettingsSwitch(Fa.UserFriends, "Hide following list", null, p.hideFollowingList, on) { v -> vm.set("hideFollowingList", v) { it.copy(hideFollowingList = v) } }
                        SettingsSwitch(Fa.UserPlus, "Hide follow button", "Nobody can follow you", p.hideFollowButton, on) { v -> vm.set("hideFollowButton", v) { it.copy(hideFollowButton = v) } }
                        SettingsSwitch(Fa.Swap, "Hide from mutual lists", "Leave mutual follower and friend lists", p.hideFromMutualList, on) { v -> vm.set("hideFromMutualList", v) { it.copy(hideFromMutualList = v) } }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
