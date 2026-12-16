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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CustomLayoutEntity
import com.example.data.CustomShortcutEntity
import com.example.data.JeelSettings
import com.example.model.ConnectedSession
import com.example.model.KeyboardLayoutPreset
import com.example.ui.components.JeelCard
import com.example.ui.components.categoryIcon
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.SignalEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControllerScreen(
    initialTab: String,
    settings: JeelSettings,
    sessions: List<ConnectedSession>,
    activeSessionId: String?,
    broadcastMode: Boolean,
    shortcuts: List<CustomShortcutEntity>,
    customLayouts: List<CustomLayoutEntity>,
    onSelectSession: (String) -> Unit,
    onToggleBroadcastMode: (Boolean) -> Unit,
    onToggleSessionBroadcast: (String) -> Unit,
    onOpenDiscovery: () -> Unit,
    onSelectKeyboardPreset: (KeyboardLayoutPreset) -> Unit,
    onSendKey: (String, List<String>) -> Unit,
    onSendText: (String) -> Unit,
    onSendShortcut: (List<String>, String) -> Unit,
    onSendClipboard: (String?) -> Unit,
    onMouseMove: (Float, Float) -> Unit,
    onMouseClick: (String, Boolean) -> Unit,
    onMouseScroll: (Float, Float) -> Unit,
    onMouseDrag: (Float, Float) -> Unit,
    onUpdateMouseSettings: (Float, Float, Boolean, Boolean) -> Unit,
    onTvAction: (String) -> Unit,
    onAddShortcut: (String, String, String, String) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onAddCustomLayout: (String, String) -> Unit
) {
    val tabs = listOf("KEYBOARD" to "Keyboard", "MOUSE" to "Mouse", "TV" to "TV Remote", "SHORTCUTS" to "Shortcuts")
    var selectedTabIndex by remember(initialTab) {
        mutableStateOf(tabs.indexOfFirst { it.first == initialTab }.coerceAtLeast(0))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Multi-Device Active Target Switcher Bar
        JeelCard(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (sessions.isEmpty()) "No Target Connected (HID/Preview)" else "Target Devices (${sessions.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Broadcast", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = broadcastMode,
                        onCheckedChange = onToggleBroadcastMode,
                        modifier = Modifier.testTag("broadcast_mode_switch")
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(sessions, key = { it.sessionId }) { session ->
                    FilterChip(
                        selected = session.sessionId == activeSessionId,
                        onClick = { onSelectSession(session.sessionId) },
                        leadingIcon = {
                            if (broadcastMode) {
                                Checkbox(
                                    checked = session.isSelectedForBroadcast,
                                    onCheckedChange = { onToggleSessionBroadcast(session.sessionId) },
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = categoryIcon(session.category),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        label = {
                            val rtt = if (session.latencyMs > 0) " ${session.latencyMs}ms" else ""
                            Text("${session.deviceName}$rtt", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    )
                }
                item {
                    OutlinedButton(onClick = onOpenDiscovery) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Target")
                    }
                }
            }
        }

        // Control Mode Tabs
        PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
            tabs.forEachIndexed { idx, (key, title) ->
                val icon = when (key) {
                    "KEYBOARD" -> Icons.Default.Keyboard
                    "MOUSE" -> Icons.Default.Mouse
                    "TV" -> Icons.Default.SettingsRemote
                    else -> Icons.Default.Bolt
                }
                Tab(
                    selected = selectedTabIndex == idx,
                    onClick = { selectedTabIndex = idx },
                    modifier = Modifier.testTag("controller_tab_$key"),
                    text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    icon = { Icon(icon, contentDescription = title, modifier = Modifier.size(18.dp)) }
                )
            }
        }

        when (tabs[selectedTabIndex].first) {
            "KEYBOARD" -> KeyboardPanel(
                selectedPreset = settings.selectedKeyboardPreset,
                customLayouts = customLayouts,
                onSelectPreset = onSelectKeyboardPreset,
                onSendKey = onSendKey,
                onSendText = onSendText,
                onSendClipboard = { onSendClipboard(null) },
                onAddCustomLayout = onAddCustomLayout
            )
            "MOUSE" -> MousePanel(
                settings = settings,
                onMove = onMouseMove,
                onClick = onMouseClick,
                onScroll = onMouseScroll,
                onDrag = onMouseDrag,
                onUpdateSensitivity = onUpdateMouseSettings
            )
            "TV" -> TvRemotePanel(onTvAction = onTvAction)
            "SHORTCUTS" -> ShortcutsAndClipboardPanel(
                shortcuts = shortcuts,
                onSendShortcut = onSendShortcut,
                onSendClipboard = onSendClipboard,
                onAddShortcut = onAddShortcut,
                onDeleteShortcut = onDeleteShortcut
            )
        }
    }
}

@Composable
private fun ShortcutsAndClipboardPanel(
    shortcuts: List<CustomShortcutEntity>,
    onSendShortcut: (List<String>, String) -> Unit,
    onSendClipboard: (String?) -> Unit,
    onAddShortcut: (String, String, String, String) -> Unit,
    onDeleteShortcut: (Long) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var clipDraft by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            JeelCard {
                Text("Clipboard Sync (Consent-Gated)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = clipDraft,
                    onValueChange = { clipDraft = it },
                    placeholder = { Text("Enter text or leave blank to push device clipboard") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        onSendClipboard(clipDraft.ifBlank { null })
                        clipDraft = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Push Clipboard to Target")
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Custom Shortcuts (${shortcuts.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Button(onClick = { showAddDialog = true }, modifier = Modifier.testTag("add_shortcut_button")) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
        }

        items(shortcuts, key = { it.id }) { shortcut ->
            JeelCard(
                modifier = Modifier.clickable {
                    val mods = shortcut.modifiersCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onSendShortcut(mods, shortcut.keyCode)
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(shortcut.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${shortcut.modifiersCsv.replace(",", " + ")} + ${shortcut.keyCode}",
                            style = MonoLabelStyle,
                            color = SignalEmerald
                        )
                        if (shortcut.description.isNotBlank()) {
                            Text(
                                text = shortcut.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row {
                        Button(onClick = {
                            val mods = shortcut.modifiersCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            onSendShortcut(mods, shortcut.keyCode)
                        }) { Text("Run") }
                        IconButton(onClick = { onDeleteShortcut(shortcut.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete shortcut")
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var label by remember { mutableStateOf("") }
        var modifiers by remember { mutableStateOf("CTRL,SHIFT") }
        var keyCode by remember { mutableStateOf("ESC") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Create Custom Shortcut") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label (e.g., Task Manager)") }, singleLine = true)
                    OutlinedTextField(value = modifiers, onValueChange = { modifiers = it }, label = { Text("Modifiers (CTRL,ALT,SHIFT,WIN)") }, singleLine = true)
                    OutlinedTextField(value = keyCode, onValueChange = { keyCode = it }, label = { Text("Key (e.g., ESC, TAB, F4, C)") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddShortcut(label, modifiers, keyCode, desc)
                        showAddDialog = false
                    },
                    enabled = label.isNotBlank() && keyCode.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}
