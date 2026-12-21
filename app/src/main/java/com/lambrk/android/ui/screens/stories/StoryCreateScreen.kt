package com.lambrk.android.ui.screens.stories

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.lambrk.android.domain.model.StoryFilter
import com.lambrk.android.domain.model.StoryLimits
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.stories.CropEditor
import com.lambrk.android.ui.components.stories.MediaFrame
import com.lambrk.android.ui.components.stories.StoryCamera
import com.lambrk.android.ui.components.stories.TrimEditor
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.viewmodels.shared.*
import com.lambrk.android.ui.viewmodels.stories.StoryCreateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun StoryCreateScreen(nav: AppNavigator, vm: StoryCreateViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    val context = LocalContext.current
    LaunchedEffect(s.done) { if (s.done) nav.back() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pick(uri, context.contentResolver.getType(uri))
    }

    fun choose() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))

    var tool by rememberSaveable { mutableStateOf<EditTool?>(null) }
    val media = s.media
    if (media == null) {
        StoryCamera(
            full = s.full, checking = s.checking, error = s.error,
            newFile = vm::captureFile, onCaptured = vm::captured, onFailed = vm::cameraFailed,
            onGallery = ::choose, onClose = nav::back,
        )
        return
    }
    when (tool) {
        EditTool.CROP -> {
            CropEditor(media, s.isVideo, s.filter, s.aspect, s.crop, s.trimStartMs, s.trimEndMs) { vm.crop(it); tool = null }
            return
        }

        EditTool.TRIM -> {
            TrimEditor(media, s.filter, s.aspect, s.durationMs, s.trimStartMs, s.trimEndMs) { start, end ->
                vm.trim(start, end); tool = null
            }
            return
        }

        null -> Unit
    }
    LightSystemBarIcons()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MediaFrame(media, s.isVideo, s.filter, s.aspect, s.crop, s.trimStartMs, s.trimEndMs)
        }

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::discard, enabled = !s.sharing) { Icon(Fa.Close, "Discard", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            if (s.isVideo) EditButton("Trim", !s.sharing) { tool = EditTool.TRIM }
            // An animated GIF would freeze, so it is shared as it is.
            if (s.canFilter) EditButton("Crop", !s.sharing) { tool = EditTool.CROP }
        }

        if (s.checking) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            s.error?.let {
                Text(
                    it,
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth().background(c.error.copy(alpha = 0.85f), RoundedCornerShape(14.dp)).padding(12.dp)
                )
            }
            if (s.canFilter) FilterRow(
                rememberThumbnail(media, s.isVideo, s.trimStartMs),
                s.filter,
                enabled = !s.sharing,
                onSelect = vm::filter
            )
            OutlinedTextField(
                value = s.caption,
                onValueChange = vm::caption,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                placeholder = {
                    Text(
                        "Add a caption...",
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                    cursorColor = Color.White,
                    focusedContainerColor = Color.Black.copy(alpha = 0.35f), unfocusedContainerColor = Color.Black.copy(alpha = 0.35f),
                ),
                maxLines = 3,
            )
            Button(
                onClick = vm::share,
                enabled = !s.sharing && !s.checking && !s.full,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) {
                if (s.sharing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                else Text("Share to your story", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private enum class EditTool { TRIM, CROP }

@Composable
private fun EditButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) { Text(label, color = Color.White, fontWeight = FontWeight.SemiBold) }
}

/** A small copy of the picked photo, or of the video's first kept frame, for the filter choices; null until read. */
@Composable
private fun rememberThumbnail(media: Uri, isVideo: Boolean, startMs: Long): ImageBitmap? {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(null, media, isVideo, startMs) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = if (isVideo) {
                    val reader = MediaMetadataRetriever()
                    try {
                        reader.setDataSource(context, media)
                        val at = startMs * 1_000
                        if (Build.VERSION.SDK_INT >= 27) {
                            reader.getScaledFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, THUMBNAIL_PX, THUMBNAIL_PX)
                        } else {
                            reader.getFrameAtTime(at)
                        }
                    } finally {
                        reader.release()
                    }
                } else {
                    val request = ImageRequest.Builder(context).data(media).size(THUMBNAIL_PX).allowHardware(false).build()
                    (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
                }
                bitmap?.asImageBitmap()
            }.getOrNull()
        }
    }.value
}

private const val THUMBNAIL_PX = 256

/** Each filter shown on the picture itself, with its name under it. */
@Composable
private fun FilterRow(thumbnail: ImageBitmap?, selected: StoryFilter, enabled: Boolean, onSelect: (StoryFilter) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(StoryFilter.entries) { filter ->
            val chosen = filter == selected
            val source = remember { MutableInteractionSource() }
            val shape = RoundedCornerShape(14.dp)
            Column(
                Modifier.pressScale(source).clip(shape)
                    .selectable(chosen, source, indication = null, enabled = enabled, role = Role.RadioButton) { onSelect(filter) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier.size(width = 62.dp, height = 78.dp).clip(shape).background(Color.White.copy(alpha = 0.15f))
                        .border(if (chosen) 2.5.dp else 1.dp, if (chosen) Color.White else Color.White.copy(alpha = 0.35f), shape),
                ) {
                    if (thumbnail != null) {
                        Image(
                            thumbnail, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                            colorFilter = ColorFilter.colorMatrix(ColorMatrix(filter.colorMatrix())),
                        )
                    }
                }
                Text(
                    filter.label, color = Color.White, style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}
