package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.bluetooth.JeelBluetoothManager
import com.example.crypto.JeelCrypto
import com.example.data.AppPreferences
import com.example.model.DeviceCategory
import com.example.model.DiagnosticEntry
import com.example.model.IncomingController
import com.example.model.ReceiverServiceState
import com.example.model.WirePacket
import com.example.network.JeelDiscoveryManager
import com.example.network.JeelWebSocketServer
import com.example.network.NetworkUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

class JeelReceiverService : Service() {

    companion object {
        private const val CHANNEL_ID = "jeel_receiver_channel"
        private const val NOTIFICATION_ID = 4789
        const val ACTION_START = "com.example.action.START_RECEIVER"
        const val ACTION_STOP = "com.example.action.STOP_RECEIVER"

        private val _serviceState = MutableStateFlow(ReceiverServiceState())
        val serviceState: StateFlow<ReceiverServiceState> = _serviceState.asStateFlow()

        private val _logs = MutableStateFlow<List<DiagnosticEntry>>(emptyList())
        val logs: StateFlow<List<DiagnosticEntry>> = _logs.asStateFlow()

        var activeInstance: JeelReceiverService? = null
            private set

        fun appendLog(direction: String, transport: String, summary: String, detail: String = "") {
            val entry = DiagnosticEntry(
                direction = direction,
                transport = transport,
                summary = summary,
                detail = detail
            )
            _logs.value = (listOf(entry) + _logs.value).take(120)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var prefs: AppPreferences
    private lateinit var wsServer: JeelWebSocketServer
    private lateinit var discoveryManager: JeelDiscoveryManager
    private lateinit var bluetoothManager: JeelBluetoothManager
    private var relaySocket: WebSocket? = null
    private var telemetryJob: Job? = null
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var clipboardConsentRequired = true
    private var currentPin = ""

    inner class LocalBinder : Binder() {
        fun getService(): JeelReceiverService = this@JeelReceiverService
    }

    private val binder = LocalBinder()

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        prefs = AppPreferences(applicationContext)
        createNotificationChannel()

        wsServer = JeelWebSocketServer(
            context = applicationContext,
            scope = scope,
            onControllersChanged = { controllers ->
                _serviceState.value = _serviceState.value.copy(incomingControllers = controllers)
            },
            onPacketReceived = { _, fromName, packet ->
                scope.launch(Dispatchers.Main) {
                    JeelInputBridge.handleIncomingPacket(
                        context = applicationContext,
                        fromDevice = fromName,
                        packet = packet,
                        clipboardConsentRequired = clipboardConsentRequired
                    )
                    _serviceState.value = _serviceState.value.copy(
                        lastInjectedEvent = JeelInputBridge.lastInjectedEvent.value,
                        pendingClipboard = JeelInputBridge.pendingClipboard.value
                    )
                }
            },
            onLog = { dir, sum, det -> appendLog(dir, "ReceiverWS", sum, det) }
        )

        discoveryManager = JeelDiscoveryManager(
            context = applicationContext,
            scope = scope,
            onLog = { dir, sum, det -> appendLog(dir, "Discovery", sum, det) }
        )

        bluetoothManager = JeelBluetoothManager(
            context = applicationContext,
            scope = scope,
            onLog = { dir, sum, det -> appendLog(dir, "Bluetooth", sum, det) },
            onIncomingPacket = { sourceName, packet ->
                scope.launch(Dispatchers.Main) {
                    JeelInputBridge.handleIncomingPacket(
                        context = applicationContext,
                        fromDevice = sourceName,
                        packet = packet,
                        clipboardConsentRequired = clipboardConsentRequired
                    )
                }
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopReceiver()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                startForeground(NOTIFICATION_ID, buildNotification("Starting JEEL Receiver..."))
                scope.launch { startReceiverInternal() }
            }
        }
        return START_STICKY
    }

    private suspend fun startReceiverInternal() {
        prefs.ensureInitialized()
        val settings = prefs.settingsFlow.first()
        clipboardConsentRequired = settings.clipboardConsentRequired
        currentPin = settings.receiverPin

        val isTv = packageManager.hasSystemFeature("android.software.leanback")
        val category = if (isTv) DeviceCategory.ANDROID_TV else DeviceCategory.ANDROID_PHONE
        val telemetry = NetworkUtils.getTelemetry(applicationContext)

        wsServer.updateConfig(
            pin = settings.receiverPin,
            deviceId = settings.deviceId,
            deviceName = settings.deviceName,
            requireEncryption = settings.encryptionEnabled
        )
        wsServer.start(settings.receiverWsPort, settings.receiverHttpPort)

        discoveryManager.registerReceiverService(
            deviceId = settings.deviceId,
            deviceName = settings.deviceName,
            category = category,
            wsPort = settings.receiverWsPort,
            httpPort = settings.receiverHttpPort
        ) { registered ->
            _serviceState.value = _serviceState.value.copy(nsdRegistered = registered)
        }

        if (bluetoothManager.hasBluetoothPermissions() && bluetoothManager.isEnabled.value) {
            bluetoothManager.startRfcommReceiverServer()
            bluetoothManager.startBleGattServer()
        }

        _serviceState.value = _serviceState.value.copy(
            isRunning = true,
            localIp = telemetry.localIp,
            wifiSsid = telemetry.wifiSsid,
            wsPort = settings.receiverWsPort,
            httpPort = settings.receiverHttpPort,
            pin = settings.receiverPin,
            deviceId = settings.deviceId,
            deviceName = settings.deviceName,
            tlsFingerprint = JeelCrypto.sha256Hex("${settings.deviceId}:${settings.receiverPin}").take(16).uppercase(),
            bluetoothListening = bluetoothManager.hasBluetoothPermissions() && bluetoothManager.isEnabled.value,
            relayRoomId = settings.relayRoomId
        )

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification("Listening on ${telemetry.localIp}:${settings.receiverWsPort} • PIN ${settings.receiverPin}"))

        telemetryJob?.cancel()
        telemetryJob = scope.launch {
            while (isActive) {
                delay(5000)
                val t = NetworkUtils.getTelemetry(applicationContext)
                _serviceState.value = _serviceState.value.copy(
                    localIp = t.localIp,
                    wifiSsid = t.wifiSsid,
                    lastInjectedEvent = JeelInputBridge.lastInjectedEvent.value,
                    pendingClipboard = JeelInputBridge.pendingClipboard.value
                )
            }
        }
    }

    fun connectReceiverToRelay(relayUrl: String, roomId: String) {
        relaySocket?.close(1000, "Restart")
        if (relayUrl.isBlank() || roomId.isBlank()) return
        val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()
        val req = Request.Builder().url(relayUrl).build()
        relaySocket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val state = _serviceState.value
                val join = WirePacket(
                    type = "RELAY_JOIN",
                    senderId = state.deviceId,
                    senderName = state.deviceName,
                    roomId = roomId
                )
                webSocket.send(json.encodeToString(WirePacket.serializer(), join))
                _serviceState.value = state.copy(relayConnected = true, relayRoomId = roomId)
                appendLog("SYS", "RelayReceiver", "Receiver joined Internet Relay room", "$relayUrl [$roomId]")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val env = runCatching { json.decodeFromString(WirePacket.serializer(), text) }.getOrNull() ?: return
                val pkt = if (env.type == "ENCRYPTED") JeelCrypto.decryptPacket(env, currentPin) ?: return else env
                if (pkt.type == "AUTH_HELLO") {
                    val ok = JeelCrypto.verifyAuthHmac(currentPin, pkt.nonce, pkt.senderId, pkt.timestamp, pkt.hmac)
                    val reply = if (ok) {
                        WirePacket(type = "AUTH_OK", senderId = _serviceState.value.deviceId, senderName = _serviceState.value.deviceName, roomId = roomId)
                    } else {
                        WirePacket(type = "AUTH_REJECTED", error = "Invalid PIN", roomId = roomId)
                    }
                    webSocket.send(json.encodeToString(WirePacket.serializer(), reply))
                } else if (pkt.type == "PING") {
                    val t = NetworkUtils.getTelemetry(applicationContext)
                    val pong = WirePacket(type = "PONG", timestamp = pkt.timestamp, batteryPercent = t.batteryPercent, isCharging = t.isCharging, roomId = roomId)
                    webSocket.send(json.encodeToString(WirePacket.serializer(), JeelCrypto.encryptPacket(pong, currentPin)))
                } else {
                    scope.launch(Dispatchers.Main) {
                        JeelInputBridge.handleIncomingPacket(applicationContext, pkt.senderName.ifBlank { "Relay Controller" }, pkt, clipboardConsentRequired)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _serviceState.value = _serviceState.value.copy(relayConnected = false)
                appendLog("ERR", "RelayReceiver", "Relay failed", t.message ?: "Error")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _serviceState.value = _serviceState.value.copy(relayConnected = false)
            }
        })
    }

    fun approveController(clientId: String) = wsServer.approveClient(clientId)
    fun rejectController(clientId: String) = wsServer.rejectOrDisconnectClient(clientId)
    fun disconnectAllControllers() = wsServer.disconnectAll()
    fun pushClipboardToControllers() {
        val text = JeelInputBridge.readClipboardDirect(applicationContext)
        if (text.isNotBlank()) wsServer.sendClipboardToAll(text)
    }

    private fun stopReceiver() {
        telemetryJob?.cancel()
        relaySocket?.close(1000, "Stopped")
        wsServer.stop()
        discoveryManager.unregisterReceiverService()
        bluetoothManager.stopRfcommReceiverServer()
        bluetoothManager.stopBleGattServer()
        _serviceState.value = _serviceState.value.copy(
            isRunning = false,
            nsdRegistered = false,
            bluetoothListening = false,
            relayConnected = false,
            incomingControllers = emptyList()
        )
    }

    override fun onDestroy() {
        activeInstance = null
        stopReceiver()
        scope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.receiver_notification_channel),
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(content: String): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pi = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.receiver_notification_title))
            .setContentText(content)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
    }
}
