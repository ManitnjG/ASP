package com.example.core.protocol

import com.example.core.model.FreefallEvent
import com.example.core.security.EndpointSecurityValidator
import com.example.core.security.UrlValidationResult
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class BridgeConnectionState(val label: String) {
    LOCAL_ONLY("Local Bus Only"),
    CONNECTING("Connecting…"),
    CONNECTED("Connected"),
    DISCONNECTED("Disconnected"),
    ERROR("Error")
}

class FreefallEventBus {
    private val _events = MutableSharedFlow<FreefallEvent>(replay = 20, extraBufferCapacity = 64)
    val events: SharedFlow<FreefallEvent> = _events.asSharedFlow()

    private val _recentEvents = MutableStateFlow<List<FreefallEvent>>(emptyList())
    val recentEvents: StateFlow<List<FreefallEvent>> = _recentEvents.asStateFlow()

    private val _bridgeState = MutableStateFlow(BridgeConnectionState.LOCAL_ONLY)
    val bridgeState: StateFlow<BridgeConnectionState> = _bridgeState.asStateFlow()

    private val _lastBridgeMessage = MutableStateFlow("In-process Freefall protocol active.")
    val lastBridgeMessage: StateFlow<String> = _lastBridgeMessage.asStateFlow()

    private var webSocket: WebSocket? = null
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .build()

    fun emit(type: String, payload: String) {
        val event = FreefallEvent(type = type, payload = payload)
        _events.tryEmit(event)
        _recentEvents.value = (listOf(event) + _recentEvents.value).take(40)

        val ws = webSocket
        if (ws != null && _bridgeState.value == BridgeConnectionState.CONNECTED) {
            val envelope = JSONObject()
                .put("type", event.type)
                .put("payload", event.payload)
                .put("timestamp_ms", event.timestampMs)
                .toString()
            ws.send(envelope)
        }
    }

    fun connectBridge(rawUrl: String, allowLocalHttp: Boolean = true) {
        disconnectBridge()
        val trimmed = rawUrl.trim()
        val normalizedHttpCheck = trimmed
            .replaceFirst("wss://", "https://", ignoreCase = true)
            .replaceFirst("ws://", "http://", ignoreCase = true)
        when (val result = EndpointSecurityValidator.validateBaseUrl(normalizedHttpCheck, allowLocalHttp)) {
            is UrlValidationResult.Invalid -> {
                _bridgeState.value = BridgeConnectionState.ERROR
                _lastBridgeMessage.value = result.reason
                return
            }
            is UrlValidationResult.Valid -> {
                if (!trimmed.startsWith("ws://", true) && !trimmed.startsWith("wss://", true)) {
                    _bridgeState.value = BridgeConnectionState.ERROR
                    _lastBridgeMessage.value = "WebSocket bridge URL must start with ws:// or wss://."
                    return
                }
            }
        }

        _bridgeState.value = BridgeConnectionState.CONNECTING
        _lastBridgeMessage.value = "Connecting to $trimmed…"
        val request = Request.Builder().url(trimmed).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _bridgeState.value = BridgeConnectionState.CONNECTED
                _lastBridgeMessage.value = "Connected to Freefall WebSocket bridge."
                emit("bridge.connected", trimmed)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val parsedType = runCatching { JSONObject(text).optString("type", "bridge.message") }
                    .getOrDefault("bridge.message")
                val event = FreefallEvent(type = parsedType, payload = text.take(400))
                _events.tryEmit(event)
                _recentEvents.value = (listOf(event) + _recentEvents.value).take(40)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                _bridgeState.value = BridgeConnectionState.DISCONNECTED
                _lastBridgeMessage.value = reason.ifBlank { "Bridge closed ($code)." }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _bridgeState.value = BridgeConnectionState.ERROR
                _lastBridgeMessage.value = t.localizedMessage ?: "WebSocket connection failed."
            }
        })
    }

    fun disconnectBridge() {
        webSocket?.close(1000, "Client disconnect")
        webSocket = null
        _bridgeState.value = BridgeConnectionState.LOCAL_ONLY
        _lastBridgeMessage.value = "In-process Freefall protocol active."
    }

    fun serializeEvent(event: FreefallEvent): String =
        JSONObject()
            .put("type", event.type)
            .put("payload", event.payload)
            .put("timestamp_ms", event.timestampMs)
            .toString()
}
