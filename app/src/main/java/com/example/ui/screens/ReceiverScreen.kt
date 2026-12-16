package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.crypto.JeelCrypto
import com.example.data.JeelSettings
import com.example.model.PairingPayload
import com.example.model.ReceiverServiceState
import com.example.network.DeviceTelemetry
import com.example.qr.QrCodeHelper
import com.example.ui.components.JeelCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.MonoHeroStyle
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.SignalEmerald

@Composable
fun ReceiverScreen(
    settings: JeelSettings,
    telemetry: DeviceTelemetry,
    receiverState: ReceiverServiceState,
    pairingPayload: PairingPayload,
    accessibilityEnabled: Boolean,
    imeEnabled: Boolean,
    onStartReceiver: () -> Unit,
    onStopReceiver: () -> Unit,
    onRegeneratePin: () -> Unit,
    onConnectRelayReceiver: () -> Unit,
    onApproveController: (String) -> Unit,
    onRejectController: (String) -> Unit,
    onDisconnectAll: () -> Unit,
    onPushClipboard: () -> Unit
) {
    val context = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        onStartReceiver()
    }

    val qrUri = remember(pairingPayload) { JeelCrypto.encodePairingUri(pairingPayload) }
    val qrBitmap = remember(qrUri) { QrCodeHelper.generateQrBitmap(qrUri, 420) }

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
                        Text("Android / TV Receiver Mode", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (receiverState.isRunning) {
                                "Accepting WebSocket, Web, Relay & Bluetooth controllers"
                            } else {
                                "Turn this phone, tablet, or Android TV into a controllable target"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        label = if (receiverState.isRunning) "LISTENING" else "STOPPED",
                        color = if (receiverState.isRunning) SignalEmerald else CoralAlert
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (receiverState.isRunning) {
                        Button(
                            onClick = onStopReceiver,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stop_receiver_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Stop Receiver")
                        }
                    } else {
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onStartReceiver()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("start_receiver_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Start Receiver")
                        }
                    }
                    FilledTonalButton(
                        onClick = onRegeneratePin,
                        modifier = Modifier.testTag("regen_pin_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New PIN")
                    }
                }
            }
        }

        // Connection Credentials & Live QR
        item {
            JeelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (qrBitmap != null) {
                        Box(
                            modifier = Modifier
                                .size(136.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .padding(8.dp)
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Receiver Pairing QR Code",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("PAIRING PIN", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(settings.receiverPin, style = MonoHeroStyle, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "WS: ${telemetry.localIp}:${settings.receiverWsPort}",
                            style = MonoLabelStyle
                        )
                        Text(
                            text = "Web UI: http://${telemetry.localIp}:${settings.receiverHttpPort}",
                            style = MonoLabelStyle,
                            color = SignalEmerald
                        )
                        Text(
                            text = "Fingerprint: ${pairingPayload.tlsFingerprint.take(12)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onConnectRelayReceiver,
                        enabled = receiverState.isRunning,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("receiver_relay_button")
                    ) {
                        Icon(Icons.Default.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (receiverState.relayConnected) "Relay Active" else "Join Relay")
                    }
                    FilledTonalButton(
                        onClick = onPushClipboard,
                        enabled = receiverState.isRunning,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("receiver_push_clipboard")
                    ) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Send Clipboard")
                    }
                }
                if (receiverState.isRunning) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Last input: ${receiverState.lastInjectedEvent}",
                        style = MonoLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Incoming Controllers & Approval Queue
        item {
            SectionHeader(
                title = "Connected Controllers (${receiverState.incomingControllers.size})",
                trailing = {
                    if (receiverState.incomingControllers.isNotEmpty()) {
                        OutlinedButton(onClick = onDisconnectAll) { Text("Disconnect All") }
                    }
                }
            )
        }

        if (receiverState.incomingControllers.isEmpty()) {
            item {
                JeelCard {
                    Text(
                        text = "No controllers connected to this receiver yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(receiverState.incomingControllers, key = { it.clientId }) { ctrl ->
            JeelCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ctrl.deviceName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${ctrl.remoteAddress} • ${ctrl.category.displayName}",
                            style = MonoLabelStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        StatusPill(
                            label = if (ctrl.isPendingApproval) "APPROVAL REQUIRED" else if (ctrl.isAuthenticated) "AUTHORIZED" else "HANDSHAKING",
                            color = if (ctrl.isPendingApproval) AmberWarn else SignalEmerald
                        )
                    }

                    Row {
                        if (ctrl.isPendingApproval) {
                            IconButton(
                                onClick = { onApproveController(ctrl.clientId) },
                                modifier = Modifier.testTag("approve_ctrl_${ctrl.clientId}")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = "Approve controller", tint = SignalEmerald)
                            }
                        }
                        IconButton(
                            onClick = { onRejectController(ctrl.clientId) },
                            modifier = Modifier.testTag("reject_ctrl_${ctrl.clientId}")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Reject or disconnect", tint = CoralAlert)
                        }
                    }
                }
            }
        }

        // OS Restrictions & Permissions Readiness Checklist
        item {
            JeelCard {
                Text("Android & Android TV Receiver Permissions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Android restricts cross-app touch & keystroke injection unless you explicitly enable Accessibility and/or Remote Keyboard IME in system settings. Volume & Media keys work without extra permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Accessibility Gesture & D-Pad", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (accessibilityEnabled) "Enabled — Tap, Scroll, Back & Home ready" else "Disabled — Required for touch/D-pad control",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (accessibilityEnabled) SignalEmerald else AmberWarn
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        },
                        modifier = Modifier.testTag("open_accessibility_settings")
                    ) {
                        Icon(Icons.Default.AccessibilityNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Enable")
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("JEEL Remote Keyboard (IME)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (imeEnabled) "Enabled — Select it as input method to type remotely" else "Disabled — Enable to accept PC keystrokes",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (imeEnabled) SignalEmerald else AmberWarn
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilledTonalButton(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            },
                            modifier = Modifier.testTag("open_ime_settings")
                        ) {
                            Icon(Icons.Default.Keyboard, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Setup")
                        }
                        if (imeEnabled) {
                            OutlinedButton(onClick = {
                                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                imm?.showInputMethodPicker()
                            }) { Text("Select") }
                        }
                    }
                }
            }
        }
    }
}
