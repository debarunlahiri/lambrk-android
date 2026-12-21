package com.lambrk.android.data.repository

import com.lambrk.android.core.network.DownloadProgress
import okhttp3.RequestBody
import okio.BufferedSink
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapNotNull
import com.lambrk.android.domain.model.LiveMove
import com.lambrk.android.core.realtime.RealtimeManager
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import java.io.IOException
import android.net.ConnectivityManager
import com.lambrk.android.domain.model.PagedList
import com.lambrk.android.core.offline.OfflineStore
import com.lambrk.android.core.network.dto.NodeJoinAnswerRequest
import com.lambrk.android.core.network.dto.NodeChatReportRequest
import com.lambrk.android.core.network.dto.NodeGroupCommunityRequest
import com.lambrk.android.domain.model.AiFeatures
import com.lambrk.android.domain.model.AiUsage
import com.lambrk.android.domain.repository.ChatSuggestions
import com.lambrk.android.domain.model.CommunityGroup
import com.lambrk.android.domain.model.CommunityRef
import com.lambrk.android.core.network.dto.NodeAddMembersRequest
import com.lambrk.android.core.network.dto.NodeAiRepliesRequest
import com.lambrk.android.core.network.dto.NodeAiFeatureRequest
import com.lambrk.android.core.network.dto.NodeAiUsageDto
import com.lambrk.android.core.network.dto.NodeCreatorVoteRequest
import com.lambrk.android.domain.model.CreatorVote
import com.lambrk.android.domain.model.WebPreview
import android.content.Context
import android.net.Uri
import com.lambrk.android.core.common.AppException
import com.lambrk.android.core.crypto.E2eeCrypto
import com.lambrk.android.core.crypto.E2eeFiles
import com.lambrk.android.core.crypto.E2eeManager
import com.lambrk.android.core.crypto.FilePayload
import com.lambrk.android.core.crypto.GeoPayload
import com.lambrk.android.core.crypto.Payload
import com.lambrk.android.core.crypto.PreparedFile
import com.lambrk.android.core.network.api.E2eeChatDto
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import com.lambrk.android.core.common.safeCall
import com.lambrk.android.core.network.dto.NodeLocationRequest
import com.lambrk.android.core.network.dto.NodeMuteRequest
import com.lambrk.android.core.network.dto.NodeRenameRequest
import com.lambrk.android.core.network.dto.NodeAdminRequest
import com.lambrk.android.core.network.dto.NodeEditRequest
import com.lambrk.android.core.network.dto.NodeForwardRequest
import com.lambrk.android.core.network.dto.NodeReactRequest
import com.lambrk.android.domain.model.Reaction
import com.lambrk.android.domain.model.ReplyPreview
import com.lambrk.android.data.remote.UriUploader
import com.lambrk.android.data.remote.absoluteUrl
import com.lambrk.android.domain.model.MessageType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.network.api.MessageApi
import com.lambrk.android.core.network.dto.NodeConversationDto
import com.lambrk.android.core.network.dto.NodeDirectRequest
import com.lambrk.android.core.network.dto.NodeGroupRequest
import com.lambrk.android.core.network.dto.NodeMessageDto
import com.lambrk.android.core.network.dto.NodeSealedDto
import com.lambrk.android.core.network.dto.NodeSendMessageRequest
import com.lambrk.android.core.network.dto.NodeTypingRequest
import com.lambrk.android.core.network.dto.NodeUserDto
import com.lambrk.android.core.network.dto.require
import com.lambrk.android.data.mapper.toDomain
import com.lambrk.android.data.remote.CursorPager
import com.lambrk.android.data.remote.toLegacy
import com.lambrk.android.domain.model.ChatMessage
import com.lambrk.android.domain.model.ChatUpdate
import com.lambrk.android.domain.model.Contact
import com.lambrk.android.domain.model.Conversation
import com.lambrk.android.domain.model.forwardedManyTimes
import okhttp3.RequestBody.Companion.asRequestBody
import com.lambrk.android.domain.repository.MessageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MessageRepositoryImpl @Inject constructor(
    private val api: MessageApi,
    private val session: SessionManager,
    private val uploader: UriUploader,
    private val client: OkHttpClient,
    @ApplicationContext private val context: Context,
    private val e2ee: E2eeManager,
    private val store: OfflineStore,
    private val realtime: RealtimeManager,
    private val linkWords: LinkWords,
) : MessageRepository {

    private val _offline = MutableStateFlow(false)
    override val offline = _offline.asStateFlow()

    /** Saving for later goes on by itself, whichever screen is open. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Chat id to the last message time already saved. */
    private val synced = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val syncing = Mutex()
    private val fetching: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val downloads = Semaphore(2)

    /** What the server says now or, if it can't be reached, what was saved. */
    private suspend fun <T : Any> orSaved(saved: suspend () -> T?, fetch: suspend () -> T): T = try {
        fetch().also { _offline.value = false }
    } catch (e: IOException) {
        saved()?.also { _offline.value = true } ?: throw e
    }

    /** Saves the newest messages of chats that have something new, so they can be read before being opened. */
    private fun sync(owner: String?, chats: List<NodeConversationDto>) {
        background.launch {
            if (!syncing.tryLock()) return@launch
            try {
                chats.filter { it.lastMessageAt != null && synced[it.id] != it.lastMessageAt }.take(SYNC_CHATS).forEach { chat ->
                    safeCall {
                        val page = api.messages(chat.id).require().messages
                        store.saveMessages(owner, chat.id, page, newest = true)
                        keepMedia(page.map { it.domain() })
                        chat.lastMessageAt?.let { synced[chat.id] = it }
                    }
                }
            } finally {
                syncing.unlock()
            }
        }
    }

    /** Pictures are saved on any connection; videos and documents only where data isn't metered. */
    private fun keepMedia(messages: List<ChatMessage>) {
        val metered = context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered != false
        messages.forEach { m ->
            val url = m.attachmentUrl ?: return@forEach
            val picture = m.type == MessageType.IMAGE || m.type == MessageType.GIF
            if (m.isDeleted || (!picture && metered) || store.hasMedia(m.id) || !fetching.add(m.id)) return@forEach
            background.launch {
                try {
                    downloads.withPermit {
                        // The interceptor saves it on the way through.
                        client.newCall(Request.Builder().url(url).build()).execute().close()
                    }
                } catch (_: IOException) {
                    // Tried again the next time the chat is read.
                } finally {
                    fetching.remove(m.id)
                }
            }
        }
    }

    /** Which chat each message seen belongs to, needed to encrypt an edit. */
    private val chatOf = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Messages that arrived encrypted: the server can't copy these, so forwarding sends them afresh. */
    private val sealedIds: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Encrypted live shares this phone is moving, and the chat each is in. */
    private val sealedShares = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val pager = CursorPager()

    /** The inbox with the account it belongs to, so it is never shown to another one. */
    private val inbox = MutableStateFlow<Pair<String?, List<Conversation>>>(null to emptyList())

    override suspend fun suggestions(conversationId: String) = safeCall {
        api.suggestions(conversationId).require().let { ChatSuggestions(it.messageId, it.replies, it.basic) }
    }

    override suspend fun catchUp(conversationId: String, count: Int) = safeCall { api.catchUp(conversationId, count).require().summary }

    override suspend fun aiUsage() = safeCall { api.aiUsage().require().toDomain() }

    override suspend fun setAiReplies(enabled: Boolean) = safeCall { api.setAiReplies(NodeAiRepliesRequest(enabled)).require().toDomain() }

    override suspend fun setAiFeature(feature: String, enabled: Boolean) =
        safeCall { api.setAiFeature(NodeAiFeatureRequest(feature, enabled)).require().toDomain() }

    private fun NodeAiUsageDto.toDomain() =
        AiUsage(used, limit, resetsAt, enabled, AiFeatures(features.summaries, features.catchup, features.search, features.recommendations))

    override suspend fun typingNow() = safeCall { api.typingNow().require().typing }

    override fun observeConversations(): Flow<List<Conversation>> =
        combine(inbox, session.session) { (owner, list), active -> if (owner == active?.user?.id) list else emptyList() }

    override suspend fun refreshConversations() = safeCall {
        val owner = session.currentUser?.id
        val chats = orSaved({ store.chats() }) {
            api.conversations().require().conversations.also { store.saveChats(owner, it) }
        }
        // A shared post, video, LoopMix or profile is named, not shown as an address.
        val list = chats.map { it.domain() }.map { chat -> chat.copy(lastMessage = chat.lastMessage?.let { linkWords.describe(it) }) }
        inbox.value = owner to list
        if (!_offline.value) sync(owner, chats)
        list
    }

    override suspend fun people() = safeCall {
        api.people().require().people.map {
            Contact(
                NodeUserDto(it.id, it.username, it.displayName, it.avatarUrl, online = it.online, lastSeenAt = it.lastSeenAt).person(),
                it.relation,
            )
        }
    }

    override suspend fun open(username: String) = safeCall {
        orSaved({ store.chats()?.firstOrNull { !it.isGroup && it.members.any { m -> m.username.equals(username, ignoreCase = true) } } }) {
            api.direct(NodeDirectRequest(username)).require().conversation
        }.domain()
    }

    override suspend fun conversation(conversationId: String) = safeCall {
        orSaved({ store.chats()?.firstOrNull { it.id == conversationId } }) {
            api.conversation(conversationId).require().conversation
        }.domain()
    }

    override suspend fun createGroup(usernames: List<String>, title: String?, communityId: String?) = safeCall {
        api.group(NodeGroupRequest(usernames, title, communityId)).require().conversation.domain()
    }

    override suspend fun leaveGroup(conversationId: String) = safeCall {
        api.leave(conversationId)
        store.removeChat(conversationId)
        Unit
    }

    override suspend fun renameGroup(conversationId: String, title: String) = safeCall {
        api.rename(conversationId, NodeRenameRequest(title)).require().conversation.domain()
    }

    override suspend fun setGroupIcon(conversationId: String, uri: Uri) = safeCall {
        api.setIcon(conversationId, uploader.part("image", uri)).require().conversation.domain()
    }

    override suspend fun setGroupAdmin(conversationId: String, userId: String, admin: Boolean) = safeCall {
        api.setAdmin(conversationId, NodeAdminRequest(userId, admin)).require().conversation.domain()
    }

    override suspend fun addMembers(conversationId: String, usernames: List<String>) = safeCall {
        api.addMembers(conversationId, NodeAddMembersRequest(usernames)).require().conversation.domain()
    }

    override suspend fun removeMember(conversationId: String, userId: String) = safeCall {
        api.removeMember(conversationId, userId).require().conversation.domain()
    }

    override suspend fun voteToRemoveCreator(conversationId: String, remove: Boolean) = safeCall {
        api.creatorVote(conversationId, NodeCreatorVoteRequest(remove)).require().conversation.domain()
    }

    override suspend fun linkPreview(url: String) = safeCall {
        api.linkPreview(url).require().preview?.let { WebPreview(it.url, it.title, it.description, it.image, it.siteName) }
    }

    override suspend fun setGroupCommunity(conversationId: String, communityId: String?) = safeCall {
        api.setCommunity(conversationId, NodeGroupCommunityRequest(communityId)).require().conversation.domain()
    }

    override suspend fun communityGroups(communityId: String) = safeCall {
        api.communityGroups(communityId).require().groups.map {
            CommunityGroup(it.id, it.title, absoluteUrl(it.iconUrl), it.memberCount, it.isMember, it.requested)
        }
    }

    override suspend fun removeCommunityGroup(communityId: String, conversationId: String) = safeCall {
        api.removeCommunityGroup(communityId, conversationId)
        Unit
    }

    override suspend fun joinGroup(conversationId: String) = safeCall {
        api.joinGroup(conversationId)
        Unit
    }

    override suspend fun cancelJoinRequest(conversationId: String) = safeCall {
        api.cancelJoinRequest(conversationId)
        Unit
    }

    override suspend fun joinRequests(conversationId: String) = safeCall {
        api.joinRequests(conversationId).require().users.map { it.person() }
    }

    override suspend fun answerJoinRequest(conversationId: String, userId: String, approve: Boolean) = safeCall {
        api.answerJoinRequest(conversationId, userId, NodeJoinAnswerRequest(approve)).require().conversation.domain()
    }

    override suspend fun messages(conversationId: String, page: Int) = safeCall {
        val owner = session.currentUser?.id
        try {
            val found = pager.load(
                "messages:$conversationId", page,
                { cursor ->
                    api.messages(conversationId, cursor).require().let {
                        store.saveMessages(owner, conversationId, it.messages, newest = cursor == null)
                        Triple(it.messages, it.nextCursor, it.hasMore)
                    }
                }
            ) { it.domain() }
            _offline.value = false
            keepMedia(found.items)
            found
        } catch (e: IOException) {
            val saved = if (page == 0) store.messages(conversationId) else emptyList()
            if (saved.isEmpty()) throw e
            _offline.value = true
            PagedList(withContext(Dispatchers.Default) { saved.map { it.domain() } }, 0, isLast = true)
        }
    }

    override suspend fun latest(conversationId: String) = safeCall {
        val owner = session.currentUser?.id
        val page = try {
            api.messages(conversationId).require()
        } catch (e: IOException) {
            _offline.value = true
            throw e
        }
        _offline.value = false
        store.saveMessages(owner, conversationId, page.messages, newest = true)
        keepMedia(page.messages.map { it.domain() })
        val me = session.currentUser?.id
        ChatUpdate(
            page.messages.map { it.domain() },
            page.typing,
            page.members.filter { it.id != me }.map { it.person() },
            page.members.filter { it.isAdmin }.map { it.id }.toSet(),
            page.members.readAt(),
            page.members.deliveredAt()
        )
    }

    override suspend fun setTyping(conversationId: String, typing: Boolean) {
        safeCall { api.typing(conversationId, NodeTypingRequest(typing)) }
    }

    /** [text] as it should leave the phone: locked, if the chat is encrypted. */
    private suspend fun outgoing(conversationId: String, text: String): String {
        // In case setting up at app start didn't get through. Never stops a message on its own.
        if (e2ee.myPublicKey() == null) runCatching { e2ee.ensureKey() }
        val chat = e2ee.chat(conversationId)
        return if (chat.encrypted) e2ee.seal(conversationId, chat, Payload(text)) else text
    }

    override suspend fun send(conversationId: String, content: String, replyToId: String?) = safeCall {
        api.send(conversationId, NodeSendMessageRequest(outgoing(conversationId, content), replyToId)).require().message.domain()
    }

    override suspend fun edit(messageId: String, content: String) = safeCall {
        val conversationId = chatOf[messageId]
        api.edit(messageId, NodeEditRequest(if (conversationId != null) outgoing(conversationId, content) else content))
        Unit
    }

    override suspend fun hide(messageId: String) = safeCall {
        api.hide(messageId)
        chatOf[messageId]?.let { store.removeMessage(it, messageId) }
        Unit
    }

    override suspend fun react(messageId: String, emoji: String?) = safeCall {
        api.react(messageId, NodeReactRequest(emoji))
        Unit
    }

    override suspend fun forward(messages: List<ChatMessage>, conversationIds: List<String>) = safeCall {
        if (conversationIds.size > 1 && messages.any { it.forwardedManyTimes }) {
            throw AppException("A message forwarded many times can only go to one chat at a time")
        }
        val chats = conversationIds.associateWith { e2ee.chat(it) }
        val serverCanCopy = chats.values.none { it.encrypted }
        // Each copy sent from here counts against the server's sending limit (60 a minute).
        val resends = messages.count { !serverCanCopy || it.id in sealedIds } * chats.size
        if (resends > MAX_RESENDS) throw AppException("That's too many at once. Pick fewer messages or chats.")
        // One at a time, so they arrive in the order they were written.
        messages.forEach { message ->
            if (serverCanCopy && message.id !in sealedIds) {
                api.forward(message.id, NodeForwardRequest(conversationIds))
            } else {
                chats.forEach { (id, chat) -> resend(message, id, chat) }
            }
        }
    }

    /** Sends [message] again from this phone, locked for [chat]'s members if it is encrypted. */
    private suspend fun resend(message: ChatMessage, conversationId: String, chat: E2eeChatDto) {
        val hops = message.forwardCount + 1
        when (message.type) {
            MessageType.TEXT -> api.send(
                conversationId,
                NodeSendMessageRequest(outgoing(conversationId, message.content), forwardCount = hops)
            ).require()
            // Someone else's live position is only passed on as the spot it was at.
            MessageType.LOCATION, MessageType.LIVE_LOCATION -> {
                val lat = message.latitude
                val lon = message.longitude
                if (lat == null || lon == null) throw AppException("That location can't be forwarded")
                place(conversationId, chat, lat, lon, null, hops)
            }

            else -> {
                val file = download(message).getOrThrow()
                val name = message.fileName ?: file.name
                val mime = message.mimeType ?: "application/octet-stream"
                if (chat.encrypted) {
                    if (file.length() > MAX_ENCRYPTED_FILE_BYTES) throw AppException("Files in encrypted chats can be up to 25 MB.")
                    val prepared = withContext(Dispatchers.IO) { PreparedFile.read(context, Uri.fromFile(file), mime, name) }
                    sendSealedFile(conversationId, chat, prepared, hops, message.content)
                } else {
                    val part = MultipartBody.Part.createFormData("file", name, file.asRequestBody(mime.toMediaType()))
                    api.sendFile(conversationId, part, countPart(hops), captionPart(message.content)).require()
                }
            }
        }
    }

    override suspend fun sendFile(conversationId: String, uri: Uri, caption: String, onProgress: (Float) -> Unit) = safeCall {
        val chat = e2ee.chat(conversationId)
        if (chat.encrypted) {
            val message = sendEncrypted(conversationId, chat, uri, caption, onProgress)
            onProgress(1f)
            return@safeCall message
        }
        val total = uploader.size(uri)
        if (total > MAX_FILE_BYTES) throw AppException("That file is too big. Pick one under 50 MB.")
        var sent = 0L
        val part = uploader.part("file", uri) { n ->
            sent += n
            if (total > 0) onProgress((sent.toFloat() / total).coerceIn(0f, 1f))
        }
        api.sendFile(conversationId, part, content = captionPart(caption)).require().message.domain()
    }

    /** An upload that says how far it has got. */
    private fun counted(bytes: ByteArray, onProgress: (Float) -> Unit) = object : RequestBody() {
        override fun contentType() = "application/octet-stream".toMediaType()
        override fun contentLength() = bytes.size.toLong()
        override fun writeTo(sink: BufferedSink) {
            var at = 0
            while (at < bytes.size) {
                val n = minOf(64 * 1024, bytes.size - at)
                sink.write(bytes, at, n)
                sink.flush()
                at += n
                onProgress(at.toFloat() / bytes.size)
            }
        }
    }

    private fun captionPart(caption: String) = caption.takeIf { it.isNotBlank() }?.toRequestBody("text/plain".toMediaType())

    private suspend fun sendEncrypted(
        conversationId: String,
        chat: E2eeChatDto,
        uri: Uri,
        caption: String,
        onProgress: (Float) -> Unit
    ): ChatMessage = withContext(Dispatchers.IO) {
        if (uploader.size(uri) > MAX_ENCRYPTED_FILE_BYTES) throw AppException("Files in encrypted chats can be up to 25 MB.")
        val file = PreparedFile.read(context, uri, uploader.mimeType(uri) ?: "application/octet-stream", uploader.displayName(uri))
        sendSealedFile(conversationId, chat, file, caption = caption, onProgress = onProgress)
    }

    private suspend fun sendSealedFile(
        conversationId: String,
        chat: E2eeChatDto,
        file: PreparedFile,
        hops: Int = 0,
        caption: String = "",
        onProgress: (Float) -> Unit = {}
    ): ChatMessage = withContext(Dispatchers.IO) {
        val key = E2eeCrypto.randomBytes(32)
        val iv = E2eeCrypto.randomBytes(12)
        val payload = Payload(
            t = caption,
            f = FilePayload(
                file.name,
                file.mime,
                E2eeCrypto.encode(key),
                E2eeCrypto.encode(iv),
                file.bytes.size.toLong(),
                file.width,
                file.height
            ),
        )
        // Locked first, so nothing is uploaded if a key is missing or has changed.
        val content = e2ee.seal(conversationId, chat, payload)
        val body = counted(E2eeCrypto.encrypt(key, iv, file.bytes), onProgress)
        api.sendEncryptedFile(
            conversationId, MultipartBody.Part.createFormData("file", "encrypted", body),
            content.toRequestBody("text/plain".toMediaType()),
            if (hops > 0) countPart(hops) else null,
        ).require().message.domain()
    }

    override suspend fun sendLocation(conversationId: String, latitude: Double, longitude: Double, liveMinutes: Int?) = safeCall {
        place(conversationId, e2ee.chat(conversationId), latitude, longitude, liveMinutes)
    }

    private suspend fun place(
        conversationId: String,
        chat: E2eeChatDto,
        latitude: Double,
        longitude: Double,
        liveMinutes: Int?,
        hops: Int = 0,
    ): ChatMessage {
        val count = hops.takeIf { it > 0 }
        val request = if (chat.encrypted) {
            val content = e2ee.seal(conversationId, chat, Payload(g = GeoPayload(latitude, longitude)))
            NodeLocationRequest(liveMinutes = liveMinutes, content = content, forwardCount = count)
        } else {
            NodeLocationRequest(latitude, longitude, liveMinutes, forwardCount = count)
        }
        val message = api.sendLocation(conversationId, request).require().message.domain()
        if (chat.encrypted && liveMinutes != null) sealedShares[message.id] = conversationId
        return message
    }

    override val liveMoves: Flow<LiveMove> = realtime.spots.mapNotNull { spot ->
        val content = spot.content
        if (content != null) {
            val here = e2ee.open(spot.conversationId, spot.senderId, content)?.payload?.g ?: return@mapNotNull null
            LiveMove(spot.messageId, here.lat, here.lon, here.s, spot.at)
        } else {
            LiveMove(spot.messageId, spot.latitude ?: return@mapNotNull null, spot.longitude ?: return@mapNotNull null, spot.speed, spot.at)
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun moveLiveLocation(messageId: String, latitude: Double, longitude: Double, speed: Float?) = safeCall {
        val conversationId = sealedShares[messageId]
        val request = if (conversationId != null) {
            // Stays locked even if encryption is switched off while the share is running.
            NodeLocationRequest(
                content = e2ee.seal(
                    conversationId,
                    e2ee.chat(conversationId),
                    Payload(g = GeoPayload(latitude, longitude, speed))
                )
            )
        } else {
            NodeLocationRequest(latitude, longitude, speed = speed)
        }
        // Over the socket; HTTP when that is down or refuses, which also says why.
        if (!realtime.sendLocation(messageId, request)) api.moveLocation(messageId, request)
        Unit
    }

    override suspend fun message(messageId: String) = safeCall { api.message(messageId).require().message.domain() }

    override suspend fun stopLiveLocation(messageId: String) = safeCall {
        api.stopLive(messageId)
        Unit
    }

    override suspend fun download(message: ChatMessage, onProgress: (Float) -> Unit) = safeCall {
        val url = message.attachmentUrl ?: throw AppException("There is nothing to open")
        withContext(Dispatchers.IO) {
            val name = (message.fileName ?: "file").replace(Regex("[/\\\\]"), "_").takeLast(100).trimStart('.').ifBlank { "file" }
            val target = File(context.cacheDir, "chat/${message.id.filter { it.isLetterOrDigit() || it == '-' }}/$name")
            if (target.length() > 0) return@withContext target
            target.parentFile?.mkdirs()
            // Written beside the target first, so a broken download is never mistaken for the file.
            val partial = File(target.parentFile, "$name.part")
            val request = Request.Builder().url(url).tag(DownloadProgress::class.java, DownloadProgress(onProgress)).build()
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) throw AppException("Couldn't download the file", res.code)
                partial.outputStream().use { out -> res.body.byteStream().copyTo(out) }
            }
            if (!partial.renameTo(target)) throw AppException("Couldn't save the file")
            target
        }
    }

    override suspend fun sharedMedia(conversationId: String) = safeCall {
        api.media(conversationId).require().messages.map { it.domain() }
    }

    override suspend fun reportChat(conversationId: String, reason: String, withMessages: Boolean, blockGroup: Boolean) = safeCall {
        val childSafety = reason == "Child safety"
        val evidence = if ((childSafety || withMessages) && e2ee.chat(conversationId).encrypted) {
            api.messages(conversationId).require().messages.map { it.domain() }.take(if (childSafety) 20 else 5)
                .joinToString("\n") { "${it.createdAt} ${it.senderUsername}: ${it.content.ifBlank { it.fileName.orEmpty() }}" }
                .take(8_000)
        } else null
        api.report(conversationId, NodeChatReportRequest(reason, evidence, blockGroup.takeIf { it }))
        Unit
    }

    override suspend fun setMuted(conversationId: String, muted: Boolean, hours: Int?) = safeCall {
        api.mute(conversationId, NodeMuteRequest(muted, hours))
        Unit
    }

    override suspend fun clearHistory(conversationId: String) = safeCall {
        api.clear(conversationId)
        store.removeChat(conversationId)
        Unit
    }

    override suspend fun markRead(conversationId: String) {
        safeCall { api.markRead(conversationId) }
    }

    override suspend fun delete(messageId: String) = safeCall {
        api.delete(messageId)
        chatOf[messageId]?.let { store.removeMessage(it, messageId) }
        Unit
    }

    private fun List<NodeUserDto>.deliveredAt() = mapNotNull { m -> m.lastDeliveredAt?.let { m.id to it } }.toMap()

    private fun List<NodeUserDto>.readAt() = mapNotNull { m -> m.lastReadAt?.let { m.id to it } }.toMap()

    private fun NodeUserDto.person() = toLegacy().toDomain().copy(online = online, lastSeenAt = lastSeenAt)

    private fun NodeConversationDto.domain(): Conversation {
        val me = session.currentUser?.id
        val others = members.filter { it.id != me }.map { it.person() }
        val name = if (isGroup) {
            title?.takeIf { it.isNotBlank() } ?: others.joinToString { it.displayName }.ifBlank { "Group" }
        } else {
            others.firstOrNull()?.username.orEmpty()
        }
        val opened = lastSealed?.let { sealed -> words(id, sealed)?.let { it to kind(id, sealed) } }
        return Conversation(
            id, name, isGroup, others, opened?.first ?: lastMessage, lastMessageAt, unreadCount,
            lastMessageType = opened?.second ?: lastMessageType?.let { runCatching { MessageType.valueOf(it) }.getOrNull() },
            lastMessageMine = lastMessageMine, muted = muted,
            iconUrl = absoluteUrl(iconUrl), adminIds = members.filter { it.isAdmin }.map { it.id }.toSet(), createdById = createdById,
            mutedUntil = mutedUntil,
            joinRequests = joinRequests,
            community = community?.let { CommunityRef(it.id, it.name) },
            creatorVote = creatorVote?.let { CreatorVote(it.count, it.needed, it.mine) },
            readAt = members.readAt(),
            deliveredAt = members.deliveredAt(),
            encrypted = encrypted,
        )
    }

    /** What an encrypted message turns out to be. */
    private fun kind(conversationId: String, sealed: NodeSealedDto): MessageType? {
        val payload = e2ee.open(conversationId, sealed.senderId, sealed.content)?.payload ?: return null
        val file = payload.f
        return when {
            payload.g != null -> MessageType.LOCATION
            file == null -> MessageType.TEXT
            file.mime == "image/gif" -> MessageType.GIF
            file.mime.startsWith("image/") -> MessageType.IMAGE
            file.mime.startsWith("video/") -> MessageType.VIDEO
            else -> MessageType.FILE
        }
    }

    /** An encrypted message in one line, as the chat list and quotes show it; null if this phone can't open it. */
    private fun words(conversationId: String, sealed: NodeSealedDto): String? {
        val payload = e2ee.open(conversationId, sealed.senderId, sealed.content)?.payload ?: return null
        if (payload.g != null) return "Location"
        val file = payload.f ?: return payload.t
        return when {
            file.mime == "image/gif" -> "GIF"
            file.mime.startsWith("image/") -> "Photo"
            file.mime.startsWith("video/") -> "Video"
            else -> file.name
        }
    }

    private fun NodeMessageDto.domain(): ChatMessage {
        chatOf[id] = conversationId
        val message = plain()
        if (isDeleted || !content.startsWith(E2eeCrypto.PREFIX)) return message
        sealedIds.add(id)
        val opened = e2ee.open(conversationId, sender.id, content)
            ?: return message.copy(
                content = "This message can't be read on this phone",
                type = MessageType.TEXT,
                attachmentUrl = null,
                fileName = null
            )
        opened.payload.g?.let { return message.copy(content = "", latitude = it.lat, longitude = it.lon, speed = it.s) }
        val file = opened.payload.f ?: return message.copy(content = opened.payload.t)
        E2eeFiles.remember(id, file)
        return message.copy(
            content = opened.payload.t,
            type = when {
                file.mime == "image/gif" -> MessageType.GIF
                file.mime.startsWith("image/") -> MessageType.IMAGE
                file.mime.startsWith("video/") -> MessageType.VIDEO
                else -> MessageType.FILE
            },
            fileName = file.name, mimeType = file.mime, fileSize = file.size, width = file.w, height = file.h,
        )
    }

    private fun NodeMessageDto.plain(): ChatMessage {
        val from = sender.toLegacy().toDomain()
        return ChatMessage(
            id = id,
            conversationId = conversationId,
            senderUsername = from.username,
            senderAvatarUrl = from.avatarUrl,
            content = if (isDeleted) "This message was deleted" else content,
            attachmentUrl = absoluteUrl(fileUrl),
            isRead = isRead,
            isDeleted = isDeleted,
            createdAt = createdAt,
            type = runCatching { MessageType.valueOf(type) }.getOrDefault(MessageType.TEXT),
            fileName = fileName,
            mimeType = mimeType,
            fileSize = fileSize ?: 0,
            width = width ?: 0,
            height = height ?: 0,
            latitude = latitude,
            longitude = longitude,
            liveUntil = liveUntil,
            liveEnded = liveEnded,
            speed = speed,
            locationAge = locationAge,
            locationUpdatedAt = locationUpdatedAt,
            edited = editedAt != null,
            forwarded = forwarded,
            forwardCount = forwardCount,
            replyTo = replyTo?.let {
                val kind = runCatching { MessageType.valueOf(it.type) }.getOrDefault(MessageType.TEXT)
                ReplyPreview(
                    it.id,
                    it.senderUsername,
                    linkWords.known(it.sealed?.let { sealed -> words(conversationId, sealed) } ?: it.text),
                    kind,
                    absoluteUrl(it.imageUrl))
            },
            reactions = reactions.map { Reaction(it.emoji, it.count, it.mine) },
        )
    }

    private companion object {
        fun countPart(hops: Int) = hops.toString().toRequestBody("text/plain".toMediaType())
        const val MAX_RESENDS = 50

        /** Chats saved in one go after reading the list. */
        const val SYNC_CHATS = 30
        const val MAX_FILE_BYTES = 50L * 1024 * 1024

        /** Encrypted files are held in memory whole, so they are capped lower. */
        const val MAX_ENCRYPTED_FILE_BYTES = 25L * 1024 * 1024
    }
}
