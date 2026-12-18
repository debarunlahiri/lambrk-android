package com.lambrk.android.core.realtime

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.lambrk.android.core.config.AppConfig
import com.lambrk.android.core.datastore.SessionManager
import com.lambrk.android.core.network.api.MessageApi
import com.lambrk.android.core.network.api.NotificationApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** "Look again" nudge from the server: [type] is "chat" (something changed) or "typing", for conversation [conversationId]. */
data class RealtimeEvent(val type: String, val conversationId: String?)

/**
 * One WebSocket per signed-in session. The server sends no data over it, only nudges; screens answer a nudge
 * with their ordinary REST call. While the socket is down they fall back to polling (see [connected]).
 */
@Singleton
class RealtimeManager @Inject constructor(
    okHttpClient: OkHttpClient,
    private val sessionManager: SessionManager,
    private val notificationApi: NotificationApi,
    private val messageApi: MessageApi,
    private val json: Json,
) {
    // A socket idles for long stretches: no read timeout, and a ping of our own to notice a dead network.
    private val client = okHttpClient.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).pingInterval(25, TimeUnit.SECONDS).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var socket: WebSocket? = null
    private var reconnectJob: Job? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _unreadNotifications = MutableStateFlow(0)
    val unreadNotifications: StateFlow<Int> = _unreadNotifications.asStateFlow()

    private val _unreadMessages = MutableStateFlow(0)
    val unreadMessages: StateFlow<Int> = _unreadMessages.asStateFlow()

    private val _chatEvents = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 64)
    val chatEvents: SharedFlow<RealtimeEvent> = _chatEvents.asSharedFlow()

    /** Conversation currently open on screen — incoming messages there don't bump the badge. */
    @Volatile
    var activeConversationId: String? = null

    fun start() {
        // Safety net: check the counts now and then while the app is on screen, more often if the socket is down.
        scope.launch(Dispatchers.Main) {
            ProcessLifecycleOwner.get().lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Coming back to the app: the socket may have died in the background.
                if (sessionManager.session.value != null && !_connected.value) connect()
                while (true) {
                    if (sessionManager.session.value != null) refreshCounts()
                    delay(if (_connected.value) CONNECTED_POLL_MS else UNREAD_POLL_MS)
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

    @Synchronized
    private fun connect() {
        if (socket != null) return
        val token = sessionManager.accessToken ?: return
        val request = Request.Builder().url(AppConfig.wsUrl).header("Authorization", "Bearer $token").build()
        var self: WebSocket? = null
        self = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (socket === self) _connected.value = true
                // Anything that happened while we were not connected.
                refreshCounts()
                _chatEvents.tryEmit(RealtimeEvent("chat", null))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (socket !== self) return
                val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                val conversationId = obj["c"]?.jsonPrimitive?.contentOrNull
                when (obj["t"]?.jsonPrimitive?.contentOrNull) {
                    "chat" -> {
                        _chatEvents.tryEmit(RealtimeEvent("chat", conversationId))
                        // A message in a chat that is not open changes the badge; the open chat marks itself read.
                        if (conversationId != activeConversationId) refreshUnreadMessages()
                    }
                    "typing" -> _chatEvents.tryEmit(RealtimeEvent("typing", conversationId))
                    "notif" -> refreshCounts()
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = lost(self)
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = lost(self)
        })
        socket = self
    }

    private fun lost(which: WebSocket?) {
        // Ignore callbacks from a socket we already replaced or closed on purpose.
        if (socket !== which) return
        socket = null
        _connected.value = false
        scheduleReconnect()
    }

    private fun scheduleReconnect() {
        if (sessionManager.session.value == null) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(RECONNECT_MS)
            if (sessionManager.session.value != null) connect()
        }
    }

    private fun disconnect() {
        reconnectJob?.cancel()
        val old = socket
        socket = null
        old?.close(1000, "bye")
        _connected.value = false
    }

    private companion object {
        const val UNREAD_POLL_MS = 30_000L
        const val CONNECTED_POLL_MS = 120_000L
        const val RECONNECT_MS = 5_000L
    }
}
