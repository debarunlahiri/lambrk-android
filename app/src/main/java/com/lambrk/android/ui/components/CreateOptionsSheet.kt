package com.lambrk.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lambrk.android.ui.navigation.ComposeKind
import com.lambrk.android.ui.theme.Lambrk
import kotlinx.coroutines.launch

private data class CreateOption(val kind: String, val title: String, val subtitle: String, val icon: ImageVector)

private val options = listOf(
    CreateOption(ComposeKind.STORY, "Story", "Photo or video that disappears after 24 hours", Fa.Camera),
    CreateOption(ComposeKind.LOOPMIX, "LoopMix", "Short vertical video for the LoopMix feed", Fa.PlayCircle),
    CreateOption(ComposeKind.POST, "Post", "Photo or GIF with a caption", Fa.Edit),
    CreateOption(ComposeKind.VIDEO, "Video", "Upload a regular video", Fa.VideoLibrary),
)

/** "What do you want to create?" sheet opened by the + button. [onSelect] gets a [ComposeKind]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateOptionsSheet(onDismiss: () -> Unit, draftCount: Int = 0, onSelect: (kind: String) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val c = Lambrk.colors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Create", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("What do you want to share?", color = c.muted, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.size(4.dp))
            val shown = if (draftCount > 0) options + CreateOption(
                ComposeKind.DRAFTS,
                "Drafts",
                "$draftCount saved, not published yet",
                Fa.Folder
            ) else options
            shown.forEach { option ->
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier
                            .clickable {
                                scope.launch { sheetState.hide() }.invokeOnCompletion {
                                    onDismiss()
                                    onSelect(option.kind)
                                }
                            }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(48.dp)
                                .background(c.fill, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(option.icon, null, tint = c.onAccent) }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            Text(option.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(option.subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                        Icon(Fa.ChevronRight, null, tint = c.muted)
                    }
                }
            }
        }
    }
}
