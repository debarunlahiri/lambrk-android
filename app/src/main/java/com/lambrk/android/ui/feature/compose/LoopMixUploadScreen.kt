package com.lambrk.android.ui.feature.compose

import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import com.lambrk.android.ui.components.Fa
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambrk.android.domain.model.User
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.EmptyArt
import com.lambrk.android.ui.components.EmptyIllustration
import com.lambrk.android.ui.components.LightSystemBarIcons
import com.lambrk.android.ui.components.VideoPlayer
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.navigation.ComposeRoute
import com.lambrk.android.ui.navigation.LambrkMotion
import com.lambrk.android.ui.navigation.LoopMixRoute
import com.lambrk.android.ui.theme.Lambrk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class LoopStep { Pick, Preview, Share }

/**
 * Reels-style LoopMix upload, separate from the regular post composer:
 * 1. Pick: full-screen gallery prompt.
 * 2. Preview: the clip plays full-bleed in 9:16 on black, with Replace / Next.
 * 3. Share: thumbnail + caption, community picker, big Share button.
 */
@Composable
fun LoopMixUploadScreen(nav: AppNavigator, me: User?, vm: ComposeViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    CollectEvents(vm.events, nav)

    // Publishing continues in the background; go back to the LoopMix feed right away.
    LaunchedEffect(s.queued) {
        if (!s.queued) return@LaunchedEffect
        nav.controller.navigate(LoopMixRoute) { popUpTo<ComposeRoute> { inclusive = true } }
    }

    val video = s.media.firstOrNull { it.isVideo }?.uri
    var step by rememberSaveable { mutableStateOf(LoopStep.Pick) }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            vm.replaceVideo(uri)
            step = LoopStep.Preview
        }
    }
    fun openGallery() = pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))

    // Open the gallery straight away the first time, like Instagram.
    var autoPicked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!autoPicked && video == null) {
            autoPicked = true
            openGallery()
        }
    }
    LaunchedEffect(video) { if (video == null) step = LoopStep.Pick }

    BackHandler(enabled = step != LoopStep.Pick) {
        step = if (step == LoopStep.Share) LoopStep.Preview else LoopStep.Pick
    }

    AnimatedContent(
        targetState = step,
        transitionSpec = {
            val forward = targetState.ordinal > initialState.ordinal
            val spec = tween<androidx.compose.ui.unit.IntOffset>(LambrkMotion.MEDIUM, easing = LambrkMotion.Emphasized)
            slideInHorizontally(spec) { if (forward) it else -it } togetherWith
                slideOutHorizontally(spec) { if (forward) -it else it }
        },
        label = "loopStep",
    ) { current ->
        when {
            current == LoopStep.Pick || video == null -> PickStep(onClose = nav::back, onPick = ::openGallery)
            current == LoopStep.Preview -> PreviewStep(
                video = video,
                onClose = { step = LoopStep.Pick },
                onReplace = ::openGallery,
                onNext = { step = LoopStep.Share },
            )
            else -> ShareStep(
                state = s,
                video = video,
                onBack = { step = LoopStep.Preview },
                onCaption = vm::onContent,
                onCommunity = vm::selectCommunity,
                onShare = vm::publish,
            )
        }
    }
}

// ─── Step 1: pick ───

@Composable
private fun PickStep(onClose: () -> Unit, onPick: () -> Unit) {
    val c = Lambrk.colors
    Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Fa.Close, "Close") }
            Text("New LoopMix", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            EmptyIllustration(EmptyArt.Posts)
            Spacer(Modifier.height(20.dp))
            Text("Make a LoopMix", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "Pick a vertical video from your gallery. Short, snappy clips loop best",
                color = c.muted,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onPick,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
            ) {
                Icon(Fa.VideoLibrary, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Choose from gallery", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ─── Step 2: full-screen preview ───

@Composable
private fun PreviewStep(video: Uri, onClose: () -> Unit, onReplace: () -> Unit, onNext: () -> Unit) {
    var muted by rememberSaveable { mutableStateOf(false) }
    LightSystemBarIcons()
    Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        Box(
            Modifier
                .padding(top = 56.dp, bottom = 88.dp, start = 8.dp, end = 8.dp)
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF111111))
                .clickable { muted = !muted },
            contentAlignment = Alignment.Center,
        ) {
            VideoPlayer(url = video.toString(), playWhenReady = true, muted = muted, modifier = Modifier.fillMaxSize())
        }

        // Top controls
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Fa.Close, "Discard", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = { muted = !muted },
                modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.15f)),
            ) {
                Icon(
                    if (muted) Fa.VolumeOff else Fa.VolumeOn,
                    if (muted) "Unmute" else "Mute",
                    tint = Color.White,
                )
            }
        }

        // Bottom actions
        Row(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onReplace,
                shape = CircleShape,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Icon(Fa.Swap, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Replace")
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onNext,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Text("Next", fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Icon(Fa.ArrowRight, null, Modifier.size(18.dp))
            }
        }
    }
}

// ─── Step 3: caption + share ───

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareStep(
    state: ComposeState,
    video: Uri,
    onBack: () -> Unit,
    onCaption: (String) -> Unit,
    onCommunity: (String?) -> Unit,
    onShare: () -> Unit,
) {
    val c = Lambrk.colors
    var communitySheet by remember { mutableStateOf(false) }
    val community = state.communities.firstOrNull { it.id == state.communityId }

    Column(Modifier.fillMaxSize().background(c.background).systemBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Fa.Back, "Back") }
            Text("New LoopMix", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(16.dp)) {
                VideoThumb(video, Modifier.width(96.dp).aspectRatio(9f / 16f), onClick = onBack)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    TextField(
                        value = state.content,
                        onValueChange = onCaption,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), placeholder = { Text("Write a caption… add #hashtags", color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            cursorColor = c.foreground,
                        ),
                        textStyle = MaterialTheme.typography.bodyLarge,
                    )
                    val over = state.remaining < 0
                    Text(
                        if (over) "${-state.remaining} over the limit" else "${state.content.length}/$MAX_POST_CHARS",
                        color = if (over) c.error else c.muted,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
            HorizontalDivider(color = c.border)
            ShareRow(
                icon = Fa.Users,
                title = "Share to community",
                value = community?.let { "r/${it.name}" } ?: "None",
                onClick = { communitySheet = true },
            )
            HorizontalDivider(color = c.border)
            ShareRow(icon = Fa.Globe, title = "Audience", value = "Everyone", onClick = null)
            HorizontalDivider(color = c.border)

            if (state.error != null) {
                Text(
                    state.error,
                    color = c.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        Button(
            onClick = onShare,
            enabled = state.canPublish,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
        ) {
            if (state.publishing) {
                CircularProgressIndicator(color = c.onAccent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
            } else {
                Text("Share LoopMix", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (communitySheet) {
        ModalBottomSheet(onDismissRequest = { communitySheet = false }, containerColor = c.card) {
            Text(
                "Share to",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                CommunityOption("No community", state.communityId == null) { onCommunity(null); communitySheet = false }
                state.communities.forEach { comm ->
                    CommunityOption("r/${comm.name}", state.communityId == comm.id) { onCommunity(comm.id); communitySheet = false }
                }
            }
        }
    }
}

@Composable
private fun VideoThumb(video: Uri, modifier: Modifier, onClick: () -> Unit) {
    val c = Lambrk.colors
    val context = LocalContext.current
    val frame by produceState<Bitmap?>(null, video) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                MediaMetadataRetriever().run {
                    try {
                        setDataSource(context, video)
                        getFrameAtTime(0)
                    } finally {
                        release()
                    }
                }
            }.getOrNull()
        }
    }
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(c.surface).border(1.dp, c.border, RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        frame?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Icon(Fa.PlayCircle, "Preview", tint = Color.White, modifier = Modifier.size(28.dp))
        Text(
            "Preview",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
        )
    }
}

@Composable
private fun ShareRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String, onClick: (() -> Unit)?) {
    val c = Lambrk.colors
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c.foreground)
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, color = c.muted, style = MaterialTheme.typography.bodyMedium)
        if (onClick != null) Icon(Fa.ChevronRight, null, tint = c.muted)
    }
}

@Composable
private fun CommunityOption(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = Lambrk.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        RadioButton(selected = selected, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = c.accent))
    }
}
