package com.lambrk.android.ui.screens.files

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambrk.android.domain.model.AppFile
import com.lambrk.android.domain.model.Media
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.navigation.AppNavigator
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.fileSize
import com.lambrk.android.ui.util.timeAgo
import com.lambrk.android.ui.viewmodels.files.FilesViewModel
import com.lambrk.android.ui.viewmodels.files.fileFilters
import com.lambrk.android.ui.viewmodels.shared.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@Composable
fun FilesScreen(nav: AppNavigator, vm: FilesViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    CollectEvents(vm.events, nav)
    val grid = rememberLazyGridState()
    val nearEnd by remember {
        derivedStateOf {
            (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= grid.layoutInfo.totalItemsCount - 6
        }
    }
    LaunchedEffect(nearEnd) { if (nearEnd && !s.loading) vm.load() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { vm.upload(it, isVideo = false) }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        u?.let {
            vm.upload(
                listOf(it),
                isVideo = true
            )
        }
    }
    var viewer by remember { mutableStateOf<AppFile?>(null) }
    var toDelete by remember { mutableStateOf<AppFile?>(null) }
    var uploadMenu by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { LambrkTopBar("My files", onBack = nav::back) },
        floatingActionButton = {
            Box {
                LambrkExtendedFab("Upload", onClick = { uploadMenu = true }) {
                    if (s.uploading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Lambrk.colors.onAccent)
                    else Icon(Fa.Upload, null, Modifier.size(18.dp))
                }
                DropdownMenu(uploadMenu, { uploadMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Images") },
                        onClick = {
                            uploadMenu = false; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        })
                    DropdownMenuItem(
                        text = { Text("Video") },
                        onClick = {
                            uploadMenu = false; pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        })
                }
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(110.dp),
            state = grid,
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            s.stats?.let { st ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile("${st.totalFiles}", "Files", Modifier.weight(1f))
                        StatTile(fileSize(st.totalSize), "Storage", Modifier.weight(1f))
                        StatTile("${st.imageCount}", "Images", Modifier.weight(1f))
                        StatTile("${st.videoCount}", "Videos", Modifier.weight(1f))
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    fileFilters.forEach { (key, label) -> PillChip(label, s.filter == key, { vm.setFilter(key) }) }
                }
            }
            when {
                s.loading && s.files.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { LoadingState() }
                s.error != null && s.files.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { ErrorState(s.error!!, vm::refresh) }
                s.files.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        "Your locker is empty",
                        "Upload images or videos and they'll live here",
                        EmptyArt.Files
                    )
                }

                else -> items(s.files, key = { it.id }) { f ->
                    Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(c.surface).clickable { viewer = f }) {
                        AsyncImage(f.thumbnailUrl ?: f.url, f.name, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
                        if (f.isVideo) Icon(
                            Fa.Video,
                            null,
                            tint = Color.White,
                            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                        )
                        IconButton(onClick = { toDelete = f }, modifier = Modifier.align(Alignment.TopEnd).size(30.dp)) {
                            Icon(Fa.Trash, "Delete", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
    viewer?.let { f -> MediaViewer(listOf(Media(f.url, f.thumbnailUrl, f.isVideo, f.mimeType == "image/gif")), 0) { viewer = null } }
    toDelete?.let { f ->
        ConfirmDialog(
            "Delete file?",
            "${f.name} · ${fileSize(f.size)} · ${timeAgo(f.uploadedAt)}\nPosts using it may break.",
            "Delete",
            { vm.delete(f) },
            { toDelete = null })
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    LambrkCard(modifier) {
        Column(Modifier.padding(10.dp)) {
            Text(value, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
            Text(label, color = Lambrk.colors.muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}
