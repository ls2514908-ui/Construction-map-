package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SaltilloZoneEntity::class,
        TabuladorEntity::class,
        ContractorEntity::class,
        ProjectEntity::class,
        ClientContactEntity::class,
        SyncQueueEntity::class,
        AppMetaEntity::class,
        PushAlertEntity::class,
        UserPostEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): ConstructionMapDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        @Volatile
        internal var dbNameOverrideForTesting: String? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val dbName = dbNameOverrideForTesting ?: "construction_map_saltillo.db"
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    dbName
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }

        internal fun closeAndClearForTesting() {
            synchronized(this) {
                try {
                    INSTANCE?.close()
                } catch (_: Throwable) {
                }
                INSTANCE = null
            }
        }
    }
}
