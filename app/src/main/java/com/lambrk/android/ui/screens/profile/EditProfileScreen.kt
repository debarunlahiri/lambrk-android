package com.lambrk.android.ui.screens.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.profile.EditProfileViewModel
import com.lambrk.android.ui.viewmodels.shared.*

@Composable
fun EditProfileScreen(nav: AppNavigator, vm: EditProfileViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    LaunchedEffect(s.saved) { if (s.saved) nav.back() }
    val imageOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val pickAvatar =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> u?.let { vm.update { s -> s.copy(newAvatar = it) } } }
    val pickHeader =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> u?.let { vm.update { s -> s.copy(newHeader = it) } } }

    Scaffold(
        topBar = {
            LambrkTopBar("Edit profile", onBack = nav::back) {
                TextButton(onClick = vm::save, enabled = !s.saving) {
                    if (s.saving) CircularProgressIndicator(
                        Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    ) else Text("Save")
                }
            }
        }
    ) { padding ->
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
                            Text(
                                vm.initials,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = c.foreground
                            )
                        }
                    }
                    EditBadge("Change photo", Modifier.align(Alignment.BottomEnd))
                }
            }
            Column(
                Modifier.padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val shape = RoundedCornerShape(16.dp)
                OutlinedTextField(
                    s.username,
                    vm::onUsernameChange,
                    label = { Text("Username") },
                    singleLine = true,
                    shape = shape,
                    modifier = Modifier.fillMaxWidth(),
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
                OutlinedTextField(
                    s.displayName,
                    { v -> vm.update { it.copy(displayName = v.take(50)) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    label = { Text("Display name") },
                    singleLine = true,
                    shape = shape,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    s.bio,
                    { v -> vm.update { it.copy(bio = v.take(160)) } },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    label = { Text("Bio") },
                    minLines = 3,
                    shape = shape,
                    modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("${s.bio.length}/160") }
                )
                PlaceField("Location", s.location, vm::onPlacePicked)
                OutlinedTextField(
                    s.website,
                    { v -> vm.update { it.copy(website = v.take(100)) } },
                    label = { Text("Website") },
                    singleLine = true,
                    shape = shape,
                    modifier = Modifier.fillMaxWidth()
                )
                s.error?.let { Text(it, color = c.error) }
            }
        }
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
internal fun ProfileCover(url: String?) {
    Box(Modifier.fillMaxWidth().height(120.dp).background(Lambrk.colors.surface)) {
        if (!url.isNullOrBlank()) {
            coil3.compose.AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Reports a smaller height so the next sibling sits closer, while the content still draws [amount] higher. */
internal fun Modifier.pullUp(amount: androidx.compose.ui.unit.Dp): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val a = amount.roundToPx()
        layout(placeable.width, placeable.height - a) { placeable.place(0, -a) }
    },
)
