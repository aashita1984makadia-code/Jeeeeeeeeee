package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ConnectionHistoryEntity
import com.example.data.CustomLayoutEntity
import com.example.data.PairedDeviceEntity
import com.example.ui.components.JeelCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.SignalEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DeviceManagementScreen(
    pairedDevices: List<PairedDeviceEntity>,
    history: List<ConnectionHistoryEntity>,
    customLayouts: List<CustomLayoutEntity>,
    onReconnect: (PairedDeviceEntity) -> Unit,
    onToggleAutoReconnect: (String, Boolean) -> Unit,
    onRemovePaired: (String) -> Unit,
    onDeleteLayout: (Long) -> Unit,
    onClearHistory: () -> Unit
) {
    val timeFmt = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault())

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader(title = "Paired & Trusted Devices (${pairedDevices.size})") }

        if (pairedDevices.isEmpty()) {
            item {
                JeelCard {
                    Text("No paired devices saved yet. Connect to any PC, Android, TV, or Relay host to save it here.")
                }
            }
        }

        items(pairedDevices, key = { it.deviceId }) { dev ->
            JeelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dev.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${dev.host}:${dev.port} • ${dev.transport}",
                            style = MonoLabelStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        dev.lastBatteryPercent?.let {
                            Text("Last Battery: $it%", style = MaterialTheme.typography.bodySmall, color = SignalEmerald)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { onReconnect(dev) }) { Text("Connect") }
                        IconButton(onClick = { onRemovePaired(dev.deviceId) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Forget device")
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Reconnect", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = dev.autoReconnect,
                        onCheckedChange = { onToggleAutoReconnect(dev.deviceId, it) }
                    )
                }
            }
        }

        if (customLayouts.isNotEmpty()) {
            item { SectionHeader(title = "Custom Keyboard Layouts (${customLayouts.size})") }
            items(customLayouts, key = { "layout-${it.id}" }) { layout ->
                JeelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(layout.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(layout.keysCsv, style = MonoLabelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onDeleteLayout(layout.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete layout")
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Connection History (${history.size})",
                trailing = {
                    if (history.isNotEmpty()) {
                        OutlinedButton(onClick = onClearHistory) { Text("Clear") }
                    }
                }
            )
        }

        items(history, key = { "hist-${it.id}" }) { entry ->
            JeelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(entry.deviceName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(entry.status, style = MonoLabelStyle, color = SignalEmerald)
                }
                Text(
                    text = "${entry.transport} • ${entry.host}",
                    style = MonoLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${timeFmt.format(Date(entry.timestampMs))} • ${entry.detail}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
