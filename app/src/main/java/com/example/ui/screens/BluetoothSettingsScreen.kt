package com.example.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.bluetooth.JeelBluetoothManager
import com.example.model.BluetoothDeviceUi
import com.example.ui.components.JeelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.SignalEmerald

@Composable
fun BluetoothSettingsScreen(
    bluetoothManager: JeelBluetoothManager,
    isSupported: Boolean,
    isEnabled: Boolean,
    isScanning: Boolean,
    bondedDevices: List<BluetoothDeviceUi>,
    discoveredDevices: List<BluetoothDeviceUi>,
    hidStatus: String,
    hidHostConnected: String?,
    activeRfcommDevice: String?,
    onConnectRfcomm: (name: String, address: String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    var hasPerms by remember { mutableStateOf(bluetoothManager.hasBluetoothPermissions()) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPerms = bluetoothManager.hasBluetoothPermissions()
        bluetoothManager.refreshState()
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        bluetoothManager.refreshState()
    }

    fun requestPermissions() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE
            )
        } else {
            arrayOf(Manifest.permission.BLUETOOTH, Manifest.permission.BLUETOOTH_ADMIN)
        }
        permLauncher.launch(perms)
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
                        Text("Bluetooth Classic, BLE & HID", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (!isSupported) "Bluetooth hardware unavailable on this device"
                            else if (!hasPerms) "Grant Bluetooth permissions to scan and connect"
                            else if (!isEnabled) "Bluetooth radio is turned off"
                            else "Ready for Classic RFCOMM, BLE GATT & HID",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        label = when {
                            !isSupported -> "UNSUPPORTED"
                            !hasPerms -> "PERM NEEDED"
                            !isEnabled -> "OFF"
                            else -> "ACTIVE"
                        },
                        color = if (isSupported && hasPerms && isEnabled) SignalEmerald else AmberWarn
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!hasPerms) {
                        Button(onClick = ::requestPermissions, modifier = Modifier.testTag("bt_grant_perms")) {
                            Text("Grant Permissions")
                        }
                    } else if (!isEnabled && isSupported) {
                        Button(
                            onClick = { enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) },
                            modifier = Modifier.testTag("bt_enable_radio")
                        ) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Enable Bluetooth")
                        }
                    } else if (isSupported) {
                        Button(
                            onClick = {
                                if (isScanning) bluetoothManager.stopScan() else bluetoothManager.startBleAndClassicScan()
                            },
                            modifier = Modifier.testTag("bt_scan_button")
                        ) {
                            Icon(Icons.Default.BluetoothSearching, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isScanning) "Stop Scan" else "Scan Classic + BLE")
                        }
                    }
                    OutlinedButton(onClick = { bluetoothManager.refreshState() }) { Text("Refresh") }
                }
            }
        }

        // Native Bluetooth HID Device Profile Card
        item {
            JeelCard {
                Text("Native Bluetooth HID (Driverless PC/TV Input)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Allows Android 9+ devices with OEM HID support to act as a standard Bluetooth Keyboard & Mouse for Windows, Linux, macOS, and Smart TVs without installing receiver software.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Text(text = "Status: $hidStatus", style = MonoLabelStyle, color = MaterialTheme.colorScheme.primary)
                hidHostConnected?.let { host ->
                    Text(text = "HID Host Connected: $host", style = MonoLabelStyle, color = SignalEmerald)
                }
                Spacer(Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = { bluetoothManager.enableBluetoothHidDeviceProfile() },
                    enabled = hasPerms && isEnabled,
                    modifier = Modifier.testTag("bt_enable_hid_button")
                ) {
                    Icon(Icons.Default.Keyboard, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Activate Bluetooth HID Profile")
                }
            }
        }

        if (activeRfcommDevice != null) {
            item {
                JeelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Active RFCOMM Link", style = MaterialTheme.typography.labelMedium, color = SignalEmerald)
                            Text(activeRfcommDevice, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = { bluetoothManager.disconnectRfcommClient() }) {
                            Text("Disconnect", color = CoralAlert)
                        }
                    }
                }
            }
        }

        item { SectionHeader(title = "Paired Bluetooth Devices (${bondedDevices.size})") }
        items(bondedDevices, key = { "bonded-${it.address}" }) { dev ->
            BluetoothDeviceRow(
                device = dev,
                onConnectRfcomm = { onConnectRfcomm(dev.name, dev.address) },
                onConnectBle = {
                    bluetoothManager.connectBleGattClient(dev.address)
                    onNotify("Connecting BLE GATT to ${dev.name}")
                }
            )
        }

        item { SectionHeader(title = "Nearby Scan Results (${discoveredDevices.size})") }
        items(discoveredDevices, key = { "scan-${it.address}" }) { dev ->
            BluetoothDeviceRow(
                device = dev,
                onConnectRfcomm = { onConnectRfcomm(dev.name, dev.address) },
                onConnectBle = {
                    bluetoothManager.connectBleGattClient(dev.address)
                    onNotify("Connecting BLE GATT to ${dev.name}")
                }
            )
        }
    }
}

@Composable
private fun BluetoothDeviceRow(
    device: BluetoothDeviceUi,
    onConnectRfcomm: () -> Unit,
    onConnectBle: () -> Unit
) {
    JeelCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(device.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "${device.address} • ${if (device.isBle) "BLE" else "Classic"}${device.rssi?.let { " • ${it}dBm" } ?: ""}",
                    style = MonoLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (device.isBle) {
                    FilledTonalButton(onClick = onConnectBle) { Text("BLE") }
                } else {
                    Button(onClick = onConnectRfcomm) { Text("RFCOMM") }
                }
            }
        }
    }
}
