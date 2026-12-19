package com.lambrk.android.ui.feature.profile

import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import com.lambrk.android.domain.model.Post
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.compact
import com.lambrk.android.ui.util.joinedDate

private enum class ProfileTab(val label: String) { POSTS("Posts"), LOOPMIX("LoopMix"), MENTIONS("Mentions") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(nav: AppNavigator, showBack: Boolean, vm: ProfileViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val me by vm.currentUserId.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val grid = rememberLazyGridState()
    var tab by rememberSaveable { mutableStateOf(ProfileTab.POSTS) }

    LifecycleResumeEffect(vm) {
        vm.onResume()
        onPauseOrDispose {}
    }

    // Load the next page near the end of the grid.
    LaunchedEffect(grid, tab) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index to grid.layoutInfo.totalItemsCount }
            .collect { (last, total) -> if (last != null && total > 0 && last >= total - 6) {
                    when (tab) {
                        ProfileTab.POSTS -> vm.loadPosts()
                        ProfileTab.LOOPMIX -> vm.loadLoopMixes()
                        ProfileTab.MENTIONS -> Unit
                    }
                }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            s.user?.username ?: "Profile",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (s.user?.isPrivate == true) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Fa.Lock, "Private account", Modifier.size(16.dp))
                        }
                    }
                },
                navigationIcon = {
                    if (showBack) IconButton(onClick = nav::back) { Icon(Fa.Back, "Back") }
                },
                actions = {
                    if (s.isMe) IconButton(onClick = { nav.open(SettingsRoute) }) { Icon(Fa.Menu, "Settings") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        val user = s.user
        when {
            s.loading -> LoadingState(Modifier.padding(padding))
            user == null -> ErrorState(s.error ?: "User not found", vm::load, Modifier.padding(padding))
            else -> PullToRefreshBox(
                isRefreshing = false,
                onRefresh = vm::load,
                modifier = Modifier.padding(padding).fillMaxSize(),
            ) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = grid,
                    contentPadding = PaddingValues(bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ProfileHeader(user, s.isMe, s.busy, postCount = s.posts.size, morePosts = !s.last, nav = nav, vm = vm)
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        ProfileTabs(tab) { tab = it }
                    }
                    val shown = when (tab) {
                        ProfileTab.POSTS -> s.posts.filterNot { it.isLoopMix }
                        ProfileTab.LOOPMIX -> s.loopMixes
                        ProfileTab.MENTIONS -> s.mentions.orEmpty()
                    }
                    val loading = when (tab) {
                        ProfileTab.POSTS -> s.loadingPosts
                        ProfileTab.LOOPMIX -> s.loadingLoops
                        ProfileTab.MENTIONS -> s.mentions == null
                    }
                    if (tab == ProfileTab.POSTS) {
                        // Full-width timeline rows, as in the feed; the other tabs stay as tiles.
                        items(shown, key = { it.id }, span = { GridItemSpan(maxLineSpan) }) { post ->
                            PostCard(post, me, nav.postActions(vm))
                        }
                    } else {
                        items(shown, key = { it.id }) { post -> PostTile(post) { nav.openPost(post) } }
                    }
                    if (loading) {
                        item(span = { GridItemSpan(maxLineSpan) }) { LoadingState() }
                    } else if (shown.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            if (!s.isMe && user.isPrivate && !user.isFollowedByMe) {
                                EmptyState("This account is private", "Follow to see their posts once they accept.", EmptyArt.Posts)
                            } else EmptyTab(tab, s.isMe)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTab(tab: ProfileTab, isMe: Boolean) {
    val (title, subtitle) = when (tab) {
        ProfileTab.POSTS ->
            if (isMe) "Your story starts here" to "Share your first photo and it'll show up right here"
            else "No posts yet" to "When they post, it'll show up here."
        ProfileTab.LOOPMIX -> "No LoopMix yet" to "Short vertical videos will show up here."
        ProfileTab.MENTIONS -> "No mentions yet" to "Recent posts that mention this account will show up here."
    }
    EmptyState(title, subtitle, EmptyArt.Posts)
}

@Composable
private fun ProfileHeader(
    user: User,
    isMe: Boolean,
    busy: Boolean,
    postCount: Int,
    morePosts: Boolean,
    nav: AppNavigator,
    vm: ProfileViewModel,
) {
    val c = Lambrk.colors
    val uri = LocalUriHandler.current
    val share = LocalShareProfile.current

    Column(Modifier.fillMaxWidth()) {
    ProfileCover(user.headerImageUrl)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        // Avatar (overlapping the cover) + counts
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .pullUp(44.dp)
                    .size(106.dp)
                    .background(c.background, CircleShape)
                    .padding(4.dp)
                    .border(3.dp, c.fill, CircleShape)
                    .padding(5.dp),
                contentAlignment = Alignment.Center,
            ) { UserAvatar(user, 82.dp) }
            Spacer(Modifier.width(14.dp))
            // One rounded card holds the three counts, so the space beside the avatar is filled and aligned.
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val posts = user.postCount ?: postCount
                StatCell(if (user.postCount == null && morePosts && postCount > 0) "$posts+" else compact(posts), "Posts", Modifier.weight(1f))
                StatDivider()
                StatCell(user.followerCount?.let { compact(it) } ?: "—", "Followers", Modifier.weight(1f), enabled = user.canViewFollowerList) {
                    nav.open(SocialRoute(user.id, user.username, 0))
                }
                StatDivider()
                StatCell(user.followingCount?.let { compact(it) } ?: "—", "Following", Modifier.weight(1f), enabled = user.canViewFollowingList) {
                    nav.open(SocialRoute(user.id, user.username, 1))
                }
            }
        }

        // Name, bio, details
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                user.displayName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (user.isVerified) {
                Spacer(Modifier.width(4.dp))
                VerifiedBadge()
            }
        }
        if (!user.displayName.equals(user.username, ignoreCase = true)) {
            Text("@${user.username}", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        }
        val bio = user.bio?.takeIf { it.isNotBlank() }
        if (bio != null) {
            Spacer(Modifier.height(6.dp))
            Text(bio, style = MaterialTheme.typography.bodyMedium)
        } else if (isMe) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Add a bio so people know who you are",
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { nav.open(EditProfileRoute) },
            )
        }
        user.website?.takeIf { it.isNotBlank() }?.let { site ->
            Spacer(Modifier.height(4.dp))
            Meta(Fa.Link, site.removePrefix("https://").removePrefix("http://"), c.accent) {
                runCatching { uri.openUri(if (site.startsWith("http")) site else "https://$site") }
            }
        }
        val details = listOfNotNull(
            user.location?.takeIf { it.isNotBlank() }?.let { Fa.MapPin to it },
            user.createdAt?.let { Fa.Calendar to "Joined ${joinedDate(it)}" },
            Fa.Fire to "${compact(user.karma)} karma",
        )
        if (details.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                details.forEach { (icon, text) -> Meta(icon, text) }
            }
        }

        // Actions: full-width buttons that share the row equally
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isMe) {
                ProfileButton("Edit profile", Modifier.weight(1f)) { nav.open(EditProfileRoute) }
                ProfileButton("Share profile", Modifier.weight(1f)) { share(user) }
            } else {
                if (user.canShowFollowButton) {
                    if (user.isFollowedByMe || user.followRequested) {
                        ProfileButton(if (user.isFollowedByMe) "Following" else "Requested", Modifier.weight(1f), enabled = !busy, onClick = vm::toggleFollow)
                    } else {
                        ProfileButton("Follow", Modifier.weight(1f), primary = true, enabled = !busy, onClick = vm::toggleFollow)
                    }
                }
                if (user.messageButtonEnabled) {
                    ProfileButton("Message", Modifier.weight(1f)) { nav.chat(user.username) }
                }
                if (user.canShowAddFriendButton) {
                    val label = when {
                        user.isFriend -> "Friends"
                        user.friendshipStatus?.contains("SENT") == true || user.friendshipStatus?.contains("OUTGOING") == true -> "Requested"
                        user.friendshipStatus?.contains("RECEIVED") == true || user.friendshipStatus?.contains("INCOMING") == true -> "Accept"
                        else -> "Add friend"
                    }
                    ProfileButton(label, Modifier.weight(1f), enabled = !busy, onClick = vm::friendAction)
                }
                if (!user.canShowFollowButton && !user.messageButtonEnabled && !user.canShowAddFriendButton) {
                    ProfileButton("Share profile", Modifier.weight(1f)) { share(user) }
                }
            }
        }
        // Their own numbers, so only on their own profile.
        if (isMe) {
            Spacer(Modifier.height(8.dp))
            ProfileButton("Video analytics", Modifier.fillMaxWidth()) { nav.open(com.lambrk.android.ui.navigation.AnalyticsRoute()) }
        }
        Spacer(Modifier.height(8.dp))
    }
    }
}

@Composable
private fun ProfileTabs(selected: ProfileTab, onSelect: (ProfileTab) -> Unit) {
    val c = Lambrk.colors
    TabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = c.foreground,
        indicator = { positions ->
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier.tabIndicatorOffset(positions[selected.ordinal]),
                width = 48.dp,
                color = c.foreground,
            )
        },
        divider = { HorizontalDivider(color = c.border) },
    ) {
        ProfileTab.entries.forEach { tab ->
            Tab(selected == tab, { onSelect(tab) }, unselectedContentColor = c.muted) {
                Text(
                    tab.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected == tab) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.padding(vertical = 14.dp),
                )
            }
        }
    }
}

/** Square thumbnail in the profile grid. */
@Composable
private fun PostTile(post: Post, onClick: () -> Unit) {
    val c = Lambrk.colors
    val first = post.media.firstOrNull()
    Box(
        Modifier
            .aspectRatio(1f)
            .background(c.surface)
            .clickable(onClick = onClick),
    ) {
        if (first != null) {
            AsyncImage(
                first.thumbnailUrl ?: first.url,
                post.content.ifBlank { null },
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Text(
                post.content,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(8.dp),
            )
        }
        val badge = when {
            post.media.size > 1 -> Fa.Images
            first?.isVideo == true -> Fa.Play
            first?.isGif == true -> Fa.FileImage
            else -> null
        }
        badge?.let {
            Icon(it, null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp))
        }
    }
}

@Composable
private fun StatCell(value: String, label: String, modifier: Modifier = Modifier, enabled: Boolean = false, onClick: () -> Unit = {}) {
    Column(
        modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Lambrk.colors.muted, maxLines = 1)
    }
}

@Composable
private fun StatDivider() {
    Box(Modifier.width(1.dp).height(28.dp).background(Lambrk.colors.border))
}

@Composable
private fun ProfileButton(
    text: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = Lambrk.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) c.accent else c.surface,
            contentColor = if (primary) c.onAccent else c.foreground,
        ),
        modifier = modifier.height(40.dp),
    ) { Text(text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun Meta(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    color: Color = Lambrk.colors.muted,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, color = color, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SocialScreen(nav: AppNavigator, vm: SocialViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)
    val list = rememberLazyListState()
    list.OnNearEnd { vm.load() }
    Scaffold(topBar = { LambrkTopBar("@${vm.route.username}", onBack = nav::back) }) { padding ->
        Column(Modifier.padding(padding)) {
            TabRow(selectedTabIndex = s.tab, containerColor = Lambrk.colors.background) {
                listOf("Followers", "Following", "Friends").forEachIndexed { i, t -> Tab(s.tab == i, { vm.selectTab(i) }, text = { Text(t) }) }
            }
            SlidingTabContent(selectedIndex = s.tab) {
                LazyColumn(state = list, contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.fillMaxSize()) {
                    when {
                        s.loading -> item { LoadingState() }
                        s.error != null && s.users.isEmpty() -> item { ErrorState(s.error!!, { vm.load(reset = true) }) }
                        s.users.isEmpty() -> item { EmptyState("It's a little lonely here", "No one to show yet. Connections will pop up here", EmptyArt.People) }
                        else -> items(s.users, key = { it.id }) { u -> UserRow(u, { nav.user(u.username) }) }
                    }
                }
            }
        }
    }
}

@Composable
fun EditProfileScreen(nav: AppNavigator, vm: EditProfileViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    LaunchedEffect(s.saved) { if (s.saved) nav.back() }
    val imageOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> u?.let { vm.update { s -> s.copy(newAvatar = it) } } }
    val pickHeader = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> u?.let { vm.update { s -> s.copy(newHeader = it) } } }

    Scaffold(topBar = {
        LambrkTopBar("Edit profile", onBack = nav::back) {
            TextButton(onClick = vm::save, enabled = !s.saving) { if (s.saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Save") }
        }
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
            // Cover: soft grey with a hint when empty; the photo (with a small camera chip) once chosen.
            val cover = s.newHeader ?: s.headerUrl
            Box(Modifier.fillMaxWidth().height(128.dp).background(c.surface).clickable { pickHeader.launch(imageOnly) }) {
                if (cover != null) {
                    AsyncImage(cover, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                    EditBadge("Change cover", Modifier.align(Alignment.BottomEnd).padding(10.dp))
                } else {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Fa.Image, null, tint = c.muted, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.height(6.dp))
                        Text("Add cover photo", style = MaterialTheme.typography.labelLarge, color = c.muted)
                    }
                }
            }
            // Avatar straddles the cover: its upper half sits over the banner, the rest in this 52dp strip.
            Box(Modifier.fillMaxWidth().height(52.dp).padding(start = 16.dp)) {
                Box(
                    Modifier
                        .wrapContentSize(unbounded = true, align = Alignment.TopStart)
                        .offset(y = (-46).dp),
                ) {
                    val avatar = s.newAvatar ?: s.avatarUrl
                    Box(
                        Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(c.surface)
                            .clickable { pickAvatar.launch(imageOnly) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (avatar != null) {
                            AsyncImage(avatar, null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                        } else {
                            Text(vm.initials, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = c.foreground)
                        }
                    }
                    EditBadge("Change photo", Modifier.align(Alignment.BottomEnd))
                }
            }
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val shape = RoundedCornerShape(16.dp)
                OutlinedTextField(
                    s.username, vm::onUsernameChange, label = { Text("Username") }, singleLine = true, shape = shape, modifier = Modifier.fillMaxWidth(),
                    prefix = { Text("@") },
                    isError = s.usernameError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Ascii),
                    supportingText = {
                        Text(
                            s.usernameError ?: when {
                                s.usernameChecking -> "Checking..."
                                s.usernameAvailable -> "@${s.username} is available"
                                else -> "Letters, numbers and underscores"
                            },
                        )
                    },
                )
                OutlinedTextField(s.displayName, { v -> vm.update { it.copy(displayName = v.take(50)) } }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), label = { Text("Display name") }, singleLine = true, shape = shape, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(s.bio, { v -> vm.update { it.copy(bio = v.take(160)) } }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), label = { Text("Bio") }, minLines = 3, shape = shape, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("${s.bio.length}/160") })
                OutlinedTextField(s.location, vm::onLocationChange, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), label = { Text("Location") }, singleLine = true, shape = shape, modifier = Modifier.fillMaxWidth(),
                    supportingText = s.placesError?.let { { Text(it) } })
                if (s.places.isNotEmpty()) PlaceSuggestions(s.places, vm::onPlacePicked)
                OutlinedTextField(s.website, { v -> vm.update { it.copy(website = v.take(100)) } }, label = { Text("Website") }, singleLine = true, shape = shape, modifier = Modifier.fillMaxWidth())
                s.error?.let { Text(it, color = c.error) }
            }
        }
    }
}

/** Places matching what's typed in the location field. */
@Composable
private fun PlaceSuggestions(places: List<String>, onPick: (String) -> Unit) {
    val c = Lambrk.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)) {
        places.forEach { place ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(place) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Fa.MapPin, null, tint = c.muted, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(10.dp))
                Text(place, style = MaterialTheme.typography.bodyMedium, color = c.foreground)
            }
        }
        // Google requires its name beside suggestions shown without a map.
        Text("Google Maps", style = MaterialTheme.typography.labelSmall, color = c.muted, modifier = Modifier.align(Alignment.End).padding(end = 16.dp, bottom = 8.dp))
    }
}

/** Small black camera chip that marks a tappable photo. */
@Composable
private fun EditBadge(description: String, modifier: Modifier = Modifier) {
    val c = Lambrk.colors
    Box(
        modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(c.fill)
            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(Fa.Camera, description, tint = c.onAccent, modifier = Modifier.size(14.dp)) }
}


/** Cover photo across the top of a profile; a plain grey band when none is set. */
@Composable
private fun ProfileCover(url: String?) {
    Box(Modifier.fillMaxWidth().height(120.dp).background(Lambrk.colors.surface)) {
        if (!url.isNullOrBlank()) {
            coil3.compose.AsyncImage(model = url, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Reports a smaller height so the next sibling sits closer, while the content still draws [amount] higher. */
private fun Modifier.pullUp(amount: androidx.compose.ui.unit.Dp): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val a = amount.roundToPx()
        layout(placeable.width, placeable.height - a) { placeable.place(0, -a) }
    },
)
