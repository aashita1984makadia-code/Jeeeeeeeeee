package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPasteGo
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CustomLayoutEntity
import com.example.model.KeyboardLayoutPreset
import com.example.ui.components.JeelCard
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun KeyboardPanel(
    selectedPreset: KeyboardLayoutPreset,
    customLayouts: List<CustomLayoutEntity>,
    onSelectPreset: (KeyboardLayoutPreset) -> Unit,
    onSendKey: (keyCode: String, modifiers: List<String>) -> Unit,
    onSendText: (String) -> Unit,
    onSendClipboard: () -> Unit,
    onAddCustomLayout: (name: String, keysCsv: String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var textBuffer by remember { mutableStateOf("") }
    var ctrlActive by remember { mutableStateOf(false) }
    var altActive by remember { mutableStateOf(false) }
    var shiftActive by remember { mutableStateOf(false) }
    var winActive by remember { mutableStateOf(false) }
    var activeCustomLayout by remember { mutableStateOf<CustomLayoutEntity?>(null) }
    var showCreateLayout by remember { mutableStateOf(false) }

    fun activeModifiers(): List<String> = buildList {
        if (ctrlActive) add("CTRL")
        if (altActive) add("ALT")
        if (shiftActive) add("SHIFT")
        if (winActive) add("WIN")
    }

    fun triggerKey(code: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSendKey(code, activeModifiers())
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Layout Switcher
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(KeyboardLayoutPreset.entries) { preset ->
                FilterChip(
                    selected = activeCustomLayout == null && selectedPreset == preset,
                    onClick = {
                        activeCustomLayout = null
                        onSelectPreset(preset)
                    },
                    label = { Text(preset.displayName) }
                )
            }
            items(customLayouts, key = { it.id }) { layout ->
                FilterChip(
                    selected = activeCustomLayout?.id == layout.id,
                    onClick = { activeCustomLayout = layout },
                    label = { Text(layout.name) }
                )
            }
            item {
                FilterChip(
                    selected = false,
                    onClick = { showCreateLayout = true },
                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Custom Layout") }
                )
            }
        }

        // Direct Text & Clipboard Sender
        JeelCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = textBuffer,
                    onValueChange = { textBuffer = it },
                    placeholder = { Text("Type text or command to send...") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("keyboard_text_input")
                )
                IconButton(
                    onClick = {
                        if (textBuffer.isNotEmpty()) {
                            onSendText(textBuffer)
                            textBuffer = ""
                        }
                    },
                    modifier = Modifier.testTag("send_text_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send text")
                }
                IconButton(
                    onClick = onSendClipboard,
                    modifier = Modifier.testTag("send_clipboard_button")
                ) {
                    Icon(Icons.Default.ContentPasteGo, contentDescription = "Send clipboard")
                }
            }
        }

        // Sticky Modifier Keys (CTRL, ALT, SHIFT, WIN)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ModifierKeyCap("CTRL", ctrlActive, Modifier.weight(1f)) { ctrlActive = !ctrlActive }
            ModifierKeyCap("ALT", altActive, Modifier.weight(1f)) { altActive = !altActive }
            ModifierKeyCap("SHIFT", shiftActive, Modifier.weight(1f)) { shiftActive = !shiftActive }
            ModifierKeyCap("WIN", winActive, Modifier.weight(1f)) { winActive = !winActive }
        }

        val custom = activeCustomLayout
        if (custom != null) {
            val pairs = custom.keysCsv.split(",").mapNotNull { token ->
                val parts = token.trim().split(":")
                if (parts.isNotEmpty() && parts[0].isNotBlank()) {
                    parts[0] to (parts.getOrNull(1) ?: parts[0])
                } else null
            }
            JeelCard {
                Text(custom.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                pairs.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        row.forEach { (label, code) ->
                            KeyCap(label, Modifier.weight(1f)) { triggerKey(code) }
                        }
                    }
                }
            }
        } else {
            when (selectedPreset) {
                KeyboardLayoutPreset.NUMPAD_ONLY -> {
                    NumpadBlock(onKey = ::triggerKey)
                }
                KeyboardLayoutPreset.DEVELOPER_TERMINAL -> {
                    DeveloperKeysBlock(onKey = ::triggerKey)
                    FullQwertyBlock(shiftActive = shiftActive, onKey = ::triggerKey)
                }
                KeyboardLayoutPreset.MEDIA_DECK -> {
                    PresentationDeckBlock(onKey = ::triggerKey)
                }
                KeyboardLayoutPreset.COMPACT_SHORTCUTS -> {
                    FunctionRowBlock(onKey = ::triggerKey)
                    NavigationClusterBlock(onKey = ::triggerKey)
                }
                KeyboardLayoutPreset.STANDARD_QWERTY -> {
                    FunctionRowBlock(onKey = ::triggerKey)
                    FullQwertyBlock(shiftActive = shiftActive, onKey = ::triggerKey)
                    NavigationClusterBlock(onKey = ::triggerKey)
                    NumpadBlock(onKey = ::triggerKey)
                }
            }
        }
    }

    if (showCreateLayout) {
        var layoutName by remember { mutableStateOf("") }
        var keysCsv by remember { mutableStateOf("Undo:Z, Save:S, Find:F, Run:F5, Term:GRAVE, Esc:ESC") }
        AlertDialog(
            onDismissRequest = { showCreateLayout = false },
            title = { Text("Create Custom Key Layout") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = layoutName,
                        onValueChange = { layoutName = it },
                        label = { Text("Layout Name (e.g., Video Editor)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = keysCsv,
                        onValueChange = { keysCsv = it },
                        label = { Text("Keys (Label:KeyCode, comma-separated)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomLayout(layoutName, keysCsv)
                        showCreateLayout = false
                    },
                    enabled = layoutName.isNotBlank() && keysCsv.isNotBlank()
                ) { Text("Save Layout") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateLayout = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FunctionRowBlock(onKey: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KeyCap("ESC", Modifier.weight(1.2f)) { onKey("ESC") }
            (1..6).forEach { n -> KeyCap("F$n", Modifier.weight(1f)) { onKey("F$n") } }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (7..12).forEach { n -> KeyCap("F$n", Modifier.weight(1f)) { onKey("F$n") } }
            KeyCap("DEL", Modifier.weight(1.2f)) { onKey("DELETE") }
        }
    }
}

@Composable
private fun FullQwertyBlock(shiftActive: Boolean, onKey: (String) -> Unit) {
    val rowNums = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    val row1 = listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P")
    val row2 = listOf("A", "S", "D", "F", "G", "H", "J", "K", "L")
    val row3 = listOf("Z", "X", "C", "V", "B", "N", "M", ",", ".")

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            rowNums.forEach { k ->
                KeyCap(k, Modifier.weight(1f)) { onKey(k) }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row1.forEach { k ->
                val disp = if (shiftActive) k else k.lowercase()
                KeyCap(disp, Modifier.weight(1f)) { onKey(k) }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KeyCap("TAB", Modifier.weight(1.3f)) { onKey("TAB") }
            row2.forEach { k ->
                val disp = if (shiftActive) k else k.lowercase()
                KeyCap(disp, Modifier.weight(1f)) { onKey(k) }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row3.forEach { k ->
                val disp = if (shiftActive && k.length == 1 && k[0].isLetter()) k else if (k[0].isLetter()) k.lowercase() else k
                KeyCap(disp, Modifier.weight(1f)) { onKey(k) }
            }
            KeyCapIcon(
                icon = { Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace", modifier = Modifier.size(16.dp)) },
                modifier = Modifier.weight(1.5f)
            ) { onKey("BACKSPACE") }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KeyCap("-", Modifier.weight(1f)) { onKey("-") }
            KeyCap("/", Modifier.weight(1f)) { onKey("/") }
            KeyCap("SPACE", Modifier.weight(4f)) { onKey("SPACE") }
            KeyCap(":", Modifier.weight(1f)) { onKey(";") }
            KeyCapIcon(
                icon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardReturn, contentDescription = "Enter", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("RET", style = MaterialTheme.typography.labelSmall)
                    }
                },
                modifier = Modifier.weight(2f)
            ) { onKey("ENTER") }
        }
    }
}

@Composable
private fun NavigationClusterBlock(onKey: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KeyCap("INS", Modifier.weight(1f)) { onKey("INSERT") }
                KeyCap("HOME", Modifier.weight(1f)) { onKey("HOME") }
                KeyCap("PGUP", Modifier.weight(1f)) { onKey("PGUP") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KeyCap("PRTSC", Modifier.weight(1f)) { onKey("PRINTSCREEN") }
                KeyCap("END", Modifier.weight(1f)) { onKey("END") }
                KeyCap("PGDN", Modifier.weight(1f)) { onKey("PGDN") }
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Spacer(Modifier.weight(1f))
                KeyCapIcon(
                    icon = { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Up", modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f)
                ) { onKey("UP") }
                Spacer(Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KeyCapIcon(
                    icon = { Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Left", modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f)
                ) { onKey("LEFT") }
                KeyCapIcon(
                    icon = { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Down", modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f)
                ) { onKey("DOWN") }
                KeyCapIcon(
                    icon = { Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Right", modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f)
                ) { onKey("RIGHT") }
            }
        }
    }
}

@Composable
private fun NumpadBlock(onKey: (String) -> Unit) {
    JeelCard {
        Text("Number Pad", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(6.dp))
        val rows = listOf(
            listOf("NUM", "/", "*", "-"),
            listOf("7", "8", "9", "+"),
            listOf("4", "5", "6", "BACKSPACE"),
            listOf("1", "2", "3", "ENTER"),
            listOf("0", "00", ".", "TAB")
        )
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            rows.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { k ->
                        val label = when (k) {
                            "BACKSPACE" -> "BKSP"
                            "ENTER" -> "ENT"
                            else -> k
                        }
                        KeyCap(label, Modifier.weight(1f)) {
                            if (k == "00") {
                                onKey("0"); onKey("0")
                            } else onKey(k)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeveloperKeysBlock(onKey: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf("~", "|", "\\", "{", "}", "[", "]", "=").forEach { sym ->
            KeyCap(sym, Modifier.weight(1f)) { onKey(sym) }
        }
    }
}

@Composable
private fun PresentationDeckBlock(onKey: (String) -> Unit) {
    JeelCard {
        Text("Presentation & Slides", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { onKey("F5") }, modifier = Modifier.weight(1f)) { Text("Start Slide (F5)") }
            FilledTonalButton(onClick = { onKey("ESC") }, modifier = Modifier.weight(1f)) { Text("Exit (ESC)") }
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onKey("LEFT") }, modifier = Modifier.weight(1f)) { Text("Previous") }
            Button(onClick = { onKey("RIGHT") }, modifier = Modifier.weight(1f)) { Text("Next Slide") }
        }
    }
}

@Composable
private fun ModifierKeyCap(label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .clickable { onClick() }
            .testTag("key_mod_$label"),
        shape = RoundedCornerShape(10.dp),
        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun KeyCap(label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(9.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun KeyCapIcon(icon: @Composable () -> Unit, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(9.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Box(contentAlignment = Alignment.Center) { icon() }
    }
}
