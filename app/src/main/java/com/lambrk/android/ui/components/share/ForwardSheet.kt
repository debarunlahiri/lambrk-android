package com.lambrk.android.ui.components.share

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.forwardedManyTimes
import com.lambrk.android.ui.components.LoadingState
import com.lambrk.android.ui.screens.share.TargetCell
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.share.ShareViewModel

/** Pick the people and groups a chat message goes on to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForwardSheet(messages: List<ChatMessage>, onDismiss: () -> Unit, vm: ShareViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val c = Lambrk.colors
    val onlyOne = messages.any { it.forwardedManyTimes }

    LaunchedEffect(messages.firstOrNull()?.id) { vm.load() }
    LaunchedEffect(s.sent) {
        if (s.sent) {
            android.widget.Toast.makeText(context, "Forwarded", android.widget.Toast.LENGTH_SHORT).show()
            vm.load()
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(
                "Forward to",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            if (onlyOne) Text(
                "Forwarded many times, so it can go to one chat at a time.",
                color = c.muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            when {
                s.loading -> LoadingState(Modifier.height(220.dp))
                s.targets.isEmpty() -> Text("No one to forward to yet.", color = c.muted, modifier = Modifier.padding(20.dp))
                else -> LazyVerticalGrid(
                    GridCells.Fixed(4), modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(s.targets, key = { it.key }) { target ->
                        TargetCell(target, target.key in s.selected) {
                            vm.toggle(
                                target.key,
                                onlyOne
                            )
                        }
                    }
                }
            }
            s.error?.let {
                Text(
                    it,
                    color = c.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            Button(
                onClick = { vm.forward(messages) }, enabled = s.selected.isNotEmpty() && !s.sending, shape = CircleShape,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(50.dp),
            ) { Text(if (s.sending) "Forwarding…" else "Forward", fontWeight = FontWeight.SemiBold) }
        }
    }
}
