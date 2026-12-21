package com.lambrk.android.ui.components.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.screens.profile.ProfileCover
import com.lambrk.android.ui.screens.profile.ProfileTab
import com.lambrk.android.ui.screens.profile.pullUp
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.util.joinedDate
import com.lambrk.android.ui.viewmodels.profile.ProfileViewModel
import com.lambrk.android.ui.viewmodels.shared.*

@Composable
internal fun EmptyTab(tab: ProfileTab, isMe: Boolean) {
    val (title, subtitle) = when (tab) {
        ProfileTab.POSTS ->
            if (isMe) "Your story starts here" to "Share your first photo and it'll show up right here"
            else "No posts yet" to "When they post, it'll show up here."

        ProfileTab.LOOPMIX -> "No LoopMix yet" to "Short vertical videos will show up here."
        ProfileTab.MENTIONS -> "No mentions yet" to "Recent posts that mention this account will show up here."
    }
    EmptyState(title, subtitle, EmptyArt.Posts)
}

@Composable
internal fun ProfileHeader(
    user: User,
    isMe: Boolean,
    busy: Boolean,
    postCount: Int,
    morePosts: Boolean,
    nav: AppNavigator,
    vm: ProfileViewModel,
) {
    val c = Lambrk.colors
    val uri = LocalUriHandler.current
    val share = LocalShareProfile.current

    Column(Modifier.fillMaxWidth()) {
        ProfileCover(user.headerImageUrl)
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            // Avatar (overlapping the cover) + counts
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .pullUp(44.dp)
                        .size(106.dp)
                        .background(c.background, CircleShape)
                        .padding(4.dp)
                        // A coloured ring while there is a story to watch; a tap on the picture opens it.
                        .then(
                            if (!user.hasStory) Modifier.border(3.dp, c.fill, CircleShape)
                            else if (user.storyUnseen) Modifier.border(
                                3.dp,
                                Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFFDB2777))),
                                CircleShape
                            )
                            else Modifier.border(3.dp, c.muted, CircleShape),
                        )
                        .padding(5.dp)
                        .clip(CircleShape)
                        .clickable(
                            enabled = user.hasStory,
                            onClickLabel = "View story"
                        ) { nav.open(com.lambrk.android.ui.navigation.StoryViewerRoute(user.id)) },
                    contentAlignment = Alignment.Center,
                ) { UserAvatar(user, 82.dp) }
                Spacer(Modifier.width(14.dp))
                // One rounded card holds the three counts, so the space beside the avatar is filled and aligned.
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(c.surface)
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val posts = user.postCount ?: postCount
                    StatCell(
                        if (user.postCount == null && morePosts && postCount > 0) "$posts+" else compact(posts),
                        "Posts",
                        Modifier.weight(1f)
                    )
                    StatDivider()
                    StatCell(user.followerCount?.let { compact(it) } ?: "—",
                        "Followers",
                        Modifier.weight(1f),
                        enabled = user.canViewFollowerList) {
                        nav.open(SocialRoute(user.id, user.username, 0))
                    }
                    StatDivider()
                    StatCell(user.followingCount?.let { compact(it) } ?: "—",
                        "Following",
                        Modifier.weight(1f),
                        enabled = user.canViewFollowingList) {
                        nav.open(SocialRoute(user.id, user.username, 1))
                    }
                }
            }

            // Name, bio, details
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    user.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (user.isVerified) {
                    Spacer(Modifier.width(4.dp))
                    VerifiedBadge()
                }
            }
            if (!user.displayName.equals(user.username, ignoreCase = true)) {
                Text("@${user.username}", style = MaterialTheme.typography.bodyMedium, color = c.muted)
            }
            val bio = user.bio?.takeIf { it.isNotBlank() }
            if (bio != null) {
                Spacer(Modifier.height(6.dp))
                Text(bio, style = MaterialTheme.typography.bodyMedium)
            } else if (isMe) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Add a bio so people know who you are",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.muted,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { nav.open(EditProfileRoute) },
                )
            }
            user.website?.takeIf { it.isNotBlank() }?.let { site ->
                Spacer(Modifier.height(4.dp))
                Meta(Fa.Link, site.removePrefix("https://").removePrefix("http://"), c.accent) {
                    runCatching { uri.openUri(if (site.startsWith("http")) site else "https://$site") }
                }
            }
            val details = listOfNotNull(
                user.location?.takeIf { it.isNotBlank() }?.let { Fa.MapPin to it },
                user.createdAt?.let { Fa.Calendar to "Joined ${joinedDate(it)}" },
                Fa.Fire to "${compact(user.karma)} karma",
            )
            if (details.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    details.forEach { (icon, text) -> Meta(icon, text) }
                }
            }

            // Actions: full-width buttons that share the row equally
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isMe) {
                    ProfileButton("Edit profile", Modifier.weight(1f)) { nav.open(EditProfileRoute) }
                    ProfileButton("Share profile", Modifier.weight(1f)) { share(user) }
                } else {
                    if (user.canShowFollowButton) {
                        if (user.isFollowedByMe || user.followRequested) {
                            ProfileButton(
                                if (user.isFollowedByMe) "Following" else "Requested",
                                Modifier.weight(1f),
                                enabled = !busy,
                                onClick = vm::toggleFollow
                            )
                        } else {
                            ProfileButton("Follow", Modifier.weight(1f), primary = true, enabled = !busy, onClick = vm::toggleFollow)
                        }
                    }
                    if (user.messageButtonEnabled) {
                        ProfileButton("Message", Modifier.weight(1f)) { nav.chat(user.username) }
                    }
                    if (user.canShowAddFriendButton) {
                        val label = when {
                            user.isFriend -> "Friends"
                            user.friendshipStatus?.contains("SENT") == true || user.friendshipStatus?.contains("OUTGOING") == true -> "Requested"
                            user.friendshipStatus?.contains("RECEIVED") == true || user.friendshipStatus?.contains("INCOMING") == true -> "Accept"
                            else -> "Add friend"
                        }
                        ProfileButton(label, Modifier.weight(1f), enabled = !busy, onClick = vm::friendAction)
                    }
                    if (!user.canShowFollowButton && !user.messageButtonEnabled && !user.canShowAddFriendButton) {
                        ProfileButton("Share profile", Modifier.weight(1f)) { share(user) }
                    }
                }
            }
            // Their own numbers, so only on their own profile.
            if (isMe) {
                Spacer(Modifier.height(8.dp))
                ProfileButton("Analytics", Modifier.fillMaxWidth()) { nav.open(com.lambrk.android.ui.navigation.AnalyticsRoute()) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
internal fun ProfileTabs(selected: ProfileTab, onSelect: (ProfileTab) -> Unit) {
    val c = Lambrk.colors
    TabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = c.foreground,
        indicator = { positions ->
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier.tabIndicatorOffset(positions[selected.ordinal]),
                width = 48.dp,
                color = c.foreground,
            )
        },
        divider = { HorizontalDivider(color = c.border) },
    ) {
        ProfileTab.entries.forEach { tab ->
            Tab(selected == tab, { onSelect(tab) }, unselectedContentColor = c.muted) {
                Text(
                    tab.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected == tab) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.padding(vertical = 14.dp),
                )
            }
        }
    }
}

/** Square thumbnail in the profile grid. */
@Composable
internal fun PostTile(post: Post, onClick: () -> Unit) {
    val c = Lambrk.colors
    val first = post.media.firstOrNull()
    Box(
        Modifier
            .aspectRatio(1f)
            .background(c.surface)
            .clickable(onClick = onClick),
    ) {
        if (first != null) {
            AsyncImage(
                first.thumbnailUrl ?: first.url,
                post.content.ifBlank { null },
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Text(
                post.content,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(8.dp),
            )
        }
        val badge = when {
            post.media.size > 1 -> Fa.Images
            first?.isVideo == true -> Fa.Play
            first?.isGif == true -> Fa.FileImage
            else -> null
        }
        badge?.let {
            Icon(it, null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp))
        }
    }
}

@Composable
private fun StatCell(value: String, label: String, modifier: Modifier = Modifier, enabled: Boolean = false, onClick: () -> Unit = {}) {
    Column(
        modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(label, style = MaterialTheme.typography.labelMedium, color = Lambrk.colors.muted, maxLines = 1)
    }
}

@Composable
private fun StatDivider() {
    Box(Modifier.width(1.dp).height(28.dp).background(Lambrk.colors.border))
}

@Composable
private fun ProfileButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = Lambrk.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) c.accent else c.surface,
            contentColor = if (primary) c.onAccent else c.foreground,
        ),
        modifier = modifier.height(40.dp),
    ) { Text(text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun Meta(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    color: Color = Lambrk.colors.muted,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = color, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
