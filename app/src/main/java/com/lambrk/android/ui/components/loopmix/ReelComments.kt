package com.lambrk.android.ui.components.loopmix

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.Comment
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.domain.repository.AuthRepository
import com.lambrk.android.domain.repository.CommentRepository
import com.lambrk.android.ui.base.BaseViewModel
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.EmptyArt
import com.lambrk.android.ui.components.EmptyIllustration
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.UserAvatar
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.util.timeAgo
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReelCommentsState(
    val postId: String? = null,
    val comments: List<Comment> = emptyList(),
    val page: Int = 0,
    val last: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val draft: String = "",
    val replyTo: Comment? = null,
    val sending: Boolean = false,
)

/** Comments for one reel, shown in a bottom sheet over the player. */
@HiltViewModel
class ReelCommentsViewModel @Inject constructor(
    private val commentRepository: CommentRepository,
    authRepository: AuthRepository,
) : BaseViewModel(authRepository) {

    private val _state = MutableStateFlow(ReelCommentsState())
    val state: StateFlow<ReelCommentsState> = _state.asStateFlow()

    fun start(postId: String) {
        if (_state.value.postId == postId) return
        _state.value = ReelCommentsState(postId = postId)
        load(reset = true)
    }

    fun load(reset: Boolean = false) {
        val s = _state.value
        val postId = s.postId ?: return
        if (s.loading || (!reset && s.last)) return
        val page = if (reset) 0 else s.page + 1
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            commentRepository.comments(postId, page)
                .onSuccess { p ->
                    _state.update {
                        it.copy(
                            comments = if (reset) p.items else (it.comments + p.items).distinctBy { c -> c.id },
                            page = page,
                            last = p.isLast,
                            loading = false,
                        )
                    }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "Couldn't load comments") } }
        }
    }

    fun onDraft(v: String) = _state.update { it.copy(draft = v) }
    fun replyTo(c: Comment?) = _state.update { it.copy(replyTo = c) }

    fun send(onSent: () -> Unit) = requireLogin("comment") {
        val s = _state.value
        val postId = s.postId ?: return@requireLogin
        if (s.draft.isBlank() || s.sending) return@requireLogin
        _state.update { it.copy(sending = true) }
        viewModelScope.launch {
            commentRepository.create(postId, s.draft, s.replyTo?.id)
                .onSuccess { c ->
                    _state.update { st ->
                        val parent = st.replyTo
                        st.copy(
                            comments = if (parent == null) listOf(c) + st.comments else st.comments.map { insertReply(it, parent.id, c) },
                            draft = "",
                            replyTo = null,
                            sending = false,
                        )
                    }
                    onSent()
                }
                .onFailure { e ->
                    _state.update { it.copy(sending = false) }
                    message(e.message ?: "Couldn't post comment")
                }
        }
    }

    fun vote(comment: Comment, vote: Vote) = requireLogin("vote on comments") {
        val newVote = if (comment.userVote == vote) Vote.NONE else vote
        val likes =
            (comment.likeCount - (if (comment.userVote == Vote.LIKE) 1 else 0) + (if (newVote == Vote.LIKE) 1 else 0)).coerceAtLeast(0)
        val dislikes =
            (comment.dislikeCount - (if (comment.userVote == Vote.DISLIKE) 1 else 0) + (if (newVote == Vote.DISLIKE) 1 else 0)).coerceAtLeast(
                0
            )
        replace(comment.copy(userVote = newVote, likeCount = likes, dislikeCount = dislikes))
        viewModelScope.launch {
            commentRepository.vote(comment.id, vote).onFailure { replace(comment); message(it.message ?: "Couldn't vote") }
        }
    }

    private fun replace(c: Comment) = _state.update { st -> st.copy(comments = st.comments.map { replaceIn(it, c) }) }

    private fun replaceIn(node: Comment, c: Comment): Comment =
        if (node.id == c.id) c else node.copy(replies = node.replies.map { replaceIn(it, c) })

    private fun insertReply(node: Comment, parentId: String, reply: Comment): Comment =
        if (node.id == parentId) node.copy(replies = node.replies + reply, replyCount = node.replyCount + 1)
        else node.copy(replies = node.replies.map { insertReply(it, parentId, reply) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelCommentsSheet(
    postId: String,
    commentCount: Int,
    nav: AppNavigator,
    onDismiss: () -> Unit,
    onCommented: () -> Unit,
    vm: ReelCommentsViewModel = hiltViewModel(key = "reel-comments"),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    LaunchedEffect(postId) { vm.start(postId) }
    val list = rememberLazyListState()
    // Infinite scroll.
    val nearEnd by remember {
        derivedStateOf {
            (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd) { if (nearEnd) vm.load() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Open fully at a fixed height so the comment box is always on screen (no half-open state).
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
    ) {
        val sheetHeight = (LocalConfiguration.current.screenHeightDp * 0.7f).dp
        Column(Modifier.fillMaxWidth().height(sheetHeight)) {
            Text(
                when (commentCount) {
                    0 -> "Comments"
                    1 -> "1 comment"
                    else -> "${compact(commentCount)} comments"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            HorizontalDivider(color = c.border)

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    s.loading && s.comments.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = c.foreground)
                    s.comments.isEmpty() && s.error != null -> Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(s.error ?: "", color = c.muted)
                        TextButton(onClick = { vm.load(reset = true) }) { Text("Try again", color = c.foreground) }
                    }

                    s.comments.isEmpty() -> Column(
                        Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        EmptyIllustration(EmptyArt.Comments, Modifier.size(width = 150.dp, height = 112.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Be the first to chime in", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "No comments yet. Say something nice, smart or funny",
                            color = c.muted,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                    }

                    else -> LazyColumn(state = list, contentPadding = PaddingValues(vertical = 8.dp)) {
                        items(s.comments, key = { it.id }) { comment ->
                            Box(Modifier.animateItem()) {
                                ReelComment(
                                    comment,
                                    depth = 0,
                                    nav = nav,
                                    onReply = vm::replyTo,
                                    onVote = vm::vote
                                )
                            }
                        }
                        if (s.loading) item {
                            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = c.foreground)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = c.border)
            // The sheet already pads for the nav bar and keyboard (its default window insets).
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                s.replyTo?.let { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Replying to @${r.author.username}",
                            color = c.muted,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { vm.replyTo(null) }) { Text("Cancel", color = c.foreground) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = s.draft,
                        onValueChange = vm::onDraft,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        placeholder = { Text("Add a comment…", color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        shape = RoundedCornerShape(24.dp),
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.foreground,
                            unfocusedBorderColor = c.border,
                            cursorColor = c.foreground,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = { vm.send(onCommented) },
                        enabled = s.draft.isNotBlank() && !s.sending,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = c.accent, contentColor = c.onAccent),
                    ) {
                        if (s.sending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = c.onAccent)
                        else Icon(Fa.Share, "Send", Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ReelComment(
    comment: Comment,
    depth: Int,
    nav: AppNavigator,
    onReply: (Comment) -> Unit,
    onVote: (Comment, Vote) -> Unit,
) {
    val c = Lambrk.colors
    Column(Modifier.padding(start = (16 + depth * 40).dp, end = 16.dp, top = 10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            UserAvatar(
                comment.author,
                if (depth == 0) 34.dp else 26.dp,
                Modifier.clip(CircleShape).clickable { nav.user(comment.author.username) })
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        comment.author.username,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clickable { nav.user(comment.author.username) })
                    Text("  ${timeAgo(comment.createdAt)}", color = c.muted, style = MaterialTheme.typography.labelSmall)
                }
                Text(
                    comment.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (comment.isDeleted) c.muted else c.foreground,
                )
                if (depth < 1) {
                    Text(
                        "Reply",
                        color = c.muted,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 4.dp).clickable { onReply(comment) },
                    )
                }
            }
            CommentVote(
                icon = if (comment.userVote == Vote.LIKE) Fa.ThumbsUpSolid else Fa.ThumbsUp,
                count = comment.likeCount,
                tint = if (comment.userVote == Vote.LIKE) c.foreground else c.muted,
            ) { onVote(comment, Vote.LIKE) }
            CommentVote(
                icon = if (comment.userVote == Vote.DISLIKE) Fa.ThumbsDownSolid else Fa.ThumbsDown,
                count = comment.dislikeCount,
                tint = if (comment.userVote == Vote.DISLIKE) c.foreground else c.muted,
            ) { onVote(comment, Vote.DISLIKE) }
        }
        comment.replies.forEach { r -> ReelComment(r, depth + 1, nav, onReply, onVote) }
    }
}

@Composable
private fun CommentVote(icon: androidx.compose.ui.graphics.vector.ImageVector, count: Int, tint: Color, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(14.dp))
        if (count > 0) Text(compact(count), color = tint, style = MaterialTheme.typography.labelSmall)
    }
}
