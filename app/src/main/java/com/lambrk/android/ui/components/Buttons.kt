package com.lambrk.android.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lambrk.android.ui.theme.Lambrk

@Composable
fun AccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    val c = Lambrk.colors
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(source, 0.97f)
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (enabled) c.fill else androidx.compose.ui.graphics.SolidColor(c.muted.copy(alpha = 0.4f)))
            .clickable(source, LocalIndication.current, enabled = enabled && !loading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(loading, label = "loading") { busy ->
            if (busy) CircularProgressIndicator(color = c.onAccent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            else Text(text, color = c.onAccent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun PillChip(text: String, selected: Boolean, onClick: () -> Unit, icon: ImageVector? = null) {
    val c = Lambrk.colors
    val source = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (selected) c.foreground else c.surface, label = "chip")
    val ink by animateColorAsState(if (selected) c.background else c.foreground, label = "chipText")
    Row(
        Modifier
            .pressScale(source)
            .clip(RoundedCornerShape(50))
            .background(fill)
            .clickable(source, LocalIndication.current, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (selected) c.background else c.muted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = ink, style = MaterialTheme.typography.labelLarge)
    }
}

/** Round floating action button in the app's monochrome style (black, white in dark mode). */
@Composable
fun LambrkFab(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = Lambrk.colors
    val source = remember { MutableInteractionSource() }
    FloatingActionButton(
        onClick = onClick,
        modifier = modifier.appear().pressScale(source),
        interactionSource = source,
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
    val source = remember { MutableInteractionSource() }
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier.appear().pressScale(source),
        interactionSource = source,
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

    AnimatedContent(
        targetState = if (isAdmin) 2 else if (joined) 1 else 0,
        transitionSpec = { (scaleIn(initialScale = 0.8f) + fadeIn()) togetherWith fadeOut() },
        label = "membership",
    ) { state ->
        when (state) {
            2 -> Soft(adminLabel, Fa.Pen, onAdmin)
            1 -> Soft("Joined", Fa.Check) { confirmLeave = true }
            else -> Button(onClick = onToggle, modifier = size, enabled = enabled, contentPadding = padding) {
                Text("Join", fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
    if (confirmLeave) {
        ConfirmDialog("Leave c/$name?", "You can join again any time.", "Leave", onToggle, { confirmLeave = false })
    }
}
