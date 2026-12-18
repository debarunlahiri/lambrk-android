package com.lambrk.android.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.repository.PostRepository
import com.lambrk.android.domain.repository.UserRepository
import com.lambrk.android.ui.feature.loopmix.ReportReasons
import com.lambrk.android.ui.theme.Lambrk
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Posts and accounts dismissed in this run of the app, so every list drops them at once. The server
 * remembers them for good; entries are per signed-in account.
 */
object Dismissed {
    private val posts = mutableStateMapOf<String, Boolean>()
    private val authors = mutableStateMapOf<String, Boolean>()

    fun hides(viewerId: String?, post: Post) = posts["$viewerId:${post.id}"] == true || authors["$viewerId:${post.author.id}"] == true
    fun post(viewerId: String?, postId: String, gone: Boolean = true) { posts["$viewerId:$postId"] = gone }
    fun author(viewerId: String?, authorId: String, gone: Boolean = true) { authors["$viewerId:$authorId"] = gone }
}

/** What the options on someone else's post do. */
@HiltViewModel
class PostOptionsViewModel @Inject constructor(
    private val users: UserRepository,
    private val posts: PostRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private fun say(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    /** "hidden", "not_interested" or "fewer": the post goes at once, and comes back if it wasn't saved. */
    fun feedback(viewerId: String?, post: Post, kind: String) {
        Dismissed.post(viewerId, post.id)
        viewModelScope.launch {
            users.postFeedback(post.id, kind)
                .onSuccess { say(if (kind == "fewer") "You'll see fewer posts like this" else "Post hidden") }
                .onFailure { Dismissed.post(viewerId, post.id, false); say(it.message ?: "Couldn't do that") }
        }
    }

    /** "hide" or "block" take their posts away; "mute" only silences their notifications. */
    fun restrict(viewerId: String?, post: Post, kind: String) {
        val name = "@${post.author.username}"
        if (kind != "mute") Dismissed.author(viewerId, post.author.id)
        viewModelScope.launch {
            users.restrict(post.author.id, kind, true)
                .onSuccess {
                    say(
                        when (kind) {
                            "mute" -> "Muted $name. You won't get notifications from them."
                            "block" -> "Blocked $name"
                            else -> "You won't see posts from $name"
                        },
                    )
                }
                .onFailure { Dismissed.author(viewerId, post.author.id, false); say(it.message ?: "Couldn't do that") }
        }
    }

    fun report(post: Post, reason: String) {
        viewModelScope.launch {
            posts.report(post.id, reason)
                .onSuccess { say("Thanks, we'll review this post") }
                .onFailure { say(it.message ?: "Couldn't send report") }
        }
    }
}

/** The ⋮ sheet of a post. [viewerId] is null when signed out, which leaves only sharing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostOptionsSheet(
    post: Post,
    viewerId: String?,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    vm: PostOptionsViewModel = hiltViewModel(),
) {
    val c = Lambrk.colors
    val name = "@${post.author.username}"
    var reporting by remember { mutableStateOf(false) }
    var blocking by remember { mutableStateOf(false) }
    fun act(action: () -> Unit) {
        action()
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            if (reporting) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { reporting = false }) { Icon(Fa.Back, "Back") }
                    Text("Why are you reporting this?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                ReportReasons.forEach { reason -> OptionRow(Fa.Shield, reason) { act { vm.report(post, reason) } } }
            } else {
                OptionRow(Fa.ShareAlt, "Share") { act(onShare) }
                if (viewerId != null && post.author.id == viewerId) {
                    OptionRow(Fa.Trash, "Delete", tint = c.error) { act(onDelete) }
                } else if (viewerId != null) {
                    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = c.border)
                    OptionRow(Fa.EyeSlash, "Not interested in this post") { act { vm.feedback(viewerId, post, "not_interested") } }
                    OptionRow(Fa.ThumbsDown, "Show fewer posts like this") { act { vm.feedback(viewerId, post, "fewer") } }
                    OptionRow(Fa.Close, "Hide this post") { act { vm.feedback(viewerId, post, "hidden") } }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = c.border)
                    OptionRow(Fa.User, "Hide all posts from $name") { act { vm.restrict(viewerId, post, "hide") } }
                    OptionRow(Fa.Bell, "Mute $name") { act { vm.restrict(viewerId, post, "mute") } }
                    OptionRow(Fa.Lock, "Block $name", tint = c.error) { blocking = true }
                    OptionRow(Fa.Shield, "Report post", tint = c.error) { reporting = true }
                }
            }
        }
    }
    if (blocking) {
        ConfirmDialog(
            "Block $name?",
            "Neither of you will see the other's posts or be able to message or follow. You can undo this in Settings.",
            "Block", { act { vm.restrict(viewerId, post, "block") } }, { blocking = false },
        )
    }
}

@Composable
private fun OptionRow(icon: ImageVector, label: String, tint: Color = Lambrk.colors.foreground, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(16.dp))
            Text(label, color = tint, fontWeight = FontWeight.SemiBold)
        }
    }
}
