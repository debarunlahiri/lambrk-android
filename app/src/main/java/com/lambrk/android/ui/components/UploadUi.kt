package com.lambrk.android.ui.components

import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lambrk.android.core.upload.ActiveUpload
import com.lambrk.android.ui.theme.Lambrk

/** Snackbar content that can carry a picture of what was published. */
class MediaSnackbarVisuals(
    override val message: String,
    val thumbnail: Any? = null,
    val isError: Boolean = false,
    override val actionLabel: String? = null,
    override val duration: SnackbarDuration = SnackbarDuration.Long,
) : SnackbarVisuals {
    override val withDismissAction: Boolean = true
}

@Composable
fun LambrkSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val c = Lambrk.colors
    SnackbarHost(state, modifier) { data ->
        val visuals = data.visuals
        if (visuals is MediaSnackbarVisuals) {
            val container = if (visuals.isError) c.error else c.accent
            val content = if (visuals.isError) androidx.compose.ui.graphics.Color.White else c.onAccent
            Snackbar(
                modifier = Modifier.padding(12.dp),
                shape = RoundedCornerShape(18.dp),
                containerColor = container,
                contentColor = content,
                // Buttons default to the theme's primary, which is the banner's own colour: set them explicitly.
                action = visuals.actionLabel?.let { label ->
                    {
                        Button(
                            onClick = { data.performAction() },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(containerColor = content, contentColor = container),
                            contentPadding = PaddingValues(horizontal = 18.dp),
                        ) { Text(label, fontWeight = FontWeight.Bold) }
                    }
                },
                dismissAction = {
                    IconButton(onClick = { data.dismiss() }) { Icon(Fa.Close, "Close", Modifier.size(14.dp), tint = content) }
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (visuals.thumbnail != null) {
                        AsyncImage(
                            model = visuals.thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Text(visuals.message, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Snackbar(data)
        }
    }
}

/** Slim card at the top of the app with a real progress bar while something is uploading. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun UploadProgressPill(uploads: List<ActiveUpload>, modifier: Modifier = Modifier) {
    val current = uploads.firstOrNull() ?: return
    val c = Lambrk.colors
    Surface(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.accent,
        contentColor = c.onAccent,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val title = if (uploads.size > 1) "Uploading ${uploads.size} items" else "Uploading your ${current.label}"
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    if (current.preparing) "Preparing" else "${(current.progress * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            LinearWavyProgressIndicator(
                progress = { current.progress },
                modifier = Modifier.fillMaxWidth(),
                color = c.onAccent,
                trackColor = c.onAccent.copy(alpha = 0.25f),
            )
        }
    }
}
