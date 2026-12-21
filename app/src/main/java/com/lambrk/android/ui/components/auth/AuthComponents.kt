package com.lambrk.android.ui.components.auth

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.auth.AuthViewModel
import com.lambrk.android.ui.viewmodels.auth.VerifyUi

// ─── Sign-in bottom sheet ───


/** What creating an account agrees to, each a tap away. */
@Composable
internal fun AgreeToRules() {
    var open by remember { mutableStateOf<com.lambrk.android.ui.components.safety.LegalPage?>(null) }
    Text("By creating an account you agree to these:", style = MaterialTheme.typography.bodySmall)
    com.lambrk.android.ui.components.safety.LegalPage.entries.forEach { page ->
        Text(
            page.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold,
            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
            modifier = Modifier.clickable { open = page }.padding(vertical = 2.dp),
        )
    }
    open?.let { page -> com.lambrk.android.ui.components.safety.LegalDialog(page) { open = null } }
}

// ─── Email code step ───

/** Where the code went, the six digits, "resend", and (for an old account with no email) a field for the address. */
@Composable
internal fun VerifyPanel(v: VerifyUi, vm: AuthViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (v.email != null) {
            Text(
                if (v.verified) "Your email ${v.email} is verified." else "We sent a code to ${v.email}. It expires in 10 minutes.",
                style = MaterialTheme.typography.bodyMedium,
                color = Lambrk.colors.muted,
            )
        } else {
            Text(
                "Add an email address to keep your account. We'll send a code to confirm it.",
                style = MaterialTheme.typography.bodyMedium,
                color = Lambrk.colors.muted,
            )
            AuthField(
                "Email",
                v.newEmail,
                vm::onNewEmail,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done,
                onDone = vm::sendCode
            )
        }
        if (!v.verified && v.email != null) {
            OutlinedTextField(
                value = v.code,
                onValueChange = vm::onCode,
                label = { Text("6-digit code") },
                singleLine = true,
                isError = v.error != null,
                textStyle = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 8.sp, textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.verifyCode() }),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        v.info?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Lambrk.colors.muted) }
        v.error?.let { ErrorBanner(it) }

        if (v.verified) {
            PrimaryButton(text = "Back to sign in", loading = false, onClick = vm::leaveVerify)
        } else {
            if (v.email != null) PrimaryButton(text = "Verify", loading = v.busy, enabled = v.code.length == 6, onClick = vm::verifyCode)
            else PrimaryButton(text = "Send code", loading = v.busy, enabled = v.newEmail.isNotBlank(), onClick = vm::sendCode)
            if (v.email != null) {
                TextButton(onClick = vm::sendCode, enabled = !v.busy && v.resendIn <= 0, modifier = Modifier.fillMaxWidth()) {
                    Text(if (v.resendIn > 0) "Send a new code in ${v.resendIn}s" else "Send a new code")
                }
            }
            TextButton(onClick = vm::leaveVerify, modifier = Modifier.fillMaxWidth()) { Text("Back") }
        }
    }
}

// ─── Shared pieces ───

@Composable
internal fun LogoMark(size: androidx.compose.ui.unit.Dp) {
    Image(
        painter = androidx.compose.ui.res.painterResource(com.lambrk.android.R.drawable.lambrk_logo),
        contentDescription = "Lambrk",
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)),
    )
}

@Composable
internal fun PrimaryButton(text: String, loading: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = CircleShape,
        contentPadding = ButtonDefaults.ContentPadding,
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.onPrimary)
        } else {
            Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun GoogleButton(loading: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val c = Lambrk.colors
    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = CircleShape,
        color = c.surface,
        modifier = Modifier.fillMaxWidth().height(56.dp),
    ) {
        Box(Modifier.fillMaxSize().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            // Logo tile on the left, label centred.
            Box(
                Modifier.align(Alignment.CenterStart).size(36.dp).background(Color.White, CircleShape).border(1.dp, c.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF4285F4))
                else GoogleLogo(Modifier.size(18.dp))
            }
            Text(
                if (loading) "Signing in..." else "Continue with Google",
                color = c.foreground,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** The four-colour Google "G", drawn as arcs so it needs no image asset. */
@Composable
private fun GoogleLogo(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = size.minDimension * 0.2f
        val inset = stroke / 2f
        val box = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
        val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
        fun arc(color: Color, start: Float, sweep: Float) =
            drawArc(
                color,
                start,
                sweep,
                useCenter = false,
                topLeft = topLeft,
                size = box,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke)
            )
        arc(Color(0xFFEA4335), 215f, 95f)   // red, top
        arc(Color(0xFFFBBC05), 140f, 80f)   // yellow, left
        arc(Color(0xFF34A853), 50f, 95f)    // green, bottom
        arc(Color(0xFF4285F4), 350f, 65f)   // blue, right
        // Blue bar of the G
        drawLine(
            Color(0xFF4285F4),
            start = androidx.compose.ui.geometry.Offset(size.width * 0.5f, size.height / 2f),
            end = androidx.compose.ui.geometry.Offset(size.width - inset, size.height / 2f),
            strokeWidth = stroke,
        )
    }
}

@Composable
internal fun OrDivider() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = Lambrk.colors.border)
        Text("  or  ", color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(Modifier.weight(1f), color = Lambrk.colors.border)
    }
}

@Composable
internal fun AuthField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    error: String? = null,
    supporting: String? = null,
    imeAction: ImeAction = ImeAction.Next,
    onDone: () -> Unit = {},
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = (error ?: supporting)?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(capitalization = capitalization, keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun PasswordField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
    error: String?,
    imeAction: ImeAction = ImeAction.Done,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Fa.EyeSlash else Fa.Eye,
                    if (visible) "Hide password" else "Show password",
                )
            }
        },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun ErrorBanner(text: String) {
    Text(
        text,
        color = Lambrk.colors.error,
        textAlign = TextAlign.Start,
        modifier = Modifier
            .fillMaxWidth()
            .background(Lambrk.colors.error.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
            .padding(14.dp),
    )
}
