package com.nasser.chat.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed class ServerEvent {
    data class NewMessage(val message: RemoteMessage) : ServerEvent()
    data class MessageAck(val clientMessageId: String, val message: RemoteMessage) : ServerEvent()
    data class MessageStatusUpdate(val chatId: String, val messageIds: List<String>, val status: String) : ServerEvent()
    data class MessageReactionUpdate(val chatId: String, val messageId: String, val reactionsSummary: String) : ServerEvent()
    data class MessageDeleted(val chatId: String, val messageId: String) : ServerEvent()
    data class Typing(val chatId: String, val userId: String, val userName: String, val isTyping: Boolean) : ServerEvent()
    data class Presence(val userId: String, val online: Boolean, val lastSeen: Long?) : ServerEvent()
    data class NewStatus(val status: RemoteStatus) : ServerEvent()
    data class IncomingCall(
        val callId: String,
        val callerId: String,
        val callerName: String,
        val callerAvatarColor: String,
        val callType: String,
    ) : ServerEvent()
    data class CallAccepted(val callId: String) : ServerEvent()
    data class CallRejected(val callId: String) : ServerEvent()
    data class CallEnded(val callId: String) : ServerEvent()
}

class ChatWebSocketClient(private val scope: CoroutineScope) {

    private val client = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var currentBaseUrl: String? = null
    private var currentToken: String? = null
    private var shouldStayConnected = false

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected

    private val _events = MutableSharedFlow<ServerEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<ServerEvent> = _events

    fun connect(baseUrl: String, token: String) {
        if (baseUrl.isBlank() || token.isBlank()) return
        currentBaseUrl = baseUrl.trim().removeSuffix("/")
        currentToken = token
        shouldStayConnected = true
        openSocket()
    }

    fun disconnect() {
        shouldStayConnected = false
        reconnectJob?.cancel()
        webSocket?.close(1000, "Client closed")
        webSocket = null
        _isConnected.value = false
    }

    private fun openSocket() {
        val base = currentBaseUrl ?: return
        val token = currentToken ?: return
        webSocket?.cancel()

        val wsUrl = when {
            base.startsWith("https://") -> "wss://${base.removePrefix("https://")}/ws?token=$token"
            base.startsWith("http://") -> "ws://${base.removePrefix("http://")}/ws?token=$token"
            else -> "ws://$base/ws?token=$token"
        }

        val request = Request.Builder().url(wsUrl).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _isConnected.value = true
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                parseAndEmit(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                _isConnected.value = false
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _isConnected.value = false
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _isConnected.value = false
                scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (!shouldStayConnected) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch(Dispatchers.IO) {
            delay(4000)
            if (shouldStayConnected && !_isConnected.value) {
                openSocket()
            }
        }
    }

    fun sendPayload(payload: JSONObject): Boolean {
        return webSocket?.send(payload.toString()) == true
    }

    private fun parseAndEmit(raw: String) {
        try {
            val json = JSONObject(raw)
            when (json.optString("type")) {
                "message:new" -> {
                    val msg = ChatApiClient.parseMessage(json.getJSONObject("message"))
                    _events.tryEmit(ServerEvent.NewMessage(msg))
                }
                "message:ack" -> {
                    val clientId = json.optString("clientMessageId")
                    val msg = ChatApiClient.parseMessage(json.getJSONObject("message"))
                    _events.tryEmit(ServerEvent.MessageAck(clientId, msg))
                }
                "message:status" -> {
                    val chatId = json.getString("chatId")
                    val arr = json.getJSONArray("messageIds")
                    val ids = List(arr.length()) { i -> arr.getString(i) }
                    val status = json.optString("status", "READ")
                    _events.tryEmit(ServerEvent.MessageStatusUpdate(chatId, ids, status))
                }
                "message:reaction" -> {
                    val chatId = json.getString("chatId")
                    val msgId = json.getString("messageId")
                    val reactionsObj = json.optJSONObject("reactions")
                    val summary = if (reactionsObj != null && reactionsObj.length() > 0) {
                        val counts = mutableMapOf<String, Int>()
                        val keys = reactionsObj.keys()
                        while (keys.hasNext()) {
                            val emoji = reactionsObj.optString(keys.next())
                            if (emoji.isNotBlank()) counts[emoji] = (counts[emoji] ?: 0) + 1
                        }
                        counts.entries.joinToString("  ") { "${it.key} ${it.value}" }
                    } else ""
                    _events.tryEmit(ServerEvent.MessageReactionUpdate(chatId, msgId, summary))
                }
                "message:deleted" -> {
                    _events.tryEmit(
                        ServerEvent.MessageDeleted(
                            chatId = json.getString("chatId"),
                            messageId = json.getString("messageId"),
                        )
                    )
                }
                "typing" -> {
                    _events.tryEmit(
                        ServerEvent.Typing(
                            chatId = json.getString("chatId"),
                            userId = json.getString("userId"),
                            userName = json.optString("userName", ""),
                            isTyping = json.optBoolean("isTyping", false),
                        )
                    )
                }
                "presence" -> {
                    _events.tryEmit(
                        ServerEvent.Presence(
                            userId = json.getString("userId"),
                            online = json.optBoolean("online", false),
                            lastSeen = if (json.isNull("lastSeen")) null else json.optLong("lastSeen"),
                        )
                    )
                }
                "status:new" -> {
                    val statusObj = json.getJSONObject("status")
                    _events.tryEmit(ServerEvent.NewStatus(ChatApiClient.parseStatus(statusObj, "")))
                }
                "call:incoming" -> {
                    _events.tryEmit(
                        ServerEvent.IncomingCall(
                            callId = json.getString("callId"),
                            callerId = json.getString("callerId"),
                            callerName = json.optString("callerName", "متصل"),
                            callerAvatarColor = json.optString("callerAvatarColor", "#9333EA"),
                            callType = json.optString("callType", "VOICE"),
                        )
                    )
                }
                "call:accepted" -> _events.tryEmit(ServerEvent.CallAccepted(json.getString("callId")))
                "call:rejected" -> _events.tryEmit(ServerEvent.CallRejected(json.getString("callId")))
                "call:ended" -> _events.tryEmit(ServerEvent.CallEnded(json.getString("callId")))
            }
        } catch (_: Exception) {
            // Ignore malformed socket frames
        }
    }
}
