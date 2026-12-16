package com.example.network

import android.content.Context
import android.util.Base64
import com.example.crypto.JeelCrypto
import com.example.model.DeviceCategory
import com.example.model.IncomingController
import com.example.model.TransportType
import com.example.model.WirePacket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class JeelWebSocketServer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onControllersChanged: (List<IncomingController>) -> Unit,
    private val onPacketReceived: (clientId: String, deviceName: String, packet: WirePacket) -> Unit,
    private val onLog: (direction: String, summary: String, detail: String) -> Unit
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private var wsServerSocket: ServerSocket? = null
    private var httpServerSocket: ServerSocket? = null
    private var wsAcceptJob: Job? = null
    private var httpAcceptJob: Job? = null

    private var receiverPin: String = "000000"
    private var receiverId: String = ""
    private var receiverName: String = "Android Receiver"
    private var requireEncryption: Boolean = true
    private var autoApprovePin: Boolean = false

    private val clients = ConcurrentHashMap<String, ClientSession>()
    private val approvedDeviceIds = ConcurrentHashMap.newKeySet<String>()

    private inner class ClientSession(
        val clientId: String,
        val socket: Socket,
        val out: OutputStream,
        var deviceId: String = "",
        var deviceName: String = "Unknown Controller",
        var category: DeviceCategory = DeviceCategory.OTHER,
        var authenticated: Boolean = false,
        var pendingApproval: Boolean = false,
        val connectedAtMs: Long = System.currentTimeMillis()
    ) {
        val writeLock = Any()
        fun sendPacket(packet: WirePacket, encrypt: Boolean = false) {
            val outgoing = if (encrypt && receiverPin.isNotBlank()) {
                JeelCrypto.encryptPacket(packet, receiverPin)
            } else {
                packet
            }
            val text = json.encodeToString(WirePacket.serializer(), outgoing)
            sendWebSocketTextFrame(text)
        }

        fun sendWebSocketTextFrame(text: String) {
            val payload = text.toByteArray(Charsets.UTF_8)
            synchronized(writeLock) {
                runCatching {
                    val header = ByteArrayOutputStream()
                    header.write(0x81) // FIN + text opcode
                    when {
                        payload.size <= 125 -> header.write(payload.size)
                        payload.size <= 65535 -> {
                            header.write(126)
                            header.write((payload.size shr 8) and 0xFF)
                            header.write(payload.size and 0xFF)
                        }
                        else -> {
                            header.write(127)
                            val len = payload.size.toLong()
                            for (i in 7 downTo 0) {
                                header.write(((len shr (i * 8)) and 0xFF).toInt())
                            }
                        }
                    }
                    out.write(header.toByteArray())
                    out.write(payload)
                    out.flush()
                }
            }
        }

        fun sendPong(payload: ByteArray) {
            synchronized(writeLock) {
                runCatching {
                    out.write(0x8A)
                    out.write(payload.size.coerceAtMost(125))
                    if (payload.isNotEmpty()) {
                        out.write(payload, 0, payload.size.coerceAtMost(125))
                    }
                    out.flush()
                }
            }
        }
    }

    fun updateConfig(
        pin: String,
        deviceId: String,
        deviceName: String,
        requireEncryption: Boolean,
        autoApproveValidPin: Boolean = false
    ) {
        this.receiverPin = pin
        this.receiverId = deviceId
        this.receiverName = deviceName
        this.requireEncryption = requireEncryption
        this.autoApprovePin = autoApproveValidPin
    }

    fun start(wsPort: Int, httpPort: Int) {
        stop()
        wsAcceptJob = scope.launch(Dispatchers.IO) {
            runCatching {
                wsServerSocket = ServerSocket(wsPort)
                onLog("SYS", "WS Receiver listening", "Port $wsPort")
                while (isActive) {
                    val socket = wsServerSocket?.accept() ?: break
                    launch(Dispatchers.IO) { handleWebSocketClient(socket) }
                }
            }.onFailure { err ->
                if (isActive) onLog("ERR", "WS server error", err.message ?: "Unknown")
            }
        }

        httpAcceptJob = scope.launch(Dispatchers.IO) {
            runCatching {
                httpServerSocket = ServerSocket(httpPort)
                onLog("SYS", "Web Controller HTTP server active", "Port $httpPort")
                while (isActive) {
                    val socket = httpServerSocket?.accept() ?: break
                    launch(Dispatchers.IO) { handleHttpClient(socket) }
                }
            }.onFailure { err ->
                if (isActive) onLog("ERR", "HTTP server error", err.message ?: "Unknown")
            }
        }
    }

    fun stop() {
        clients.values.forEach { session ->
            runCatching {
                session.sendPacket(
                    WirePacket(type = "DISCONNECT", senderId = receiverId, senderName = receiverName, text = "Receiver stopped")
                )
                session.socket.close()
            }
        }
        clients.clear()
        emitControllers()
        runCatching { wsServerSocket?.close() }
        runCatching { httpServerSocket?.close() }
        wsServerSocket = null
        httpServerSocket = null
        wsAcceptJob?.cancel()
        httpAcceptJob?.cancel()
    }

    fun approveClient(clientId: String) {
        val session = clients[clientId] ?: return
        session.authenticated = true
        session.pendingApproval = false
        if (session.deviceId.isNotBlank()) {
            approvedDeviceIds.add(session.deviceId)
        }
        val telemetry = NetworkUtils.getTelemetry(context)
        session.sendPacket(
            WirePacket(
                type = "AUTH_OK",
                senderId = receiverId,
                senderName = receiverName,
                senderCategory = DeviceCategory.ANDROID_PHONE.name,
                batteryPercent = telemetry.batteryPercent,
                isCharging = telemetry.isCharging,
                text = "Approved by receiver"
            ),
            encrypt = false
        )
        onLog("SYS", "Controller approved", "${session.deviceName} (${session.socket.inetAddress.hostAddress})")
        emitControllers()
    }

    fun rejectOrDisconnectClient(clientId: String) {
        val session = clients.remove(clientId) ?: return
        runCatching {
            session.sendPacket(
                WirePacket(
                    type = "AUTH_REJECTED",
                    senderId = receiverId,
                    senderName = receiverName,
                    error = "Disconnected or denied by receiver host"
                )
            )
            session.socket.close()
        }
        onLog("SYS", "Controller disconnected", session.deviceName)
        emitControllers()
    }

    fun disconnectAll() {
        clients.keys.toList().forEach { rejectOrDisconnectClient(it) }
    }

    fun sendClipboardToAll(text: String) {
        val pkt = WirePacket(
            type = "CLIPBOARD_DATA",
            senderId = receiverId,
            senderName = receiverName,
            text = text
        )
        clients.values.filter { it.authenticated }.forEach {
            it.sendPacket(pkt, encrypt = requireEncryption)
        }
    }

    private fun emitControllers() {
        val list = clients.values.map {
            IncomingController(
                clientId = it.clientId,
                deviceId = it.deviceId.ifBlank { it.clientId },
                deviceName = it.deviceName,
                category = it.category,
                transport = TransportType.WIFI_WS,
                remoteAddress = it.socket.inetAddress?.hostAddress ?: "unknown",
                isAuthenticated = it.authenticated,
                isPendingApproval = it.pendingApproval,
                connectedAtMs = it.connectedAtMs
            )
        }
        onControllersChanged(list)
    }

    private fun handleWebSocketClient(socket: Socket) {
        val clientId = UUID.randomUUID().toString().take(8)
        try {
            socket.tcpNoDelay = true
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream())
            val headers = readHttpHeaders(input) ?: run {
                socket.close()
                return
            }
            val wsKey = headers["sec-websocket-key"]
            if (wsKey.isNullOrBlank()) {
                val body = "JEEL Wireless WebSocket Endpoint. Connect using WebSocket protocol."
                val resp = "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
                output.write(resp.toByteArray())
                output.flush()
                socket.close()
                return
            }

            val acceptKey = computeWebSocketAccept(wsKey)
            val handshake = buildString {
                append("HTTP/1.1 101 Switching Protocols\r\n")
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Accept: $acceptKey\r\n\r\n")
            }
            output.write(handshake.toByteArray(Charsets.US_ASCII))
            output.flush()

            val session = ClientSession(clientId = clientId, socket = socket, out = output)
            clients[clientId] = session
            emitControllers()

            while (true) {
                val frame = readWebSocketFrame(input) ?: break
                when (frame.opcode) {
                    0x8 -> break // Close
                    0x9 -> session.sendPong(frame.payload) // Ping
                    0xA -> Unit // Pong
                    0x1 -> { // Text
                        val rawText = String(frame.payload, Charsets.UTF_8)
                        processIncomingMessage(session, rawText)
                    }
                }
            }
        } catch (_: Exception) {
            // Connection closed
        } finally {
            clients.remove(clientId)
            runCatching { socket.close() }
            emitControllers()
        }
    }

    private fun processIncomingMessage(session: ClientSession, rawText: String) {
        val envelope = runCatching { json.decodeFromString(WirePacket.serializer(), rawText) }.getOrNull() ?: return
        val packet = if (envelope.type == "ENCRYPTED") {
            JeelCrypto.decryptPacket(envelope, receiverPin) ?: run {
                onLog("ERR", "Decrypt failed from ${session.deviceName}", "PIN mismatch or tampered frame")
                session.sendPacket(WirePacket(type = "AUTH_REJECTED", error = "Decryption failed — verify pairing PIN"))
                return
            }
        } else {
            envelope
        }

        when (packet.type) {
            "AUTH_HELLO" -> {
                session.deviceId = packet.senderId.ifBlank { session.clientId }
                session.deviceName = packet.senderName.ifBlank { "Controller ${session.clientId}" }
                session.category = DeviceCategory.entries.firstOrNull { it.name == packet.senderCategory }
                    ?: DeviceCategory.OTHER

                val validHmac = JeelCrypto.verifyAuthHmac(
                    pin = receiverPin,
                    nonce = packet.nonce,
                    senderId = packet.senderId,
                    timestamp = packet.timestamp,
                    candidateHmac = packet.hmac
                )

                if (!validHmac) {
                    onLog("ERR", "Auth rejected (${session.deviceName})", "Invalid PIN HMAC")
                    session.sendPacket(
                        WirePacket(
                            type = "AUTH_REJECTED",
                            senderId = receiverId,
                            senderName = receiverName,
                            error = "Invalid pairing PIN"
                        )
                    )
                    return
                }

                if (autoApprovePin || approvedDeviceIds.contains(session.deviceId)) {
                    approveClient(session.clientId)
                } else {
                    session.pendingApproval = true
                    session.authenticated = false
                    session.sendPacket(
                        WirePacket(
                            type = "PAIR_PENDING",
                            senderId = receiverId,
                            senderName = receiverName,
                            text = "Waiting for host approval on $receiverName"
                        )
                    )
                    onLog("SYS", "Pairing approval requested", "${session.deviceName} (${session.category.displayName})")
                    emitControllers()
                }
            }
            "PING" -> {
                val telemetry = NetworkUtils.getTelemetry(context)
                session.sendPacket(
                    WirePacket(
                        type = "PONG",
                        senderId = receiverId,
                        senderName = receiverName,
                        timestamp = packet.timestamp,
                        batteryPercent = telemetry.batteryPercent,
                        isCharging = telemetry.isCharging
                    ),
                    encrypt = session.authenticated && requireEncryption
                )
            }
            "DISCONNECT" -> {
                rejectOrDisconnectClient(session.clientId)
            }
            else -> {
                if (!session.authenticated) {
                    session.sendPacket(WirePacket(type = "AUTH_REJECTED", error = "Not authenticated"))
                    return
                }
                onLog("RX", "${packet.type} from ${session.deviceName}", packet.keyCode.ifBlank { packet.tvAction.ifBlank { packet.text.take(40) } })
                onPacketReceived(session.clientId, session.deviceName, packet)
            }
        }
    }

    private fun handleHttpClient(socket: Socket) {
        try {
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream())
            val requestLineAndHeaders = readHttpRequestLineAndHeaders(input) ?: run {
                socket.close()
                return
            }
            val requestPath = requestLineAndHeaders.first.split(" ").getOrNull(1)?.substringBefore("?") ?: "/"
            val assetPath = when (requestPath) {
                "/", "/index.html" -> "web_controller/index.html"
                "/style.css" -> "web_controller/style.css"
                "/app.js" -> "web_controller/app.js"
                else -> null
            }

            if (assetPath != null) {
                val bytes = runCatching { context.assets.open(assetPath).use { it.readBytes() } }.getOrNull()
                if (bytes != null) {
                    val mime = when {
                        assetPath.endsWith(".html") -> "text/html; charset=utf-8"
                        assetPath.endsWith(".css") -> "text/css; charset=utf-8"
                        assetPath.endsWith(".js") -> "application/javascript; charset=utf-8"
                        else -> "application/octet-stream"
                    }
                    val headers = "HTTP/1.1 200 OK\r\nContent-Type: $mime\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                    output.write(headers.toByteArray(Charsets.US_ASCII))
                    output.write(bytes)
                    output.flush()
                } else {
                    write404(output)
                }
            } else {
                write404(output)
            }
        } catch (_: Exception) {
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun write404(output: OutputStream) {
        val body = "404 Not Found"
        val resp = "HTTP/1.1 404 Not Found\r\nContent-Length: ${body.length}\r\nConnection: close\r\n\r\n$body"
        output.write(resp.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private fun readHttpHeaders(input: InputStream): Map<String, String>? {
        return readHttpRequestLineAndHeaders(input)?.second
    }

    private fun readHttpRequestLineAndHeaders(input: InputStream): Pair<String, Map<String, String>>? {
        val lines = mutableListOf<String>()
        val current = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) return null
            if (b == '\n'.code) {
                val lineBytes = current.toByteArray()
                current.reset()
                val line = String(lineBytes, Charsets.US_ASCII).trimEnd('\r')
                if (line.isEmpty()) break
                lines.add(line)
                if (lines.size > 64) break
            } else {
                current.write(b)
            }
            prev = b
        }
        if (lines.isEmpty()) return null
        val reqLine = lines.first()
        val map = mutableMapOf<String, String>()
        for (i in 1 until lines.size) {
            val idx = lines[i].indexOf(':')
            if (idx > 0) {
                map[lines[i].substring(0, idx).trim().lowercase()] = lines[i].substring(idx + 1).trim()
            }
        }
        return reqLine to map
    }

    private fun computeWebSocketAccept(key: String): String {
        val sha1 = MessageDigest.getInstance("SHA-1")
            .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(sha1, Base64.NO_WRAP)
    }

    private data class WsFrame(val opcode: Int, val payload: ByteArray)

    private fun readWebSocketFrame(input: InputStream): WsFrame? {
        val b1 = input.read()
        if (b1 == -1) return null
        val b2 = input.read()
        if (b2 == -1) return null
        val opcode = b1 and 0x0F
        val masked = (b2 and 0x80) != 0
        var length = (b2 and 0x7F).toLong()
        if (length == 126L) {
            val hi = input.read()
            val lo = input.read()
            if (hi == -1 || lo == -1) throw EOFException()
            length = ((hi shl 8) or lo).toLong()
        } else if (length == 127L) {
            var acc = 0L
            repeat(8) {
                val next = input.read()
                if (next == -1) throw EOFException()
                acc = (acc shl 8) or next.toLong()
            }
            length = acc
        }
        if (length > 4 * 1024 * 1024) throw IllegalStateException("Frame too large")
        val mask = ByteArray(4)
        if (masked) {
            readFully(input, mask)
        }
        val payload = ByteArray(length.toInt())
        readFully(input, payload)
        if (masked) {
            for (i in payload.indices) {
                payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
            }
        }
        return WsFrame(opcode, payload)
    }

    private fun readFully(input: InputStream, buffer: ByteArray) {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read == -1) throw EOFException()
            offset += read
        }
    }
}
