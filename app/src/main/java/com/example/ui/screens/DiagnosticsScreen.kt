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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.DiagnosticEntry
import com.example.network.DeviceTelemetry
import com.example.ui.components.JeelCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.SignalEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    telemetry: DeviceTelemetry,
    accessibilityEnabled: Boolean,
    imeEnabled: Boolean,
    bluetoothReady: Boolean,
    probeResult: String?,
    logs: List<DiagnosticEntry>,
    onRunProbe: (host: String, port: Int) -> Unit,
    onClearLogs: () -> Unit
) {
    var probeHost by remember { mutableStateOf(telemetry.localIp) }
    var probePort by remember { mutableStateOf("47891") }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            JeelCard {
                Text("TCP / WebSocket Reachability Probe", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = probeHost,
                        onValueChange = { probeHost = it },
                        label = { Text("Target IP / Host") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = probePort,
                        onValueChange = { probePort = it },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onRunProbe(probeHost, probePort.toIntOrNull() ?: 47891) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("run_probe_button")
                ) { Text("Run Latency & Port Test") }
                probeResult?.let { res ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = res,
                        style = MonoLabelStyle,
                        color = if (res.startsWith("Reachable")) SignalEmerald else CoralAlert
                    )
                }
            }
        }

        item {
            JeelCard {
                Text("System & OS Permission Audit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                AuditLine("Local Network", "${telemetry.wifiSsid} (${telemetry.localIp})", telemetry.wifiConnected)
                AuditLine("Battery Telemetry", "${telemetry.batteryPercent}% ${if (telemetry.isCharging) "(Charging)" else ""}", true)
                AuditLine("Bluetooth Radio & Perms", if (bluetoothReady) "Permitted & Ready" else "Disabled or Missing Permission", bluetoothReady)
                AuditLine("Android Receiver Accessibility", if (accessibilityEnabled) "Active" else "Not Enabled (Optional for Controller)", accessibilityEnabled)
                AuditLine("JEEL Remote Keyboard IME", if (imeEnabled) "Enabled" else "Not Enabled (Optional for Receiver)", imeEnabled)
            }
        }

        item {
            SectionHeader(
                title = "Live Protocol & Event Log (${logs.size})",
                trailing = {
                    OutlinedButton(onClick = onClearLogs) { Text("Clear") }
                }
            )
        }

        if (logs.isEmpty()) {
            item {
                JeelCard {
                    Text("No protocol events recorded in this session yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        items(logs, key = { it.id }) { log ->
            JeelCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "[${log.direction}] ${log.transport}",
                        style = MonoLabelStyle,
                        color = when (log.direction) {
                            "ERR" -> CoralAlert
                            "RX" -> SignalEmerald
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = timeFmt.format(Date(log.timestampMs)),
                        style = MonoLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(log.summary, style = MaterialTheme.typography.titleSmall)
                if (log.detail.isNotBlank()) {
                    Text(log.detail, style = MonoLabelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun AuditLine(label: String, value: String, ok: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MonoLabelStyle, color = if (ok) SignalEmerald else CoralAlert)
    }
    Spacer(Modifier.height(4.dp))
}
