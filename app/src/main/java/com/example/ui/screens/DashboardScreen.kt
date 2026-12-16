package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.JeelSettings
import com.example.data.PairedDeviceEntity
import com.example.model.ConnectedSession
import com.example.model.ReceiverServiceState
import com.example.model.SessionStatus
import com.example.network.DeviceTelemetry
import com.example.ui.components.JeelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SessionStatusPill
import com.example.ui.components.SessionTelemetryChip
import com.example.ui.components.StatusPill
import com.example.ui.components.categoryIcon
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.SignalEmerald

private data class QuickActionTile(
    val tag: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit
)

@Composable
fun DashboardScreen(
    settings: JeelSettings,
    telemetry: DeviceTelemetry,
    sessions: List<ConnectedSession>,
    receiverState: ReceiverServiceState,
    savedDevices: List<PairedDeviceEntity>,
    onOpenDiscovery: () -> Unit,
    onOpenControllerTab: (String) -> Unit,
    onOpenReceiver: () -> Unit,
    onOpenQrPairing: () -> Unit,
    onOpenBluetooth: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenDeviceManagement: () -> Unit,
    onSelectSessionAndControl: (String) -> Unit,
    onDisconnectSession: (String) -> Unit,
    onReconnectSaved: (PairedDeviceEntity) -> Unit
) {
    val activeCount = sessions.count { it.status == SessionStatus.CONNECTED }
    val tiles = listOf(
        QuickActionTile("tile_keyboard", "Keyboard Mode", "Full PC, Numpad & Layouts", Icons.Default.Keyboard, MaterialTheme.colorScheme.primary) { onOpenControllerTab("KEYBOARD") },
        QuickActionTile("tile_mouse", "Mouse & Touchpad", "Scroll, Drag & Sensitivity", Icons.Default.Mouse, MaterialTheme.colorScheme.secondary) { onOpenControllerTab("MOUSE") },
        QuickActionTile("tile_tv_remote", "TV Remote", "D-Pad, Media & Volume", Icons.Default.SettingsRemote, SignalEmerald) { onOpenControllerTab("TV") },
        QuickActionTile("tile_receiver", "Receiver Mode", if (receiverState.isRunning) "Active • ${receiverState.incomingControllers.size} host" else "Start Host Server", Icons.Default.CellTower, MaterialTheme.colorScheme.primary) { onOpenReceiver() },
        QuickActionTile("tile_discover", "Device Discovery", "mDNS, UDP, Relay & IP", Icons.Default.Radar, MaterialTheme.colorScheme.secondary) { onOpenDiscovery() },
        QuickActionTile("tile_qr", "QR Pairing", "Scan or Display QR", Icons.Default.QrCodeScanner, SignalEmerald) { onOpenQrPairing() },
        QuickActionTile("tile_bluetooth", "Bluetooth & HID", "Classic, BLE & Native HID", Icons.Default.Bluetooth, MaterialTheme.colorScheme.primary) { onOpenBluetooth() },
        QuickActionTile("tile_diagnostics", "Diagnostics", "Latency, Logs & Audits", Icons.Default.Analytics, MaterialTheme.colorScheme.secondary) { onOpenDiagnostics() }
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Banner Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(196.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_ecosystem_hero),
                    contentDescription = "JEEL Wireless multi-device ecosystem illustration",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xAA070B14),
                                    Color(0xE8070B14)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "JEEL WIRELESS PC",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Universal Device Control",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        StatusPill(
                            label = if (activeCount > 0) "$activeCount ACTIVE" else if (receiverState.isRunning) "RECEIVER ON" else "STANDBY",
                            color = if (activeCount > 0 || receiverState.isRunning) SignalEmerald else MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = settings.deviceName,
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                            Text(
                                text = "${telemetry.wifiSsid} • ${telemetry.localIp} • Bat ${telemetry.batteryPercent}%",
                                style = MonoLabelStyle,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = onOpenDiscovery,
                            modifier = Modifier.testTag("hero_connect_button")
                        ) {
                            Text("Connect")
                        }
                    }
                }
            }
        }

        // Quick Utility Row (Wi-Fi Settings & Device Management)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenWifi,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_wifi_button")
                ) {
                    Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Wi-Fi & Relay", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onOpenDeviceManagement,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_devices_button")
                ) {
                    Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Saved (${savedDevices.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Active Connected Sessions
        item {
            SectionHeader(
                title = "Active Target Connections (${sessions.size})",
                trailing = {
                    if (sessions.isNotEmpty()) {
                        Text(
                            text = "Multi-Device Ready",
                            style = MaterialTheme.typography.labelMedium,
                            color = SignalEmerald
                        )
                    }
                }
            )
            if (sessions.isEmpty()) {
                JeelCard {
                    Text(
                        text = "No active remote targets connected yet.",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Scan your LAN, scan a Receiver QR code, enter an IP & PIN, or switch this device into Receiver Mode.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onOpenDiscovery,
                            modifier = Modifier.testTag("empty_discover_button")
                        ) {
                            Text("Discover Devices")
                        }
                        FilledTonalButton(
                            onClick = onOpenQrPairing,
                            modifier = Modifier.testTag("empty_qr_button")
                        ) {
                            Text("Scan QR")
                        }
                    }
                }
            }
        }

        items(sessions, key = { it.sessionId }) { session ->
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
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = categoryIcon(session.category),
                                    contentDescription = session.category.displayName,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.deviceName,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${session.host}:${session.port} • ${session.transport.displayName}",
                                style = MonoLabelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SessionStatusPill(session.status)
                                SessionTelemetryChip(session)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = { onSelectSessionAndControl(session.sessionId) },
                            modifier = Modifier.testTag("control_session_${session.sessionId}")
                        ) {
                            Text("Control")
                        }
                        IconButton(
                            onClick = { onDisconnectSession(session.sessionId) },
                            modifier = Modifier.testTag("disconnect_session_${session.sessionId}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Disconnect ${session.deviceName}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // Control & Ecosystem Grid
        item {
            SectionHeader(title = "Control Deck & Modules")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tiles.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { tile ->
                            JeelCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag(tile.tag)
                                    .clickable { tile.onClick() }
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = tile.accent.copy(alpha = 0.16f),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = tile.icon,
                                            contentDescription = tile.title,
                                            tint = tile.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = tile.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tile.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Reconnect Saved Devices
        if (savedDevices.isNotEmpty()) {
            item {
                SectionHeader(title = "Recent & Saved Devices")
            }
            items(savedDevices.take(4), key = { it.deviceId }) { dev ->
                JeelCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${dev.host}:${dev.port} • ${dev.transport}",
                                style = MonoLabelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onReconnectSaved(dev) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.testTag("reconnect_${dev.deviceId}")
                        ) {
                            Text("Reconnect")
                        }
                    }
                }
            }
        }
    }
}
