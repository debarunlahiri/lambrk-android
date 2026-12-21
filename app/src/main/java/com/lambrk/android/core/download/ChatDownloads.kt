package com.lambrk.android.core.download

import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.MessageType
import com.lambrk.android.domain.repository.MessageRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Whether a message has a file that can be saved to the phone. */
val ChatMessage.isDownloadable: Boolean
    get() = !isDeleted && attachmentUrl != null &&
        (type == MessageType.IMAGE || type == MessageType.GIF || type == MessageType.VIDEO || type == MessageType.FILE)

/**
 * Saves chat attachments to the phone's gallery or Downloads folder, one after another, with a notification
 * that counts them off. It carries on when the chat is closed.
 */
@Singleton
class ChatDownloads @Inject constructor(
    @ApplicationContext private val context: Context,
    private val messages: MessageRepository,
) {
    private val prefs = context.getSharedPreferences("lambrk_downloads", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _saved = MutableStateFlow(prefs.getStringSet(KEY, null).orEmpty().toSet())

    /** Ids of the messages whose file is on the phone already. */
    val saved = _saved.asStateFlow()

    private val _active = MutableStateFlow(emptySet<String>())

    /** Ids waiting or being saved. */
    val active = _active.asStateFlow()

    private val _progress = MutableStateFlow(emptyMap<String, Float>())

    /** How far each file being saved has got, 0 to 1. */
    val progress = _progress.asStateFlow()

    private val queue = ArrayDeque<ChatMessage>()
    private var running = false
    private var total = 0
    private var done = 0
    private var failed = 0

    @Synchronized
    fun add(wanted: List<ChatMessage>) {
        val fresh = wanted.filter { it.isDownloadable && it.id !in _saved.value && it.id !in _active.value }
        if (fresh.isEmpty()) return
        queue.addAll(fresh)
        total += fresh.size
        _active.update { ids -> ids + fresh.map { it.id } }
        if (!running) {
            running = true
            scope.launch { work() }
        }
    }

    private suspend fun work() {
        while (true) {
            val next = take() ?: return
            progress(next)
            val ok =
                runCatching { keep(next, messages.download(next) { p -> _progress.update { it + (next.id to p) } }.getOrThrow()) }.isSuccess
            finished(next, ok)
        }
    }

    /** The next one, or null after showing how the batch went. */
    @Synchronized
    private fun take(): ChatMessage? {
        queue.removeFirstOrNull()?.let { return it }
        summary()
        running = false
        total = 0
        done = 0
        failed = 0
        return null
    }

    @Synchronized
    private fun finished(message: ChatMessage, ok: Boolean) {
        done++
        if (ok) {
            _saved.update { it + message.id }
            prefs.edit().putStringSet(KEY, _saved.value).apply()
        } else {
            failed++
        }
        _active.update { it - message.id }
        _progress.update { it - message.id }
    }

    /** Copies [file] where other apps can see it. */
    private fun keep(message: ChatMessage, file: File) {
        val mime = message.mimeType ?: "application/octet-stream"
        val extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
        val name = (message.fileName ?: "lambrk-${message.id.take(8)}.$extension").replace(Regex("[/\\\\]"), "_").takeLast(100)
        val folder = when {
            mime.startsWith("image/") -> Environment.DIRECTORY_PICTURES
            mime.startsWith("video/") -> Environment.DIRECTORY_MOVIES
            else -> Environment.DIRECTORY_DOWNLOADS
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val collection = when (folder) {
                Environment.DIRECTORY_PICTURES -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                Environment.DIRECTORY_MOVIES -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/Lambrk")
                // Hidden from other apps until it is all there.
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val target = resolver.insert(collection, values) ?: throw IOException("Couldn't create the file")
            try {
                resolver.openOutputStream(target)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                    ?: throw IOException("Couldn't write the file")
                resolver.update(target, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                resolver.delete(target, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(folder), "Lambrk").apply { mkdirs() }
            var target = File(dir, name)
            var copy = 1
            while (target.exists()) target = File(dir, "${copy++}-$name")
            file.copyTo(target)
            MediaScannerConnection.scanFile(context, arrayOf(target.path), arrayOf(mime), null)
        }
    }

    private fun builder(): NotificationCompat.Builder {
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
        }
        val open = PendingIntent.getActivity(context, 0, Intent(DownloadManager.ACTION_VIEW_DOWNLOADS), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(context, CHANNEL).setContentIntent(open).setOnlyAlertOnce(true)
    }

    @Synchronized
    private fun progress(message: ChatMessage) = show(
        builder().setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading ${done + 1} of $total")
            .setContentText(message.fileName ?: "Attachment")
            .setProgress(total, done, false)
            .setOngoing(true),
    )

    private fun summary() {
        val ok = done - failed
        show(
            builder().setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(if (failed == 0) "Download complete" else "Download finished")
                .setContentText(
                    if (failed == 0) "$ok ${if (ok == 1) "file" else "files"} saved"
                    else "$ok saved, $failed couldn't be downloaded",
                )
                .setAutoCancel(true),
        )
    }

    /** Without the notification permission the downloads still happen. */
    private fun show(builder: NotificationCompat.Builder) {
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
        }
    }

    private companion object {
        const val KEY = "saved"
        const val CHANNEL = "downloads"
        const val NOTIFICATION_ID = 4103
    }
}
