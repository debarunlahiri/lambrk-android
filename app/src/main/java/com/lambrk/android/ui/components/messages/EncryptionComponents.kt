package com.lambrk.android.ui.components.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.screens.messages.MIN_PIN
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.messages.EncryptionState
import com.lambrk.android.ui.viewmodels.messages.Peer
import com.lambrk.android.ui.viewmodels.shared.*

/** Where the chat stands, at a glance. */
@Composable
internal fun Status(s: EncryptionState) {
    val c = Lambrk.colors
    val (icon, title, detail) = when {
        !s.ready -> Triple(Icons.Filled.VpnKey, "Set up your key", "This phone needs a key before it can read encrypted messages.")
        s.encrypted -> Triple(
            Icons.Filled.Lock,
            "Encrypted",
            "Messages, photos, videos and files are locked on your phone. Lambrk's servers can't read them."
        )

        s.wanted -> Triple(
            Icons.Filled.HourglassTop,
            "Almost there",
            "Encryption starts by itself once everyone has opened the updated app. Until then our servers can read messages."
        )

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
        Text(
            detail,
            style = MaterialTheme.typography.bodyMedium,
            color = c.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}

/** The two ways of keeping a new key; tap one to read what it means. */
@Composable
internal fun Setup(s: EncryptionState, onCreate: (String?) -> Unit) {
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
        Button(
            onClick = { onCreate(null) },
            enabled = !s.busy,
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) { Text("Set up on this phone") }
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
internal fun CodeCard(peer: Peer, busy: Boolean, onSeen: () -> Unit) {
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
internal fun PinSheet(changing: Boolean, busy: Boolean, onDismiss: () -> Unit, onPin: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                if (changing) "Change PIN" else "Turn on backup",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Explain("We never receive your PIN and can't reset it. A longer PIN or a phrase is safer.")
            PinFields("New PIN or phrase", busy, "Save", confirm = true, onPin = onPin)
        }
    }
}

@Composable
internal fun Heading(text: String) = Text(
    text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
)

@Composable
internal fun Explain(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = Lambrk.colors.muted)

@Composable
internal fun Point(text: String) = Row {
    Explain("•")
    Spacer(Modifier.width(8.dp))
    Explain(text)
}

@Composable
internal fun ErrorNote(text: String) = Text(
    text, color = Lambrk.colors.error, style = MaterialTheme.typography.bodyMedium,
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Lambrk.colors.error.copy(alpha = 0.12f)).padding(14.dp),
)

@Composable
internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Lambrk.colors.surface).border(1.dp, Lambrk.colors.border, shape),
        content = content
    )
}

@Composable
internal fun Expandable(title: String, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Icon(
                if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                if (open) "Show less" else "Show more",
                tint = Lambrk.colors.muted
            )
        }
        if (open) content()
    }
}

@Composable
internal fun ActionRow(icon: ImageVector, title: String, detail: String, good: Boolean) {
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
internal fun Link(label: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) = Text(
    label, fontWeight = FontWeight.SemiBold,
    color = if (danger) Lambrk.colors.error else Lambrk.colors.foreground,
    modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(16.dp),
)

@Composable
internal fun PinFields(label: String, busy: Boolean, button: String, confirm: Boolean = false, onPin: (String) -> Unit) {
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
