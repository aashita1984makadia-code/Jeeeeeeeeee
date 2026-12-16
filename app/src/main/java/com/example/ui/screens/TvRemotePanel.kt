package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Input
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.JeelCard

@Composable
fun TvRemotePanel(
    onTvAction: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    fun fire(action: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onTvAction(action)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Utility Row (Power, Input, Mute)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            FilledTonalIconButton(
                onClick = { fire("POWER") },
                modifier = Modifier
                    .size(56.dp)
                    .testTag("tv_power")
            ) {
                Icon(Icons.Default.PowerSettingsNew, contentDescription = "Power", tint = MaterialTheme.colorScheme.error)
            }
            FilledTonalIconButton(
                onClick = { fire("INPUT") },
                modifier = Modifier
                    .size(56.dp)
                    .testTag("tv_input")
            ) {
                Icon(Icons.Default.Input, contentDescription = "Input Source")
            }
            FilledTonalIconButton(
                onClick = { fire("MUTE") },
                modifier = Modifier
                    .size(56.dp)
                    .testTag("tv_mute")
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = "Mute")
            }
        }

        // Ergonomic D-Pad
        Surface(
            modifier = Modifier.size(230.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                FilledTonalIconButton(
                    onClick = { fire("UP") },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(56.dp)
                        .testTag("tv_dpad_up")
                ) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Up") }

                FilledTonalIconButton(
                    onClick = { fire("DOWN") },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .size(56.dp)
                        .testTag("tv_dpad_down")
                ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Down") }

                FilledTonalIconButton(
                    onClick = { fire("LEFT") },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(56.dp)
                        .testTag("tv_dpad_left")
                ) { Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Left") }

                FilledTonalIconButton(
                    onClick = { fire("RIGHT") },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(56.dp)
                        .testTag("tv_dpad_right")
                ) { Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Right") }

                Button(
                    onClick = { fire("OK") },
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(74.dp)
                        .testTag("tv_dpad_ok")
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Navigation Row: Back, Home, Menu
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = { fire("BACK") },
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("tv_back")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Back")
            }
            FilledTonalButton(
                onClick = { fire("HOME") },
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("tv_home")
            ) {
                Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Home")
            }
            FilledTonalButton(
                onClick = { fire("MENU") },
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("tv_menu")
            ) {
                Icon(Icons.Default.Menu, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Menu")
            }
        }

        // Volume & Channel Rockers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            JeelCard(modifier = Modifier.weight(1f)) {
                Text("Volume", style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    FilledTonalIconButton(onClick = { fire("VOL_DOWN") }, modifier = Modifier.testTag("tv_vol_down")) {
                        Icon(Icons.Default.VolumeDown, contentDescription = "Volume Down")
                    }
                    FilledTonalIconButton(onClick = { fire("VOL_UP") }, modifier = Modifier.testTag("tv_vol_up")) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Volume Up")
                    }
                }
            }

            JeelCard(modifier = Modifier.weight(1f)) {
                Text("Channel", style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    FilledTonalButton(onClick = { fire("CH_DOWN") }, modifier = Modifier.testTag("tv_ch_down")) {
                        Text("CH -")
                    }
                    FilledTonalButton(onClick = { fire("CH_UP") }, modifier = Modifier.testTag("tv_ch_up")) {
                        Text("CH +")
                    }
                }
            }
        }

        // Media Playback Controls
        JeelCard {
            Text("Media Playback", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilledTonalIconButton(onClick = { fire("PREV") }, modifier = Modifier.testTag("tv_prev")) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Previous")
                }
                FilledTonalIconButton(onClick = { fire("REWIND") }, modifier = Modifier.testTag("tv_rew")) {
                    Icon(Icons.Default.FastRewind, contentDescription = "Rewind")
                }
                Button(
                    onClick = { fire("PLAY_PAUSE") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("tv_play_pause")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Play/Pause")
                }
                FilledTonalIconButton(onClick = { fire("STOP") }, modifier = Modifier.testTag("tv_stop")) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop")
                }
                FilledTonalIconButton(onClick = { fire("FAST_FORWARD") }, modifier = Modifier.testTag("tv_ff")) {
                    Icon(Icons.Default.FastForward, contentDescription = "Fast Forward")
                }
                FilledTonalIconButton(onClick = { fire("NEXT") }, modifier = Modifier.testTag("tv_next")) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next")
                }
            }
        }
    }
}
