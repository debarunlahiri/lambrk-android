package com.lambrk.android.ui.screens.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.components.BrandText
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.auth.AgreeToRules
import com.lambrk.android.ui.components.auth.AuthField
import com.lambrk.android.ui.components.auth.ErrorBanner
import com.lambrk.android.ui.components.auth.GoogleButton
import com.lambrk.android.ui.components.auth.LogoMark
import com.lambrk.android.ui.components.auth.OrDivider
import com.lambrk.android.ui.components.auth.PasswordField
import com.lambrk.android.ui.components.auth.PrimaryButton
import com.lambrk.android.ui.components.auth.VerifyPanel
import com.lambrk.android.ui.components.auth.requestGoogleIdToken
import com.lambrk.android.ui.navigation.AuthSheetMode
import com.lambrk.android.ui.navigation.LambrkMotion
import com.lambrk.android.ui.screens.accounts.AccountRow
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.accounts.AccountsViewModel
import com.lambrk.android.ui.viewmodels.auth.AuthViewModel
import com.lambrk.android.ui.viewmodels.auth.UsernameStatus
import kotlinx.coroutines.launch

// ─── Sign-in bottom sheet ───


/**
 * Sign in / create account, shown as a modal bottom sheet over whatever screen the user is on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthBottomSheet(
    initialMode: AuthSheetMode,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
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
        onDone()
    }

    LaunchedEffect(s.done) {
        if (s.done == null) return@LaunchedEffect
        sheetState.hide()
        vm.consumeDone()
        onDone()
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
                            AuthField(
                                "Email or username",
                                s.username,
                                vm::onUsername,
                                error = s.fieldErrors["username"],
                                keyboardType = KeyboardType.Email
                            )
                            PasswordField("Password", s.password, vm::onPassword, onDone = vm::login, error = s.fieldErrors["password"])
                        } else if (s.step == 0) {
                            AuthField("Your name", s.name, vm::onName, capitalization = KeyboardCapitalization.Words)
                            com.lambrk.android.ui.components.BirthDateField(s.dateOfBirth, vm::onDateOfBirth)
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
                            AuthField(
                                "Email",
                                s.regEmail,
                                vm::onRegEmail,
                                keyboardType = KeyboardType.Email,
                                supporting = "We'll send a code to confirm it"
                            )
                            PasswordField("Password", s.regPassword, vm::onRegPassword, onDone = vm::register, error = null)
                            AgreeToRules()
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
