package com.lambrk.android.data.remote

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import javax.inject.Inject
import javax.inject.Singleton

/** Builds multipart parts that stream content:// URIs instead of loading them into memory. */
@Singleton
class UriUploader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    /** Size, duration and first frame of a local video, read on the caller's (IO) thread. */
    data class VideoInfo(val width: Int?, val height: Int?, val durationMs: Long?, val coverJpeg: ByteArray?)

    fun videoInfo(uri: Uri): VideoInfo {
        val r = android.media.MediaMetadataRetriever()
        return try {
            r.setDataSource(context, uri)
            val rotation = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            var w = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            var h = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            if (rotation == 90 || rotation == 270) w = h.also { h = w }
            val duration = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            val cover = r.getFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { bmp ->
                java.io.ByteArrayOutputStream().use { out ->
                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                    bmp.recycle()
                    out.toByteArray()
                }
            }
            VideoInfo(w, h, duration, cover)
        } catch (_: Exception) {
            VideoInfo(null, null, null, null)
        } finally {
            runCatching { r.release() }
        }
    }

    /** [onBytes] is told how many bytes were just sent, for a real progress bar. */
    fun part(name: String, uri: Uri, onBytes: ((Long) -> Unit)? = null): MultipartBody.Part =
        MultipartBody.Part.createFormData(name, displayName(uri), UriRequestBody(uri, onBytes))

    /** content:// answers through the resolver; files in the app's own storage (drafts) go by extension. */
    fun mimeType(uri: Uri): String? =
        if (uri.scheme == "file") {
            android.webkit.MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase())
        } else context.contentResolver.getType(uri)

    fun displayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0)?.let { return it } }
        return uri.lastPathSegment ?: "upload"
    }

    fun size(uri: Uri): Long =
        if (uri.scheme == "file") uri.path?.let { java.io.File(it).length() } ?: -1L
        else context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L } ?: -1L

    private inner class UriRequestBody(private val uri: Uri, private val onBytes: ((Long) -> Unit)?) : RequestBody() {
        override fun contentType(): MediaType? = mimeType(uri)?.toMediaTypeOrNull()
        override fun contentLength(): Long = size(uri)
        override fun writeTo(sink: BufferedSink) {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw com.lambrk.android.core.common.AppException("We couldn't read the selected file. Please choose it again.")
            input.use { stream ->
                val source = stream.source()
                val buffer = okio.Buffer()
                while (true) {
                    val n = source.read(buffer, 64 * 1024)
                    if (n == -1L) break
                    sink.write(buffer, n)
                    onBytes?.invoke(n)
                }
            }
        }
    }
}
