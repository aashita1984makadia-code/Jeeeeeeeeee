package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.JeelSettings
import com.example.model.ThemeMode
import com.example.ui.components.JeelCard

private data class ManageMenuItem(
    val tag: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

@Composable
fun ManageHubScreen(
    settings: JeelSettings,
    savedCount: Int,
    onUpdateTheme: (ThemeMode) -> Unit,
    onOpenQrPairing: () -> Unit,
    onOpenBluetooth: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenDeviceManagement: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    val itemsList = listOf(
        ManageMenuItem("hub_qr", "QR Code Pairing", "Scan Receiver QR or show your pairing QR", Icons.Default.QrCodeScanner, onOpenQrPairing),
        ManageMenuItem("hub_bt", "Bluetooth & Native HID", "Classic RFCOMM, BLE GATT & Keyboard/Mouse HID", Icons.Default.Bluetooth, onOpenBluetooth),
        ManageMenuItem("hub_wifi", "Wi-Fi, Relay & Security", "Ports, Internet Relay URL, AES-GCM & Discovery", Icons.Default.Wifi, onOpenWifi),
        ManageMenuItem("hub_devices", "Device Management & History", "$savedCount saved devices, layouts & logs", Icons.Default.Devices, onOpenDeviceManagement),
        ManageMenuItem("hub_diag", "Connection Diagnostics", "Latency probe, permission audit & live packets", Icons.Default.Analytics, onOpenDiagnostics)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            JeelCard {
                Text("Theme & Interface", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateTheme(mode) },
                            label = { Text(mode.displayName) }
                        )
                    }
                }
            }
        }

        items(itemsList, key = { it.tag }) { item ->
            JeelCard(
                modifier = Modifier
                    .testTag(item.tag)
                    .clickable { item.onClick() }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.title,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                item.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
    }
}
