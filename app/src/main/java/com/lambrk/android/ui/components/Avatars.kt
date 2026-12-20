package com.lambrk.android.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.theme.Lambrk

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
    val grown by animateFloatAsState(if (online) 1f else 0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "online")
    val dot = Lambrk.colors.success
    return drawWithContent {
        drawContent()
        if (grown <= 0f) return@drawWithContent
        val full = size.minDimension * 0.13f
        val radius = full * grown
        val center = Offset(size.width - full * 1.2f, size.height - full * 1.2f)
        drawCircle(ring, radius * 1.4f, center)
        drawCircle(dot, radius, center)
    }
}

@Composable
fun UserAvatar(user: User, size: Dp = 40.dp, modifier: Modifier = Modifier) =
    Avatar(user.avatarUrl, user.initials, size, modifier)

/**
 * A group's picture: its icon if it has one, otherwise two members' faces (photo or initials)
 * overlapping. [ring] matches what is behind it.
 */
@Composable
fun GroupAvatar(
    iconUrl: String?, members: List<User>, title: String, size: Dp, modifier: Modifier = Modifier,
    ring: Color = MaterialTheme.colorScheme.background,
) {
    if (iconUrl != null || members.size < 2) {
        val only = members.singleOrNull().takeIf { iconUrl == null }
        Avatar(iconUrl ?: only?.avatarUrl, only?.initials ?: title.take(2).uppercase(), size, modifier)
    } else {
        Box(modifier.size(size)) {
            UserAvatar(members[1], size * 0.68f, Modifier.align(Alignment.TopEnd))
            UserAvatar(members[0], size * 0.72f, Modifier.align(Alignment.BottomStart).border(2.dp, ring, CircleShape))
        }
    }
}

@Composable
fun VerifiedBadge() = Icon(Fa.Verified, contentDescription = "Verified", tint = Lambrk.colors.accent, modifier = Modifier.size(14.dp))
