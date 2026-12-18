package com.lambrk.android.data.repository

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
) : MessageRepository {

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
        val list = api.conversations().require().conversations.map { it.domain() }
        inbox.value = owner to list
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
        api.direct(NodeDirectRequest(username)).require().conversation.domain()
    }

    override suspend fun conversation(conversationId: String) = safeCall {
        api.conversation(conversationId).require().conversation.domain()
    }

    override suspend fun createGroup(usernames: List<String>, title: String?, communityId: String?) = safeCall {
        api.group(NodeGroupRequest(usernames, title, communityId)).require().conversation.domain()
    }

    override suspend fun leaveGroup(conversationId: String) = safeCall {
        api.leave(conversationId)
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
        pager.load("messages:$conversationId", page, { cursor ->
            api.messages(conversationId, cursor).require().let { Triple(it.messages, it.nextCursor, it.hasMore) }
        }) { it.domain() }
    }

    override suspend fun latest(conversationId: String) = safeCall {
        val page = api.messages(conversationId).require()
        val me = session.currentUser?.id
        ChatUpdate(page.messages.map { it.domain() }, page.typing, page.members.filter { it.id != me }.map { it.person() }, page.members.filter { it.isAdmin }.map { it.id }.toSet(), page.members.readAt(), page.members.deliveredAt())
    }

    override suspend fun setTyping(conversationId: String, typing: Boolean) {
        safeCall { api.typing(conversationId, NodeTypingRequest(typing)) }
    }

    override suspend fun send(conversationId: String, content: String, replyToId: String?) = safeCall {
        api.send(conversationId, NodeSendMessageRequest(content, replyToId)).require().message.domain()
    }

    override suspend fun edit(messageId: String, content: String) = safeCall {
        api.edit(messageId, NodeEditRequest(content))
        Unit
    }

    override suspend fun hide(messageId: String) = safeCall {
        api.hide(messageId)
        Unit
    }

    override suspend fun react(messageId: String, emoji: String?) = safeCall {
        api.react(messageId, NodeReactRequest(emoji))
        Unit
    }

    override suspend fun forward(messageId: String, conversationIds: List<String>) = safeCall {
        api.forward(messageId, NodeForwardRequest(conversationIds))
        Unit
    }

    override suspend fun sendFile(conversationId: String, uri: Uri, onProgress: (Float) -> Unit) = safeCall {
        val total = uploader.size(uri)
        if (total > MAX_FILE_BYTES) throw AppException("That file is too big. Pick one under 50 MB.")
        var sent = 0L
        val part = uploader.part("file", uri) { n ->
            sent += n
            if (total > 0) onProgress((sent.toFloat() / total).coerceIn(0f, 1f))
        }
        api.sendFile(conversationId, part).require().message.domain()
    }

    override suspend fun sendLocation(conversationId: String, latitude: Double, longitude: Double, liveMinutes: Int?) = safeCall {
        api.sendLocation(conversationId, NodeLocationRequest(latitude, longitude, liveMinutes)).require().message.domain()
    }

    override suspend fun moveLiveLocation(messageId: String, latitude: Double, longitude: Double) = safeCall {
        api.moveLocation(messageId, NodeLocationRequest(latitude, longitude))
        Unit
    }

    override suspend fun stopLiveLocation(messageId: String) = safeCall {
        api.stopLive(messageId)
        Unit
    }

    override suspend fun download(message: ChatMessage) = safeCall {
        val url = message.attachmentUrl ?: throw AppException("There is nothing to open")
        withContext(Dispatchers.IO) {
            val name = (message.fileName ?: "file").replace(Regex("[/\\\\]"), "_").takeLast(100).trimStart('.').ifBlank { "file" }
            val target = File(context.cacheDir, "chat/${message.id.filter { it.isLetterOrDigit() || it == '-' }}/$name")
            if (target.length() > 0) return@withContext target
            target.parentFile?.mkdirs()
            // Written beside the target first, so a broken download is never mistaken for the file.
            val partial = File(target.parentFile, "$name.part")
            client.newCall(Request.Builder().url(url).build()).execute().use { res ->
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

    override suspend fun reportChat(conversationId: String, reason: String) = safeCall {
        api.report(conversationId, NodeChatReportRequest(reason))
        Unit
    }

    override suspend fun setMuted(conversationId: String, muted: Boolean, hours: Int?) = safeCall {
        api.mute(conversationId, NodeMuteRequest(muted, hours))
        Unit
    }

    override suspend fun clearHistory(conversationId: String) = safeCall {
        api.clear(conversationId)
        Unit
    }

    override suspend fun markRead(conversationId: String) {
        safeCall { api.markRead(conversationId) }
    }

    override suspend fun delete(messageId: String) = safeCall {
        api.delete(messageId)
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
        return Conversation(id, name, isGroup, others, lastMessage, lastMessageAt, unreadCount, lastMessageMine, muted,
            iconUrl = absoluteUrl(iconUrl), adminIds = members.filter { it.isAdmin }.map { it.id }.toSet(), createdById = createdById,
            mutedUntil = mutedUntil,
            joinRequests = joinRequests,
            community = community?.let { CommunityRef(it.id, it.name) },
            creatorVote = creatorVote?.let { CreatorVote(it.count, it.needed, it.mine) },
            readAt = members.readAt(),
            deliveredAt = members.deliveredAt(),
        )
    }

    private fun NodeMessageDto.domain(): ChatMessage {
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
            locationUpdatedAt = locationUpdatedAt,
            edited = editedAt != null,
            forwarded = forwarded,
            replyTo = replyTo?.let {
                val kind = runCatching { MessageType.valueOf(it.type) }.getOrDefault(MessageType.TEXT)
                ReplyPreview(it.id, it.senderUsername, it.text, kind, absoluteUrl(it.imageUrl))
            },
            reactions = reactions.map { Reaction(it.emoji, it.count, it.mine) },
        )
    }

    private companion object {
        const val MAX_FILE_BYTES = 50L * 1024 * 1024
    }
}
