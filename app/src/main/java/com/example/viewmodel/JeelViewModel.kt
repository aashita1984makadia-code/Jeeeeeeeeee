package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.bluetooth.JeelBluetoothManager
import com.example.crypto.JeelCrypto
import com.example.data.AppPreferences
import com.example.data.ConnectionHistoryEntity
import com.example.data.CustomLayoutEntity
import com.example.data.CustomShortcutEntity
import com.example.data.JeelDatabase
import com.example.data.JeelRepository
import com.example.data.JeelSettings
import com.example.data.PairedDeviceEntity
import com.example.model.ConnectedSession
import com.example.model.DeviceCategory
import com.example.model.DiagnosticEntry
import com.example.model.DiscoveredDevice
import com.example.model.KeyboardLayoutPreset
import com.example.model.PairingPayload
import com.example.model.PendingClipboardRequest
import com.example.model.ReceiverServiceState
import com.example.model.ThemeMode
import com.example.model.TransportType
import com.example.model.WirePacket
import com.example.network.DeviceTelemetry
import com.example.network.JeelControllerTransportManager
import com.example.network.JeelDiscoveryManager
import com.example.network.NetworkUtils
import com.example.service.JeelInputBridge
import com.example.service.JeelReceiverService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

class JeelViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val database = JeelDatabase.getInstance(appContext)
    private val repository = JeelRepository(database.jeelDao())
    val preferences = AppPreferences(appContext)

    private val _controllerLogs = MutableStateFlow<List<DiagnosticEntry>>(emptyList())

    val diagnosticsLogs: StateFlow<List<DiagnosticEntry>> = combine(
        _controllerLogs,
        JeelReceiverService.logs
    ) { ctrl, recv ->
        (ctrl + recv).sortedByDescending { it.timestampMs }.take(150)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun addLog(direction: String, transport: String, summary: String, detail: String = "") {
        val entry = DiagnosticEntry(
            direction = direction,
            transport = transport,
            summary = summary,
            detail = detail
        )
        _controllerLogs.value = (listOf(entry) + _controllerLogs.value).take(120)
    }

    val bluetoothManager = JeelBluetoothManager(
        context = appContext,
        scope = viewModelScope,
        onLog = { d, s, det -> addLog(d, "Bluetooth", s, det) },
        onIncomingPacket = { source, pkt ->
            JeelInputBridge.handleIncomingPacket(appContext, source, pkt, settings.value.clipboardConsentRequired)
        }
    )

    val discoveryManager = JeelDiscoveryManager(
        context = appContext,
        scope = viewModelScope,
        onLog = { d, s, det -> addLog(d, "Discovery", s, det) }
    )

    private val _incomingControllerClipboard = MutableStateFlow<PendingClipboardRequest?>(null)
    val pendingClipboard: StateFlow<PendingClipboardRequest?> = combine(
        _incomingControllerClipboard,
        JeelInputBridge.pendingClipboard
    ) { ctrlClip, recvClip ->
        ctrlClip ?: recvClip
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val transportManager = JeelControllerTransportManager(
        context = appContext,
        scope = viewModelScope,
        repository = repository,
        bluetoothManager = bluetoothManager,
        onClipboardReceived = { fromDevice, text ->
            if (settings.value.clipboardConsentRequired) {
                _incomingControllerClipboard.value = PendingClipboardRequest(
                    id = UUID.randomUUID().toString().take(8),
                    fromDeviceName = fromDevice,
                    text = text
                )
            } else {
                JeelInputBridge.writeClipboardDirect(appContext, text)
                showBanner("Clipboard synced from $fromDevice")
            }
        },
        onLog = { d, s, det -> addLog(d, "Transport", s, det) }
    )

    val settings: StateFlow<JeelSettings> = preferences.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        JeelSettings(
            deviceId = "jeel-init",
            deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
            receiverPin = "482910",
            receiverWsPort = 47891,
            receiverHttpPort = 47892,
            relayUrl = "wss://relay.jeelwireless.local:8443",
            relayRoomId = "JEEL-ROOM",
            themeMode = ThemeMode.DARK,
            mouseSensitivity = 1.6f,
            scrollSpeed = 1.2f,
            naturalScroll = false,
            tapToClick = true,
            encryptionEnabled = true,
            autoReconnect = true,
            clipboardConsentRequired = true,
            nsdDiscoveryEnabled = true,
            udpDiscoveryEnabled = true,
            bluetoothAutoAdvertise = false,
            selectedKeyboardPreset = KeyboardLayoutPreset.STANDARD_QWERTY
        )
    )

    private val _telemetry = MutableStateFlow(NetworkUtils.getTelemetry(appContext))
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = discoveryManager.discoveredDevices
    val isDiscovering: StateFlow<Boolean> = discoveryManager.isScanning
    val sessions: StateFlow<List<ConnectedSession>> = transportManager.sessions
    val activeSessionId: StateFlow<String?> = transportManager.activeSessionId
    val broadcastMode: StateFlow<Boolean> = transportManager.broadcastMode
    val receiverState: StateFlow<ReceiverServiceState> = JeelReceiverService.serviceState

    val pairedDevices: StateFlow<List<PairedDeviceEntity>> = repository.pairedDevices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val history: StateFlow<List<ConnectionHistoryEntity>> = repository.connectionHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val shortcuts: StateFlow<List<CustomShortcutEntity>> = repository.customShortcuts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val customLayouts: StateFlow<List<CustomLayoutEntity>> = repository.customLayouts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _accessibilityEnabled = MutableStateFlow(false)
    val accessibilityEnabled: StateFlow<Boolean> = _accessibilityEnabled.asStateFlow()

    private val _imeEnabled = MutableStateFlow(false)
    val imeEnabled: StateFlow<Boolean> = _imeEnabled.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _diagnosticProbeResult = MutableStateFlow<String?>(null)
    val diagnosticProbeResult: StateFlow<String?> = _diagnosticProbeResult.asStateFlow()

    init {
        viewModelScope.launch {
            preferences.ensureInitialized()
            repository.seedDefaultShortcutsIfEmpty()
            settings.collect { s ->
                transportManager.updateIdentity(s.deviceId, s.deviceName)
            }
        }
        viewModelScope.launch {
            while (isActive) {
                _telemetry.value = NetworkUtils.getTelemetry(appContext)
                refreshSystemPermissions()
                bluetoothManager.refreshState()
                delay(4000)
            }
        }
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun refreshSystemPermissions() {
        _accessibilityEnabled.value = JeelInputBridge.isAccessibilityEnabledInSystem(appContext)
        _imeEnabled.value = JeelInputBridge.isImeEnabledInSystem(appContext)
    }

    // --- Discovery & Connections ---
    fun startDiscovery() {
        val s = settings.value
        discoveryManager.startDiscovery(
            enableNsd = s.nsdDiscoveryEnabled,
            enableUdp = s.udpDiscoveryEnabled,
            enableSmartTvSsdp = true
        )
    }

    fun stopDiscovery() = discoveryManager.stopDiscovery()

    fun connectToDiscovered(device: DiscoveredDevice, pin: String) {
        if (!device.supportsInputProtocol) {
            showBanner(device.osNotes)
            return
        }
        val s = settings.value
        transportManager.connectWebSocket(
            deviceId = device.id,
            deviceName = device.name,
            category = device.category,
            host = device.host,
            port = device.port,
            pin = pin,
            transport = device.transport,
            encryptionEnabled = s.encryptionEnabled,
            autoReconnect = s.autoReconnect
        )
    }

    fun connectManual(
        name: String,
        category: DeviceCategory,
        host: String,
        port: Int,
        pin: String,
        useWss: Boolean
    ) {
        val s = settings.value
        transportManager.connectWebSocket(
            deviceId = "manual-${host.trim()}:$port",
            deviceName = name.ifBlank { host.trim() },
            category = category,
            host = host.trim(),
            port = port,
            pin = pin.trim(),
            transport = if (useWss) TransportType.WIFI_WSS else TransportType.WIFI_WS,
            encryptionEnabled = s.encryptionEnabled,
            autoReconnect = s.autoReconnect
        )
        showBanner("Connecting to ${host.trim()}:$port")
    }

    fun connectRelay(
        targetName: String,
        category: DeviceCategory,
        relayUrl: String,
        roomId: String,
        pin: String
    ) {
        val s = settings.value
        transportManager.connectWebSocket(
            deviceId = "relay-${roomId.trim()}",
            deviceName = targetName.ifBlank { "Relay $roomId" },
            category = category,
            host = relayUrl.trim(),
            port = 443,
            pin = pin.trim(),
            transport = TransportType.INTERNET_RELAY,
            relayRoomId = roomId.trim(),
            encryptionEnabled = s.encryptionEnabled,
            autoReconnect = s.autoReconnect
        )
        showBanner("Joining Internet Relay room $roomId")
    }

    fun connectFromQr(rawQr: String): Boolean {
        val payload = JeelCrypto.parsePairingPayload(rawQr) ?: return false
        val s = settings.value
        if (payload.lanIp.isNotBlank()) {
            transportManager.connectWebSocket(
                deviceId = payload.deviceId,
                deviceName = payload.deviceName,
                category = payload.category,
                host = payload.lanIp,
                port = payload.wsPort,
                pin = payload.pin,
                transport = TransportType.WIFI_WS,
                encryptionEnabled = payload.supportsEncryption && s.encryptionEnabled,
                autoReconnect = s.autoReconnect
            )
            showBanner("Paired via QR with ${payload.deviceName}")
            return true
        } else if (payload.relayUrl.isNotBlank() && payload.roomId.isNotBlank()) {
            connectRelay(payload.deviceName, payload.category, payload.relayUrl, payload.roomId, payload.pin)
            return true
        }
        return false
    }

    fun reconnectSaved(entity: PairedDeviceEntity) {
        val transport = TransportType.entries.firstOrNull { it.name == entity.transport } ?: TransportType.WIFI_WS
        val category = DeviceCategory.entries.firstOrNull { it.name == entity.category } ?: DeviceCategory.OTHER
        if (transport == TransportType.BLUETOOTH_CLASSIC && entity.bluetoothAddress.isNotBlank()) {
            transportManager.connectBluetoothSession(entity.name, entity.bluetoothAddress)
        } else {
            transportManager.connectWebSocket(
                deviceId = entity.deviceId,
                deviceName = entity.name,
                category = category,
                host = entity.host,
                port = entity.port,
                pin = entity.pin,
                transport = transport,
                relayRoomId = entity.relayRoomId,
                encryptionEnabled = settings.value.encryptionEnabled,
                autoReconnect = entity.autoReconnect
            )
        }
    }

    fun disconnectSession(sessionId: String) = transportManager.disconnectSession(sessionId)
    fun setActiveSession(sessionId: String) = transportManager.setActiveSession(sessionId)
    fun toggleBroadcastMode(enabled: Boolean) = transportManager.toggleBroadcastMode(enabled)
    fun toggleSessionBroadcast(sessionId: String) = transportManager.toggleSessionBroadcastSelection(sessionId)

    // --- Input Commands ---
    fun sendKey(keyCode: String, modifiers: List<String> = emptyList(), action: String = "TAP") {
        transportManager.sendControlPacket(
            WirePacket(type = "KEY_EVENT", keyCode = keyCode, keyAction = action, modifiers = modifiers)
        )
    }

    fun sendText(text: String) {
        if (text.isEmpty()) return
        transportManager.sendControlPacket(WirePacket(type = "TEXT_INPUT", text = text))
    }

    fun sendShortcut(modifiers: List<String>, keyCode: String) {
        transportManager.sendControlPacket(
            WirePacket(type = "SHORTCUT", modifiers = modifiers, keyCode = keyCode)
        )
    }

    fun sendMouseMove(dx: Float, dy: Float) {
        val sens = settings.value.mouseSensitivity
        transportManager.sendControlPacket(
            WirePacket(type = "MOUSE_MOVE", dx = dx * sens, dy = dy * sens)
        )
    }

    fun sendMouseClick(button: String, doubleClick: Boolean = false) {
        transportManager.sendControlPacket(
            WirePacket(type = "MOUSE_CLICK", button = button, keyAction = if (doubleClick) "DOUBLE" else "TAP")
        )
    }

    fun sendMouseScroll(scrollX: Float, scrollY: Float) {
        val speed = settings.value.scrollSpeed
        val dir = if (settings.value.naturalScroll) -1f else 1f
        transportManager.sendControlPacket(
            WirePacket(type = "MOUSE_SCROLL", scrollX = scrollX * speed, scrollY = scrollY * speed * dir)
        )
    }

    fun sendMouseDrag(dx: Float, dy: Float) {
        val sens = settings.value.mouseSensitivity
        transportManager.sendControlPacket(
            WirePacket(type = "MOUSE_DRAG", dx = dx * sens, dy = dy * sens)
        )
    }

    fun sendTvRemote(action: String) {
        transportManager.sendControlPacket(
            WirePacket(type = "TV_REMOTE", tvAction = action)
        )
    }

    fun sendClipboardToTarget(customText: String? = null) {
        val text = customText ?: JeelInputBridge.readClipboardDirect(appContext)
        if (text.isBlank()) {
            showBanner("Clipboard is empty")
            return
        }
        transportManager.sendControlPacket(WirePacket(type = "CLIPBOARD_SET", text = text))
        showBanner("Clipboard sent (${text.length} chars)")
    }

    fun acceptPendingClipboard() {
        val ctrl = _incomingControllerClipboard.value
        if (ctrl != null) {
            JeelInputBridge.writeClipboardDirect(appContext, ctrl.text)
            _incomingControllerClipboard.value = null
            showBanner("Copied clipboard from ${ctrl.fromDeviceName}")
        } else {
            JeelInputBridge.approvePendingClipboard(appContext)
        }
    }

    fun dismissPendingClipboard() {
        _incomingControllerClipboard.value = null
        JeelInputBridge.dismissPendingClipboard()
    }

    // --- Receiver Mode ---
    fun buildMyPairingPayload(): PairingPayload {
        val s = settings.value
        val t = telemetry.value
        val isTv = appContext.packageManager.hasSystemFeature("android.software.leanback")
        return PairingPayload(
            deviceId = s.deviceId,
            deviceName = s.deviceName,
            category = if (isTv) DeviceCategory.ANDROID_TV else DeviceCategory.ANDROID_PHONE,
            lanIp = t.localIp,
            wsPort = s.receiverWsPort,
            httpPort = s.receiverHttpPort,
            pin = s.receiverPin,
            relayUrl = s.relayUrl,
            roomId = s.relayRoomId,
            tlsFingerprint = JeelCrypto.sha256Hex("${s.deviceId}:${s.receiverPin}").take(16).uppercase(),
            supportsEncryption = s.encryptionEnabled
        )
    }

    fun startReceiverService() {
        val intent = Intent(appContext, JeelReceiverService::class.java).apply {
            action = JeelReceiverService.ACTION_START
        }
        ContextCompat.startForegroundService(appContext, intent)
    }

    fun stopReceiverService() {
        val intent = Intent(appContext, JeelReceiverService::class.java).apply {
            action = JeelReceiverService.ACTION_STOP
        }
        appContext.startService(intent)
    }

    fun connectReceiverToRelay() {
        val s = settings.value
        JeelReceiverService.activeInstance?.connectReceiverToRelay(s.relayUrl, s.relayRoomId)
            ?: showBanner("Start Receiver Mode first")
    }

    fun approveIncomingController(clientId: String) {
        JeelReceiverService.activeInstance?.approveController(clientId)
    }

    fun rejectIncomingController(clientId: String) {
        JeelReceiverService.activeInstance?.rejectController(clientId)
    }

    fun disconnectAllIncoming() {
        JeelReceiverService.activeInstance?.disconnectAllControllers()
    }

    fun pushReceiverClipboard() {
        JeelReceiverService.activeInstance?.pushClipboardToControllers()
        showBanner("Pushed clipboard to authenticated controllers")
    }

    fun regeneratePin() {
        viewModelScope.launch {
            val newPin = preferences.regeneratePin()
            showBanner("New Pairing PIN: $newPin")
            if (receiverState.value.isRunning) {
                startReceiverService()
            }
        }
    }

    // --- Diagnostics & Settings ---
    fun runDiagnosticProbe(host: String, port: Int) {
        viewModelScope.launch {
            _diagnosticProbeResult.value = "Probing $host:$port..."
            val res = NetworkUtils.probeTcpLatency(host.trim(), port)
            _diagnosticProbeResult.value = res.fold(
                onSuccess = { ms ->
                    addLog("SYS", "Diagnostics", "TCP Probe OK: $host:$port", "${ms}ms RTT")
                    "Reachable in ${ms}ms ($host:$port)"
                },
                onFailure = { err ->
                    addLog("ERR", "Diagnostics", "TCP Probe failed: $host:$port", err.message ?: "Timeout")
                    "Unreachable: ${err.message ?: "Timeout"}"
                }
            )
        }
    }

    fun clearDiagnostics() {
        _controllerLogs.value = emptyList()
    }

    fun updateDeviceName(name: String) = viewModelScope.launch { preferences.updateDeviceName(name) }
    fun updatePorts(wsPort: Int, httpPort: Int) = viewModelScope.launch { preferences.updatePorts(wsPort, httpPort) }
    fun updateRelay(url: String, roomId: String) = viewModelScope.launch { preferences.updateRelay(url, roomId) }
    fun updateThemeMode(mode: ThemeMode) = viewModelScope.launch { preferences.updateThemeMode(mode) }
    fun updateMouseSettings(sens: Float, scroll: Float, natural: Boolean, tapClick: Boolean) =
        viewModelScope.launch { preferences.updateMouseSettings(sens, scroll, natural, tapClick) }
    fun updateNetworkToggles(enc: Boolean, autoRec: Boolean, clipConsent: Boolean, nsd: Boolean, udp: Boolean) =
        viewModelScope.launch { preferences.updateNetworkToggles(enc, autoRec, clipConsent, nsd, udp) }
    fun updateKeyboardPreset(preset: KeyboardLayoutPreset) =
        viewModelScope.launch { preferences.updateKeyboardPreset(preset) }

    fun addShortcut(label: String, modifiersCsv: String, keyCode: String, desc: String) =
        viewModelScope.launch { repository.addShortcut(label, modifiersCsv, keyCode, desc) }
    fun deleteShortcut(id: Long) = viewModelScope.launch { repository.deleteShortcut(id) }
    fun addCustomLayout(name: String, keysCsv: String) =
        viewModelScope.launch { repository.addCustomLayout(name, keysCsv) }
    fun deleteCustomLayout(id: Long) = viewModelScope.launch { repository.deleteCustomLayout(id) }
    fun removePairedDevice(deviceId: String) = viewModelScope.launch { repository.removePairedDevice(deviceId) }
    fun toggleSavedAutoReconnect(deviceId: String, enabled: Boolean) =
        viewModelScope.launch { repository.setAutoReconnect(deviceId, enabled) }
    fun clearHistory() = viewModelScope.launch { repository.clearHistory() }

    override fun onCleared() {
        discoveryManager.stopDiscovery()
        bluetoothManager.cleanup()
        transportManager.cleanup()
        super.onCleared()
    }
}
