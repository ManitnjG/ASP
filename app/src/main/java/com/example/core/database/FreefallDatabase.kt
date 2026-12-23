package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TaskEntity::class,
        TaskStepEntity::class,
        ActionLogEntity::class,
        ProviderConfigEntity::class,
        ExcludedAppEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FreefallDatabase : RoomDatabase() {
    abstract fun freefallDao(): FreefallDao

    companion object {
        @Volatile
        private var INSTANCE: FreefallDatabase? = null

        fun getInstance(context: Context): FreefallDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FreefallDatabase::class.java,
                    "freefall_android.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
