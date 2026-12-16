package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.model.DeviceCategory
import com.example.model.DiscoveredDevice
import com.example.ui.components.JeelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.categoryIcon
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.SignalEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoveryScreen(
    settings: JeelSettings,
    discoveredDevices: List<DiscoveredDevice>,
    isDiscovering: Boolean,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onConnectDiscovered: (DiscoveredDevice, String) -> Unit,
    onConnectManual: (name: String, category: DeviceCategory, host: String, port: Int, pin: String, useWss: Boolean) -> Unit,
    onConnectRelay: (name: String, category: DeviceCategory, relayUrl: String, roomId: String, pin: String) -> Unit,
    onOpenQrPairing: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf("ALL") }
    var showManualDialog by remember { mutableStateOf(false) }
    var showRelayDialog by remember { mutableStateOf(false) }
    var pinPromptDevice by remember { mutableStateOf<DiscoveredDevice?>(null) }

    val filtered = remember(discoveredDevices, selectedFilter) {
        when (selectedFilter) {
            "PC" -> discoveredDevices.filter {
                it.category in listOf(DeviceCategory.WINDOWS_PC, DeviceCategory.LINUX_PC, DeviceCategory.MACOS_PC)
            }
            "ANDROID" -> discoveredDevices.filter {
                it.category in listOf(DeviceCategory.ANDROID_PHONE, DeviceCategory.ANDROID_TABLET, DeviceCategory.ANDROID_TV)
            }
            "TV" -> discoveredDevices.filter {
                it.category in listOf(DeviceCategory.ANDROID_TV, DeviceCategory.SMART_TV)
            }
            else -> discoveredDevices
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            JeelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Network Device Discovery", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Scans mDNS (_jeelctrl._tcp), LAN UDP beacons, and Smart TV SSDP/DIAL",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isDiscovering) {
                        Button(
                            onClick = onStopDiscovery,
                            modifier = Modifier.testTag("stop_scan_button")
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop")
                        }
                    } else {
                        Button(
                            onClick = onStartDiscovery,
                            modifier = Modifier.testTag("start_scan_button")
                        ) {
                            Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Scan LAN")
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { showManualDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_ip_button")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("IP & PIN")
                    }
                    FilledTonalButton(
                        onClick = { showRelayDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("internet_relay_button")
                    ) {
                        Icon(Icons.Default.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Internet Relay")
                    }
                    OutlinedButton(
                        onClick = onOpenQrPairing,
                        modifier = Modifier.testTag("discovery_qr_button")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "QR Pair", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val filters = listOf("ALL" to "All Devices", "PC" to "Windows / Linux / Mac", "ANDROID" to "Android & TV", "TV" to "Smart TVs")
                items(filters) { (key, label) ->
                    FilterChip(
                        selected = selectedFilter == key,
                        onClick = { selectedFilter = key },
                        label = { Text(label) }
                    )
                }
            }
        }

        item {
            SectionHeader(title = "Discovered Receivers (${filtered.size})")
        }

        if (filtered.isEmpty()) {
            item {
                JeelCard {
                    Text(
                        text = if (isDiscovering) "Listening for mDNS, UDP & SSDP replies on local subnet..." else "No receivers discovered yet.",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Ensure the target Windows, Linux, macOS, Android, or Android TV receiver is running on the same Wi-Fi network, or tap 'IP & PIN' / 'Internet Relay' to connect across networks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { device ->
            JeelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = categoryIcon(device.category),
                                    contentDescription = device.category.displayName,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(device.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${device.host}:${device.port} • ${device.category.displayName}",
                                style = MonoLabelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (device.osNotes.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = device.osNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (device.supportsInputProtocol) MaterialTheme.colorScheme.onSurfaceVariant else AmberWarn
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            StatusPill(
                                label = if (device.supportsInputProtocol) device.transport.displayName else "API INFO ONLY",
                                color = if (device.supportsInputProtocol) SignalEmerald else AmberWarn
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { pinPromptDevice = device },
                        enabled = device.supportsInputProtocol,
                        modifier = Modifier.testTag("pair_device_${device.id}")
                    ) {
                        Text("Pair")
                    }
                }
            }
        }
    }

    // PIN Prompt Dialog for Discovered Receiver
    pinPromptDevice?.let { dev ->
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pinPromptDevice = null },
            title = { Text("Pair with ${dev.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter the 6-digit pairing PIN displayed on ${dev.name} (${dev.host}:${dev.port}).")
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it },
                        label = { Text("Pairing PIN") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("discovered_pin_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConnectDiscovered(dev, pin)
                        pinPromptDevice = null
                    },
                    enabled = pin.isNotBlank(),
                    modifier = Modifier.testTag("confirm_pair_button")
                ) { Text("Authenticate & Connect") }
            },
            dismissButton = {
                TextButton(onClick = { pinPromptDevice = null }) { Text("Cancel") }
            }
        )
    }

    // Manual IP & PIN Dialog
    if (showManualDialog) {
        var name by remember { mutableStateOf("") }
        var host by remember { mutableStateOf("192.168.1.") }
        var portText by remember { mutableStateOf("47891") }
        var pin by remember { mutableStateOf("") }
        var useWss by remember { mutableStateOf(false) }
        var category by remember { mutableStateOf(DeviceCategory.WINDOWS_PC) }
        var expanded by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showManualDialog = false },
            title = { Text("Manual IP & Pairing PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Device Label (e.g., Office PC)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                        OutlinedTextField(
                            value = category.displayName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Target OS / Device") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            DeviceCategory.entries.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat.displayName) },
                                    onClick = {
                                        category = cat
                                        expanded = false
                                    }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text("Host / IP") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(2f)
                                .testTag("manual_host_input")
                        )
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it },
                            label = { Text("Port") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it },
                        label = { Text("6-Digit Pairing PIN") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_pin_input")
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = useWss, onCheckedChange = { useWss = it })
                        Text("Use Secure TLS WebSocket (wss://)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConnectManual(name, category, host, portText.toIntOrNull() ?: 47891, pin, useWss)
                        showManualDialog = false
                    },
                    enabled = host.isNotBlank() && pin.isNotBlank(),
                    modifier = Modifier.testTag("manual_connect_submit")
                ) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { showManualDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Internet Relay Dialog
    if (showRelayDialog) {
        var targetName by remember { mutableStateOf("Remote Workstation") }
        var relayUrl by remember { mutableStateOf(settings.relayUrl) }
        var roomId by remember { mutableStateOf(settings.relayRoomId) }
        var pin by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showRelayDialog = false },
            title = { Text("Internet Cross-Network Relay") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Connect over the Internet when controller and receiver are on different networks. Payloads remain AES-256-GCM encrypted using your PIN.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = targetName,
                        onValueChange = { targetName = it },
                        label = { Text("Target Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = relayUrl,
                        onValueChange = { relayUrl = it },
                        label = { Text("Relay WebSocket URL (wss://...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = roomId,
                        onValueChange = { roomId = it },
                        label = { Text("Shared Room Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it },
                        label = { Text("End-to-End Pairing PIN") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConnectRelay(targetName, DeviceCategory.WINDOWS_PC, relayUrl, roomId, pin)
                        showRelayDialog = false
                    },
                    enabled = relayUrl.isNotBlank() && roomId.isNotBlank() && pin.isNotBlank(),
                    modifier = Modifier.testTag("relay_connect_submit")
                ) { Text("Join & Pair") }
            },
            dismissButton = {
                TextButton(onClick = { showRelayDialog = false }) { Text("Cancel") }
            }
        )
    }
}
