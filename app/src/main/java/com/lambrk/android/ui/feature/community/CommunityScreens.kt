package com.lambrk.android.ui.feature.community

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.CommunityRoute
import com.lambrk.android.ui.navigation.CreateCommunityRoute
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.util.joinedDate

@Composable
fun CommunityScreen(nav: AppNavigator, vm: CommunityViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    val listState = rememberLazyListState()
    listState.OnNearEnd { vm.loadPosts() }

    Scaffold(topBar = { LambrkTopBar(s.community?.let { "r/${it.name}" } ?: "Community", onBack = nav::back) }) { padding ->
        val community = s.community
        when {
            s.loading -> LoadingState(Modifier.padding(padding))
            community == null -> ErrorState(s.error ?: "Community not found", vm::load, Modifier.padding(padding))
            else -> LazyColumn(state = listState, modifier = Modifier.padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
                item {
                    Column {
                        Box(Modifier.fillMaxWidth().height(130.dp).background(c.fill)) {
                            if (community.headerUrl != null) AsyncImage(community.headerUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                        }
                        Row(Modifier.padding(horizontal = 16.dp).offset(y = (-28).dp), verticalAlignment = Alignment.Bottom) {
                            Avatar(community.iconUrl, community.name.take(1).uppercase(), 72.dp)
                            Spacer(Modifier.weight(1f))
                            if (community.isSubscribed) OutlinedButton(onClick = vm::toggleJoin, enabled = !s.joining) { Text("Joined") }
                            else Button(onClick = vm::toggleJoin, enabled = !s.joining) { Text("Join") }
                        }
                        Column(Modifier.padding(horizontal = 16.dp).offset(y = (-16).dp)) {
                            Text(community.title, style = MaterialTheme.typography.headlineMedium)
                            Text("r/${community.name}", color = c.muted)
                            community.description?.let { Spacer(Modifier.height(8.dp)); Text(it) }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "${compact(community.memberCount)} members · ${compact(community.activeUserCount)} online" +
                                    (community.createdAt?.let { " · Created ${joinedDate(it)}" } ?: ""),
                                color = c.muted, style = MaterialTheme.typography.bodySmall,
                            )
                            if (community.categories.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    community.categories.take(4).forEach { cat -> PillChip(cat.name, false, {}) }
                                }
                            }
                        }
                    }
                }
                if (s.posts.isEmpty() && !s.loadingMore) item { EmptyState("Fresh community vibes", "No posts yet. Be the first to post in r/${community.name}", EmptyArt.Posts) }
                items(s.posts, key = { it.id }) { p -> PostCard(p, me, nav.postActions(vm)) }
                if (s.loadingMore) item { LoadingState() }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateCommunityScreen(nav: AppNavigator, vm: CreateCommunityViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    LaunchedEffect(s.createdName) {
        s.createdName?.let { nav.controller.navigate(CommunityRoute(it)) { popUpTo(CreateCommunityRoute) { inclusive = true } } }
    }
    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { u -> vm.update { it.copy(icon = u) } } }
    val pickBanner = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { u -> vm.update { it.copy(banner = u) } } }
    val imageOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    Scaffold(
        topBar = { LambrkTopBar("Create community", onBack = nav::back) },
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                s.error?.let { Text(it, color = c.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp)) }
                AccentButton("Create community", vm::submit, Modifier.fillMaxWidth(), enabled = s.canSubmit, loading = s.saving)
            }
        },
    ) { padding ->
        val border = androidx.compose.foundation.BorderStroke(1.dp, c.border)
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            // Banner full width, with the icon overlapping its bottom edge (like a profile).
            Box(Modifier.fillMaxWidth().height(160.dp).background(c.surface).clickable { pickBanner.launch(imageOnly) }) {
                if (s.banner != null) AsyncImage(s.banner, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                else Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Fa.Image, null, tint = c.muted, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("Add a banner", color = c.muted, style = MaterialTheme.typography.bodyMedium)
                }
                CameraChip(Modifier.align(Alignment.BottomEnd).padding(10.dp))
            }
            Box(Modifier.padding(horizontal = 16.dp).offset(y = (-40).dp).size(88.dp)) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.background).padding(4.dp)
                        .clip(RoundedCornerShape(22.dp)).background(c.fill).clickable { pickIcon.launch(imageOnly) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (s.icon != null) AsyncImage(s.icon, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                    else Text(
                        (s.name.firstOrNull() ?: 'r').uppercase(), color = c.onAccent, fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                }
                CameraChip(Modifier.align(Alignment.BottomEnd))
            }

            Column(Modifier.padding(horizontal = 16.dp).offset(y = (-24).dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("About", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    s.name, { v -> vm.update { it.copy(name = v.filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(21)) } },
                    label = { Text("Name") }, prefix = { Text("r/") }, singleLine = true,
                    supportingText = { Text("3-21 characters. Letters, numbers, underscores.") },
                    isError = s.name.isNotEmpty() && !s.nameValid, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                )
                OutlinedTextField(s.title, { v -> vm.update { it.copy(title = v.take(100)) } }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
                OutlinedTextField(
                    s.description, { v -> vm.update { it.copy(description = v.take(500)) } }, label = { Text("Description") }, minLines = 3,
                    supportingText = { Text("${s.description.length}/500") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                )
                OutlinedTextField(s.sidebar, { v -> vm.update { it.copy(sidebar = v) } }, label = { Text("Rules (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))

                if (s.categories.isNotEmpty()) {
                    Text("Categories", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        s.categories.forEach { cat -> PillChip(cat.name, cat.id in s.selectedCategories, { vm.toggleCategory(cat.id) }) }
                    }
                }

                Text("Who can do what", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer, border = border) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                        ToggleRow("Public", "Anyone can view and join", s.isPublic) { v -> vm.update { it.copy(isPublic = v) } }
                        HorizontalDivider(color = c.border)
                        ToggleRow("Restricted", "Only approved users can post", s.isRestricted) { v -> vm.update { it.copy(isRestricted = v) } }
                        HorizontalDivider(color = c.border)
                        ToggleRow("18+ content", "Mark this community as NSFW", s.isOver18) { v -> vm.update { it.copy(isOver18 = v) } }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/** Small round camera badge that marks an image as tappable. */
@Composable
private fun CameraChip(modifier: Modifier = Modifier) {
    val c = Lambrk.colors
    Box(
        modifier.size(30.dp).background(c.accent, androidx.compose.foundation.shape.CircleShape)
            .border(2.dp, MaterialTheme.colorScheme.background, androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(Fa.Camera, null, tint = c.onAccent, modifier = Modifier.size(14.dp)) }
}

@Composable
fun ToggleRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, color = Lambrk.colors.muted, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(12.dp))
        LambrkSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
