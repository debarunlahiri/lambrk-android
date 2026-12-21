package com.lambrk.android.ui.components.community

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.messages.SheetRow
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.shared.*

/** What can be done with a group listed in a community. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun GroupOptionsSheet(
    group: com.lambrk.android.domain.model.CommunityGroup,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = Lambrk.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(group.iconUrl, group.title.take(2).uppercase(), 44.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(group.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${group.memberCount} members", color = c.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider(color = c.border)
            val (icon, label) = when {
                group.isMember -> Fa.Comment to "Open chat"
                group.requested -> Fa.Close to "Cancel join request"
                else -> Fa.UserPlus to "Ask to join"
            }
            SheetRow(icon, label) { onDismiss(); onOpen() }
            // The community's admin decides what is listed here.
            if (isAdmin) SheetRow(Fa.Trash, "Remove from community", tint = c.error) { onDismiss(); onRemove() }
        }
    }
}
