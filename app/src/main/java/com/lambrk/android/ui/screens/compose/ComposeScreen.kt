package com.lambrk.android.ui.screens.compose

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.CommunityRoute
import com.lambrk.android.ui.navigation.ComposeRoute
import com.lambrk.android.ui.navigation.PostRoute
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.compose.ComposeViewModel
import com.lambrk.android.ui.viewmodels.compose.PendingMedia
import com.lambrk.android.ui.viewmodels.shared.*

@Composable
fun ComposeScreen(nav: AppNavigator, me: User?, vm: ComposeViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)

    // Publishing continues in the background (progress bar + notification); leave the composer.
    LaunchedEffect(s.queued) { if (s.queued) nav.back() }

    val context = LocalContext.current
    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        vm.addMedia(uris.map { PendingMedia(it, context.contentResolver.getType(it)?.startsWith("video/") == true) })
    }
    var communityMenu by remember { mutableStateOf(false) }

    // Video options open straight into the video picker (once).
    var autoPicked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(s.kind) {
        if (s.isVideoKind && !autoPicked && s.media.isEmpty()) {
            autoPicked = true
            pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
        }
    }

    Scaffold(
        topBar = {
            LambrkTopBar(s.title, onBack = nav::back) {
                Button(
                    onClick = vm::publish, enabled = s.canPublish, shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = c.foreground, contentColor = c.background)
                ) {
                    Icon(Fa.Send, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Publish")
                }
                Spacer(Modifier.width(8.dp))
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(12.dp)) {
            LambrkCard {
                Row(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (me != null) UserAvatar(me, 44.dp) else Avatar(null, "YO", 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(me?.displayName ?: "You", fontWeight = FontWeight.Bold)
                        Text("@${me?.username ?: "username"}", color = c.muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                // Under the header at full width: its own inset puts the words in line with the picture.
                TextField(
                    value = s.content,
                    onValueChange = vm::onContent,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    placeholder = { Text(s.placeholder, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Light),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                if (s.media.isNotEmpty()) {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed(s.media) { i, m ->
                            Box(Modifier.size(140.dp).clip(RoundedCornerShape(16.dp)).background(c.surface)) {
                                AsyncImage(m.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                                if (m.isVideo) Icon(
                                    Fa.Video,
                                    null,
                                    tint = Color.White,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                                )
                                IconButton(
                                    onClick = { vm.removeMedia(i) }, enabled = !s.publishing,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(30.dp).clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.5f)),
                                ) { Icon(Fa.Close, "Remove", tint = Color.White, modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                HorizontalDivider(color = c.border)
                Row(
                    Modifier.fillMaxWidth().background(c.surface.copy(alpha = 0.5f)).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!s.isVideoKind) {
                        IconButton(
                            onClick = { pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            enabled = !s.publishing && !s.isFull
                        ) {
                            Icon(Fa.Image, "Add photos", tint = if (s.isFull) c.muted else c.accent)
                        }
                    }
                    IconButton(
                        onClick = { pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                        enabled = !s.publishing && !s.isFull
                    ) {
                        Icon(Fa.Video, "Add videos", tint = if (s.isFull) c.muted else c.accent)
                    }
                    Box {
                        val selected = s.communities.firstOrNull { it.id == s.communityId }
                        TextButton(onClick = { communityMenu = true }, enabled = !s.publishing) {
                            Icon(if (selected != null) Fa.Hashtag else Fa.Globe, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(selected?.let { "c/${it.name}" } ?: "No community", maxLines = 1)
                        }
                        DropdownMenu(expanded = communityMenu, onDismissRequest = { communityMenu = false }) {
                            DropdownMenuItem(text = { Text("No community") }, onClick = { vm.selectCommunity(null); communityMenu = false })
                            if (s.communities.isEmpty()) DropdownMenuItem(
                                text = { Text("No subscriptions yet", color = c.muted) },
                                onClick = {},
                                enabled = false
                            )
                            s.communities.forEach { comm ->
                                DropdownMenuItem(
                                    text = { Text("c/${comm.name}") },
                                    onClick = { vm.selectCommunity(comm.id); communityMenu = false })
                            }
                        }
                    }
                    // Characters left, at the end of the toolbar; turns red when running out.
                    Spacer(Modifier.weight(1f))
                    val left = s.remaining
                    Text(
                        "$left",
                        color = if (left < 20) c.error else c.muted,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
            }
            s.error?.let {
                Spacer(Modifier.height(12.dp))
                Text(
                    it,
                    color = c.error,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.error.copy(alpha = 0.1f)).padding(12.dp)
                )
            }
        }
    }
}
