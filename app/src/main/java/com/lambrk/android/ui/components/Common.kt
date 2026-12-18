package com.lambrk.android.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.Community
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact

/** Photo avatar, or a neutral circle with initials. */
@Composable
fun Avatar(url: String?, initials: String, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val c = Lambrk.colors
    Box(
        modifier.size(size).clip(CircleShape).background(c.surface),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials.take(2), color = c.foreground, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.36f).sp)
        if (!url.isNullOrBlank()) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
    }
}

/** A green dot on an avatar's lower right while that person is online; [ring] matches what is behind it. */
@Composable
fun Modifier.onlineDot(online: Boolean, ring: Color = MaterialTheme.colorScheme.background): Modifier {
    if (!online) return this
    val dot = Lambrk.colors.success
    return drawWithContent {
        drawContent()
        val radius = size.minDimension * 0.13f
        val center = Offset(size.width - radius * 1.2f, size.height - radius * 1.2f)
        drawCircle(ring, radius * 1.4f, center)
        drawCircle(dot, radius, center)
    }
}

@Composable
fun UserAvatar(user: User, size: Dp = 40.dp, modifier: Modifier = Modifier) =
    Avatar(user.avatarUrl, user.initials, size, modifier)

@Composable
fun VerifiedBadge() = Icon(Fa.Verified, contentDescription = "Verified", tint = Lambrk.colors.accent, modifier = Modifier.size(14.dp))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LambrkTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Fa.Back, "Back") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

/** Big heading: "Your **Feed**" (second word bold). */
@Composable
fun PageHeader(plain: String, highlighted: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row {
            Text("$plain ", style = MaterialTheme.typography.headlineMedium)
            BrandText(highlighted, style = MaterialTheme.typography.headlineMedium)
        }
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Lambrk.colors.muted)
    }
}

@Composable
fun BrandText(text: String, style: androidx.compose.ui.text.TextStyle) {
    Text(text, style = style, color = Lambrk.colors.foreground, fontWeight = FontWeight.ExtraBold)
}

@Composable
fun AccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    val c = Lambrk.colors
    Box(
        modifier
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (enabled) c.fill else androidx.compose.ui.graphics.SolidColor(c.muted.copy(alpha = 0.4f)))
            .clickable(enabled = enabled && !loading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) CircularProgressIndicator(color = c.onAccent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        else Text(text, color = c.onAccent, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PillChip(text: String, selected: Boolean, onClick: () -> Unit, icon: ImageVector? = null) {
    val c = Lambrk.colors
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) c.foreground else c.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) c.background else c.muted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = if (selected) c.background else c.foreground, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Lambrk.colors.accent)
    }
}

@Composable
fun ErrorState(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = Lambrk.colors.error, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onRetry) {
                Icon(Fa.Refresh, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Try again")
            }
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    subtitle: String? = null,
    art: EmptyArt = EmptyArt.Generic,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = Lambrk.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyIllustration(art)
        Spacer(Modifier.height(20.dp))
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = c.foreground,
            textAlign = TextAlign.Center,
        )
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                color = c.muted,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 300.dp),
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onAction,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            ) { Text(actionLabel, fontWeight = FontWeight.Bold) }
        }
    }
}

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
                if (user.isVerified) { Spacer(Modifier.width(4.dp)); VerifiedBadge() }
            }
            Text("@${user.username}", color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
            if (!user.bio.isNullOrBlank()) Text(user.bio, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (status != null) Text(status, color = if (online) Lambrk.colors.success else Lambrk.colors.muted, style = MaterialTheme.typography.labelSmall)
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
            Text("r/${community.name}", fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
                "${compact(community.memberCount)} members" + (community.description?.let { " · $it" } ?: ""),
                color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

@Composable
fun LoginRequiredDialog(action: String, onDismiss: () -> Unit, onSignIn: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sign in required") },
        text = { Text("Sign in to $action.") },
        confirmButton = { TextButton(onClick = onSignIn) { Text("Sign in") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, destructive: Boolean = true) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) {
                Text(confirm, color = if (destructive) Lambrk.colors.error else Lambrk.colors.accent)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), style = MaterialTheme.typography.labelMedium, color = Lambrk.colors.muted,
        letterSpacing = 1.sp, modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/**
 * Monochrome switch. On: solid black track (white in dark mode) with a contrasting thumb and check.
 * Off: light grey track, clear outline and a visible grey thumb, so it never looks washed out.
 */
@Composable
fun LambrkSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Lambrk.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        thumbContent = if (checked) {
            { Icon(Fa.Check, null, Modifier.size(SwitchDefaults.IconSize), tint = c.accent) }
        } else null,
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.onAccent,
            checkedTrackColor = c.accent,
            checkedBorderColor = c.accent,
            checkedIconColor = c.accent,
            uncheckedThumbColor = c.muted,
            uncheckedTrackColor = c.surface,
            uncheckedBorderColor = c.muted.copy(alpha = 0.6f),
            disabledCheckedThumbColor = c.onAccent.copy(alpha = 0.8f),
            disabledCheckedTrackColor = c.accent.copy(alpha = 0.3f),
            disabledUncheckedThumbColor = c.muted.copy(alpha = 0.4f),
            disabledUncheckedTrackColor = c.surface,
            disabledUncheckedBorderColor = c.border,
        ),
    )
}

/** Round floating action button in the app's monochrome style (black, white in dark mode). */
@Composable
fun LambrkFab(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = Lambrk.colors
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        containerColor = c.accent,
        contentColor = c.onAccent,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp, pressedElevation = 1.dp),
        content = content,
    )
}

/** Pill-shaped floating action button with an icon and label, same style as [LambrkFab]. */
@Composable
fun LambrkExtendedFab(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    val c = Lambrk.colors
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        containerColor = c.accent,
        contentColor = c.onAccent,
        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp, pressedElevation = 1.dp),
        icon = icon,
        text = { Text(text, fontWeight = FontWeight.Bold) },
    )
}

/**
 * Membership button for a community: filled "Join", soft "Joined" with a tick, or the admin's own action.
 * Leaving asks for confirmation first.
 */
@Composable
fun CommunityButton(
    name: String,
    joined: Boolean,
    isAdmin: Boolean,
    onToggle: () -> Unit,
    onAdmin: () -> Unit,
    adminLabel: String = "Admin",
    enabled: Boolean = true,
) {
    val c = Lambrk.colors
    var confirmLeave by remember { mutableStateOf(false) }
    val size = Modifier.widthIn(min = 104.dp)
    val padding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)

    @Composable
    fun Soft(label: String, icon: ImageVector, onClick: () -> Unit) {
        FilledTonalButton(
            onClick = onClick, modifier = size, enabled = enabled, contentPadding = padding,
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = c.surface, contentColor = c.foreground),
        ) {
            Icon(icon, null, Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }

    when {
        isAdmin -> Soft(adminLabel, Fa.Pen, onAdmin)
        joined -> Soft("Joined", Fa.Check) { confirmLeave = true }
        else -> Button(onClick = onToggle, modifier = size, enabled = enabled, contentPadding = padding) {
            Text("Join", fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
    if (confirmLeave) {
        ConfirmDialog("Leave r/$name?", "You can join again any time.", "Leave", onToggle, { confirmLeave = false })
    }
}
