package com.lambrk.android.ui.screens.messages

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.messages.ActionRow
import com.lambrk.android.ui.components.messages.CodeCard
import com.lambrk.android.ui.components.messages.ErrorNote
import com.lambrk.android.ui.components.messages.Expandable
import com.lambrk.android.ui.components.messages.Explain
import com.lambrk.android.ui.components.messages.Heading
import com.lambrk.android.ui.components.messages.Link
import com.lambrk.android.ui.components.messages.Panel
import com.lambrk.android.ui.components.messages.PinFields
import com.lambrk.android.ui.components.messages.PinSheet
import com.lambrk.android.ui.components.messages.Point
import com.lambrk.android.ui.components.messages.Setup
import com.lambrk.android.ui.components.messages.Status
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.messages.EncryptionViewModel
import com.lambrk.android.ui.viewmodels.shared.*
import kotlinx.coroutines.delay

internal const val MIN_PIN = 6

/** Turning end-to-end encryption on for a chat, and looking after this phone's key. */
@Composable
fun EncryptionScreen(nav: AppNavigator, vm: EncryptionViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    var confirmFresh by remember { mutableStateOf(false) }
    var startingFresh by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var choosingPin by remember { mutableStateOf(false) }
    val waiting = s.peers.any { it.publicKey == null }
    LaunchedEffect(waiting) {
        while (waiting) {
            delay(4_000)
            vm.refresh()
        }
    }

    Scaffold(topBar = { LambrkTopBar("Encryption", onBack = nav::back) }) { padding ->
        if (s.loading) {
            LoadingState(Modifier.padding(padding))
            return@Scaffold
        }
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Column(
                Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Status(s)
                s.error?.let { ErrorNote(it) }
                when {
                    !s.ready && s.hasBackup && !startingFresh -> {
                        Heading("Restore your key")
                        Panel {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Explain("Enter your backup PIN to read your encrypted messages on this phone.")
                                PinFields("Backup PIN", s.busy, "Restore") { vm.restore(it) }
                            }
                        }
                        TextButton(onClick = { confirmFresh = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text("Forgot the PIN? Start again", color = Lambrk.colors.error)
                        }
                    }

                    !s.ready -> Setup(s, vm::create)
                    else -> {
                        Panel {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Encrypt this chat", fontWeight = FontWeight.SemiBold)
                                    Explain("Only people in this chat can read it")
                                }
                                Spacer(Modifier.width(12.dp))
                                LambrkSwitch(s.wanted, { on -> if (on) vm.setEncrypted(true) else confirmOff = true }, enabled = !s.busy)
                            }
                            HorizontalDivider(color = Lambrk.colors.border)
                            Expandable("What changes while it's on") {
                                Point("AI replies and catch-up summaries are unavailable.")
                                Point("Forwarding to a chat that isn't encrypted makes that copy readable by our servers.")
                                Point("Shared places are shown on Google Maps, so Google sees the spot when a map loads.")
                                Point("Files can be up to 25 MB.")
                                Point("The web app can't read encrypted messages.")
                                Point("Messages sent before stay as they were.")
                            }
                        }

                        Heading("Security codes")
                        s.peers.forEach { peer -> CodeCard(peer, s.busy) { vm.dismissChange(peer) } }
                        Explain("Set up automatically. To be sure nobody is in the middle, check that both phones show the same numbers.")

                        Heading("Key backup")
                        Panel {
                            ActionRow(
                                Icons.Filled.VpnKey,
                                if (s.hasBackup) "Backed up" else "Not backed up",
                                if (s.hasBackup) "A PIN-locked copy of your key is on our servers" else "Lose this phone and your encrypted messages are gone",
                                good = s.hasBackup,
                            )
                            HorizontalDivider(color = Lambrk.colors.border)
                            Link(if (s.hasBackup) "Change PIN" else "Turn on backup", !s.busy) { choosingPin = true }
                            if (s.hasBackup) {
                                HorizontalDivider(color = Lambrk.colors.border)
                                Link("Remove backup", !s.busy, danger = true) { confirmRemove = true }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (choosingPin) PinSheet(s.hasBackup, s.busy, { choosingPin = false }) { vm.setBackup(it); choosingPin = false }
    if (confirmFresh) ConfirmDialog(
        "Start again?", "Messages encrypted with your old key can never be read again.", "Start again",
        { startingFresh = true }, { confirmFresh = false },
    )
    if (confirmOff) ConfirmDialog(
        "Turn encryption off?", "New messages in this chat will be readable by our servers, for everyone in it.", "Turn off",
        { vm.setEncrypted(false) }, { confirmOff = false },
    )
    if (confirmRemove) ConfirmDialog(
        "Remove backup?", "Your key will be only on this phone. If you lose it, your encrypted messages are gone for good.", "Remove",
        { vm.setBackup(null) }, { confirmRemove = false },
    )
}
