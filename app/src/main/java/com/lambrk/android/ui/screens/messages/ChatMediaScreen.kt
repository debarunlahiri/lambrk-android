package com.lambrk.android.ui.screens.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambrk.android.core.download.isDownloadable
import com.lambrk.android.domain.model.Media
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.ui.base.CollectEvents
import com.lambrk.android.ui.base.LocalSnackbar
import com.lambrk.android.ui.components.*
import com.lambrk.android.ui.components.messages.DownloadFooter
import com.lambrk.android.ui.components.messages.SheetRow
import com.lambrk.android.ui.components.messages.openFile
import com.lambrk.android.ui.components.messages.rememberDownloader
import com.lambrk.android.ui.navigation.*
import com.lambrk.android.ui.theme.Lambrk
import com.lambrk.android.ui.util.fileSize
import com.lambrk.android.ui.viewmodels.messages.ChatViewModel
import com.lambrk.android.ui.viewmodels.shared.*

@Composable
internal fun ChatMediaScreen(nav: AppNavigator, vm: ChatViewModel) {
    val s by vm.state.collectAsStateWithLifecycle()
    val c = Lambrk.colors
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    // Where in the pictures and videos the viewer is open, or null.
    var viewing by rememberSaveable { mutableStateOf<Int?>(null) }
    CollectEvents(vm.events, nav)
    LaunchedEffect(Unit) { vm.loadShared() }
    val saved by vm.savedFiles.collectAsStateWithLifecycle()
    val saving by vm.savingFiles.collectAsStateWithLifecycle()
    val progress by vm.downloadProgress.collectAsStateWithLifecycle()
    val download = rememberDownloader(vm::download)
    val gallery = s.shared.orEmpty().filter { it.type == MessageType.IMAGE || it.type == MessageType.GIF || it.type == MessageType.VIDEO }
    // A downloaded document goes to whatever can open it.
    LaunchedEffect(s.opened) {
        val (message, file) = s.opened ?: return@LaunchedEffect
        vm.openedShown()
        if (!openFile(context, file, message.mimeType)) {
            snackbar.showSnackbar("No app on this phone can open that file")
        }
    }

    Scaffold(topBar = { LambrkTopBar("Media and documents", onBack = nav::back) }) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
            val shared = s.shared
            if (shared == null) item { LoadingState() }
            else if (shared.isEmpty()) item { Text("Nothing has been shared yet.", color = c.muted, modifier = Modifier.padding(16.dp)) }
            else {
                val files = shared.filterNot { it in gallery }
                // Only what other people sent: your own files are already yours.
                val all = shared.filter { it.isDownloadable && it.senderUsername != vm.me }
                if (all.isNotEmpty()) item { DownloadFooter(all, saved, saving, c.foreground, download, progress) }
                items(gallery.chunked(3)) { line ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        line.forEach { m ->
                            val tile = Modifier.weight(1f).aspectRatio(1f).clickable { viewing = gallery.indexOf(m) }
                            Box(tile, contentAlignment = Alignment.Center) {
                                if (m.type == MessageType.VIDEO) {
                                    // Chat videos have no cover picture.
                                    Box(Modifier.fillMaxSize().background(c.surface), contentAlignment = Alignment.Center) {
                                        Icon(Fa.Play, "Video", tint = c.foreground, modifier = Modifier.size(28.dp))
                                    }
                                } else {
                                    AsyncImage(
                                        m.attachmentUrl,
                                        m.fileName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                // Gone once the file is on the phone.
                                if (m.senderUsername != vm.me && m.id !in saved) {
                                    Box(
                                        Modifier.align(Alignment.BottomEnd).padding(6.dp).size(32.dp)
                                            .background(c.background.copy(alpha = 0.85f), CircleShape)
                                            .clickable(onClickLabel = "Download") { download(listOf(m)) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (m.id in saving) CircularProgressIndicator(
                                            Modifier.size(14.dp),
                                            color = c.foreground,
                                            strokeWidth = 2.dp
                                        )
                                        else Icon(Fa.Download, "Download", tint = c.foreground, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                        repeat(3 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                items(files, key = { it.id }) { m ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            SheetRow(
                                Fa.Folder,
                                m.fileName ?: "File",
                                trailing = fileSize(m.fileSize),
                            ) { vm.open(m) }
                        }
                        if (m.id in saving) CircularProgressIndicator(
                            Modifier.padding(12.dp).size(16.dp),
                            color = c.foreground,
                            strokeWidth = 2.dp
                        )
                        else if (m.senderUsername != vm.me && m.id !in saved) IconButton(onClick = { download(listOf(m)) }) {
                            Icon(
                                Fa.Download,
                                "Download",
                                Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    viewing?.let { start ->
        if (start in gallery.indices) {
            MediaViewer(
                gallery.map { Media(it.attachmentUrl.orEmpty(), null, it.type == MessageType.VIDEO, it.type == MessageType.GIF) },
                start,
                onDismiss = { viewing = null },
                videoSource = { vm.videoFile(it.url) },
            )
        }
    }
}
