package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PairedDeviceEntity::class,
        ConnectionHistoryEntity::class,
        CustomShortcutEntity::class,
        CustomLayoutEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class JeelDatabase : RoomDatabase() {
    abstract fun jeelDao(): JeelDao

    companion object {
        @Volatile
        private var INSTANCE: JeelDatabase? = null

        fun getInstance(context: Context): JeelDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JeelDatabase::class.java,
                    "jeel_wireless_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
