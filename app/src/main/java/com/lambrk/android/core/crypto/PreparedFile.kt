package com.lambrk.android.core.crypto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.lambrk.android.core.common.AppException
import java.io.ByteArrayOutputStream

/** A file ready to be encrypted. */
class PreparedFile(val name: String, val mime: String, val bytes: ByteArray, val width: Int = 0, val height: Int = 0) {
    companion object {
        private const val MAX_SIDE = 2048

        /**
         * Photos are redrawn here, as the server does for ordinary chats: it can't once they are
         * encrypted, and the original would carry where it was taken.
         */
        fun read(context: Context, uri: Uri, mime: String, name: String): PreparedFile {
            fun open() = context.contentResolver.openInputStream(uri)
                ?: throw AppException("We couldn't read the selected file. Please choose it again.")
            if (!mime.startsWith("image/") || mime == "image/gif") return PreparedFile(name, mime, open().use { it.readBytes() })

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open().use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            val decoded = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
                ?: throw AppException("We couldn't read that photo.")
            val turn = when (open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
            val matrix = Matrix().apply { postScale(scale, scale); postRotate(turn) }
            val bitmap = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            val out = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            return PreparedFile(name.substringBeforeLast('.') + ".jpg", "image/jpeg", out.toByteArray(), bitmap.width, bitmap.height)
        }
    }
}
