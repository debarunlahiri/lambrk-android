package com.lambrk.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.util.timeAgo

/** Callbacks shared by every list that shows posts. */
data class PostActions(
    val onOpen: (Post) -> Unit,
    val onAuthor: (String) -> Unit,
    val onCommunity: (String) -> Unit,
    val onVote: (Post, Vote) -> Unit,
    val onBookmark: (Post) -> Unit,
    val onDelete: (Post) -> Unit,
)

/**
 * A post as a flat timeline row, like X: no card around it, the avatar in its own column and a
 * hairline under each post. [expanded] is the post's own page, where the body uses the full width.
 */
@Composable
fun PostCard(
    post: Post,
    currentUserId: String?,
    actions: PostActions,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
) {
    val c = Lambrk.colors
    val share = LocalSharePost.current
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val avatar = @Composable { UserAvatar(post.author, 42.dp, Modifier.clickable { actions.onAuthor(post.author.username) }) }
    val more = @Composable {
        Box {
            Icon(
                Fa.MoreHoriz, "More", tint = c.muted,
                modifier = Modifier.clip(CircleShape).clickable { menu = true }.padding(6.dp).size(16.dp),
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Share") }, leadingIcon = { Icon(Fa.ShareAlt, null) },
                    onClick = { menu = false; share(post) },
                )
                if (post.author.id == currentUserId) {
                    DropdownMenuItem(
                        text = { Text("Delete", color = c.error) },
                        leadingIcon = { Icon(Fa.Trash, null, tint = c.error) },
                        onClick = { menu = false; confirmDelete = true },
                    )
                }
            }
        }
    }
    val community = @Composable {
        post.community?.let { comm ->
            Text(
                "r/${comm.name}", color = c.muted, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { actions.onCommunity(comm.name) },
            )
        }
        Unit
    }
    val body = @Composable {
        Column(Modifier.fillMaxWidth()) {
            if (!post.title.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(post.title, style = MaterialTheme.typography.titleMedium)
            }
            if (post.flairText != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    post.flairText, style = MaterialTheme.typography.labelSmall, color = c.accent,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(c.accent.copy(alpha = 0.1f)).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            if (post.content.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    post.content, style = MaterialTheme.typography.bodyLarge,
                    maxLines = if (expanded) Int.MAX_VALUE else 8, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    // Actions spread from edge to edge. With each button's own 8 dp, the icons sit 16 dp in from the sides.
    val footer = @Composable {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionButton(
                icon = if (post.userVote == Vote.LIKE) Fa.ThumbsUpSolid else Fa.ThumbsUp,
                label = compact(post.likeCount),
                tint = if (post.userVote == Vote.LIKE) c.accent else c.muted,
                description = "Like",
            ) { actions.onVote(post, Vote.LIKE) }
            ActionButton(
                icon = if (post.userVote == Vote.DISLIKE) Fa.ThumbsDownSolid else Fa.ThumbsDown,
                label = compact(post.dislikeCount),
                tint = if (post.userVote == Vote.DISLIKE) c.accent else c.muted,
                description = "Dislike",
            ) { actions.onVote(post, Vote.DISLIKE) }
            ActionButton(Fa.Comment, compact(post.commentCount), c.muted, "Comments") { actions.onOpen(post) }
            ActionButton(
                icon = if (post.isBookmarked) Fa.BookmarkSolid else Fa.Bookmark,
                label = null,
                tint = if (post.isBookmarked) c.accent else c.muted,
                description = "Bookmark",
            ) { actions.onBookmark(post) }
            ActionButton(Fa.ShareAlt, null, c.muted, "Share") { share(post) }
        }
    }

    Column(modifier.fillMaxWidth().clickable(enabled = !expanded) { actions.onOpen(post) }) {
        if (expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    avatar()
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                post.author.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false).clickable { actions.onAuthor(post.author.username) },
                            )
                            if (post.author.isVerified) { Spacer(Modifier.width(4.dp)); VerifiedBadge() }
                        }
                        Text("@${post.author.username} · ${timeAgo(post.createdAt)}", color = c.muted, style = MaterialTheme.typography.bodySmall)
                        community()
                    }
                    more()
                }
                Spacer(Modifier.height(6.dp))
                body()
            }
        } else {
            Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 18.dp)) {
                avatar()
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    // Name on top, handle and time underneath.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    post.author.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false).clickable { actions.onAuthor(post.author.username) },
                                )
                                if (post.author.isVerified) { Spacer(Modifier.width(4.dp)); VerifiedBadge() }
                            }
                            Text(
                                "@${post.author.username} · ${timeAgo(post.createdAt)}", color = c.muted,
                                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        more()
                    }
                    community()
                    body()
                }
            }
        }
        if (post.media.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            MediaCarousel(post.media)
        }
        footer()
        HorizontalDivider(color = c.border)
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Delete post?", message = "This can't be undone.", confirm = "Delete",
            onConfirm = { actions.onDelete(post) }, onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String?, tint: androidx.compose.ui.graphics.Color, description: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(17.dp))
        if (label != null) {
            Spacer(Modifier.width(6.dp))
            Text(label, color = tint, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Opens the share sheet; provided by the app root, which hosts it. */
val LocalSharePost = staticCompositionLocalOf<(Post) -> Unit> { {} }
val LocalShareProfile = staticCompositionLocalOf<(com.lambrk.android.domain.model.User) -> Unit> { {} }
