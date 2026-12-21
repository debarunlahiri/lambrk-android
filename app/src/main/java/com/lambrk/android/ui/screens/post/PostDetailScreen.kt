package com.lambrk.android.ui.screens.post

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.Comment
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.util.timeAgo
import com.lambrk.android.ui.viewmodels.post.PostDetailViewModel
import com.lambrk.android.ui.viewmodels.shared.*

@Composable
fun PostDetailScreen(nav: AppNavigator, vm: PostDetailViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val listState = rememberLazyListState()
    listState.OnNearEnd { vm.loadComments() }
    val commentBox = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    Scaffold(
        topBar = { LambrkTopBar("Post", onBack = nav::back) },
        bottomBar = {
            if (s.post != null) CommentComposer(
                s.draft,
                s.replyTo,
                s.sending,
                vm::onDraft,
                vm::sendComment,
                commentBox
            ) { vm.replyTo(null) }
        },
    ) { padding ->
        when {
            s.loading -> LoadingState(Modifier.padding(padding))
            s.post == null -> ErrorState(s.error ?: "Post not found", vm::load, Modifier.padding(padding))
            else -> LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.padding(padding),
            ) {
                // Already on the post's page, so its comment button starts a comment instead of opening it again.
                item {
                    PostCard(
                        s.post!!,
                        me,
                        nav.postActions(vm).copy(onOpen = { commentBox.requestFocus(); keyboard?.show() }),
                        expanded = true
                    )
                }
                item { SectionTitle("Comments (${s.post!!.commentCount})") }
                if (s.comments.isEmpty() && !s.commentsLoading) {
                    item {
                        EmptyState(
                            "Be the first to chime in",
                            "No comments yet. Say something nice, smart or funny",
                            EmptyArt.Comments
                        )
                    }
                }
                items(s.comments, key = { it.id }) { c ->
                    Box(Modifier.animateItem()) {
                        CommentItem(
                            c,
                            depth = 0,
                            me = me,
                            nav = nav,
                            onReply = vm::replyTo,
                            onVote = vm::voteComment,
                            onDelete = vm::deleteComment
                        )
                    }
                }
                if (s.commentsLoading) item { LoadingState() }
                if (s.related.isNotEmpty()) {
                    item {
                        // Sets the suggestions apart from this post and its comments.
                        HorizontalDivider(Modifier.padding(top = 8.dp), thickness = 8.dp, color = Lambrk.colors.surface)
                        SectionTitle("More like this", Modifier.padding(top = 8.dp))
                    }
                    items(s.related, key = { "rel-" + it.id }) { p ->
                        PostCard(p, me, nav.postActions(vm), Modifier.animateItem())
                    }
                }
            }
        }
    }
}

@Composable
internal fun CommentItem(
    c: Comment,
    depth: Int,
    me: String?,
    nav: AppNavigator,
    onReply: (Comment) -> Unit,
    onVote: (Comment, Vote) -> Unit,
    onDelete: (Comment) -> Unit,
) {
    val colors = Lambrk.colors
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.padding(start = (16 + depth * 28).dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            UserAvatar(c.author, 32.dp, Modifier.clickable { nav.user(c.author.username) })
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        c.author.displayName,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.clickable { nav.user(c.author.username) })
                    Text(" · ${timeAgo(c.createdAt)}", color = colors.muted, style = MaterialTheme.typography.bodySmall)
                }
                Text(c.content, style = MaterialTheme.typography.bodyMedium, color = if (c.isDeleted) colors.muted else colors.foreground)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SmallAction(
                        if (c.userVote == Vote.LIKE) Fa.ThumbsUpSolid else Fa.ThumbsUp,
                        compact(c.likeCount), if (c.userVote == Vote.LIKE) colors.accent else colors.muted
                    ) { onVote(c, Vote.LIKE) }
                    SmallAction(
                        if (c.userVote == Vote.DISLIKE) Fa.ThumbsDownSolid else Fa.ThumbsDown,
                        compact(c.dislikeCount), if (c.userVote == Vote.DISLIKE) colors.accent else colors.muted
                    ) { onVote(c, Vote.DISLIKE) }
                    // Like the web, replies nest one level deep.
                    if (depth < 1) TextButton(onClick = { onReply(c) }) { Text("Reply", style = MaterialTheme.typography.labelMedium) }
                    if (c.author.id == me && !c.isDeleted) TextButton(onClick = { confirm = true }) {
                        Text("Delete", color = colors.error, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        c.replies.forEach { r -> CommentItem(r, depth + 1, me, nav, onReply, onVote, onDelete) }
    }
    if (confirm) ConfirmDialog("Delete comment?", "This can't be undone.", "Delete", { onDelete(c) }, { confirm = false })
}

@Composable
private fun SmallAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Row(Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = tint, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun CommentComposer(
    draft: String,
    replyTo: Comment?,
    sending: Boolean,
    onDraft: (String) -> Unit,
    onSend: () -> Unit,
    focus: FocusRequester,
    onCancelReply: () -> Unit,
) {
    val c = Lambrk.colors
    Surface(color = c.card, tonalElevation = 2.dp) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (replyTo != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Replying to @${replyTo.author.username}",
                        color = c.muted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onCancelReply, modifier = Modifier.size(28.dp)) { Icon(Fa.Close, "Cancel", Modifier.size(16.dp)) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = draft,
                    onValueChange = onDraft,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    placeholder = { Text("Add a comment…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).focusRequester(focus),
                    maxLines = 4,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = c.surface, unfocusedContainerColor = c.surface,
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(onClick = onSend, enabled = draft.isNotBlank() && !sending) {
                    if (sending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(Fa.Send, "Send")
                }
            }
        }
    }
}
