package com.lambrk.android.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.RgbMatrix
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.lambrk.android.domain.model.StoryFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(UnstableApi::class)
fun StoryFilter.videoEffect(): RgbMatrix {
    val matrix = glMatrix()
    return RgbMatrix { _, _ -> matrix }
}

/** Temporary story files: camera captures and filtered copies. */
@Singleton
class StoryMedia @Inject constructor(@ApplicationContext private val context: Context) {

    private fun newFile(extension: String): File {
        val dir = File(context.cacheDir, "story").apply { mkdirs() }
        // Anything older than a day has long been copied into its draft.
        val old = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        dir.listFiles()?.filter { it.lastModified() < old }?.forEach { it.delete() }
        return File(dir, "${UUID.randomUUID()}.$extension")
    }

    private fun uriFor(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    /** Where the camera app should write a new photo or video. */
    fun captureUri(video: Boolean): Uri = uriFor(newFile(if (video) "mp4" else "jpg"))

    suspend fun applyFilter(source: Uri, isVideo: Boolean, filter: StoryFilter): Uri =
        if (isVideo) filterVideo(source, filter) else filterPhoto(source, filter)

    private suspend fun filterPhoto(source: Uri, filter: StoryFilter): Uri = withContext(Dispatchers.IO) {
        // Coil decodes HEIC and applies the camera's rotation.
        val request = ImageRequest.Builder(context).data(source).size(1080, 1920).allowHardware(false).build()
        val decoded = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
            ?: throw java.io.IOException("Couldn't read that photo")
        val output = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(filter.colorMatrix()) }
        Canvas(output).drawBitmap(decoded, 0f, 0f, paint)
        val file = newFile("jpg")
        file.outputStream().use { output.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        output.recycle()
        uriFor(file)
    }

    /** Transformer must be driven from the main thread; the encoding itself runs in the background. */
    @OptIn(UnstableApi::class)
    private suspend fun filterVideo(source: Uri, filter: StoryFilter): Uri = withContext(Dispatchers.Main) {
        val file = newFile("mp4")
        suspendCancellableCoroutine { continuation ->
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        continuation.resume(uriFor(file))
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        file.delete()
                        continuation.resumeWithException(java.io.IOException("Couldn't apply the filter to this video"))
                    }
                })
                .build()
            val item = EditedMediaItem.Builder(MediaItem.fromUri(source))
                .setEffects(Effects(emptyList(), listOf(filter.videoEffect())))
                .build()
            transformer.start(item, file.absolutePath)
            continuation.invokeOnCancellation {
                // Cancellation can arrive on any thread.
                android.os.Handler(android.os.Looper.getMainLooper()).post { transformer.cancel(); file.delete() }
            }
        }
    }
}
