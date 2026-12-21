package com.lambrk.android.ui.components.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.core.config.AppConfig
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.components.ConfirmDialog
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.LocalShareProfile
import com.lambrk.android.ui.components.UserAvatar
import com.lambrk.android.ui.components.loopmix.ReportReasons
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.joinedDate
import com.lambrk.android.ui.viewmodels.profile.ProfileMenuViewModel

private enum class Page { OPTIONS, ABOUT, REPORT }

/** What can be done about someone else's account. [onChanged] reloads the profile after a block or unblock. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileMenu(
    user: User,
    open: Boolean,
    signedIn: Boolean,
    onDismiss: () -> Unit,
    onSignIn: () -> Unit,
    onChanged: () -> Unit,
    vm: ProfileMenuViewModel = hiltViewModel()
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    val context = LocalContext.current
    val share = LocalShareProfile.current
    var page by remember { mutableStateOf(Page.OPTIONS) }
    var confirm by remember { mutableStateOf<String?>(null) }
    val name = "@${user.username}"
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    LaunchedEffect(s.note) { s.note?.let { toast(it); vm.told() } }
    LaunchedEffect(open) {
        if (open) {
            page = Page.OPTIONS
            if (signedIn) vm.open(user.id)
        }
    }

    if (open) ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, bottom = 20.dp)
        ) {
            fun then(action: () -> Unit) {
                if (signedIn) action() else {
                    onDismiss(); onSignIn()
                }
            }
            when (page) {
                Page.OPTIONS -> {
                    MenuRow(Fa.User, "About this account") { page = Page.ABOUT }
                    MenuRow(Fa.Copy, "Copy profile URL") {
                        val url = "${AppConfig.WEB_BASE_URL.trimEnd('/')}/${user.username}"
                        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Profile", url))
                        toast("Profile link copied")
                        onDismiss()
                    }
                    MenuRow(Fa.ShareAlt, "Share this profile") { onDismiss(); share(user) }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = c.border)
                    val restricted = "restrict" in s.on
                    MenuRow(Fa.EyeSlash, if (restricted) "Unrestrict $name" else "Restrict $name") {
                        then {
                            if (restricted) {
                                vm.set(user.id, "restrict", false, "$name is no longer restricted") {}; onDismiss()
                            } else confirm = "restrict"
                        }
                    }
                    val blocked = "block" in s.on
                    MenuRow(Fa.Lock, if (blocked) "Unblock $name" else "Block $name", tint = c.error) {
                        then {
                            if (blocked) {
                                vm.set(user.id, "block", false, "$name is unblocked", onChanged); onDismiss()
                            } else confirm = "block"
                        }
                    }
                    MenuRow(Fa.Shield, "Report", tint = c.error) { then { page = Page.REPORT } }
                }

                Page.ABOUT -> {
                    MenuHeader("About this account") { page = Page.OPTIONS }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        UserAvatar(user, 72.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(user.displayName, fontWeight = FontWeight.Bold)
                        Text(name, color = c.muted)
                    }
                    Spacer(Modifier.height(12.dp))
                    joinedDate(user.createdAt).takeIf { it.isNotBlank() }?.let { Fact("Joined", it) }
                    Fact("Account", if (user.isPrivate) "Private" else "Public")
                    Fact("Verified", if (user.isVerified) "Yes" else "No")
                    user.location?.takeIf { it.isNotBlank() }?.let { Fact("Location", it) }
                }

                Page.REPORT -> {
                    MenuHeader("Why are you reporting this account?") { page = Page.OPTIONS }
                    ReportReasons.forEach { reason -> MenuRow(Fa.Shield, reason) { vm.report(user.id, reason); onDismiss() } }
                }
            }
        }
    }

    when (confirm) {
        "restrict" -> ConfirmDialog(
            "Restrict $name?",
            "You won't get notifications from them, and their comments on your posts will only be visible to them and you. They aren't told.",
            "Restrict",
            { vm.set(user.id, "restrict", true, "$name is restricted") {}; onDismiss() },
            { confirm = null },
            destructive = false,
        )

        "block" -> ConfirmDialog(
            "Block $name?",
            "Neither of you will see the other's posts or be able to message or follow. You can undo this in Settings.",
            "Block", { vm.set(user.id, "block", true, "$name is blocked", onChanged); onDismiss() }, { confirm = null },
        )
    }
}

@Composable
private fun MenuHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Fa.Back, "Back") }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(label, color = Lambrk.colors.muted, modifier = Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, tint: Color = Lambrk.colors.foreground, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(16.dp))
            Text(label, color = tint, fontWeight = FontWeight.SemiBold)
        }
    }
}
