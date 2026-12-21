package com.lambrk.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lambrk.android.domain.model.Community
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact

@Composable
fun LambrkCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = Lambrk.colors
    Column(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(c.card)
            .border(1.dp, c.border, RoundedCornerShape(24.dp)),
        content = content,
    )
}

@Composable
fun UserRow(
    user: User,
    onClick: () -> Unit,
    /** A line under the handle, such as when they were last around; [online] adds the green dot. */
    status: String? = null,
    online: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(user, 44.dp, Modifier.onlineDot(online))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(user.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (user.isVerified) {
                    Spacer(Modifier.width(4.dp)); VerifiedBadge()
                }
            }
            Text("@${user.username}", color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
            if (!user.bio.isNullOrBlank()) Text(
                user.bio,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (status != null) Text(
                status,
                color = if (online) Lambrk.colors.success else Lambrk.colors.muted,
                style = MaterialTheme.typography.labelSmall
            )
        }
        trailing()
    }
}

@Composable
fun CommunityRow(community: Community, onClick: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(community.iconUrl, community.name.take(1).uppercase(), 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("c/${community.name}", fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
                "${compact(community.memberCount)} members" + (community.description?.let { " · $it" } ?: ""),
                color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}
