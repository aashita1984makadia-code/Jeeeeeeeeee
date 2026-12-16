package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.JeelSettings
import com.example.model.ThemeMode
import com.example.network.DeviceTelemetry
import com.example.ui.components.JeelCard
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.SignalEmerald

@Composable
fun WifiSettingsScreen(
    settings: JeelSettings,
    telemetry: DeviceTelemetry,
    onUpdateDeviceName: (String) -> Unit,
    onUpdatePorts: (wsPort: Int, httpPort: Int) -> Unit,
    onUpdateRelay: (url: String, roomId: String) -> Unit,
    onUpdateToggles: (enc: Boolean, autoRec: Boolean, clipConsent: Boolean, nsd: Boolean, udp: Boolean) -> Unit,
    onUpdateTheme: (ThemeMode) -> Unit,
    onNotify: (String) -> Unit
) {
    var deviceName by remember(settings.deviceName) { mutableStateOf(settings.deviceName) }
    var wsPort by remember(settings.receiverWsPort) { mutableStateOf(settings.receiverWsPort.toString()) }
    var httpPort by remember(settings.receiverHttpPort) { mutableStateOf(settings.receiverHttpPort.toString()) }
    var relayUrl by remember(settings.relayUrl) { mutableStateOf(settings.relayUrl) }
    var relayRoom by remember(settings.relayRoomId) { mutableStateOf(settings.relayRoomId) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            JeelCard {
                Text("Local Wi-Fi & Network Interface", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("SSID: ${telemetry.wifiSsid}", style = MonoLabelStyle)
                Text("Local IPv4: ${telemetry.localIp}", style = MonoLabelStyle, color = SignalEmerald)
                Text("Device ID: ${settings.deviceId}", style = MonoLabelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item {
            JeelCard {
                Text("Appearance & Theme", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateTheme(mode) },
                            label = { Text(mode.displayName) },
                            modifier = Modifier.testTag("theme_${mode.name}")
                        )
                    }
                }
            }
        }

        item {
            JeelCard {
                Text("Identity & Receiver Ports", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = deviceName,
                    onValueChange = { deviceName = it },
                    label = { Text("Device Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wsPort,
                        onValueChange = { wsPort = it },
                        label = { Text("WebSocket Port") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = httpPort,
                        onValueChange = { httpPort = it },
                        label = { Text("Web Controller Port") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onUpdateDeviceName(deviceName)
                        onUpdatePorts(wsPort.toIntOrNull() ?: 47891, httpPort.toIntOrNull() ?: 47892)
                        onNotify("Identity & ports saved")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Identity & Ports") }
            }
        }

        item {
            JeelCard {
                Text("Internet Relay Configuration", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Used for cross-network Internet control when controller and receiver are not on the same Wi-Fi LAN.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = relayUrl,
                    onValueChange = { relayUrl = it },
                    label = { Text("Relay WebSocket URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = relayRoom,
                    onValueChange = { relayRoom = it },
                    label = { Text("Default Relay Room ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onUpdateRelay(relayUrl, relayRoom)
                        onNotify("Relay configuration saved")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Relay Settings") }
            }
        }

        item {
            JeelCard {
                Text("Security, Discovery & Reconnection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                ToggleRow(
                    title = "AES-256-GCM Payload Encryption",
                    subtitle = "Encrypts control commands with PIN-derived key",
                    checked = settings.encryptionEnabled
                ) { v ->
                    onUpdateToggles(v, settings.autoReconnect, settings.clipboardConsentRequired, settings.nsdDiscoveryEnabled, settings.udpDiscoveryEnabled)
                }
                ToggleRow(
                    title = "Automatic Reconnection",
                    subtitle = "Reconnect automatically if Wi-Fi or socket drops",
                    checked = settings.autoReconnect
                ) { v ->
                    onUpdateToggles(settings.encryptionEnabled, v, settings.clipboardConsentRequired, settings.nsdDiscoveryEnabled, settings.udpDiscoveryEnabled)
                }
                ToggleRow(
                    title = "Clipboard Sharing Consent",
                    subtitle = "Ask before overwriting local device clipboard",
                    checked = settings.clipboardConsentRequired
                ) { v ->
                    onUpdateToggles(settings.encryptionEnabled, settings.autoReconnect, v, settings.nsdDiscoveryEnabled, settings.udpDiscoveryEnabled)
                }
                ToggleRow(
                    title = "mDNS / NSD Auto-Discovery",
                    subtitle = "Discover & advertise _jeelctrl._tcp services",
                    checked = settings.nsdDiscoveryEnabled
                ) { v ->
                    onUpdateToggles(settings.encryptionEnabled, settings.autoReconnect, settings.clipboardConsentRequired, v, settings.udpDiscoveryEnabled)
                }
                ToggleRow(
                    title = "UDP Broadcast Discovery",
                    subtitle = "Discover Windows/Linux/macOS receivers on port 47890",
                    checked = settings.udpDiscoveryEnabled
                ) { v ->
                    onUpdateToggles(settings.encryptionEnabled, settings.autoReconnect, settings.clipboardConsentRequired, settings.nsdDiscoveryEnabled, v)
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
    Spacer(Modifier.height(8.dp))
}
