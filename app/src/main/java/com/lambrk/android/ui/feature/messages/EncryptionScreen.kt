package com.lambrk.android.ui.feature.messages

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.lambrk.android.core.common.toAppException
import com.lambrk.android.core.crypto.E2eeCrypto
import com.lambrk.android.core.crypto.E2eeManager
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.network.api.E2eeChatDto
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.ChatEncryptionRoute
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

private const val MIN_PIN = 6

/** One other person in the chat, as far as encryption goes. */
data class Peer(val userId: String, val name: String, val publicKey: String?, val code: String?, val changed: Boolean)

data class EncryptionState(
    val loading: Boolean = true,
    val encrypted: Boolean = false,
    /** What the switch is set to; it takes effect once everyone has a key. */
    val wanted: Boolean = false,
    /** This phone holds the key the server knows for me. */
    val ready: Boolean = false,
    /** The server has a key for me, so another phone or install set one up. */
    val hasServerKey: Boolean = false,
    val hasBackup: Boolean = false,
    val peers: List<Peer> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class EncryptionViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val manager: E2eeManager,
    private val session: SessionManager,
) : ViewModel() {
    private val conversationId = savedState.toRoute<ChatEncryptionRoute>().conversationId
    private val _state = MutableStateFlow(EncryptionState())
    val state = _state.asStateFlow()

    /** Does [work], then reads everything again. */
    fun run(work: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                // Stretching a PIN takes a moment; not on the screen's thread.
                withContext(Dispatchers.Default) { work() }
                reload()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, busy = false, error = e.toAppException().message) }
            }
        }
    }

    init { run {} }

    private suspend fun reload() {
        // Setting up when the app started may not have got through; without a key there is no code to show.
        manager.ensureKey()
        val chat: E2eeChatDto = manager.chat(conversationId)
        val server = manager.serverKey()
        val mine = manager.myPublicKey()
        val changed = manager.noteKeys(chat)
        val me = session.currentUser?.id
        _state.update {
            EncryptionState(
                loading = false,
                encrypted = chat.encrypted,
                wanted = chat.wanted,
                ready = mine != null && mine == server.publicKey,
                hasServerKey = server.publicKey != null,
                hasBackup = server.backup != null,
                peers = chat.members.filter { m -> m.userId != me }.map { m ->
                    Peer(m.userId, m.name, m.publicKey, if (mine != null && m.publicKey != null) E2eeCrypto.safetyCode(mine, m.publicKey) else null, m.userId in changed)
                },
            )
        }
    }

    /** Looks again without a spinner, so a code appears as soon as the other person's phone has a key. */
    suspend fun refresh() {
        if (_state.value.busy || _state.value.loading) return
        try {
            withContext(Dispatchers.Default) { reload() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The next look will do.
        }
    }

    fun create(pin: String?) = run { manager.create(pin) }
    fun restore(pin: String) = run { manager.restore(pin) }
    fun setBackup(pin: String?) = run { manager.setBackup(pin) }
    fun setEncrypted(on: Boolean) = run { manager.setEncrypted(conversationId, on) }
    fun dismissChange(peer: Peer) = run { manager.dismissChange(peer.userId) }
}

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

/** Where the chat stands, at a glance. */
@Composable
private fun Status(s: EncryptionState) {
    val c = Lambrk.colors
    val (icon, title, detail) = when {
        !s.ready -> Triple(Icons.Filled.VpnKey, "Set up your key", "This phone needs a key before it can read encrypted messages.")
        s.encrypted -> Triple(Icons.Filled.Lock, "Encrypted", "Messages, photos, videos and files are locked on your phone. Lambrk's servers can't read them.")
        s.wanted -> Triple(Icons.Filled.HourglassTop, "Almost there", "Encryption starts by itself once everyone has opened the updated app. Until then our servers can read messages.")
        else -> Triple(Icons.Filled.LockOpen, "Not encrypted", "Messages in this chat can be read by our servers.")
    }
    val tint = if (s.ready && s.encrypted) c.success else c.muted
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp).clip(CircleShape).background(tint.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(38.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp))
    }
}

/** The two ways of keeping a new key; tap one to read what it means. */
@Composable
private fun Setup(s: EncryptionState, onCreate: (String?) -> Unit) {
    var backup by remember { mutableStateOf(true) }
    Heading("Choose how to keep your key")
    if (s.hasServerKey) Explain("A key was made on another phone or an earlier install. A new one can't read messages encrypted before, and others will see a new security code for you.")
    Option(
        "Backup with a PIN", "Recommended. Get old messages back on a new phone.", backup, { backup = true },
        listOf(
            "A copy of your key, locked with your PIN, is kept on our servers.",
            "We never receive the PIN and can't reset it.",
            "Someone with the server copy could try PINs one by one, so a longer PIN or a phrase is safer.",
        ),
    )
    Option(
        "This phone only", "Most private. Nothing is kept on our servers.", !backup, { backup = false },
        listOf(
            "Your key never leaves this phone.",
            "If you uninstall, clear data, lose or change the phone, your encrypted messages are gone for good.",
        ),
    )
    if (backup) {
        PinFields("New PIN or phrase", s.busy, "Set up with backup", confirm = true) { onCreate(it) }
    } else {
        Button(onClick = { onCreate(null) }, enabled = !s.busy, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Set up on this phone") }
    }
}

@Composable
private fun Option(title: String, summary: String, selected: Boolean, onSelect: () -> Unit, points: List<String>) {
    val c = Lambrk.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.foreground else c.border, shape)
            .selectable(selected = selected, onClick = onSelect).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Explain(summary)
            }
            RadioButton(selected = selected, onClick = null)
        }
        if (selected) points.forEach { Point(it) }
    }
}

/** One person's code, in blocks that are easy to read aloud. */
@Composable
private fun CodeCard(peer: Peer, busy: Boolean, onSeen: () -> Unit) {
    val c = Lambrk.colors
    Panel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(null, peer.name.take(1).uppercase(), 36.dp)
                Spacer(Modifier.width(10.dp))
                Text(peer.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (peer.code != null) Icon(Icons.Filled.VerifiedUser, null, tint = c.success, modifier = Modifier.size(18.dp))
            }
            if (peer.code == null) {
                Explain("Their code appears once they open the updated app.")
            } else {
                peer.code.split(" ").chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { Text(it, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Monospace) }
                    }
                }
            }
            if (peer.changed) {
                Explain("Their code changed, usually because they reinstalled or changed phone.")
                TextButton(onClick = onSeen, enabled = !busy) { Text("OK") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PinSheet(changing: Boolean, busy: Boolean, onDismiss: () -> Unit, onPin: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(if (changing) "Change PIN" else "Turn on backup", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Explain("We never receive your PIN and can't reset it. A longer PIN or a phrase is safer.")
            PinFields("New PIN or phrase", busy, "Save", confirm = true, onPin = onPin)
        }
    }
}

@Composable
private fun Heading(text: String) = Text(
    text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
)

@Composable
private fun Explain(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = Lambrk.colors.muted)

@Composable
private fun Point(text: String) = Row {
    Explain("•")
    Spacer(Modifier.width(8.dp))
    Explain(text)
}

@Composable
private fun ErrorNote(text: String) = Text(
    text, color = Lambrk.colors.error, style = MaterialTheme.typography.bodyMedium,
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Lambrk.colors.error.copy(alpha = 0.12f)).padding(14.dp),
)

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Lambrk.colors.surface).border(1.dp, Lambrk.colors.border, shape), content = content)
}

@Composable
private fun Expandable(title: String, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (open) "Show less" else "Show more", tint = Lambrk.colors.muted)
        }
        if (open) content()
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, detail: String, good: Boolean) {
    val tint = if (good) Lambrk.colors.success else Lambrk.colors.muted
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Explain(detail)
        }
    }
}

@Composable
private fun Link(label: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) = Text(
    label, fontWeight = FontWeight.SemiBold,
    color = if (danger) Lambrk.colors.error else Lambrk.colors.foreground,
    modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(16.dp),
)

@Composable
private fun PinFields(label: String, busy: Boolean, button: String, confirm: Boolean = false, onPin: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    val field: @Composable (String, String, String?, (String) -> Unit) -> Unit = { value, hint, note, change ->
        OutlinedTextField(
            value = value, onValueChange = change, label = { Text(hint) }, singleLine = true, shape = RoundedCornerShape(16.dp),
            visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { shown = !shown }) {
                    Icon(if (shown) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (shown) "Hide" else "Show")
                }
            },
            supportingText = note?.let { { Text(it) } },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    field(pin, label, if (confirm) "At least $MIN_PIN characters" else null) { pin = it }
    if (confirm) field(again, "Type it again", if (again.isNotEmpty() && again != pin) "These don't match yet" else null) { again = it }
    Button(
        onClick = { onPin(pin) },
        // Restoring takes whatever was chosen before; a new one has to be long enough and typed twice.
        enabled = !busy && if (confirm) pin.length >= MIN_PIN && pin == again else pin.isNotEmpty(),
        modifier = Modifier.fillMaxWidth().height(50.dp),
    ) { Text(button, fontWeight = FontWeight.SemiBold) }
}
