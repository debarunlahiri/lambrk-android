package com.lambrk.android.ui.components.share

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.lambrk.android.core.config.AppConfig
import com.lambrk.android.domain.model.Post
import com.lambrk.android.domain.model.User
import java.io.File
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val WHATSAPP = "com.whatsapp"
private const val FACEBOOK = "com.facebook.katana"

private val base get() = AppConfig.WEB_BASE_URL.trimEnd('/')

/** Something with a public link: a post, a LoopMix clip or a profile. */
data class ShareItem(
    val id: String,
    val link: String,
    /** Words that go with the link. */
    val text: String,
    /** Public picture or video, used for WhatsApp Status. */
    val mediaUrl: String? = null,
    val isVideo: Boolean = false,
    /** Where a video was when Share was tapped; the sheet then offers a link that starts there. */
    val atMs: Long? = null,
)

/** The short link to a post; the long form only for one saved before it had a code. */
val Post.link: String get() = shortCode?.let { "$base/$it" } ?: "$base/post/$id"

fun Post.toShareItem() = ShareItem(id, link, content, media.firstOrNull()?.url, media.firstOrNull()?.isVideo == true)

fun User.toShareItem() = ShareItem(id, "$base/$username", "$displayName (@$username) on Lambrk", avatarUrl)

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

private fun textIntent(item: ShareItem) = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_SUBJECT, item.text.take(60))
    putExtra(Intent.EXTRA_TEXT, item.link)
}

private fun openWeb(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        toast(context, "No app can open that")
    }
}

fun copyLink(context: Context, item: ShareItem) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Lambrk link", item.link))
    toast(context, "Link copied")
}

fun shareToWhatsApp(context: Context, item: ShareItem) {
    try {
        context.startActivity(textIntent(item).setPackage(WHATSAPP))
    } catch (_: ActivityNotFoundException) {
        toast(context, "WhatsApp isn't installed")
    }
}

/**
 * WhatsApp offers no direct way to post a status: we hand it the picture or video with the link as caption,
 * and the person picks "My status" on its screen.
 */
suspend fun shareToWhatsAppStatus(context: Context, item: ShareItem) {
    val file = item.mediaUrl?.let { download(context, item.id, it) }
    val send = if (file == null) {
        textIntent(item)
    } else {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        Intent(Intent.ACTION_SEND).apply {
            type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension) ?: if (item.isVideo) "video/mp4" else "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, item.link)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
    try {
        context.startActivity(send.setPackage(WHATSAPP))
        toast(context, "Choose \"My status\"")
    } catch (_: ActivityNotFoundException) {
        toast(context, "WhatsApp isn't installed")
    }
}

/** Post media is public, so it needs no sign-in to fetch. */
private suspend fun download(context: Context, postId: String, url: String): File? = withContext(Dispatchers.IO) {
    runCatching {
        val extension = url.substringBefore('?').substringAfterLast('.', "").take(5).filter { it.isLetterOrDigit() }.ifBlank { "jpg" }
        val target = File(context.cacheDir, "share/${postId.filter { it.isLetterOrDigit() || it == '-' }}.$extension")
        if (target.length() == 0L) {
            target.parentFile?.mkdirs()
            val partial = File(target.path + ".part")
            URL(url).openStream().use { input -> partial.outputStream().use { input.copyTo(it) } }
            check(partial.renameTo(target))
        }
        target
    }.getOrNull()
}

fun shareToFacebook(context: Context, item: ShareItem) {
    try {
        context.startActivity(textIntent(item).setPackage(FACEBOOK))
    } catch (_: ActivityNotFoundException) {
        openWeb(context, "https://www.facebook.com/sharer/sharer.php?u=${Uri.encode(item.link)}")
    }
}

/** The web intent opens the X app when it is installed. */
fun shareToX(context: Context, item: ShareItem) =
    openWeb(context, "https://twitter.com/intent/tweet?url=${Uri.encode(item.link)}&text=${Uri.encode(item.text.take(200))}")

fun shareElsewhere(context: Context, item: ShareItem) = context.startActivity(Intent.createChooser(textIntent(item), "Share"))
