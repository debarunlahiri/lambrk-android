package com.lambrk.android.ui.feature.stories

import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.StoryFilter
import com.lambrk.android.domain.model.StoryLimits
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk

/** The camera app is asked to stop recording at the story limit. */
private class RecordStoryVideo : ActivityResultContracts.CaptureVideo() {
    override fun createIntent(context: Context, input: Uri): Intent =
        super.createIntent(context, input).putExtra(MediaStore.EXTRA_DURATION_LIMIT, StoryLimits.MAX_VIDEO_SECONDS)
}

@Composable
fun StoryCreateScreen(nav: AppNavigator, vm: StoryCreateViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    val context = LocalContext.current
    LaunchedEffect(s.done) { if (s.done) nav.back() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.pick(uri, context.contentResolver.getType(uri))
    }
    // Saved, because the app can be recreated while the camera is open.
    var captureTarget by rememberSaveable { mutableStateOf<String?>(null) }
    val photoCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) captureTarget?.let { vm.pick(Uri.parse(it), "image/jpeg") }
    }
    val videoCamera = rememberLauncherForActivityResult(remember { RecordStoryVideo() }) { recorded ->
        if (recorded) captureTarget?.let { vm.pick(Uri.parse(it), "video/mp4") }
    }

    fun capture(video: Boolean) {
        val target = vm.captureUri(video)
        captureTarget = target.toString()
        try {
            if (video) videoCamera.launch(target) else photoCamera.launch(target)
        } catch (_: ActivityNotFoundException) {
            vm.cameraMissing()
        }
    }

    fun choose() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))

    var changing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(s.media) { changing = false }
    LightSystemBarIcons()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val media = s.media
        val showSources = media == null || changing
        if (!showSources && media != null) {
            if (s.isVideo) StoryVideoPreview(media, s.filter, Modifier.fillMaxSize())
            else AsyncImage(
                media, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                colorFilter = ColorFilter.colorMatrix(ColorMatrix(s.filter.colorMatrix())),
            )
        } else {
            Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SourceButton(Fa.Camera, "Take a photo", !s.full) { capture(video = false) }
                SourceButton(Fa.Video, "Record a video", !s.full) { capture(video = true) }
                SourceButton(Fa.Image, "Choose from gallery", !s.full) { choose() }
                Text(StoryLimits.SUMMARY, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }

        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (changing) changing = false else nav.back() }) { Icon(Fa.Close, "Close", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            if (!showSources) {
                TextButton(onClick = { changing = true }, enabled = !s.sharing) { Text("Change", color = Color.White, fontWeight = FontWeight.SemiBold) }
            }
        }

        if (s.checking) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            s.error?.let {
                Text(it, color = Color.White, modifier = Modifier.fillMaxWidth().background(c.error.copy(alpha = 0.85f), RoundedCornerShape(14.dp)).padding(12.dp))
            }
            if (!showSources) {
                if (s.canFilter) FilterRow(s.filter, enabled = !s.sharing, onSelect = vm::filter)
                OutlinedTextField(
                    value = s.caption,
                    onValueChange = vm::caption,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), placeholder = { Text("Add a caption...", color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
}

@Composable
private fun SourceButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White, contentColor = Color.Black,
            disabledContainerColor = Color.White.copy(alpha = 0.3f), disabledContentColor = Color.Black,
        ),
    ) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FilterRow(selected: StoryFilter, enabled: Boolean, onSelect: (StoryFilter) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(StoryFilter.entries) { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelect(filter) },
                enabled = enabled,
                label = { Text(filter.label) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = Color.Black.copy(alpha = 0.5f), labelColor = Color.White,
                    selectedContainerColor = Color.White, selectedLabelColor = Color.Black,
                ),
            )
        }
    }
}
