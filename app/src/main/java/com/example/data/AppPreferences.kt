package com.example.data

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.crypto.JeelCrypto
import com.example.model.KeyboardLayoutPreset
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.jeelDataStore: DataStore<Preferences> by preferencesDataStore(name = "jeel_prefs")

data class JeelSettings(
    val deviceId: String,
    val deviceName: String,
    val receiverPin: String,
    val receiverWsPort: Int,
    val receiverHttpPort: Int,
    val relayUrl: String,
    val relayRoomId: String,
    val themeMode: ThemeMode,
    val mouseSensitivity: Float,
    val scrollSpeed: Float,
    val naturalScroll: Boolean,
    val tapToClick: Boolean,
    val encryptionEnabled: Boolean,
    val autoReconnect: Boolean,
    val clipboardConsentRequired: Boolean,
    val nsdDiscoveryEnabled: Boolean,
    val udpDiscoveryEnabled: Boolean,
    val bluetoothAutoAdvertise: Boolean,
    val selectedKeyboardPreset: KeyboardLayoutPreset
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val DEVICE_ID = stringPreferencesKey("device_id")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val RECEIVER_PIN = stringPreferencesKey("receiver_pin")
        val RECEIVER_WS_PORT = intPreferencesKey("receiver_ws_port")
        val RECEIVER_HTTP_PORT = intPreferencesKey("receiver_http_port")
        val RELAY_URL = stringPreferencesKey("relay_url")
        val RELAY_ROOM_ID = stringPreferencesKey("relay_room_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MOUSE_SENSITIVITY = floatPreferencesKey("mouse_sensitivity")
        val SCROLL_SPEED = floatPreferencesKey("scroll_speed")
        val NATURAL_SCROLL = booleanPreferencesKey("natural_scroll")
        val TAP_TO_CLICK = booleanPreferencesKey("tap_to_click")
        val ENCRYPTION_ENABLED = booleanPreferencesKey("encryption_enabled")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val CLIPBOARD_CONSENT = booleanPreferencesKey("clipboard_consent")
        val NSD_ENABLED = booleanPreferencesKey("nsd_enabled")
        val UDP_ENABLED = booleanPreferencesKey("udp_enabled")
        val BT_AUTO_ADVERTISE = booleanPreferencesKey("bt_auto_advertise")
        val KEYBOARD_PRESET = stringPreferencesKey("keyboard_preset")
    }

    private val defaultDeviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"

    val settingsFlow: Flow<JeelSettings> = context.jeelDataStore.data.map { prefs ->
        JeelSettings(
            deviceId = prefs[Keys.DEVICE_ID] ?: "jeel-${JeelCrypto.sha256Hex(Build.FINGERPRINT + Build.MODEL).take(10)}",
            deviceName = prefs[Keys.DEVICE_NAME] ?: defaultDeviceName,
            receiverPin = prefs[Keys.RECEIVER_PIN] ?: "482910",
            receiverWsPort = prefs[Keys.RECEIVER_WS_PORT] ?: 47891,
            receiverHttpPort = prefs[Keys.RECEIVER_HTTP_PORT] ?: 47892,
            relayUrl = prefs[Keys.RELAY_URL] ?: "wss://relay.jeelwireless.local:8443",
            relayRoomId = prefs[Keys.RELAY_ROOM_ID] ?: "JEEL-${Build.MODEL.filter { it.isLetterOrDigit() }.take(4).uppercase()}",
            themeMode = prefs[Keys.THEME_MODE]?.let { name ->
                ThemeMode.entries.firstOrNull { it.name == name }
            } ?: ThemeMode.DARK,
            mouseSensitivity = prefs[Keys.MOUSE_SENSITIVITY] ?: 1.6f,
            scrollSpeed = prefs[Keys.SCROLL_SPEED] ?: 1.2f,
            naturalScroll = prefs[Keys.NATURAL_SCROLL] ?: false,
            tapToClick = prefs[Keys.TAP_TO_CLICK] ?: true,
            encryptionEnabled = prefs[Keys.ENCRYPTION_ENABLED] ?: true,
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            clipboardConsentRequired = prefs[Keys.CLIPBOARD_CONSENT] ?: true,
            nsdDiscoveryEnabled = prefs[Keys.NSD_ENABLED] ?: true,
            udpDiscoveryEnabled = prefs[Keys.UDP_ENABLED] ?: true,
            bluetoothAutoAdvertise = prefs[Keys.BT_AUTO_ADVERTISE] ?: false,
            selectedKeyboardPreset = prefs[Keys.KEYBOARD_PRESET]?.let { name ->
                KeyboardLayoutPreset.entries.firstOrNull { it.name == name }
            } ?: KeyboardLayoutPreset.STANDARD_QWERTY
        )
    }

    suspend fun ensureInitialized() {
        val prefs = context.jeelDataStore.data.first()
        if (prefs[Keys.DEVICE_ID] == null || prefs[Keys.RECEIVER_PIN] == null) {
            context.jeelDataStore.edit { edit ->
                if (edit[Keys.DEVICE_ID] == null) {
                    edit[Keys.DEVICE_ID] = "jeel-${JeelCrypto.generateNonce().take(10)}"
                }
                if (edit[Keys.RECEIVER_PIN] == null) {
                    edit[Keys.RECEIVER_PIN] = JeelCrypto.generatePin(6)
                }
            }
        }
    }

    suspend fun updateDeviceName(name: String) = context.jeelDataStore.edit { it[Keys.DEVICE_NAME] = name.trim() }
    suspend fun regeneratePin(): String {
        val newPin = JeelCrypto.generatePin(6)
        context.jeelDataStore.edit { it[Keys.RECEIVER_PIN] = newPin }
        return newPin
    }
    suspend fun updateReceiverPin(pin: String) = context.jeelDataStore.edit { it[Keys.RECEIVER_PIN] = pin.trim() }
    suspend fun updatePorts(wsPort: Int, httpPort: Int) = context.jeelDataStore.edit {
        it[Keys.RECEIVER_WS_PORT] = wsPort
        it[Keys.RECEIVER_HTTP_PORT] = httpPort
    }
    suspend fun updateRelay(url: String, roomId: String) = context.jeelDataStore.edit {
        it[Keys.RELAY_URL] = url.trim()
        it[Keys.RELAY_ROOM_ID] = roomId.trim()
    }
    suspend fun updateThemeMode(mode: ThemeMode) = context.jeelDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun updateMouseSettings(sensitivity: Float, scrollSpeed: Float, naturalScroll: Boolean, tapToClick: Boolean) =
        context.jeelDataStore.edit {
            it[Keys.MOUSE_SENSITIVITY] = sensitivity
            it[Keys.SCROLL_SPEED] = scrollSpeed
            it[Keys.NATURAL_SCROLL] = naturalScroll
            it[Keys.TAP_TO_CLICK] = tapToClick
        }
    suspend fun updateNetworkToggles(
        encryption: Boolean,
        autoReconnect: Boolean,
        clipboardConsent: Boolean,
        nsdEnabled: Boolean,
        udpEnabled: Boolean
    ) = context.jeelDataStore.edit {
        it[Keys.ENCRYPTION_ENABLED] = encryption
        it[Keys.AUTO_RECONNECT] = autoReconnect
        it[Keys.CLIPBOARD_CONSENT] = clipboardConsent
        it[Keys.NSD_ENABLED] = nsdEnabled
        it[Keys.UDP_ENABLED] = udpEnabled
    }
    suspend fun updateBluetoothAdvertise(enabled: Boolean) = context.jeelDataStore.edit {
        it[Keys.BT_AUTO_ADVERTISE] = enabled
    }
    suspend fun updateKeyboardPreset(preset: KeyboardLayoutPreset) = context.jeelDataStore.edit {
        it[Keys.KEYBOARD_PRESET] = preset.name
    }
}
