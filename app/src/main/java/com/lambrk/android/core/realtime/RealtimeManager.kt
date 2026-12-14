package com.lambrk.android.core.realtime

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lambrk.android.core.config.AppConfig
import com.lambrk.android.core.network.api.MessageApi
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.network.api.NotificationApi
import com.lambrk.android.core.network.dto.ChatEventDto
import com.lambrk.android.core.network.dto.SendMessageRequestDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mirrors the web app's WebSocketContext: one STOMP connection per signed-in session,
 * unread badges for notifications and messages, and a stream of chat events.
 */
@Singleton
class RealtimeManager @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val sessionManager: SessionManager,
    private val notificationApi: NotificationApi,
    private val messageApi: MessageApi,
    private val json: Json,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var stomp: StompClient? = null
    private var reconnectJob: Job? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _unreadNotifications = MutableStateFlow(0)
    val unreadNotifications: StateFlow<Int> = _unreadNotifications.asStateFlow()

    private val _unreadMessages = MutableStateFlow(0)
    val unreadMessages: StateFlow<Int> = _unreadMessages.asStateFlow()

    private val _chatEvents = MutableSharedFlow<ChatEventDto>(extraBufferCapacity = 64)
    val chatEvents: SharedFlow<ChatEventDto> = _chatEvents.asSharedFlow()

    /** Conversation currently open on screen — incoming messages there don't bump the badge. */
    @Volatile
    var activeConversationId: String? = null

    fun start() {
        // No socket yet: check for new messages while the app is on screen.
        scope.launch(Dispatchers.Main) {
            ProcessLifecycleOwner.get().lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    if (sessionManager.session.value != null) refreshCounts()
                    delay(UNREAD_POLL_MS)
                }
            }
        }
        scope.launch {
            sessionManager.session
                .distinctUntilChangedBy { it?.user?.id }
                .collect { session ->
                    disconnect()
                    if (session != null) {
                        refreshCounts()
                        connect()
                    } else {
                        _unreadMessages.value = 0
                        _unreadNotifications.value = 0
                    }
                }
        }
    }

    fun refreshUnreadMessages() {
        if (sessionManager.session.value == null) return
        scope.launch {
            runCatching { messageApi.unreadCount().data?.count }
                .onSuccess { count -> if (count != null) _unreadMessages.value = count }
        }
    }

    fun refreshCounts() {
        refreshUnreadMessages()
        scope.launch {
            runCatching { notificationApi.unreadCount().data?.count }
                .onSuccess { count -> if (count != null) _unreadNotifications.value = count }
        }
    }

    fun decrementNotifications(by: Int = 1) = _unreadNotifications.update { (it - by).coerceAtLeast(0) }
    fun clearNotifications() { _unreadNotifications.value = 0 }
    fun decrementMessages(by: Int) = _unreadMessages.update { (it - by).coerceAtLeast(0) }

    private fun connect() {
        val wsUrl = AppConfig.wsUrl ?: return // realtime not available on this backend
        val token = sessionManager.accessToken ?: return
        val me = sessionManager.currentUser?.username
        var self: StompClient? = null
        val client = StompClient(
            client = okHttpClient,
            url = wsUrl,
            connectHeaders = mapOf("Authorization" to "Bearer $token"),
            onConnected = {
                _connected.value = true
                self?.send("/app/connect", "")
                self?.send("/app/subscribe/notifications", "")
            },
            onDisconnected = {
                // Ignore callbacks from a client we already replaced or closed on purpose.
                if (stomp === self) {
                    _connected.value = false
                    scheduleReconnect()
                }
            },
        )
        self = client
        client.subscribe("/user/queue/notifications") { _unreadNotifications.update { it + 1 } }
        client.subscribe("/user/queue/notifications/unread-count") { body ->
            body.trim().toIntOrNull()?.let { _unreadNotifications.value = it }
        }
        client.subscribe("/user/queue/messages") { body ->
            val event = runCatching { json.decodeFromString(ChatEventDto.serializer(), body) }.getOrNull()
                ?: return@subscribe
            _chatEvents.tryEmit(event)
            if (event.eventType == "MESSAGE_SENT" && event.message != null &&
                event.actorUsername != me && event.conversationId != activeConversationId
            ) {
                _unreadMessages.update { it + 1 }
            }
        }
        stomp = client
        client.connect()
    }

    private fun scheduleReconnect() {
        if (sessionManager.session.value == null) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(5_000)
            if (sessionManager.session.value != null && stomp?.isConnected != true) {
                val old = stomp
                stomp = null
                old?.disconnect()
                connect()
            }
        }
    }

    private fun disconnect() {
        reconnectJob?.cancel()
        val old = stomp
        stomp = null
        old?.disconnect()
        _connected.value = false
    }

    /** Sends over the socket when connected; otherwise falls back to REST. */
    suspend fun sendChatMessage(recipientUsername: String, content: String): Boolean {
        val s = stomp
        if (s != null && s.isConnected) {
            val body = json.encodeToString(SendMessageRequestDto.serializer(), SendMessageRequestDto(recipientUsername, content))
            s.send("/app/chat.send", body)
            return true
        }
        return false
    }

    fun sendReadReceipt(messageId: String) = stomp?.send("/app/chat.read", messageId, "text/plain")
    fun sendTyping(conversationId: String) = stomp?.send("/app/chat.typing", conversationId, "text/plain")

    /** Usernames typing in [conversationId]. */
    fun typing(conversationId: String): Flow<String> = callbackFlow {
        val s = stomp
        if (s == null) {
            awaitClose { }
            return@callbackFlow
        }
        val id = s.subscribe("/topic/chat/typing/$conversationId") { body ->
            val name = runCatching {
                val obj = json.parseToJsonElement(body).jsonObject
                (obj["actorUsername"] ?: obj["username"])?.jsonPrimitive?.contentOrNull
            }.getOrNull() ?: body.trim('"')
            trySend(name)
        }
        awaitClose { s.unsubscribe(id) }
    }

    private companion object {
        const val UNREAD_POLL_MS = 30_000L
    }
}
