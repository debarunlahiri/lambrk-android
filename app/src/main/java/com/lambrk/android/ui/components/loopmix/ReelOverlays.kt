package com.lambrk.android.ui.components.loopmix

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lambrk.android.domain.model.Post
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.UserAvatar
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.viewmodels.loopmix.filters
import kotlinx.coroutines.launch

// ─── State ───


@Composable
internal fun LoopTopBar(
    type: String,
    onType: (String) -> Unit,
    onCreate: () -> Unit,
    muted: Boolean,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)))
            .statusBarsPadding()
            .padding(horizontal = 4.dp)
            .padding(bottom = 20.dp),
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(Fa.Back, "Back", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        // The two feeds side by side, like the tabs on Home.
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            filters.forEach { (key, label) ->
                val selected = key == type
                Column(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .selectable(selected = selected, role = Role.Tab) { onType(key) }
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        label,
                        color = Color.White.copy(alpha = if (selected) 1f else 0.6f),
                        style = MaterialTheme.typography.titleMedium.copy(shadow = OverlayShadow),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.width(20.dp).height(3.dp).clip(CircleShape).background(if (selected) Color.White else Color.Transparent))
                }
            }
        }
        Row(Modifier.align(Alignment.CenterEnd)) {
            IconButton(onClick = onToggleMute) {
                Icon(
                    if (muted) Fa.VolumeOff else Fa.VolumeOn,
                    if (muted) "Unmute" else "Mute",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onCreate) {
                Icon(Fa.Camera, "Create a LoopMix", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun ReelCaption(post: Post, nav: AppNavigator, modifier: Modifier = Modifier) {
    var expanded by remember(post.id) { mutableStateOf(false) }
    val shadowed = TextStyle(shadow = OverlayShadow)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .clip(CircleShape)
                    .border(1.5.dp, Color.White, CircleShape)
                    .clickable { nav.user(post.author.username) },
            ) { UserAvatar(post.author, 34.dp) }
            Spacer(Modifier.width(10.dp))
            Text(
                post.author.username,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleSmall.merge(shadowed),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clickable { nav.user(post.author.username) },
            )
            post.community?.let { community ->
                Spacer(Modifier.width(10.dp))
                Text(
                    "c/${community.name}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .clickable { nav.community(community.name) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        if (post.content.isNotBlank()) {
            Text(
                post.content,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium.merge(shadowed),
                maxLines = if (expanded) 8 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { expanded = !expanded },
            )
        }
    }
}

@Composable
internal fun RailAction(
    icon: ImageVector,
    label: String?,
    description: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = {
                scope.launch {
                    press.animateTo(0.8f, tween(70))
                    press.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                }
                onClick()
            },
            modifier = Modifier.scale(press.value),
        ) { Icon(icon, description, tint = tint, modifier = Modifier.size(22.dp)) }
        if (label != null) {
            Text(
                label,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium.copy(shadow = OverlayShadow),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun LoopMessage(
    icon: ImageVector,
    title: String,
    subtitle: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(44.dp)) }
        Spacer(Modifier.height(20.dp))
        Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(24.dp))
        if (action == "Try again") {
            OutlinedButton(onClick = onAction, shape = CircleShape) { Text(action, color = Color.White) }
        } else {
            Button(
                onClick = onAction,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) { Text(action, fontWeight = FontWeight.SemiBold) }
        }
    }
}
