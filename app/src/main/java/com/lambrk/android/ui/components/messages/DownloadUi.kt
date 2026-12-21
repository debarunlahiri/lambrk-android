package com.lambrk.android.ui.components.messages

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.ui.components.Fa

/** Starts a download, asking first for storage access where Android (9 and older) needs it. */
@Composable
internal fun rememberDownloader(download: (List<ChatMessage>) -> Unit): (List<ChatMessage>) -> Unit {
    val context = LocalContext.current
    var waiting by remember { mutableStateOf(emptyList<ChatMessage>()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) download(waiting)
        waiting = emptyList()
    }
    return { files ->
        val needed = Build.VERSION.SDK_INT < 29 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        if (needed) {
            waiting = files
            permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            download(files)
        }
    }
}

/** Under an attachment: the download button, then progress, then just a note that it is saved. */
@Composable
internal fun DownloadFooter(
    files: List<ChatMessage>, saved: Set<String>, active: Set<String>, tint: Color, onDownload: (List<ChatMessage>) -> Unit,
    progress: Map<String, Float> = emptyMap(),
) {
    val left = files.filterNot { it.id in saved }
    val busy = files.any { it.id in active }
    // One figure for the whole group: the saved ones count as done.
    val overall = files.sumOf { (if (it.id in saved) 1f else progress[it.id] ?: 0f).toDouble() }.toFloat() / files.size.coerceAtLeast(1)
    Row(
        Modifier
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(CircleShape)
            .then(if (left.isNotEmpty() && !busy) Modifier.clickable { onDownload(left) } else Modifier)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            busy -> CircularProgressIndicator(
                progress = { overall },
                modifier = Modifier.size(14.dp),
                color = tint,
                trackColor = tint.copy(alpha = 0.25f),
                strokeWidth = 2.dp
            )

            left.isEmpty() -> Icon(Fa.Check, null, tint = tint.copy(alpha = 0.6f), modifier = Modifier.size(12.dp))
            else -> Icon(Fa.Download, null, tint = tint, modifier = Modifier.size(12.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(
            when {
                busy -> "Downloading ${(overall * 100).toInt()}%"
                left.isEmpty() -> "Saved"
                files.size > 1 -> "Download all (${left.size})"
                else -> "Download"
            },
            color = if (left.isEmpty()) tint.copy(alpha = 0.6f) else tint,
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        )
    }
}

/** The round button on one photo of a group: saves just that one, shows how far it has got, then a tick. */
@Composable
internal fun PhotoDownload(
    message: ChatMessage, saved: Set<String>, active: Set<String>, progress: Map<String, Float>,
    onDownload: (List<ChatMessage>) -> Unit, modifier: Modifier = Modifier,
) {
    val done = message.id in saved
    val busy = message.id in active
    Box(
        modifier.padding(6.dp).size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
            .then(if (!done && !busy) Modifier.clickable(onClickLabel = "Download") { onDownload(listOf(message)) } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        when {
            busy -> CircularProgressIndicator(
                progress = { progress[message.id] ?: 0f },
                modifier = Modifier.size(22.dp),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.25f),
                strokeWidth = 2.5.dp
            )

            done -> Icon(Fa.Check, "Saved", tint = Color.White, modifier = Modifier.size(12.dp))
            else -> Icon(Fa.Download, "Download", tint = Color.White, modifier = Modifier.size(13.dp))
        }
    }
}
