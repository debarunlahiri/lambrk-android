package com.lambrk.android.ui.components.watch

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.Comment
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.model.Vote
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.screens.post.CommentComposer
import com.lambrk.android.ui.screens.post.CommentItem
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.util.timeAgo
import com.lambrk.android.ui.viewmodels.post.CommentSort
import com.lambrk.android.ui.viewmodels.post.PostDetailState
import com.lambrk.android.ui.viewmodels.post.PostDetailViewModel
import com.lambrk.android.ui.viewmodels.shared.*
import kotlinx.coroutines.delay

/** One related video: its picture from edge to edge, as in the home feed, with what it is underneath. */
@Composable
internal fun RelatedRow(video: Post) {
    val watch = LocalWatchVideo.current
    val index = video.media.indexOfFirst { it.isVideo }
    if (index < 0) return
    val c = Lambrk.colors
    Column(Modifier.fillMaxWidth().clickable { watch(video.id, index) }.padding(bottom = 10.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black), contentAlignment = Alignment.Center) {
            // Fitted, as the feed does, so an upright video isn't cut down to a strip.
            AsyncImage(video.media[index].thumbnailUrl, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                Icon(Fa.Play, null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(video.author, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    video.title?.takeIf { it.isNotBlank() } ?: video.content.ifBlank { "Video" },
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${video.author.displayName} · ${compact(video.viewCount)} views · ${timeAgo(video.createdAt)}",
                    color = c.muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Only the creator sees this: the way to the video's numbers. */
@Composable
internal fun AnalyticsLink(onClick: () -> Unit) {
    val c = Lambrk.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).clip(RoundedCornerShape(16.dp)).background(c.surface)
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("View analytics", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Icon(Fa.ChevronRight, null, tint = c.muted, modifier = Modifier.size(14.dp))
    }
}

/** Shown over a finished video: watch it again, or go on to another. */
@Composable
internal fun EndScreen(upNext: List<Post>, onReplay: () -> Unit) {
    val watch = LocalWatchVideo.current
    Column(
        // Swallows taps, so the controls underneath don't react.
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .pointerInput(Unit) { detectTapGestures { } },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        TextButton(onClick = onReplay) {
            Icon(Icons.Filled.Replay, null, tint = Color.White)
            Spacer(Modifier.width(8.dp))
            Text("Replay", color = Color.White, fontWeight = FontWeight.Bold)
        }
        if (upNext.isNotEmpty()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(upNext, key = { it.id }) { next ->
                    val index = next.media.indexOfFirst { it.isVideo }
                    if (index >= 0) {
                        Column(
                            Modifier
                                .width(140.dp)
                                .clickable { watch(next.id, index) }
                        ) {
                            AsyncImage(
                                next.media[index].thumbnailUrl, null, contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.DarkGray),
                            )
                            Text(
                                next.title?.takeIf { it.isNotBlank() } ?: next.content.ifBlank { "Video" },
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            Text(
                                next.author.displayName,
                                color = Color.LightGray,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** One of the best comments at a time, moving on every few seconds; a tap opens them all. */
@Composable
internal fun CommentPill(count: Int, top: List<Comment>, onClick: () -> Unit) {
    val c = Lambrk.colors
    var turn by remember { mutableIntStateOf(0) }
    LaunchedEffect(top) {
        while (top.size > 1) {
            delay(4_000)
            turn++
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).clip(CircleShape).background(c.surface)
            .clickable(onClickLabel = "Open comments", onClick = onClick).heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (count > 0) compact(count) else "", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        if (count > 0) Spacer(Modifier.width(10.dp))
        AnimatedContent(
            targetState = top.getOrNull(if (top.isEmpty()) 0 else turn % top.size),
            transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
            label = "comment",
            modifier = Modifier.weight(1f),
        ) { comment ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (comment == null) {
                    Text(if (count > 0) "See comments" else "Add a comment…", color = c.muted, style = MaterialTheme.typography.bodyMedium)
                } else {
                    UserAvatar(comment.author, 24.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(comment.content, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(Fa.ChevronDown, null, tint = c.muted, modifier = Modifier.size(11.dp))
    }
}

/** All the comments, with the box to write one at the bottom. */
@Composable
internal fun CommentsPanel(
    s: PostDetailState, me: String?, nav: AppNavigator, vm: PostDetailViewModel, commentBox: FocusRequester, onDismiss: () -> Unit,
) {
    val list = rememberLazyListState()
    list.OnNearEnd { vm.loadComments() }
    BackHandler(onBack = onDismiss)
    val close by rememberUpdatedState(onDismiss)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Pulling the header down closes it, as the ✕ and back do.
        Row(
            Modifier.fillMaxWidth().pointerInput(Unit) {
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onDragEnd = { if (pulled > 48.dp.toPx()) close() }) { change, amount ->
                    change.consume()
                    pulled += amount
                }
            }.padding(top = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(Modifier.weight(1f)) { SectionTitle("Comments (${s.post?.commentCount ?: 0})") }
            IconButton(onClick = onDismiss) { Icon(Fa.Close, "Close comments", modifier = Modifier.size(16.dp)) }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CommentSort.entries.forEach { sort ->
                FilterChip(selected = s.sort == sort, onClick = { vm.setSort(sort) }, label = { Text(sort.label) })
            }
        }
        LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 12.dp)) {
            if (s.comments.isEmpty() && !s.commentsLoading) {
                item { EmptyState("Be the first to chime in", "No comments yet. Say something nice, smart or funny", EmptyArt.Comments) }
            }
            items(s.comments, key = { it.id }) { comment ->
                CommentItem(
                    comment,
                    depth = 0,
                    me = me,
                    nav = nav,
                    onReply = vm::replyTo,
                    onVote = vm::voteComment,
                    onDelete = vm::deleteComment
                )
            }
            if (s.commentsLoading) item { LoadingState() }
        }
        CommentComposer(s.draft, s.replyTo, s.sending, vm::onDraft, vm::sendComment, commentBox) { vm.replyTo(null) }
    }
}

/** A post with no title of its own is named by the start of its text. */
internal fun Post.videoTitle() = title?.takeIf { it.isNotBlank() } ?: content.lineSequence().firstOrNull { it.isNotBlank() } ?: "Video"

/** Title and description; a tap opens and closes it. */
@Composable
internal fun Details(post: Post) {
    val c = Lambrk.colors
    var open by rememberSaveable { mutableStateOf(false) }
    val title = post.videoTitle()
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { open = !open }
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "${compact(post.viewCount)} views · ${timeAgo(post.createdAt)}  " + if (open) "Show less" else "…more",
            color = c.muted, style = MaterialTheme.typography.bodySmall,
        )
        if (open && post.content.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            ExpandableText(
                AnnotatedString(post.content),
                style = MaterialTheme.typography.bodyMedium,
                collapsible = false,
                linkColor = c.accent,
            )
        }
        if (open) VideoLabels(post)
    }
}

/** The category and tags, at the foot of the opened description. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoLabels(post: Post) {
    val c = Lambrk.colors
    post.categoryName?.let {
        Spacer(Modifier.height(12.dp))
        Text("Category: $it", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
    if (post.tags.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            post.tags.forEach {
                Text(
                    it, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(c.surface)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** Who posted it, how many follow them, and a button to follow or stop following. */
@Composable
internal fun AuthorRow(author: User, profile: User?, me: String?, busy: Boolean, nav: AppNavigator, onFollow: () -> Unit) {
    val c = Lambrk.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { nav.user(author.username) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(author, 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    author.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (author.isVerified) {
                    Spacer(Modifier.width(4.dp)); VerifiedBadge()
                }
            }
            // Missing when the person keeps the number to themselves.
            profile?.followerCount?.let {
                Text(
                    "${compact(it)} ${if (it == 1) "follower" else "followers"}",
                    color = c.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (profile != null && profile.id != me && profile.canShowFollowButton) {
            Spacer(Modifier.width(10.dp))
            val followed = profile.isFollowedByMe || profile.followRequested
            Text(
                when {
                    profile.isFollowedByMe -> "Following"
                    profile.followRequested -> "Requested"
                    else -> "Follow"
                },
                color = if (followed) c.foreground else c.background,
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (followed) c.surface else c.foreground)
                    .clickable(enabled = !busy, onClick = onFollow)
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            )
        }
    }
}

@Composable
internal fun Actions(post: Post, onVote: (Vote) -> Unit, onShare: () -> Unit, onSave: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        val liked = post.userVote == Vote.LIKE
        val disliked = post.userVote == Vote.DISLIKE
        Pill(if (liked) Fa.ThumbsUpSolid else Fa.ThumbsUp, compact(post.likeCount), "Like", liked) { onVote(Vote.LIKE) }
        Pill(if (disliked) Fa.ThumbsDownSolid else Fa.ThumbsDown, compact(post.dislikeCount), "Dislike", disliked) { onVote(Vote.DISLIKE) }
        Pill(Fa.ShareAlt, "Share", "Share", false, onShare)
        Pill(
            if (post.isBookmarked) Fa.BookmarkSolid else Fa.Bookmark,
            if (post.isBookmarked) "Saved" else "Save",
            "Save",
            post.isBookmarked,
            onSave,
        )
    }
}

@Composable
private fun Pill(icon: ImageVector, label: String, description: String, active: Boolean, onClick: () -> Unit) {
    val c = Lambrk.colors
    val tint = if (active) c.accent else c.foreground
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(c.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = tint, style = MaterialTheme.typography.labelMedium)
    }
}
