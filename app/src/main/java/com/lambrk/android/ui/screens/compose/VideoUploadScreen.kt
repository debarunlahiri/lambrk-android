package com.lambrk.android.ui.screens.compose

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.watch.rememberFullscreen
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.screens.watch.pinchAndDrag
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.compose.ComposeViewModel
import com.lambrk.android.ui.viewmodels.compose.MAX_POST_CHARS
import com.lambrk.android.ui.viewmodels.compose.MAX_TITLE_CHARS
import com.lambrk.android.ui.viewmodels.compose.MAX_WORDS
import com.lambrk.android.ui.viewmodels.shared.*

/** Which list the bottom sheet is offering. */
private enum class Choosing { CATEGORY, COMMUNITY }

/** Uploading a video, laid out as on YouTube: the clip on top, then its details. */
@Composable
fun VideoUploadScreen(nav: AppNavigator, vm: ComposeViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    // Uploading carries on in the background; leave the screen.
    LaunchedEffect(s.queued) { if (s.queued) nav.back() }

    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::replaceVideo) }
    fun pick() = pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    var autoPicked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!autoPicked && s.media.isEmpty()) {
            autoPicked = true
            pick()
        }
    }
    var choosing by remember { mutableStateOf<Choosing?>(null) }
    val category = s.categories?.firstOrNull { it.id == s.categoryId }
    val community = s.communities.firstOrNull { it.id == s.communityId }

    // The same player as a video's own page, minus the mini player and picture-in-picture.
    var player by remember { mutableStateOf<Player?>(null) }
    val full = rememberFullscreen(player, inPictureInPicture = false)
    val zoom = remember { ZoomState() }
    var stretched by remember { mutableStateOf(false) }
    LaunchedEffect(full.active) {
        if (!full.active) {
            zoom.reset()
            stretched = false
        }
    }

    Scaffold(
        contentWindowInsets = if (full.active) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets,
        topBar = { if (!full.active) LambrkTopBar("Add details", onBack = nav::back) },
        bottomBar = {
            if (!full.active) Button(
                onClick = vm::publish, enabled = s.canPublish, shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = c.foreground, contentColor = c.background),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp).height(50.dp),
            ) { Text("Upload video", fontWeight = FontWeight.Bold) }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            val video = s.media.firstOrNull { it.isVideo }
            Box(
                // Above the form, so the seek bar hanging off its edge is drawn and touched first.
                Modifier.zIndex(1f).fillMaxWidth()
                    .then(if (full.active) Modifier.weight(1f) else Modifier.aspectRatio(16f / 9f))
                    .then(if (full.active) Modifier.pinchAndDrag(zoom) else Modifier)
                    .background(Color.Black)
                    .then(if (full.active) Modifier.displayCutoutPadding() else Modifier)
                    .consumeWindowInsets(WindowInsets.navigationBars),
                contentAlignment = Alignment.Center,
            ) {
                if (video == null) {
                    TextButton(onClick = ::pick) { Text("Choose a video", color = Color.White) }
                } else {
                    VideoPlayer(
                        video.uri.toString(), playWhenReady = true, showControls = true, modifier = Modifier.fillMaxSize(),
                        onPlayer = { player = it },
                        seekBarOnEdge = !full.active, fullscreen = full.active, onToggleFullscreen = full.toggle,
                        zoom = zoom, stretched = stretched,
                        onToggleStretch = if (full.active) ({ stretched = !stretched }) else null,
                    )
                }
            }
            // The form scrolls under the video, which stays put.
            if (!full.active) Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (video != null) TextButton(
                    onClick = ::pick,
                    modifier = Modifier.align(Alignment.End).padding(top = 8.dp, end = 8.dp)
                ) { Text("Change video") }

                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(
                        value = s.videoTitle, onValueChange = vm::onTitle, label = { Text("Title (required)") },
                        supportingText = { Text("${s.videoTitle.length}/$MAX_TITLE_CHARS") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        maxLines = 3, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = s.content, onValueChange = { vm.onContent(it.take(MAX_POST_CHARS)) }, label = { Text("Description") },
                        supportingText = { Text("${s.content.length}/$MAX_POST_CHARS") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        minLines = 3, modifier = Modifier.fillMaxWidth(),
                    )
                }
                PickRow(Fa.Hashtag, "Category", category?.name ?: "Choose") { choosing = Choosing.CATEGORY; vm.loadCategories() }
                PickRow(Fa.Globe, "Community", community?.let { "c/${it.name}" } ?: "None") { choosing = Choosing.COMMUNITY }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    WordsField("Tags", s.tags, s.tagDraft, vm::onTagDraft, vm::addTags, vm::removeTag)
                }
            }
        }
    }

    when (choosing) {
        Choosing.CATEGORY -> ChoiceSheet(
            "Category", s.categories?.map { it.id to it.name }, s.categoryId,
            empty = "Couldn't load categories. Close this and try again.",
            onPick = { vm.selectCategory(it); choosing = null },
        ) { choosing = null }

        Choosing.COMMUNITY -> ChoiceSheet(
            "Community",
            listOf<Pair<String?, String>>(null to "No community") + s.communities.map { it.id to "c/${it.name}" },
            s.communityId,
            empty = "",
            onPick = { vm.selectCommunity(it); choosing = null },
        ) { choosing = null }

        null -> Unit
    }
}

@Composable
private fun PickRow(icon: ImageVector, label: String, value: String, onClick: () -> Unit) {
    val c = Lambrk.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = c.muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(14.dp))
        Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(value, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        Icon(Fa.ChevronRight, null, tint = c.muted, modifier = Modifier.size(12.dp))
    }
}

/** Words typed one at a time, each becoming a chip inside the box on a comma or the keyboard's Done. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun WordsField(
    label: String, words: List<String>, draft: String,
    onDraft: (String) -> Unit, onAdd: () -> Unit, onRemove: (String) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val colors = OutlinedTextFieldDefaults.colors()
    val full = words.size >= MAX_WORDS
    BasicTextField(
        value = draft, onValueChange = onDraft, singleLine = true, readOnly = full,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onAdd() }),
        interactionSource = interaction,
        // Room above the outline for the label.
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        decorationBox = { typing ->
            OutlinedTextFieldDefaults.DecorationBox(
                // Chips count as content too, so the label stays up on the outline.
                value = if (words.isEmpty()) draft else " ",
                innerTextField = {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        words.forEach { word ->
                            InputChip(
                                selected = false, onClick = { onRemove(word) }, label = { Text(word) },
                                trailingIcon = { Icon(Fa.Close, "Remove", Modifier.size(12.dp)) },
                            )
                        }
                        // Takes the rest of the chips' last line, or a new one when that is too short.
                        Box(Modifier.weight(1f).widthIn(min = 80.dp).height(48.dp), contentAlignment = Alignment.CenterStart) { typing() }
                    }
                },
                enabled = true, singleLine = false, visualTransformation = VisualTransformation.None,
                interactionSource = interaction, label = { Text(label) },
                supportingText = { Text("${words.size}/$MAX_WORDS · press Done or type a comma to add") },
                colors = colors,
                contentPadding = OutlinedTextFieldDefaults.contentPadding(top = 8.dp, bottom = 8.dp),
                container = {
                    OutlinedTextFieldDefaults.Container(
                        enabled = true,
                        isError = false,
                        interactionSource = interaction,
                        colors = colors
                    )
                },
            )
        },
    )
}

/** A bottom sheet of choices; [options] is null while they are still on their way. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> ChoiceSheet(
    title: String, options: List<Pair<T, String>>?, chosen: T?, empty: String,
    onPick: (T) -> Unit, onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            when {
                options == null -> LoadingState()
                options.isEmpty() -> Text(empty, color = Lambrk.colors.muted, modifier = Modifier.padding(24.dp))
                else -> options.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).selectable(selected = value == chosen) { onPick(value) }
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == chosen, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Text(label)
                    }
                }
            }
        }
    }
}
