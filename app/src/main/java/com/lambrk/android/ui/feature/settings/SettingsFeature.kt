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
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.core.datastore.DarkShade
import com.lambrk.android.core.datastore.ThemeMode
import com.lambrk.android.core.datastore.ThemeStore
import com.lambrk.android.core.datastore.VideoPrefs
import com.lambrk.android.domain.model.AiUsage
import com.lambrk.android.domain.model.PrivacySettings
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.MessageRepository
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

    init { loadAiUsage() }

    fun loadAiUsage() {
        viewModelScope.launch { messageRepository.aiUsage().onSuccess { u -> _state.update { it.copy(aiUsage = u) } } }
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
    val email by vm.emailStatus.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    // Back from the AI replies screen: its on/off and count may have changed.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) { vm.loadAiUsage() } }
    LaunchedEffect(s.signedOut) { if (s.signedOut) nav.resetToHome() }
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }
    var showShade by remember { mutableStateOf(false) }
    var showBirthDate by remember { mutableStateOf(false) }
    var showSafetyReport by remember { mutableStateOf(false) }
    val age: com.lambrk.android.ui.feature.safety.AgeViewModel = hiltViewModel()
    var legal by remember { mutableStateOf<com.lambrk.android.ui.feature.safety.LegalPage?>(null) }
    val darkShade by vm.darkShade.collectAsStateWithLifecycle()
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val autoplay by vm.autoplay.collectAsStateWithLifecycle()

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
                        // Which login this is: the email on the account, and whether it is confirmed yet.
                        email?.let { e ->
                            Text(
                                (e.email ?: "No email added") + if (e.email != null && !e.verified) " · not verified" else "",
                                color = if (!e.verified) MaterialTheme.colorScheme.error else c.muted,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text("Switch or manage accounts", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                    Icon(Fa.ChevronRight, null, tint = c.muted, modifier = Modifier.size(16.dp))
                }
            }

            Group("Account") {
                SettingsRow(Fa.User, "Account", "Edit profile, files, bookmarks, hidden accounts", onClick = { nav.open(AccountSettingsRoute) })
            }

            Group("Safety") {
                SettingsRow(Fa.User, "Date of birth", "Private, used only to check your age", onClick = { showBirthDate = true })
                SettingsRow(Fa.Shield, "Report a child safety concern", null, onClick = { showSafetyReport = true })
            }

            Group("Privacy") {
                SettingsRow(Fa.Lock, "Privacy", "Private account, message button, followers and following", onClick = { nav.open(PrivacySettingsRoute) })
            }

            Group("AI features") {
                SettingsRow(
                    Fa.Sparkle, "AI features",
                    s.aiUsage?.let { u ->
                        val f = u.features
                        val on = listOf(u.enabled, f.summaries, f.catchup, f.search, f.recommendations).count { it }
                        val state = when (on) { 5 -> "All on"; 0 -> "All off"; else -> "$on of 5 on" }
                        "$state · ${u.creditsLeft} credits left"
                    } ?: "Replies, summaries, search and more",
                    onClick = { nav.open(com.lambrk.android.ui.navigation.AiRepliesRoute) },
                )
            }

            Group("Appearance") {
                SettingsRow(Fa.Palette, "Theme", null, trailingText = themeMode.label, onClick = { showTheme = true })
                SettingsRow(Fa.Palette, "Dark shade", "Used when the app is dark", trailingText = darkShade.label, onClick = { showShade = true })
            }

            Group("Videos") {
                SettingsSwitch(Fa.Play, "Autoplay videos", "Play videos in posts as you scroll to them", autoplay, true, vm::setAutoplay)
            }

            Group("About") {
                com.lambrk.android.ui.feature.safety.LegalPage.entries.forEach { page ->
                    SettingsRow(Fa.Shield, page.title, null, onClick = { legal = page })
                }
            }

            Group("Session") {
                SettingsRow(Fa.SignOut, "Sign out", null, onClick = { confirmSignOut = true })
            }

            // Kept well away from Sign out so it can't be tapped by accident.
            Spacer(Modifier.height(72.dp))
            Group("Danger zone") {
                SettingsRow(Fa.TrashSolid, "Delete account", "Permanently delete your account and data", danger = true, onClick = { confirmDelete = true })
            }
            Spacer(Modifier.height(32.dp))
            Text(
                "Lambrk version ${com.lambrk.android.BuildConfig.VERSION_NAME} (${com.lambrk.android.BuildConfig.VERSION_CODE})",
                color = c.muted, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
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
    legal?.let { page -> com.lambrk.android.ui.feature.safety.LegalDialog(page) { legal = null } }
    if (showBirthDate) com.lambrk.android.ui.feature.safety.BirthDateDialog(age) { showBirthDate = false }
    if (showSafetyReport) com.lambrk.android.ui.feature.safety.ChildSafetyReportDialog(age) { showSafetyReport = false }
    if (showShade) {
        AlertDialog(
            onDismissRequest = { showShade = false },
            title = { Text("Dark shade", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    DarkShade.entries.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                // Stays open, so shades can be tried one after another.
                                .clickable { vm.setDarkShade(option) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // A sample of the shade itself.
                            Box(
                                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp))
                                    .background(Color(option.background)).border(1.dp, c.muted, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) { Box(Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(Color(option.surface))) }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(option.label, fontWeight = FontWeight.SemiBold)
                                Text(option.hint, color = c.muted, style = MaterialTheme.typography.bodySmall)
                            }
                            RadioButton(
                                selected = darkShade == option,
                                onClick = { vm.setDarkShade(option) },
                                colors = RadioButtonDefaults.colors(selectedColor = c.accent, unselectedColor = c.muted),
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showShade = false }) { Text("Done") } },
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
internal fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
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

/** The month's AI credits: how many are left, with a bar; basic replies take over when they run out. */
@Composable
internal fun ColumnScope.AiUsageRow(usage: AiUsage) {
    val c = Lambrk.colors
    val resets = runCatching {
        java.time.OffsetDateTime.parse(usage.resetsAt).atZoneSameInstant(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM"))
    }.getOrNull()
    Column(Modifier.fillMaxWidth().topHairline(c.border).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Fa.Sparkle, false)
            Spacer(Modifier.width(14.dp))
            RowText(
                "${usage.limit} credits a month",
                if (usage.exhausted) "All used. Basic replies are used${resets?.let { " until $it" } ?: ""}"
                else "Suggested replies use 1 credit each" + (resets?.let { " · resets $it" } ?: ""),
                false,
                Modifier.weight(1f),
            )
            Text("${usage.creditsLeft} left", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { if (usage.limit == 0) 0f else (usage.used.toFloat() / usage.limit).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = if (usage.exhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            trackColor = c.border,
            drawStopIndicator = {},
        )
    }
}

@Composable
internal fun ColumnScope.SettingsRow(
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
internal fun ColumnScope.SettingsSwitch(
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
