package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class DeviceCategory(val displayName: String) {
    ANDROID_PHONE("Android Phone"),
    ANDROID_TABLET("Android Tablet"),
    ANDROID_TV("Android TV"),
    WINDOWS_PC("Windows PC"),
    LINUX_PC("Linux PC"),
    MACOS_PC("macOS"),
    SMART_TV("Smart TV"),
    WEB_BROWSER("Web Browser"),
    OTHER("Compatible Device")
}

@Serializable
enum class TransportType(val displayName: String) {
    WIFI_WS("Wi-Fi LAN (WS)"),
    WIFI_WSS("Wi-Fi Secure (WSS)"),
    INTERNET_RELAY("Internet Relay"),
    BLUETOOTH_CLASSIC("Bluetooth Classic"),
    BLUETOOTH_BLE("Bluetooth BLE"),
    BLUETOOTH_HID("Bluetooth HID"),
    SMART_TV_SSDP("Smart TV API/SSDP")
}

@Serializable
enum class ThemeMode(val displayName: String) {
    DARK("Obsidian Dark"),
    LIGHT("Studio Light"),
    SYSTEM("Follow System")
}

@Serializable
enum class KeyboardLayoutPreset(val displayName: String) {
    STANDARD_QWERTY("Full PC QWERTY"),
    COMPACT_SHORTCUTS("Shortcut Deck"),
    NUMPAD_ONLY("Numeric Pad"),
    DEVELOPER_TERMINAL("Developer / CLI"),
    MEDIA_DECK("Presentation & Media")
}

@Serializable
enum class SessionStatus {
    CONNECTING,
    AUTHENTICATING,
    PENDING_APPROVAL,
    CONNECTED,
    RECONNECTING,
    DISCONNECTED
}

@Serializable
data class PairingPayload(
    val deviceId: String,
    val deviceName: String,
    val category: DeviceCategory = DeviceCategory.OTHER,
    val lanIp: String = "",
    val wsPort: Int = 47891,
    val httpPort: Int = 47892,
    val pin: String = "",
    val relayUrl: String = "",
    val roomId: String = "",
    val tlsFingerprint: String = "",
    val supportsEncryption: Boolean = true
)

data class DiscoveredDevice(
    val id: String,
    val name: String,
    val category: DeviceCategory,
    val host: String,
    val port: Int,
    val httpPort: Int = 47892,
    val transport: TransportType,
    val supportsEncryption: Boolean = true,
    val supportsInputProtocol: Boolean = true,
    val osNotes: String = "",
    val batteryPercent: Int? = null,
    val isSaved: Boolean = false,
    val lastSeenMs: Long = System.currentTimeMillis(),
    val bluetoothAddress: String? = null
)

data class ConnectedSession(
    val sessionId: String,
    val deviceId: String,
    val deviceName: String,
    val category: DeviceCategory,
    val host: String,
    val port: Int,
    val transport: TransportType,
    val isEncrypted: Boolean,
    val status: SessionStatus,
    val latencyMs: Long = 0L,
    val remoteBatteryPercent: Int? = null,
    val remoteCharging: Boolean = false,
    val connectedAtMs: Long = System.currentTimeMillis(),
    val isSelectedForBroadcast: Boolean = true,
    val pin: String = "",
    val relayRoomId: String = "",
    val autoReconnect: Boolean = true,
    val lastError: String? = null
)

data class IncomingController(
    val clientId: String,
    val deviceId: String,
    val deviceName: String,
    val category: DeviceCategory,
    val transport: TransportType,
    val remoteAddress: String,
    val isAuthenticated: Boolean,
    val isPendingApproval: Boolean,
    val connectedAtMs: Long = System.currentTimeMillis()
)

data class PendingClipboardRequest(
    val id: String,
    val fromDeviceName: String,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)

data class DiagnosticEntry(
    val id: Long = System.nanoTime(),
    val timestampMs: Long = System.currentTimeMillis(),
    val direction: String, // TX, RX, SYS, ERR
    val transport: String,
    val summary: String,
    val detail: String = ""
)

@Serializable
data class WirePacket(
    val type: String,
    val senderId: String = "",
    val senderName: String = "",
    val senderCategory: String = DeviceCategory.ANDROID_PHONE.name,
    val timestamp: Long = System.currentTimeMillis(),
    val nonce: String = "",
    val hmac: String = "",
    val keyCode: String = "",
    val keyAction: String = "TAP", // DOWN, UP, TAP
    val modifiers: List<String> = emptyList(),
    val dx: Float = 0f,
    val dy: Float = 0f,
    val button: String = "", // LEFT, RIGHT, MIDDLE
    val scrollX: Float = 0f,
    val scrollY: Float = 0f,
    val text: String = "",
    val tvAction: String = "",
    val encryptedData: String = "",
    val iv: String = "",
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val roomId: String = "",
    val targetId: String = "",
    val payloadJson: String = "",
    val error: String = ""
)

data class BluetoothDeviceUi(
    val name: String,
    val address: String,
    val isBonded: Boolean,
    val isBle: Boolean,
    val rssi: Int? = null
)

data class ReceiverServiceState(
    val isRunning: Boolean = false,
    val localIp: String = "0.0.0.0",
    val wifiSsid: String = "Not connected",
    val wsPort: Int = 47891,
    val httpPort: Int = 47892,
    val pin: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val tlsFingerprint: String = "",
    val nsdRegistered: Boolean = false,
    val bluetoothListening: Boolean = false,
    val relayConnected: Boolean = false,
    val relayRoomId: String = "",
    val incomingControllers: List<IncomingController> = emptyList(),
    val pendingClipboard: PendingClipboardRequest? = null,
    val lastInjectedEvent: String = "Waiting for input..."
)
