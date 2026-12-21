package com.lambrk.android.ui.components.stories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.*
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.StoryViewerRoute
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.shared.*
import com.lambrk.android.ui.viewmodels.stories.StoryTrayViewModel

// ─── Tray on Home ───


/** Instagram-style row: "Your story" first, then people you follow with an unseen ring. */
@Composable
fun StoryTray(me: User?, nav: AppNavigator, onAdd: () -> Unit, vm: StoryTrayViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
    if (me == null) return
    val mine = items.firstOrNull { it.author.id == me.id }
    val others = items.filter { it.author.id != me.id }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "me") {
            StoryBubble(
                label = "Your story",
                initials = me.initials,
                avatarUrl = me.avatarUrl,
                ring = when {
                    mine == null -> RingStyle.NONE
                    mine.hasUnseen -> RingStyle.UNSEEN
                    else -> RingStyle.SEEN
                },
                showPlus = true,
                onClick = { if (mine != null) nav.open(StoryViewerRoute(me.id)) else onAdd() },
                onPlusClick = onAdd,
            )
        }
        items(others, key = { it.author.id }) { item ->
            StoryBubble(
                label = item.author.username,
                initials = item.author.initials,
                avatarUrl = item.author.avatarUrl,
                ring = if (item.hasUnseen) RingStyle.UNSEEN else RingStyle.SEEN,
                showPlus = false,
                onClick = { nav.open(StoryViewerRoute(item.author.id)) },
            )
        }
    }
}

private enum class RingStyle { NONE, SEEN, UNSEEN }

/** The ring round a story you haven't watched; it ends on its first colour so there is no seam. */
private val NewStoryRing = Brush.sweepGradient(
    listOf(
        Color(0xFFFEDA75),
        Color(0xFFFA7E1E),
        Color(0xFFD62976),
        Color(0xFF962FBF),
        Color(0xFF4F5BD5),
        Color(0xFFD62976),
        Color(0xFFFEDA75)
    ),
)

@Composable
private fun StoryBubble(
    label: String,
    initials: String,
    avatarUrl: String?,
    ring: RingStyle,
    showPlus: Boolean,
    onClick: () -> Unit,
    onPlusClick: () -> Unit = onClick,
) {
    val c = Lambrk.colors
    Column(
        // No rounded clip here: its corners cut the first and last letters off the name.
        Modifier.width(76.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(68.dp), contentAlignment = Alignment.Center) {
            val ringModifier = when (ring) {
                RingStyle.UNSEEN -> Modifier.border(3.dp, NewStoryRing, CircleShape)
                RingStyle.SEEN -> Modifier.border(2.dp, c.border, CircleShape)
                RingStyle.NONE -> Modifier
            }
            Box(Modifier.fillMaxSize().then(ringModifier).padding(5.dp)) { Avatar(avatarUrl, initials, 58.dp) }
            if (showPlus) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .background(c.accent, CircleShape)
                        .border(2.dp, c.background, CircleShape)
                        .clickable(onClick = onPlusClick),
                    contentAlignment = Alignment.Center,
                ) { Icon(Fa.Plus, "Add story", tint = c.onAccent, modifier = Modifier.size(11.dp)) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = c.foreground,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}
