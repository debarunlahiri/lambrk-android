package com.lambrk.android.ui.feature.community

import com.lambrk.android.ui.feature.messages.SheetRow
import androidx.compose.foundation.layout.navigationBarsPadding
import com.lambrk.android.ui.navigation.CommunityGroupRoute
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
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
import com.lambrk.android.ui.navigation.ComposeRoute
import com.lambrk.android.ui.navigation.CreateCommunityRoute
import com.lambrk.android.ui.navigation.EditCommunityRoute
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

    val isAdmin = me != null && s.community?.creatorId == me
    var unlisting by remember { mutableStateOf<com.lambrk.android.domain.model.CommunityGroup?>(null) }
    LaunchedEffect(Unit) { vm.refreshDetails() }
    var optionsFor by remember { mutableStateOf<com.lambrk.android.domain.model.CommunityGroup?>(null) }
    optionsFor?.let { group ->
        GroupOptionsSheet(
            group, isAdmin,
            onDismiss = { optionsFor = null },
            onOpen = { vm.openGroup(group) },
            onRemove = { unlisting = group },
        )
    }
    unlisting?.let { group ->
        ConfirmDialog("Remove ${group.title}?", "It stops being listed in this community. Its members stay in it.", "Remove", { vm.removeGroup(group.id) }, { unlisting = null })
    }

    Scaffold(
        topBar = { LambrkTopBar(s.community?.let { "c/${it.name}" } ?: "Community", onBack = nav::back) },
        floatingActionButton = {
            // Only for people who may post here: the admin, or members when posting isn't restricted.
            val target = s.community?.takeIf { isAdmin || (it.isSubscribed && !it.isRestricted) }
            if (target != null) {
                LambrkExtendedFab("Add post", onClick = { nav.open(ComposeRoute(communityId = target.id)) }) {
                    Icon(Fa.Plus, null, Modifier.size(18.dp))
                }
            }
        },
    ) { padding ->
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
                        Row(Modifier.padding(horizontal = 16.dp).offset(y = (-28).dp), verticalAlignment = Alignment.Top) {
                            Avatar(community.iconUrl, community.name.take(1).uppercase(), 72.dp)
                            Spacer(Modifier.weight(1f))
                            // Pushed down past the 28dp the row overlaps the banner, leaving a gap under it.
                            Box(Modifier.padding(top = 36.dp)) {
                                // The creator is the admin: always joined, so they get Edit instead of Join/Leave.
                                CommunityButton(
                                    community.name, community.isSubscribed, isAdmin,
                                    onToggle = vm::toggleJoin, onAdmin = { nav.open(EditCommunityRoute(community.name)) },
                                    adminLabel = "Edit community", enabled = !s.joining,
                                )
                            }
                        }
                        Column(Modifier.padding(horizontal = 16.dp).offset(y = (-16).dp)) {
                            Text(community.title, style = MaterialTheme.typography.headlineMedium)
                            Text(if (isAdmin) "c/${community.name} · You're the admin" else "c/${community.name}", color = c.muted)
                            community.description?.let { Spacer(Modifier.height(8.dp)); Text(it) }
                            val labels = listOfNotNull("18+".takeIf { community.isOver18 }, "Only the admin can post".takeIf { community.isRestricted })
                            if (labels.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Text(labels.joinToString(" · "), color = c.muted, style = MaterialTheme.typography.labelMedium)
                            }
                            community.sidebarText?.takeIf { it.isNotBlank() }?.let {
                                Spacer(Modifier.height(12.dp))
                                Text("Rules", fontWeight = FontWeight.Bold)
                                Text(it)
                            }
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
                if (s.groups.isNotEmpty()) item {
                    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        HorizontalDivider(color = c.border)
                        Text("Groups", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp))
                        s.groups.forEach { group ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Avatar(group.iconUrl, group.title.take(2).uppercase(), 44.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(group.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${group.memberCount} members", color = c.muted, style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(onClick = { vm.openGroup(group) }) { Text(if (group.isMember) "Open" else if (group.requested) "Requested" else "Ask to join", fontWeight = FontWeight.Bold) }
                                IconButton(onClick = { optionsFor = group }) {
                                    Icon(Fa.More, "Options for ${group.title}", Modifier.size(16.dp), tint = c.muted)
                                }
                            }
                        }
                        HorizontalDivider(color = c.border)
                    }
                }
                if (s.posts.isEmpty() && !s.loadingMore) item { EmptyState("Fresh community vibes", "No posts yet. Be the first to post in c/${community.name}", EmptyArt.Posts) }
                items(s.posts, key = { it.id }) { p -> PostCard(p, me, nav.postActions(vm), Modifier.animateItem()) }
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
        s.createdName?.let {
            nav.controller.navigate(CommunityRoute(it)) { popUpTo(CreateCommunityRoute) { inclusive = true } }
            // On top of the community, so finishing or backing out of it lands there.
            val id = s.createdId
            if (s.addGroupChat && id != null) nav.open(CommunityGroupRoute(id, s.title.trim()))
        }
    }
    Scaffold(
        topBar = { LambrkTopBar("Create community", onBack = nav::back) },
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                s.error?.let { Text(it, color = c.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp)) }
                AccentButton("Create community", vm::submit, Modifier.fillMaxWidth(), enabled = s.canSubmit, loading = s.saving)
            }
        },
    ) { padding ->
        CommunityForm(s, vm::update, Modifier.padding(padding), showName = true, onToggleCategory = vm::toggleCategory)
    }
}

@Composable
fun EditCommunityScreen(nav: AppNavigator, vm: EditCommunityViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    LaunchedEffect(s.saved) {
        if (s.saved) {
            nav.back()
            // On top of the community, so finishing or backing out of it lands there.
            val id = s.id
            if (s.addGroupChat && id != null) nav.open(CommunityGroupRoute(id, s.title.trim()))
        }
    }

    Scaffold(
        topBar = { LambrkTopBar("Edit community", onBack = nav::back) },
        bottomBar = {
            if (s.id != null) Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
                s.error?.let { Text(it, color = c.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp)) }
                AccentButton("Save changes", vm::save, Modifier.fillMaxWidth(), enabled = s.title.isNotBlank() && !s.saving, loading = s.saving)
            }
        },
    ) { padding ->
        when {
            s.loading -> LoadingState(Modifier.padding(padding))
            s.id == null -> ErrorState(s.error ?: "Community not found", vm::load, Modifier.padding(padding))
            else -> CommunityForm(s, vm::update, Modifier.padding(padding), showName = false)
        }
    }
}

/** The community fields, shared by the create and edit screens. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommunityForm(
    s: CreateCommunityState,
    update: ((CreateCommunityState) -> CreateCommunityState) -> Unit,
    modifier: Modifier = Modifier,
    showName: Boolean,
    onToggleCategory: (String) -> Unit = {},
) {
    val c = Lambrk.colors
    val pickIcon = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { u -> update { it.copy(icon = u) } } }
    val pickBanner = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { u -> update { it.copy(banner = u) } } }
    val imageOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val border = androidx.compose.foundation.BorderStroke(1.dp, c.border)
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Banner full width, with the icon overlapping its bottom edge (like a profile).
        Box(Modifier.fillMaxWidth().height(160.dp).background(c.surface).clickable { pickBanner.launch(imageOnly) }) {
            val banner: Any? = s.banner ?: s.bannerUrl
            if (banner != null) AsyncImage(banner, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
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
                val icon: Any? = s.icon ?: s.iconUrl
                if (icon != null) AsyncImage(icon, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                else Text(
                    (s.name.firstOrNull() ?: 'r').uppercase(), color = c.onAccent, fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
            CameraChip(Modifier.align(Alignment.BottomEnd))
        }

        Column(Modifier.padding(horizontal = 16.dp).offset(y = (-24).dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("About", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (showName) {
                OutlinedTextField(
                    s.name, { v -> update { it.copy(name = v.filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(21).lowercase()) } },
                    label = { Text("Name") }, prefix = { Text("c/") }, singleLine = true,
                    supportingText = { Text("3-21 characters. Letters, numbers, underscores.") },
                    isError = s.name.isNotEmpty() && !s.nameValid, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                )
            }
            OutlinedTextField(s.title, { v -> update { it.copy(title = v.take(100)) } }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))
            OutlinedTextField(
                s.description, { v -> update { it.copy(description = v.take(500)) } }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), label = { Text("Description") }, minLines = 3,
                supportingText = { Text("${s.description.length}/500") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            )
            OutlinedTextField(s.sidebar, { v -> update { it.copy(sidebar = v) } }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), label = { Text("Rules (optional)") }, minLines = 2, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp))

            if (s.categories.isNotEmpty()) {
                Text("Categories", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.categories.forEach { cat -> PillChip(cat.name, cat.id in s.selectedCategories, { onToggleCategory(cat.id) }) }
                }
            }

            Text("Who can do what", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer, border = border) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    ToggleRow("Public", "Anyone can view and join", s.isPublic) { v -> update { it.copy(isPublic = v) } }
                    HorizontalDivider(color = c.border)
                    ToggleRow("Restricted", "Only you can post", s.isRestricted) { v -> update { it.copy(isRestricted = v) } }
                    HorizontalDivider(color = c.border)
                    ToggleRow("18+ content", "Mark this community as NSFW", s.isOver18) { v -> update { it.copy(isOver18 = v) } }
                }
            }

            Text("Group chat", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer, border = border) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    // An existing community may have groups already, so there it adds another.
                    val hint = if (showName) "Set one up next; members of the community can ask to join"
                    else "Set up a new one after saving; members of the community can ask to join"
                    ToggleRow("Add a group chat", hint, s.addGroupChat) { v -> update { it.copy(addGroupChat = v) } }
                }
            }
            Spacer(Modifier.height(8.dp))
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

/** What can be done with a group listed in a community. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun GroupOptionsSheet(
    group: com.lambrk.android.domain.model.CommunityGroup,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = Lambrk.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 20.dp)) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(group.iconUrl, group.title.take(2).uppercase(), 44.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(group.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${group.memberCount} members", color = c.muted, style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider(color = c.border)
            val (icon, label) = when {
                group.isMember -> Fa.Comment to "Open chat"
                group.requested -> Fa.Close to "Cancel join request"
                else -> Fa.UserPlus to "Ask to join"
            }
            SheetRow(icon, label) { onDismiss(); onOpen() }
            // The community's admin decides what is listed here.
            if (isAdmin) SheetRow(Fa.Trash, "Remove from community", tint = c.error) { onDismiss(); onRemove() }
        }
    }
}
