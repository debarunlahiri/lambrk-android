package com.lambrk.android.core.offline

import android.content.Context
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.network.dto.NodeConversationDto
import com.lambrk.android.core.network.dto.NodeMessageDto
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.buffer
import okio.source
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Chats, recent messages and attachments kept on the phone for reading without a connection, each account
 * apart. They are stored as the server sent them, so what is end-to-end encrypted stays locked on disk and
 * is only opened when shown. Nothing here goes into the phone's backups.
 */
@Singleton
class OfflineStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val session: SessionManager,
    private val json: Json,
) : Interceptor {
    private val chatList = ListSerializer(NodeConversationDto.serializer())
    private val messageList = ListSerializer(NodeMessageDto.serializer())

    private fun safe(name: String) = name.filter { it.isLetterOrDigit() || it == '-' }
    private fun folder(userId: String) = File(context.noBackupFilesDir, "offline/${safe(userId)}")
    private fun mine(): File? = session.currentUser?.id?.let(::folder)
    private fun chatsFile(dir: File) = File(dir, "chats.json")
    private fun messagesFile(dir: File, conversationId: String) = File(dir, "messages/${safe(conversationId)}.json")
    private fun mediaFile(dir: File, messageId: String) = File(dir, "media/${safe(messageId)}")

    private suspend fun <T> locked(block: () -> T): T = withContext(Dispatchers.IO) { synchronized(this@OfflineStore) { block() } }

    private fun <T> read(file: File, serializer: KSerializer<T>): T? =
        if (!file.exists()) null else runCatching { json.decodeFromString(serializer, file.readText()) }.getOrNull()

    /** Written beside the old copy first, so being killed half way never leaves a broken file. */
    private fun <T> write(file: File, serializer: KSerializer<T>, value: T) {
        runCatching {
            file.parentFile?.mkdirs()
            val partial = File(file.path + ".part")
            partial.writeText(json.encodeToString(serializer, value))
            partial.renameTo(file)
        }
    }

    suspend fun chats(): List<NodeConversationDto>? = locked {
        // Who was online when this was saved says nothing about now.
        mine()?.let { read(chatsFile(it), chatList) }?.map { chat -> chat.copy(members = chat.members.map { it.copy(online = false) }) }
    }

    /** [owner] is who asked: an answer that arrives after switching or signing out is dropped. */
    suspend fun saveChats(owner: String?, chats: List<NodeConversationDto>) = locked {
        val dir = mine()
        if (dir != null && owner == session.currentUser?.id) {
            // Chats that are gone (left, or removed from) take their messages with them.
            val gone = read(chatsFile(dir), chatList).orEmpty().map { it.id } - chats.map { it.id }.toSet()
            gone.forEach { drop(dir, it) }
            write(chatsFile(dir), chatList, chats)
        }
    }

    suspend fun messages(conversationId: String): List<NodeMessageDto> =
        locked { mine()?.let { read(messagesFile(it, conversationId), messageList) }.orEmpty() }

    /** With [newest], [incoming] is the latest page, so anything saved in that stretch but missing from it is gone. */
    suspend fun saveMessages(owner: String?, conversationId: String, incoming: List<NodeMessageDto>, newest: Boolean) = locked {
        val dir = mine()
        if (dir != null && owner == session.currentUser?.id) {
            val old = read(messagesFile(dir, conversationId), messageList).orEmpty()
            val from = incoming.minOfOrNull { it.createdAt }
            val kept = if (newest) old.filter { from != null && it.createdAt < from } else old
            val merged = (incoming + kept).distinctBy { it.id }.sortedByDescending { it.createdAt }.take(KEEP)
            val left = merged.filterNot { it.isDeleted }.map { it.id }.toSet()
            old.filter { it.id !in left }.forEach { mediaFile(dir, it.id).delete() }
            if (merged != old) write(messagesFile(dir, conversationId), messageList, merged)
        }
    }

    suspend fun removeMessage(conversationId: String, messageId: String) = locked {
        val dir = mine()
        if (dir != null) {
            val file = messagesFile(dir, conversationId)
            read(file, messageList)?.let { all -> write(file, messageList, all.filterNot { it.id == messageId }) }
            mediaFile(dir, messageId).delete()
        }
    }

    /** Clears a chat's saved messages and attachments. */
    suspend fun removeChat(conversationId: String) = locked { mine()?.let { drop(it, conversationId) } ?: Unit }

    private fun drop(dir: File, conversationId: String) {
        val file = messagesFile(dir, conversationId)
        read(file, messageList).orEmpty().forEach { mediaFile(dir, it.id).delete() }
        file.delete()
    }

    /** Signing out: everything saved for [userId], and the copies opened from chats. */
    suspend fun forget(userId: String) = locked {
        folder(userId).deleteRecursively()
        File(context.cacheDir, "chat").deleteRecursively()
        Unit
    }

    fun hasMedia(messageId: String): Boolean = mine()?.let { mediaFile(it, messageId).exists() } == true

    /**
     * Keeps each chat attachment that passes through, and answers from that copy from then on (an attachment
     * never changes). This sits after the decrypting interceptor, so encrypted files are saved locked.
     */
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val path = request.url.encodedPath
        val dir = mine()
        if (dir == null || "/api/conversations/files/" !in path) return chain.proceed(request)
        val file = mediaFile(dir, path.substringAfterLast('/'))
        if (file.exists()) {
            return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body(file, null)).build()
        }
        val response = chain.proceed(request)
        // A slice of a file is not the file.
        if (response.code != 200 || request.header("Range") != null) return response
        file.parentFile?.mkdirs()
        val partial = File.createTempFile("get", ".part", file.parentFile)
        try {
            partial.outputStream().use { out -> response.body.byteStream().use { it.copyTo(out) } }
            if (!partial.renameTo(file)) throw IOException("Couldn't save the attachment")
        } finally {
            partial.delete()
        }
        trim(file.parentFile)
        return response.newBuilder().body(body(file, response.body.contentType())).build()
    }

    private fun body(file: File, type: MediaType?) = file.source().buffer().asResponseBody(type, file.length())

    /** The oldest attachments make room once the space is used up. */
    private fun trim(media: File?) {
        val files = media?.listFiles()?.filterNot { it.name.endsWith(".part") } ?: return
        var total = files.sumOf { it.length() }
        files.sortedBy { it.lastModified() }.forEach {
            if (total <= MAX_MEDIA_BYTES) return
            total -= it.length()
            it.delete()
        }
    }

    private companion object {
        /** Messages kept for each chat. */
        const val KEEP = 200
        const val MAX_MEDIA_BYTES = 500L * 1024 * 1024
    }
}
