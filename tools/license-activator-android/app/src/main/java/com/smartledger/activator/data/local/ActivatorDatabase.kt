package com.smartledger.activator.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [IssuedLicenseEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ActivatorDatabase : RoomDatabase() {
    abstract fun issuedLicenseDao(): IssuedLicenseDao

    companion object {
        @Volatile
        private var instance: ActivatorDatabase? = null

        fun getInstance(context: Context): ActivatorDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ActivatorDatabase::class.java,
                    "smartledger_activator.db"
                ).build().also { instance = it }
            }
    }
}
