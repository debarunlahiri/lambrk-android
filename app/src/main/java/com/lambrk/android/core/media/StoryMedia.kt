package com.lambrk.android.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.RgbMatrix
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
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

    /** A new file for the camera to write, and [shareUri] is how the rest of the app reads it. */
    fun captureFile(video: Boolean): File = newFile(if (video) "mp4" else "jpg")

    fun shareUri(file: File): Uri = uriFor(file)

    /** Width over height as the picture is shown, or null if it can't be read. */
    suspend fun imageAspect(source: Uri): Float? = withContext(Dispatchers.IO) {
        val request = ImageRequest.Builder(context).data(source).size(256).allowHardware(false).build()
        val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image
        image?.takeIf { it.height > 0 }?.let { it.width.toFloat() / it.height }
    }

    /**
     * The media as it will be posted: cropped, filtered and, for a video, cut to [startMs]..[endMs] and
     * re-encoded small enough to upload.
     */
    suspend fun export(source: Uri, isVideo: Boolean, filter: StoryFilter, crop: CropRect?, startMs: Long, endMs: Long): Uri =
        if (isVideo) exportVideo(source, filter, crop, startMs, endMs) else exportPhoto(source, filter, crop)

    private suspend fun exportPhoto(source: Uri, filter: StoryFilter, crop: CropRect?): Uri = withContext(Dispatchers.IO) {
        // Coil decodes HEIC and applies the camera's rotation.
        val request = ImageRequest.Builder(context).data(source).size(2160, 2160).allowHardware(false).build()
        val decoded = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
            ?: throw com.lambrk.android.core.common.AppException("We couldn't read that photo.")
        val left = ((crop?.left ?: 0f) * decoded.width).toInt().coerceIn(0, decoded.width - 1)
        val top = ((crop?.top ?: 0f) * decoded.height).toInt().coerceIn(0, decoded.height - 1)
        val width = ((crop?.width ?: 1f) * decoded.width).toInt().coerceIn(1, decoded.width - left)
        val height = ((crop?.height ?: 1f) * decoded.height).toInt().coerceIn(1, decoded.height - top)
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(filter.colorMatrix()) }
        Canvas(output).drawBitmap(decoded, -left.toFloat(), -top.toFloat(), paint)
        val file = newFile("jpg")
        file.outputStream().use { output.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        output.recycle()
        uriFor(file)
    }

    /** Transformer must be driven from the main thread; the encoding itself runs in the background. */
    @OptIn(UnstableApi::class)
    private suspend fun exportVideo(source: Uri, filter: StoryFilter, crop: CropRect?, startMs: Long, endMs: Long): Uri =
        withContext(Dispatchers.Main) {
            val file = newFile("mp4")
            suspendCancellableCoroutine { continuation ->
                val encoder = DefaultEncoderFactory.Builder(context)
                    // Two minutes at this rate stays well under the upload limit.
                    .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(VIDEO_BITRATE).build())
                    .build()
                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setEncoderFactory(encoder)
                    .addListener(
                        object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                continuation.resume(uriFor(file))
                            }

                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                file.delete()
                                continuation.resumeWithException(com.lambrk.android.core.common.AppException("We couldn't process this video."))
                            }
                        }
                    )
                    .build()
                val media = MediaItem.Builder()
                    .setUri(source)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder().setStartPositionMs(startMs).setEndPositionMs(endMs).build(),
                    )
                    .build()
                val effects = buildList<Effect> {
                    // Media3 measures a crop from the middle, -1 to 1, with up being positive.
                    if (crop != null) add(
                        Crop(
                            2 * crop.left - 1,
                            2 * (crop.left + crop.width) - 1,
                            1 - 2 * (crop.top + crop.height),
                            1 - 2 * crop.top
                        )
                    )
                    if (filter != StoryFilter.ORIGINAL) add(filter.videoEffect())
                }
                val item = EditedMediaItem.Builder(media).setEffects(Effects(emptyList(), effects)).build()
                transformer.start(item, file.absolutePath)
                continuation.invokeOnCancellation {
                    // Cancellation can arrive on any thread.
                    android.os.Handler(android.os.Looper.getMainLooper()).post { transformer.cancel(); file.delete() }
                }
            }
        }

    private companion object {
        const val VIDEO_BITRATE = 3_500_000
    }
}

/** The part of a picture to keep, as fractions of its width and height. */
data class CropRect(val left: Float, val top: Float, val width: Float, val height: Float)
