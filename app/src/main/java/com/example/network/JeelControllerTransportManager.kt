package com.example.network

import android.content.Context
import com.example.bluetooth.JeelBluetoothManager
import com.example.crypto.JeelCrypto
import com.example.data.JeelRepository
import com.example.model.ConnectedSession
import com.example.model.DeviceCategory
import com.example.model.SessionStatus
import com.example.model.TransportType
import com.example.model.WirePacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class JeelControllerTransportManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repository: JeelRepository,
    private val bluetoothManager: JeelBluetoothManager,
    private val onClipboardReceived: (fromDevice: String, text: String) -> Unit,
    private val onLog: (direction: String, summary: String, detail: String) -> Unit
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val okHttpPlain = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    // Supports self-signed WSS LAN receivers when user opts into local WSS
    private val okHttpSelfSignedWss: OkHttpClient by lazy {
        val trustAll = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
        )
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, trustAll, SecureRandom())
        }
        OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, trustAll[0] as X509TrustManager)
            .hostnameVerifier { _, _ -> true }
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
    }

    private data class ActiveSocketHandle(
        val sessionId: String,
        var webSocket: WebSocket? = null,
        var pin: String = "",
        var encryptionEnabled: Boolean = true,
        var reconnectJob: Job? = null,
        var manualClosed: Boolean = false
    )

    private val sessionsMap = ConcurrentHashMap<String, ConnectedSession>()
    private val socketHandles = ConcurrentHashMap<String, ActiveSocketHandle>()

    private val _sessions = MutableStateFlow<List<ConnectedSession>>(emptyList())
    val sessions: StateFlow<List<ConnectedSession>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _broadcastMode = MutableStateFlow(false)
    val broadcastMode: StateFlow<Boolean> = _broadcastMode.asStateFlow()

    private var heartbeatJob: Job? = null
    private var localDeviceId: String = "android-ctrl"
    private var localDeviceName: String = "JEEL Android"

    init {
        startHeartbeatLoop()
    }

    fun updateIdentity(deviceId: String, deviceName: String) {
        localDeviceId = deviceId
        localDeviceName = deviceName
    }

    fun setActiveSession(sessionId: String) {
        if (sessionsMap.containsKey(sessionId)) {
            _activeSessionId.value = sessionId
        }
    }

    fun toggleBroadcastMode(enabled: Boolean) {
        _broadcastMode.value = enabled
    }

    fun toggleSessionBroadcastSelection(sessionId: String) {
        val current = sessionsMap[sessionId] ?: return
        sessionsMap[sessionId] = current.copy(isSelectedForBroadcast = !current.isSelectedForBroadcast)
        emitSessions()
    }

    fun connectWebSocket(
        deviceId: String,
        deviceName: String,
        category: DeviceCategory,
        host: String,
        port: Int,
        pin: String,
        transport: TransportType = TransportType.WIFI_WS,
        relayRoomId: String = "",
        encryptionEnabled: Boolean = true,
        autoReconnect: Boolean = true
    ) {
        val sessionId = "${transport.name}-$host:$port-$relayRoomId"
        socketHandles[sessionId]?.let {
            it.manualClosed = true
            it.reconnectJob?.cancel()
            it.webSocket?.close(1000, "Reconnecting")
        }

        val session = ConnectedSession(
            sessionId = sessionId,
            deviceId = deviceId.ifBlank { sessionId },
            deviceName = deviceName,
            category = category,
            host = host,
            port = port,
            transport = transport,
            isEncrypted = encryptionEnabled && pin.isNotBlank(),
            status = SessionStatus.CONNECTING,
            pin = pin,
            relayRoomId = relayRoomId,
            autoReconnect = autoReconnect
        )
        sessionsMap[sessionId] = session
        _activeSessionId.value = sessionId
        emitSessions()

        val handle = ActiveSocketHandle(
            sessionId = sessionId,
            pin = pin,
            encryptionEnabled = encryptionEnabled && pin.isNotBlank()
        )
        socketHandles[sessionId] = handle

        openWebSocketInternal(session, handle)
    }

    private fun openWebSocketInternal(session: ConnectedSession, handle: ActiveSocketHandle) {
        val url = when {
            session.transport == TransportType.INTERNET_RELAY -> {
                if (session.host.startsWith("ws://") || session.host.startsWith("wss://")) session.host
                else "wss://${session.host}:${session.port}"
            }
            session.transport == TransportType.WIFI_WSS -> "wss://${session.host}:${session.port}"
            else -> "ws://${session.host}:${session.port}"
        }

        onLog("SYS", "Connecting to ${session.deviceName}", url)
        val client = if (session.transport == TransportType.WIFI_WSS) okHttpSelfSignedWss else okHttpPlain
        val request = Request.Builder().url(url).build()

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                handle.webSocket = webSocket
                updateSession(session.sessionId) { it.copy(status = SessionStatus.AUTHENTICATING, lastError = null) }

                if (session.transport == TransportType.INTERNET_RELAY && session.relayRoomId.isNotBlank()) {
                    val joinPkt = WirePacket(
                        type = "RELAY_JOIN",
                        senderId = localDeviceId,
                        senderName = localDeviceName,
                        senderCategory = DeviceCategory.ANDROID_PHONE.name,
                        roomId = session.relayRoomId
                    )
                    webSocket.send(json.encodeToString(WirePacket.serializer(), joinPkt))
                }

                val nonce = JeelCrypto.generateNonce()
                val ts = System.currentTimeMillis()
                val hmac = JeelCrypto.computeAuthHmac(session.pin, nonce, localDeviceId, ts)
                val hello = WirePacket(
                    type = "AUTH_HELLO",
                    senderId = localDeviceId,
                    senderName = localDeviceName,
                    senderCategory = DeviceCategory.ANDROID_PHONE.name,
                    timestamp = ts,
                    nonce = nonce,
                    hmac = hmac,
                    roomId = session.relayRoomId
                )
                webSocket.send(json.encodeToString(WirePacket.serializer(), hello))
                onLog("TX", "AUTH_HELLO sent", "Target=${session.deviceName}")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val envelope = runCatching { json.decodeFromString(WirePacket.serializer(), text) }.getOrNull() ?: return
                val packet = if (envelope.type == "ENCRYPTED") {
                    JeelCrypto.decryptPacket(envelope, handle.pin) ?: return
                } else {
                    envelope
                }
                when (packet.type) {
                    "PAIR_PENDING" -> {
                        updateSession(session.sessionId) {
                            it.copy(status = SessionStatus.PENDING_APPROVAL, lastError = packet.text)
                        }
                        onLog("RX", "Pairing approval pending", packet.text)
                    }
                    "AUTH_OK" -> {
                        updateSession(session.sessionId) {
                            it.copy(
                                status = SessionStatus.CONNECTED,
                                remoteBatteryPercent = packet.batteryPercent,
                                remoteCharging = packet.isCharging,
                                lastError = null
                            )
                        }
                        onLog("RX", "Authenticated with ${session.deviceName}", "Encrypted=${handle.encryptionEnabled}")
                        scope.launch {
                            repository.savePairedDevice(
                                com.example.data.PairedDeviceEntity(
                                    deviceId = session.deviceId,
                                    name = session.deviceName,
                                    category = session.category.name,
                                    host = session.host,
                                    port = session.port,
                                    transport = session.transport.name,
                                    pin = session.pin,
                                    relayRoomId = session.relayRoomId,
                                    autoReconnect = session.autoReconnect,
                                    lastBatteryPercent = packet.batteryPercent
                                )
                            )
                            repository.recordHistory(
                                deviceId = session.deviceId,
                                deviceName = session.deviceName,
                                category = session.category.name,
                                transport = session.transport.displayName,
                                host = "${session.host}:${session.port}",
                                status = "CONNECTED",
                                detail = if (handle.encryptionEnabled) "AES-GCM Encrypted" else "Authenticated"
                            )
                        }
                    }
                    "AUTH_REJECTED" -> {
                        handle.manualClosed = true
                        updateSession(session.sessionId) {
                            it.copy(status = SessionStatus.DISCONNECTED, lastError = packet.error.ifBlank { "Rejected by host" })
                        }
                        onLog("ERR", "Auth rejected by ${session.deviceName}", packet.error)
                        webSocket.close(1008, "Rejected")
                    }
                    "PONG" -> {
                        val rtt = (System.currentTimeMillis() - packet.timestamp).coerceAtLeast(1L)
                        updateSession(session.sessionId) {
                            it.copy(
                                latencyMs = rtt,
                                remoteBatteryPercent = packet.batteryPercent ?: it.remoteBatteryPercent,
                                remoteCharging = packet.isCharging
                            )
                        }
                    }
                    "CLIPBOARD_DATA" -> {
                        if (packet.text.isNotBlank()) {
                            onClipboardReceived(session.deviceName, packet.text)
                            onLog("RX", "Clipboard received", "${packet.text.length} chars from ${session.deviceName}")
                        }
                    }
                    "DISCONNECT" -> {
                        handle.manualClosed = true
                        updateSession(session.sessionId) { it.copy(status = SessionStatus.DISCONNECTED, lastError = "Host disconnected") }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                onLog("ERR", "Connection lost (${session.deviceName})", t.message ?: "Socket failure")
                if (!handle.manualClosed && session.autoReconnect) {
                    scheduleReconnect(session, handle)
                } else {
                    updateSession(session.sessionId) {
                        it.copy(status = SessionStatus.DISCONNECTED, lastError = t.message ?: "Connection failed")
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!handle.manualClosed && session.autoReconnect && code != 1000 && code != 1008) {
                    scheduleReconnect(session, handle)
                } else {
                    updateSession(session.sessionId) { it.copy(status = SessionStatus.DISCONNECTED) }
                }
            }
        }
        client.newWebSocket(request, listener)
    }

    private fun scheduleReconnect(session: ConnectedSession, handle: ActiveSocketHandle) {
        if (handle.reconnectJob?.isActive == true) return
        updateSession(session.sessionId) { it.copy(status = SessionStatus.RECONNECTING) }
        handle.reconnectJob = scope.launch(Dispatchers.IO) {
            delay(2500)
            if (isActive && !handle.manualClosed) {
                onLog("SYS", "Auto-reconnecting", session.deviceName)
                openWebSocketInternal(session, handle)
            }
        }
    }

    fun connectBluetoothSession(name: String, address: String) {
        val sessionId = "BT-$address"
        val session = ConnectedSession(
            sessionId = sessionId,
            deviceId = address,
            deviceName = name,
            category = DeviceCategory.OTHER,
            host = address,
            port = 0,
            transport = TransportType.BLUETOOTH_CLASSIC,
            isEncrypted = true,
            status = SessionStatus.CONNECTING
        )
        sessionsMap[sessionId] = session
        _activeSessionId.value = sessionId
        emitSessions()

        bluetoothManager.connectRfcommClient(address) { ok, info ->
            updateSession(sessionId) {
                if (ok) it.copy(status = SessionStatus.CONNECTED, lastError = null)
                else it.copy(status = SessionStatus.DISCONNECTED, lastError = info)
            }
        }
    }

    fun disconnectSession(sessionId: String) {
        val session = sessionsMap[sessionId] ?: return
        if (session.transport == TransportType.BLUETOOTH_CLASSIC) {
            bluetoothManager.disconnectRfcommClient()
        } else {
            socketHandles[sessionId]?.let { handle ->
                handle.manualClosed = true
                handle.reconnectJob?.cancel()
                runCatching {
                    val bye = WirePacket(type = "DISCONNECT", senderId = localDeviceId, senderName = localDeviceName)
                    handle.webSocket?.send(json.encodeToString(WirePacket.serializer(), bye))
                    handle.webSocket?.close(1000, "User disconnected")
                }
            }
            socketHandles.remove(sessionId)
        }
        sessionsMap.remove(sessionId)
        if (_activeSessionId.value == sessionId) {
            _activeSessionId.value = sessionsMap.keys.firstOrNull()
        }
        emitSessions()
        onLog("SYS", "Disconnected", session.deviceName)
    }

    fun sendControlPacket(packet: WirePacket) {
        val enriched = packet.copy(
            senderId = localDeviceId,
            senderName = localDeviceName,
            senderCategory = DeviceCategory.ANDROID_PHONE.name,
            timestamp = System.currentTimeMillis()
        )
        // Always mirror to Bluetooth HID if host connected
        if (bluetoothManager.hidHostConnected.value != null) {
            when (packet.type) {
                "MOUSE_MOVE" -> bluetoothManager.sendHidMouseMove(packet.dx.toInt(), packet.dy.toInt())
                "MOUSE_CLICK" -> bluetoothManager.sendHidMouseMove(0, 0, leftDown = packet.button == "LEFT", rightDown = packet.button == "RIGHT").also {
                    bluetoothManager.sendHidMouseMove(0, 0, leftDown = false, rightDown = false)
                }
                "MOUSE_SCROLL" -> bluetoothManager.sendHidMouseMove(0, 0, wheel = packet.scrollY.toInt())
            }
        }

        val targets = if (_broadcastMode.value) {
            sessionsMap.values.filter { it.status == SessionStatus.CONNECTED && it.isSelectedForBroadcast }
        } else {
            val active = _activeSessionId.value?.let { sessionsMap[it] }
            if (active != null && active.status == SessionStatus.CONNECTED) listOf(active) else emptyList()
        }

        targets.forEach { target ->
            if (target.transport == TransportType.BLUETOOTH_CLASSIC) {
                bluetoothManager.sendPacketOverBluetooth(enriched)
            } else {
                val handle = socketHandles[target.sessionId] ?: return@forEach
                val withRoom = if (target.relayRoomId.isNotBlank()) enriched.copy(roomId = target.relayRoomId) else enriched
                val outgoing = if (handle.encryptionEnabled && handle.pin.isNotBlank()) {
                    JeelCrypto.encryptPacket(withRoom, handle.pin)
                } else {
                    withRoom
                }
                handle.webSocket?.send(json.encodeToString(WirePacket.serializer(), outgoing))
            }
        }
    }

    private fun startHeartbeatLoop() {
        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(4000)
                val ts = System.currentTimeMillis()
                sessionsMap.values.filter { it.status == SessionStatus.CONNECTED }.forEach { session ->
                    if (session.transport != TransportType.BLUETOOTH_CLASSIC) {
                        val handle = socketHandles[session.sessionId] ?: return@forEach
                        val ping = WirePacket(
                            type = "PING",
                            senderId = localDeviceId,
                            senderName = localDeviceName,
                            timestamp = ts,
                            roomId = session.relayRoomId
                        )
                        val outgoing = if (handle.encryptionEnabled && handle.pin.isNotBlank()) {
                            JeelCrypto.encryptPacket(ping, handle.pin)
                        } else ping
                        handle.webSocket?.send(json.encodeToString(WirePacket.serializer(), outgoing))
                    }
                }
            }
        }
    }

    private fun updateSession(sessionId: String, transform: (ConnectedSession) -> ConnectedSession) {
        sessionsMap[sessionId]?.let { current ->
            sessionsMap[sessionId] = transform(current)
            emitSessions()
        }
    }

    private fun emitSessions() {
        _sessions.value = sessionsMap.values.sortedBy { it.connectedAtMs }
    }

    fun cleanup() {
        heartbeatJob?.cancel()
        sessionsMap.keys.toList().forEach { disconnectSession(it) }
    }
}
