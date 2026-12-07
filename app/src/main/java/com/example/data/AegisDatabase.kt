package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [UsServerEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AegisDatabase : RoomDatabase() {
    abstract fun usServerDao(): UsServerDao

    companion object {
        @Volatile
        private var instance: AegisDatabase? = null

        fun getInstance(context: Context): AegisDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AegisDatabase::class.java,
                    "aegis_us_vpn.db"
                ).build().also { instance = it }
            }
        }
    }
}
