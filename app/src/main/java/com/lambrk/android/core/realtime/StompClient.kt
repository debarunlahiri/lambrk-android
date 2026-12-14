package com.lambrk.android.core.realtime

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Minimal STOMP 1.2 client over an OkHttp WebSocket — enough for Lambrk's
 * Spring broker (CONNECT / SUBSCRIBE / UNSUBSCRIBE / SEND / MESSAGE).
 */
class StompClient(
    private val client: OkHttpClient,
    private val url: String,
    private val connectHeaders: Map<String, String>,
    private val onConnected: () -> Unit,
    private val onDisconnected: (Throwable?) -> Unit,
) {
    private var socket: WebSocket? = null
    private val ids = AtomicInteger(0)
    private val handlers = ConcurrentHashMap<String, (String) -> Unit>()
    private val destinations = ConcurrentHashMap<String, String>()

    @Volatile
    var isConnected: Boolean = false
        private set

    fun connect() {
        socket = client.newWebSocket(Request.Builder().url(url).build(), Listener())
    }

    fun disconnect() {
        runCatching { sendFrame("DISCONNECT", emptyMap(), "") }
        socket?.close(1000, "bye")
        socket = null
        isConnected = false
        handlers.clear()
        destinations.clear()
    }

    /** Returns a subscription id usable with [unsubscribe]. */
    fun subscribe(destination: String, handler: (String) -> Unit): String {
        val id = "sub-${ids.incrementAndGet()}"
        handlers[id] = handler
        destinations[id] = destination
        if (isConnected) sendFrame("SUBSCRIBE", mapOf("id" to id, "destination" to destination), "")
        return id
    }

    fun unsubscribe(id: String) {
        handlers.remove(id)
        destinations.remove(id)
        if (isConnected) sendFrame("UNSUBSCRIBE", mapOf("id" to id), "")
    }

    fun send(destination: String, body: String, contentType: String = "application/json") {
        if (!isConnected) return
        sendFrame("SEND", mapOf("destination" to destination, "content-type" to contentType), body)
    }

    private fun sendFrame(command: String, headers: Map<String, String>, body: String) {
        val sb = StringBuilder(command).append('\n')
        headers.forEach { (k, v) -> sb.append(k).append(':').append(v).append('\n') }
        sb.append('\n').append(body).append('\u0000')
        socket?.send(sb.toString())
    }

    private inner class Listener : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            val headers = linkedMapOf(
                "accept-version" to "1.2,1.1",
                "heart-beat" to "0,0",
            )
            headers.putAll(connectHeaders)
            sendFrame("CONNECT", headers, "")
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            text.split('\u0000').filter { it.isNotBlank() }.forEach { handleFrame(it.trimStart('\n', '\r')) }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            isConnected = false
            onDisconnected(null)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            isConnected = false
            onDisconnected(t)
        }
    }

    private fun handleFrame(frame: String) {
        val headerEnd = frame.indexOf("\n\n")
        val head = if (headerEnd >= 0) frame.substring(0, headerEnd) else frame
        val body = if (headerEnd >= 0) frame.substring(headerEnd + 2) else ""
        val lines = head.lines()
        val command = lines.firstOrNull()?.trim().orEmpty()
        val headers = lines.drop(1).mapNotNull { line ->
            val i = line.indexOf(':')
            if (i <= 0) null else line.substring(0, i) to line.substring(i + 1)
        }.toMap()

        when (command) {
            "CONNECTED" -> {
                isConnected = true
                // (Re)subscribe everything registered before the connection was ready.
                destinations.forEach { (id, dest) -> sendFrame("SUBSCRIBE", mapOf("id" to id, "destination" to dest), "") }
                onConnected()
            }
            "MESSAGE" -> headers["subscription"]?.let { handlers[it]?.invoke(body) }
            "ERROR" -> onDisconnected(IllegalStateException(headers["message"] ?: body))
        }
    }
}
