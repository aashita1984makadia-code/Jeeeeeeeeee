package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.JeelSettings
import com.example.ui.components.JeelCard
import com.example.ui.theme.MonoLabelStyle

@Composable
fun MousePanel(
    settings: JeelSettings,
    onMove: (Float, Float) -> Unit,
    onClick: (button: String, doubleClick: Boolean) -> Unit,
    onScroll: (Float, Float) -> Unit,
    onDrag: (Float, Float) -> Unit,
    onUpdateSensitivity: (sens: Float, scroll: Float, natural: Boolean, tapClick: Boolean) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var dragLock by remember { mutableStateOf(false) }
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
    val accentColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Touchpad + Vertical Scroll Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("mouse_touchpad_surface"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (dragLock) 2.dp else 1.dp,
                    color = if (dragLock) accentColor else MaterialTheme.colorScheme.outline
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(dragLock, settings.tapToClick) {
                            detectTapGestures(
                                onTap = {
                                    if (settings.tapToClick) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onClick("LEFT", false)
                                    }
                                },
                                onDoubleTap = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onClick("LEFT", true)
                                },
                                onLongPress = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onClick("RIGHT", false)
                                }
                            )
                        }
                        .pointerInput(dragLock) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                if (dragLock) {
                                    onDrag(dragAmount.x, dragAmount.y)
                                } else {
                                    onMove(dragAmount.x, dragAmount.y)
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val step = 28.dp.toPx()
                        var x = step
                        while (x < size.width) {
                            var y = step
                            while (y < size.height) {
                                drawCircle(color = gridColor, radius = 1.6f, center = Offset(x, y))
                                y += step
                            }
                            x += step
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (dragLock) Icons.Default.DragIndicator else Icons.Default.Mouse,
                            contentDescription = "Touchpad",
                            tint = accentColor.copy(alpha = 0.65f)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (dragLock) "DRAG & DROP LOCK ACTIVE" else "PRECISION TOUCHPAD",
                            style = MonoLabelStyle,
                            color = if (dragLock) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Tap = Click • Double-Tap = 2x Click • Long-Press = Right Click",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Dedicated Vertical Scroll Rail
            Surface(
                modifier = Modifier
                    .width(52.dp)
                    .fillMaxHeight()
                    .testTag("mouse_scroll_rail")
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onScroll(0f, dragAmount.y * 0.25f)
                        }
                    },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "S\nC\nR\nO\nL\nL",
                        style = MonoLabelStyle,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Physical Mouse Buttons + Drag Lock + Double Click
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = { onClick("LEFT", false) },
                modifier = Modifier
                    .weight(1.2f)
                    .height(52.dp)
                    .testTag("mouse_left_click")
            ) { Text("Left", fontWeight = FontWeight.Bold) }

            FilledTonalButton(
                onClick = { onClick("MIDDLE", false) },
                modifier = Modifier
                    .weight(0.8f)
                    .height(52.dp)
                    .testTag("mouse_middle_click")
            ) { Text("Mid") }

            FilledTonalButton(
                onClick = { onClick("RIGHT", false) },
                modifier = Modifier
                    .weight(1.2f)
                    .height(52.dp)
                    .testTag("mouse_right_click")
            ) { Text("Right", fontWeight = FontWeight.Bold) }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { dragLock = !dragLock },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (dragLock) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (dragLock) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("mouse_drag_lock")
            ) {
                Text(if (dragLock) "Drag Lock: ON" else "Drag & Drop Lock")
            }
            FilledTonalButton(
                onClick = { onClick("LEFT", true) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("mouse_double_click")
            ) {
                Text("Double Click")
            }
        }

        // Sensitivity & Behavior Tuning
        JeelCard {
            Text("Pointer & Scroll Calibration", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Cursor Sensitivity", style = MaterialTheme.typography.bodyMedium)
                Text("${String.format("%.1f", settings.mouseSensitivity)}x", style = MonoLabelStyle, color = accentColor)
            }
            Slider(
                value = settings.mouseSensitivity,
                onValueChange = {
                    onUpdateSensitivity(it, settings.scrollSpeed, settings.naturalScroll, settings.tapToClick)
                },
                valueRange = 0.5f..4.0f
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Scroll Speed", style = MaterialTheme.typography.bodyMedium)
                Text("${String.format("%.1f", settings.scrollSpeed)}x", style = MonoLabelStyle, color = accentColor)
            }
            Slider(
                value = settings.scrollSpeed,
                onValueChange = {
                    onUpdateSensitivity(settings.mouseSensitivity, it, settings.naturalScroll, settings.tapToClick)
                },
                valueRange = 0.5f..3.0f
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Tap-to-Click", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = settings.tapToClick,
                    onCheckedChange = {
                        onUpdateSensitivity(settings.mouseSensitivity, settings.scrollSpeed, settings.naturalScroll, it)
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Natural Scroll Direction", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = settings.naturalScroll,
                    onCheckedChange = {
                        onUpdateSensitivity(settings.mouseSensitivity, settings.scrollSpeed, it, settings.tapToClick)
                    }
                )
            }
        }
    }
}
