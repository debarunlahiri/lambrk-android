package com.lambrk.android.ui.screens.safety

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.ui.components.BirthDateField
import com.lambrk.android.ui.components.MINIMUM_AGE
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.safety.AgeViewModel

/** Nothing else can be done until an adult's date of birth is on the account. */
@Composable
fun AgeGate(vm: AgeViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    if (s.closed) {
        AlertDialog(
            onDismissRequest = vm::dismissClosed,
            title = { Text("Account closed", fontWeight = FontWeight.Bold) },
            text = { Text("You must be at least $MINIMUM_AGE to use Lambrk.") },
            confirmButton = { TextButton(onClick = vm::dismissClosed) { Text("OK") } },
        )
        return
    }
    if (!s.needed) return
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text("Your date of birth", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "We need it to keep Lambrk safe. It is private and never shown on your profile.",
                    color = Lambrk.colors.muted,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                BirthDateField(s.dateOfBirth, vm::choose)
                s.note?.let { Spacer(Modifier.height(8.dp)); Text(it, color = Lambrk.colors.error) }
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = vm::save,
                    enabled = s.dateOfBirth.isNotEmpty() && !s.busy,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) { Text("Continue") }
            }
        }
    }
}
