package com.lambrk.android.ui.components.loopmix

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lambrk.android.domain.model.Post
import com.lambrk.android.ui.components.ConfirmDialog
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.LambrkSwitch
import com.lambrk.android.ui.components.LocalSharePost
import com.lambrk.android.ui.components.share.link
import com.lambrk.android.ui.theme.Lambrk

internal val ReportReasons = listOf(
    "Child safety",
    "Spam or misleading",
    "Nudity or sexual content",
    "Hate speech or symbols",
    "Violence or dangerous acts",
    "Harassment or bullying",
    "False information",
    "Intellectual property",
    "Something else",
)

/** Everything behind a reel's ⋮ button. The report step slides in inside the same sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelMoreSheet(
    post: Post,
    isMine: Boolean,
    /** Null when signed out. */
    viewerId: String?,
    onDismiss: () -> Unit,
    onBookmark: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenPost: () -> Unit,
    onNotInterested: () -> Unit,
    onReport: (String) -> Unit,
    onDelete: () -> Unit,
    autoScroll: Boolean,
    onToggleAutoScroll: () -> Unit,
) {
    val options: com.lambrk.android.ui.viewmodels.shared.PostOptionsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    var blocking by remember { mutableStateOf(false) }
    val c = Lambrk.colors
    val context = LocalContext.current
    val share = LocalSharePost.current
    var reporting by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
    ) {
        AnimatedContent(
            targetState = reporting,
            transitionSpec = {
                val forward = targetState
                slideInHorizontally { if (forward) it else -it } togetherWith slideOutHorizontally { if (forward) -it else it }
            },
            label = "reelMore",
        ) { report ->
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                if (!report) {
                    // Quick actions row
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        QuickAction(if (post.isBookmarked) Fa.BookmarkSolid else Fa.Bookmark, if (post.isBookmarked) "Saved" else "Save") {
                            onBookmark(); onDismiss()
                        }
                        QuickAction(Fa.Link, "Copy link") {
                            copyLink(context, post); onDismiss()
                        }
                        QuickAction(Fa.Share, "Share") {
                            share(post); onDismiss()
                        }
                    }
                    HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 8.dp))
                    Row(
                        Modifier.fillMaxWidth()
                            .toggleable(value = autoScroll, role = Role.Switch) { onToggleAutoScroll() }
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Fa.Forward, null, tint = c.foreground, modifier = Modifier.width(24.dp))
                        Spacer(Modifier.width(16.dp))
                        Text(
                            "Auto scroll",
                            color = c.foreground,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        LambrkSwitch(checked = autoScroll, onCheckedChange = null)
                    }
                    MoreRow(Fa.User, "About @${post.author.username}") { onOpenProfile(); onDismiss() }
                    MoreRow(Fa.Comment, "Open post page") { onOpenPost(); onDismiss() }
                    if (!isMine) {
                        val name = "@${post.author.username}"
                        MoreRow(Fa.EyeSlash, "Not interested") { onNotInterested(); onDismiss() }
                        MoreRow(Fa.ThumbsDown, "Show fewer like this") {
                            options.feedback(
                                viewerId,
                                post,
                                "fewer"
                            ); onNotInterested(); onDismiss()
                        }
                        MoreRow(Fa.Close, "Hide this clip") { options.feedback(viewerId, post, "hidden"); onNotInterested(); onDismiss() }
                        MoreRow(Fa.User, "Hide all posts from $name") {
                            options.restrict(
                                viewerId,
                                post,
                                "hide"
                            ); onNotInterested(); onDismiss()
                        }
                        MoreRow(Fa.Bell, "Mute $name") { options.restrict(viewerId, post, "mute"); onDismiss() }
                        MoreRow(Fa.Lock, "Block $name", tint = c.error) { blocking = true }
                        MoreRow(Fa.Shield, "Report", tint = c.error) { reporting = true }
                    } else {
                        MoreRow(Fa.Trash, "Delete", tint = c.error) { confirmDelete = true }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { reporting = false }) { Icon(Fa.Back, "Back") }
                        Text("Why are you reporting this?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Your report is anonymous. If someone is in immediate danger, call local emergency services.",
                        color = c.muted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                    ReportReasons.forEach { reason ->
                        MoreRow(null, reason, trailing = true) { onReport(reason); onDismiss() }
                    }
                }
            }
        }
    }

    if (blocking) {
        ConfirmDialog(
            "Block @${post.author.username}?",
            "Neither of you will see the other's posts or be able to message or follow. You can undo this in Settings.",
            "Block",
            { options.restrict(viewerId, post, "block"); onNotInterested(); onDismiss() },
            { blocking = false },
        )
    }

    if (confirmDelete) {
        ConfirmDialog(
            "Delete this LoopMix?",
            "It will be removed for everyone. This can't be undone.",
            "Delete",
            { onDelete(); onDismiss() },
            { confirmDelete = false },
        )
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = Lambrk.colors
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(c.surface),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = c.foreground) }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun MoreRow(icon: ImageVector?, label: String, tint: Color = Color.Unspecified, trailing: Boolean = false, onClick: () -> Unit) {
    val c = Lambrk.colors
    val color = if (tint == Color.Unspecified) c.foreground else tint
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.width(24.dp))
            Spacer(Modifier.width(16.dp))
        }
        Text(label, color = color, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (trailing) Icon(Fa.ChevronRight, null, tint = c.muted, modifier = Modifier.size(14.dp))
    }
}

private fun copyLink(context: Context, post: Post) {
    val url = post.link
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("LoopMix link", url))
    // Android 13+ shows its own clipboard confirmation.
    if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
}
