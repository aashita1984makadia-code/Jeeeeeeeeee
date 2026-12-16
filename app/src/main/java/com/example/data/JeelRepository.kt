package com.example.data

import kotlinx.coroutines.flow.Flow

class JeelRepository(private val dao: JeelDao) {
    val pairedDevices: Flow<List<PairedDeviceEntity>> = dao.observePairedDevices()
    val connectionHistory: Flow<List<ConnectionHistoryEntity>> = dao.observeHistory()
    val customShortcuts: Flow<List<CustomShortcutEntity>> = dao.observeShortcuts()
    val customLayouts: Flow<List<CustomLayoutEntity>> = dao.observeLayouts()

    suspend fun seedDefaultShortcutsIfEmpty() {
        if (dao.countShortcuts() == 0) {
            dao.insertShortcuts(
                listOf(
                    CustomShortcutEntity(label = "Copy", modifiersCsv = "CTRL", keyCode = "C", description = "Copy selection (Windows/Linux)", category = "Edit"),
                    CustomShortcutEntity(label = "Paste", modifiersCsv = "CTRL", keyCode = "V", description = "Paste clipboard (Windows/Linux)", category = "Edit"),
                    CustomShortcutEntity(label = "Switch App", modifiersCsv = "ALT", keyCode = "TAB", description = "Cycle open windows", category = "Window"),
                    CustomShortcutEntity(label = "Show Desktop", modifiersCsv = "WIN", keyCode = "D", description = "Minimize/Restore desktop", category = "Window"),
                    CustomShortcutEntity(label = "Reopen Tab", modifiersCsv = "CTRL,SHIFT", keyCode = "T", description = "Reopen closed browser tab", category = "Browser"),
                    CustomShortcutEntity(label = "Task View", modifiersCsv = "CTRL,ALT", keyCode = "DELETE", description = "System security / Task options", category = "System"),
                    CustomShortcutEntity(label = "Spotlight", modifiersCsv = "WIN", keyCode = "SPACE", description = "macOS Spotlight / Launcher", category = "macOS"),
                    CustomShortcutEntity(label = "Lock Screen", modifiersCsv = "WIN", keyCode = "L", description = "Lock workstation immediately", category = "System")
                )
            )
        }
    }

    suspend fun savePairedDevice(device: PairedDeviceEntity) = dao.upsertPairedDevice(device)
    suspend fun getPairedDevice(deviceId: String): PairedDeviceEntity? = dao.getPairedDevice(deviceId)
    suspend fun removePairedDevice(deviceId: String) = dao.deletePairedDevice(deviceId)
    suspend fun setAutoReconnect(deviceId: String, enabled: Boolean) = dao.updateAutoReconnect(deviceId, enabled)

    suspend fun recordHistory(
        deviceId: String,
        deviceName: String,
        category: String,
        transport: String,
        host: String,
        status: String,
        detail: String = ""
    ) {
        dao.insertHistory(
            ConnectionHistoryEntity(
                deviceId = deviceId,
                deviceName = deviceName,
                category = category,
                transport = transport,
                host = host,
                status = status,
                detail = detail
            )
        )
    }

    suspend fun clearHistory() = dao.clearHistory()

    suspend fun addShortcut(label: String, modifiersCsv: String, keyCode: String, description: String) {
        dao.insertShortcut(
            CustomShortcutEntity(
                label = label.trim(),
                modifiersCsv = modifiersCsv.trim(),
                keyCode = keyCode.trim(),
                description = description.trim(),
                category = "Custom"
            )
        )
    }

    suspend fun deleteShortcut(id: Long) = dao.deleteShortcut(id)

    suspend fun addCustomLayout(name: String, keysCsv: String) {
        dao.insertLayout(CustomLayoutEntity(name = name.trim(), keysCsv = keysCsv.trim()))
    }

    suspend fun deleteCustomLayout(id: Long) = dao.deleteLayout(id)
}
