package com.lambrk.android.ui.components.messages

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lambrk.android.core.config.AppConfig
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.User
import com.lambrk.android.domain.model.WebPreview
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.LocalOpenProfile
import com.lambrk.android.ui.components.UserAvatar
import com.lambrk.android.ui.util.compact

/** A link to a post (LoopMix clips included) or a profile on Lambrk. */
data class LambrkLink(val url: String, val value: String, val isProfile: Boolean) {
    companion object {
        // lambrk.com/username, lambrk.com/k3Tq-9fZa (a post), and the older /post/… and /user/… links. A path
        // with more after it, such as a policy page, is just a web link.
        private val PATTERN = Regex(
            Regex.escape(AppConfig.WEB_BASE_URL.trimEnd('/')) +
                "/(?:(post|user)/([A-Za-z0-9_-]+)|([A-Za-z0-9]{4}-[A-Za-z0-9]{4}|[A-Za-z0-9_]{3,30})(?![A-Za-z0-9_/-]))",
        )

        fun find(text: String): LambrkLink? = PATTERN.find(text)?.let { match ->
            val (kind, old, short) = match.destructured
            if (kind.isNotEmpty()) LambrkLink(match.value, old, kind == "user")
            // Only a post's code has a hyphen; anything else is a username.
            else LambrkLink(match.value, short, '-' !in short)
        }
    }
}

/** The first web address in a message, without the punctuation that ends the sentence around it. */
private val WEB_LINK = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)

fun findWebLink(text: String): String? =
    WEB_LINK.find(text)?.value?.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '\'')

/** A web page's picture, title and site, under the words of the message that links to it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WebLinkCard(preview: WebPreview, content: Color, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(
        Modifier.width(250.dp).padding(6.dp).clip(RoundedCornerShape(14.dp)).background(content.copy(alpha = 0.1f))
            .combinedClickable(onClickLabel = "Open link", onClick = onClick, onLongClick = onLongClick),
    ) {
        if (preview.imageUrl != null) {
            AsyncImage(preview.imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(1.91f))
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                preview.title,
                color = content,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            preview.description?.let {
                Text(
                    it,
                    color = content.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(preview.siteName, color = content.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

sealed interface LinkPreview {
    data object Loading : LinkPreview
    data object Unavailable : LinkPreview
    data class OfPost(val post: Post) : LinkPreview
    data class OfProfile(val user: User) : LinkPreview
}

/** What was shared, shown inside the message bubble. [content] is the bubble's text colour. */
@Composable
fun LinkCard(link: LambrkLink, preview: LinkPreview, content: Color) {
    Column(Modifier.width(250.dp)) {
        when (preview) {
            LinkPreview.Loading -> Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), color = content, strokeWidth = 2.dp)
            }

            LinkPreview.Unavailable -> Text(
                if (link.isProfile) "This profile isn't available" else "This post isn't available",
                color = content.copy(alpha = 0.7f), modifier = Modifier.padding(14.dp),
            )

            is LinkPreview.OfPost -> PostPreview(preview.post, content)
            is LinkPreview.OfProfile -> ProfilePreview(preview.user, content)
        }
    }
}

@Composable
private fun PostPreview(post: Post, content: Color) {
    val media = post.media.firstOrNull()
    val openProfile = LocalOpenProfile.current
    // The author opens their profile; the rest of the card opens the post.
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "View profile") { openProfile(post.author.username) }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UserAvatar(post.author, 30.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                post.author.displayName,
                color = content,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text("@${post.author.username}", color = content.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        if (post.isLoopMix) Text(
            "LoopMix",
            color = content.copy(alpha = 0.7f),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold
        )
    }
    if (media != null) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(if (post.isLoopMix) 3f / 4f else 1f).background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                if (media.isVideo) media.thumbnailUrl else media.url,
                null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            if (media.isVideo) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Fa.Play, "Video", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    if (post.content.isNotBlank()) {
        Text(
            post.content,
            color = content,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp)
        )
    }
    ViewButton(if (post.isLoopMix) "Watch" else "View post", content)
}

@Composable
private fun ProfilePreview(user: User, content: Color) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        UserAvatar(user, 72.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            user.displayName,
            color = content,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text("@${user.username}", color = content.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
        user.followerCount?.let {
            Text(
                "${compact(it)} followers",
                color = content.copy(alpha = 0.6f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        ViewButton("View profile", content)
    }
}

/** Looks like a button; the tap is handled by the whole bubble. */
@Composable
private fun ViewButton(label: String, content: Color) {
    Box(
        Modifier.fillMaxWidth().padding(10.dp)
            .clip(RoundedCornerShape(12.dp)).background(content.copy(alpha = 0.12f)).padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = content, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge) }
}
