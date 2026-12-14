package com.lambrk.android.ui.base

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.lambrk.android.ui.components.LoginRequiredDialog
import com.lambrk.android.ui.navigation.AppNavigator
import kotlinx.coroutines.flow.Flow

val LocalSnackbar = staticCompositionLocalOf { SnackbarHostState() }

/** Shows messages in the app snackbar and a sign-in prompt when an action needs an account. */
@Composable
fun CollectEvents(events: Flow<UiEvent>, nav: AppNavigator) {
    val snackbar = LocalSnackbar.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var loginAction by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(events, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            events.collect { e ->
                when (e) {
                    is UiEvent.Message -> snackbar.showSnackbar(e.text)
                    is UiEvent.LoginRequired -> loginAction = e.action
                    is UiEvent.Navigate -> nav.open(e.route)
                }
            }
        }
    }
    loginAction?.let { action ->
        LoginRequiredDialog(action, onDismiss = { loginAction = null }, onSignIn = { loginAction = null; nav.login() })
    }
}
