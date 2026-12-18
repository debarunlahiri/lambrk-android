package com.lambrk.android.ui.feature.stories

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.alpha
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
            TrimEditor(media, s.filter, s.aspect, s.durationMs, s.trimStartMs, s.trimEndMs) { start, end -> vm.trim(start, end); tool = null }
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
                Text(it, color = Color.White, modifier = Modifier.fillMaxWidth().background(c.error.copy(alpha = 0.85f), RoundedCornerShape(14.dp)).padding(12.dp))
            }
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

private enum class EditTool { TRIM, CROP }

@Composable
private fun EditButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) { Text(label, color = Color.White, fontWeight = FontWeight.SemiBold) }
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
