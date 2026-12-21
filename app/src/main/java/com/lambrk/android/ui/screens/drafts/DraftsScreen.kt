package com.lambrk.android.ui.screens.drafts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambrk.android.core.upload.Draft
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.ComposeKind
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.drafts.DraftsViewModel
import com.lambrk.android.ui.viewmodels.shared.*

@Composable
fun DraftsScreen(nav: AppNavigator, vm: DraftsViewModel = hiltViewModel()) {
    val drafts by vm.drafts.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    var toDelete by remember { mutableStateOf<Draft?>(null) }

    Scaffold(topBar = { LambrkTopBar("Drafts", onBack = nav::back) }) { padding ->
        if (drafts.isEmpty()) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                    Text("No drafts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Posts that fail to upload are saved here so you never lose them.", color = c.muted)
                }
            }
        } else {
            LazyColumn(
                Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(drafts, key = { it.id }) { d ->
                    val running = active.firstOrNull { it.draftId == d.id }
                    Column(
                        Modifier.animateItem().fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val thumb = vm.thumbnail(d)
                            Box(
                                Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(c.fill),
                                contentAlignment = Alignment.Center
                            ) {
                                if (thumb != null) AsyncImage(
                                    thumb,
                                    null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                                else Icon(Fa.Video, null, tint = c.onAccent)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(kindLabel(d.kind), fontWeight = FontWeight.Bold)
                                Text(
                                    d.caption.ifBlank { "No caption" }, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        if (running != null) {
                            LinearProgressIndicator(
                                progress = { running.progress },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                color = c.accent,
                                trackColor = c.border,
                                drawStopIndicator = {},
                            )
                            Text(
                                if (running.preparing) "Preparing..." else "Uploading ${(running.progress * 100).toInt()}%",
                                color = c.muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            Text(
                                d.lastError ?: "Not published yet",
                                color = if (d.lastError != null) c.error else c.muted,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { vm.retry(d.id) },
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
                                ) { Text("Try again") }
                                OutlinedButton(onClick = { toDelete = d }, shape = RoundedCornerShape(50)) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }

    toDelete?.let { d ->
        ConfirmDialog(
            "Delete draft?",
            "This removes it and its media for good.",
            "Delete",
            onConfirm = { vm.discard(d.id) },
            onDismiss = { toDelete = null })
    }
}

private fun kindLabel(kind: String) = when (kind) {
    ComposeKind.STORY -> "Story"
    ComposeKind.LOOPMIX -> "LoopMix"
    ComposeKind.VIDEO -> "Video"
    else -> "Post"
}
