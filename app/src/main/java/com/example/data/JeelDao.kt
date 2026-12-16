package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface JeelDao {
    @Query("SELECT * FROM paired_devices ORDER BY lastConnectedMs DESC")
    fun observePairedDevices(): Flow<List<PairedDeviceEntity>>

    @Query("SELECT * FROM paired_devices WHERE deviceId = :deviceId LIMIT 1")
    suspend fun getPairedDevice(deviceId: String): PairedDeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPairedDevice(device: PairedDeviceEntity)

    @Query("DELETE FROM paired_devices WHERE deviceId = :deviceId")
    suspend fun deletePairedDevice(deviceId: String)

    @Query("UPDATE paired_devices SET autoReconnect = :enabled WHERE deviceId = :deviceId")
    suspend fun updateAutoReconnect(deviceId: String, enabled: Boolean)

    @Query("SELECT * FROM connection_history ORDER BY timestampMs DESC LIMIT 100")
    fun observeHistory(): Flow<List<ConnectionHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: ConnectionHistoryEntity)

    @Query("DELETE FROM connection_history")
    suspend fun clearHistory()

    @Query("SELECT * FROM custom_shortcuts ORDER BY id ASC")
    fun observeShortcuts(): Flow<List<CustomShortcutEntity>>

    @Query("SELECT COUNT(*) FROM custom_shortcuts")
    suspend fun countShortcuts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShortcut(shortcut: CustomShortcutEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShortcuts(shortcuts: List<CustomShortcutEntity>)

    @Query("DELETE FROM custom_shortcuts WHERE id = :id")
    suspend fun deleteShortcut(id: Long)

    @Query("SELECT * FROM custom_layouts ORDER BY createdAtMs DESC")
    fun observeLayouts(): Flow<List<CustomLayoutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLayout(layout: CustomLayoutEntity)

    @Query("DELETE FROM custom_layouts WHERE id = :id")
    suspend fun deleteLayout(id: Long)
}
