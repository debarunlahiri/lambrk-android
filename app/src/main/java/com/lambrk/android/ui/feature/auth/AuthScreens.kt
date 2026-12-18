package com.lambrk.android.ui.feature.auth

import androidx.compose.ui.text.input.KeyboardCapitalization
import com.lambrk.android.ui.components.Fa
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.components.BrandText
import com.lambrk.android.ui.feature.accounts.AccountRow
import com.lambrk.android.ui.feature.accounts.AccountsViewModel
import com.lambrk.android.ui.navigation.AuthSheetMode
import com.lambrk.android.ui.navigation.LambrkMotion
import com.lambrk.android.ui.theme.Lambrk
import kotlinx.coroutines.launch

// ─── Sign-in bottom sheet ───

/**
 * Sign in / create account, shown as a modal bottom sheet over whatever screen the user is on.
 * [onDone] receives `true` when a new account still needs the full-screen setup step.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthBottomSheet(
    initialMode: AuthSheetMode,
    onDismiss: () -> Unit,
    onDone: (needsSetup: Boolean) -> Unit,
    initialUsername: String? = null,
    vm: AuthViewModel = hiltViewModel(),
    accountsVm: AccountsViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var mode by rememberSaveable { mutableStateOf(initialMode) }

    val currentUser by accountsVm.currentUser.collectAsStateWithLifecycle()
    val saved by accountsVm.accounts.collectAsStateWithLifecycle()
    val switch by accountsVm.state.collectAsStateWithLifecycle()

    LaunchedEffect(initialUsername) { initialUsername?.let(vm::onUsername) }
    LaunchedEffect(switch.done) {
        if (!switch.done) return@LaunchedEffect
        sheetState.hide()
        accountsVm.reset()
        onDone(false)
    }

    LaunchedEffect(s.done) {
        val done = s.done ?: return@LaunchedEffect
        sheetState.hide()
        vm.consumeDone()
        onDone(done.needsSetup)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LogoMark(40.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    if (s.verify != null) {
                        Text("Check your email", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Enter the 6-digit code",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Lambrk.colors.muted,
                        )
                    } else {
                    Row {
                        Text(
                            if (mode == AuthSheetMode.SIGN_IN) "Welcome " else "Join ",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        BrandText(
                            if (mode == AuthSheetMode.SIGN_IN) "back" else "Lambrk",
                            MaterialTheme.typography.headlineSmall,
                        )
                    }
                    Text(
                        if (mode == AuthSheetMode.SIGN_IN) "Sign in to keep going" else if (s.step == 0) "Step 1 of 2: about you" else "Step 2 of 2: your account",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Lambrk.colors.muted,
                    )
                    }
                }
            }

            // Signed out: one tap goes back into a saved account.
            val oneTap = saved.filterNot { it.needsSignIn }
            if (s.verify == null && currentUser == null && mode == AuthSheetMode.SIGN_IN && oneTap.isNotEmpty()) {
                oneTap.forEach { account ->
                    AccountRow(
                        user = account.user,
                        subtitle = "@${account.user.username}",
                        enabled = switch.switchingId == null && !s.loading && !s.googleLoading,
                        onClick = { accountsVm.switchTo(account.user.id) },
                    ) {
                        if (switch.switchingId == account.user.id) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Fa.ChevronRight, null, Modifier.size(14.dp), tint = Lambrk.colors.muted)
                    }
                }
                switch.error?.let { ErrorBanner(it) }
                OrDivider()
            }

            val verify = s.verify
            if (verify != null) {
                VerifyPanel(verify, vm)
            } else {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AuthSheetMode.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = mode == option,
                        onClick = {
                            mode = option
                            vm.clearError()
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, AuthSheetMode.entries.size),
                    ) { Text(if (option == AuthSheetMode.SIGN_IN) "Sign in" else "Create account") }
                }
            }

            GoogleButton(
                loading = s.googleLoading,
                enabled = !s.loading && !s.googleLoading,
                onClick = {
                    vm.onGoogleStarted()
                    scope.launch { vm.onGoogleResult(requestGoogleIdToken(context)) }
                },
            )
            OrDivider()

            // Forms slide sideways when switching tabs (no fade).
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    val spec = tween<androidx.compose.ui.unit.IntOffset>(LambrkMotion.MEDIUM, easing = LambrkMotion.Emphasized)
                    slideInHorizontally(spec) { it * dir } togetherWith slideOutHorizontally(spec) { -it * dir }
                },
                label = "authMode",
            ) { current ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (current == AuthSheetMode.SIGN_IN) {
                        AuthField("Email or username", s.username, vm::onUsername, error = s.fieldErrors["username"], keyboardType = KeyboardType.Email)
                        PasswordField("Password", s.password, vm::onPassword, onDone = vm::login, error = s.fieldErrors["password"])
                    } else if (s.step == 0) {
                        AuthField("Your name", s.name, vm::onName, capitalization = KeyboardCapitalization.Words)
                        AuthField(
                            label = "Bio (optional)",
                            capitalization = KeyboardCapitalization.Sentences,
                            value = s.bio,
                            onChange = vm::onBio,
                            supporting = "${s.bio.length}/160",
                            imeAction = ImeAction.Done,
                            onDone = vm::nextStep,
                        )
                    } else {
                        val status = s.usernameStatus
                        AuthField(
                            label = "Username",
                            value = s.regUsername,
                            onChange = vm::onRegUsername,
                            error = (status as? UsernameStatus.Unavailable)?.message,
                            supporting = when (status) {
                                UsernameStatus.Checking -> "Checking..."
                                UsernameStatus.Available -> "@${s.regUsername} is available"
                                else -> "Letters, numbers and underscores"
                            },
                            imeAction = ImeAction.Next,
                        )
                        (status as? UsernameStatus.Unavailable)?.suggestion?.let { sug ->
                            TextButton(onClick = { vm.onRegUsername(sug) }) { Text("Try @$sug") }
                        }
                        AuthField("Email", s.regEmail, vm::onRegEmail, keyboardType = KeyboardType.Email, supporting = "We'll send a code to confirm it")
                        PasswordField("Password", s.regPassword, vm::onRegPassword, onDone = vm::register, error = null)
                    }
                }
            }

            s.error?.let { ErrorBanner(it) }

            val signIn = mode == AuthSheetMode.SIGN_IN
            PrimaryButton(
                text = if (signIn) "Sign in" else if (s.step == 0) "Continue" else "Create account",
                loading = s.loading,
                enabled = !s.googleLoading && (signIn || s.step == 0 || (s.usernameStatus == UsernameStatus.Available && s.regEmail.isNotBlank() && s.regPassword.isNotEmpty())),
                onClick = if (signIn) vm::login else if (s.step == 0) vm::nextStep else vm::register,
            )
            if (!signIn && s.step == 1) {
                TextButton(onClick = vm::previousStep, modifier = Modifier.fillMaxWidth()) { Text("Back") }
            }
            }
        }
    }
}

// ─── Email code step ───

/** Where the code went, the six digits, "resend", and (for an old account with no email) a field for the address. */
@Composable
private fun VerifyPanel(v: VerifyUi, vm: AuthViewModel) {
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
            AuthField("Email", v.newEmail, vm::onNewEmail, keyboardType = KeyboardType.Email, imeAction = ImeAction.Done, onDone = vm::sendCode)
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

// ─── Account setup (full screen) ───

/** Shown after a new account is created: recovery key, QR and an optional password. */
@Composable
fun SetupScreen(
    onFinished: () -> Unit,
    vm: SetupViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(s.finished) { if (s.finished) onFinished() }
    val setup = s.setup
    LaunchedEffect(setup) { if (setup == null) onFinished() }
    if (setup == null) return

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        LogoMark(56.dp)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Text("You're in, ", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                BrandText("@${setup.username}", MaterialTheme.typography.headlineLarge)
            }
            Text("Two quick steps to keep your account safe.", color = Lambrk.colors.muted)
        }

        setup.recoveryToken?.let { token ->
            SetupCard(step = 1, title = "Save your recovery key") {
                Text(
                    "It's the only way back in if you forget your password. We can't show it again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Lambrk.colors.muted,
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Fa.Key, null, tint = Lambrk.colors.accent)
                        Spacer(Modifier.width(12.dp))
                        Text(token, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                        IconButton(onClick = { clipboard.setText(AnnotatedString(token)) }) {
                            Icon(Fa.Copy, "Copy recovery key")
                        }
                    }
                }
                setup.recoveryQrDataUrl?.let { QrImage(it) }
            }
        }

        if (!setup.viaGoogle) {
            SetupCard(step = if (setup.recoveryToken != null) 2 else 1, title = "Choose a password") {
                Text(
                    "We generated one for you. Set your own now, or skip and do it later in Settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Lambrk.colors.muted,
                )
                PasswordField("New password", s.password, vm::onPassword, onDone = {}, error = null, imeAction = ImeAction.Next)
                PasswordField("Confirm password", s.confirm, vm::onConfirm, onDone = vm::finish, error = null)
            }
        }

        s.error?.let { ErrorBanner(it) }

        PrimaryButton(
            text = if (s.password.isEmpty()) "Continue to Lambrk" else "Save and continue",
            loading = s.saving,
            onClick = vm::finish,
        )
    }
}

@Composable
private fun SetupCard(step: Int, title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, Lambrk.colors.border),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(28.dp).background(Lambrk.colors.fill, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("$step", color = Lambrk.colors.onAccent, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            content()
        }
    }
}

@Composable
private fun QrImage(dataUrl: String) {
    val bitmap = remember(dataUrl) {
        runCatching {
            val bytes = Base64.decode(dataUrl.substringAfter("base64,"), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    } ?: return
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(20.dp), color = Color.White) {
            Image(bitmap, "Recovery key QR code", Modifier.padding(12.dp).size(168.dp))
        }
    }
}

// ─── Shared pieces ───

@Composable
private fun LogoMark(size: androidx.compose.ui.unit.Dp) {
    Image(
        painter = androidx.compose.ui.res.painterResource(com.lambrk.android.R.drawable.lambrk_logo),
        contentDescription = "Lambrk",
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)),
    )
}

@Composable
private fun PrimaryButton(text: String, loading: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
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
private fun GoogleButton(loading: Boolean, enabled: Boolean, onClick: () -> Unit) {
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
            drawArc(color, start, sweep, useCenter = false, topLeft = topLeft, size = box, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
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
private fun OrDivider() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = Lambrk.colors.border)
        Text("  or  ", color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
        HorizontalDivider(Modifier.weight(1f), color = Lambrk.colors.border)
    }
}

@Composable
private fun AuthField(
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
private fun PasswordField(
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
private fun ErrorBanner(text: String) {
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
