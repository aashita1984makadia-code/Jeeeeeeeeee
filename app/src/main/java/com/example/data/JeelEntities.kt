package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "paired_devices")
data class PairedDeviceEntity(
    @PrimaryKey val deviceId: String,
    val name: String,
    val category: String,
    val host: String,
    val port: Int,
    val httpPort: Int = 47892,
    val transport: String,
    val pin: String = "",
    val relayRoomId: String = "",
    val bluetoothAddress: String = "",
    val autoReconnect: Boolean = true,
    val lastConnectedMs: Long = System.currentTimeMillis(),
    val lastBatteryPercent: Int? = null
)

@Entity(tableName = "connection_history")
data class ConnectionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val deviceName: String,
    val category: String,
    val transport: String,
    val host: String,
    val status: String,
    val detail: String = "",
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_shortcuts")
data class CustomShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val modifiersCsv: String, // e.g., "CTRL,ALT"
    val keyCode: String,      // e.g., "DELETE"
    val description: String,
    val category: String = "System"
)

@Entity(tableName = "custom_layouts")
data class CustomLayoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val keysCsv: String, // comma-separated label:keyCode pairs
    val createdAtMs: Long = System.currentTimeMillis()
)
