package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        QrHistoryEntity::class,
        TranslationHistoryEntity::class,
        TransferLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ToolCutsDatabase : RoomDatabase() {
    abstract fun toolCutsDao(): ToolCutsDao

    companion object {
        @Volatile
        private var INSTANCE: ToolCutsDatabase? = null

        fun getInstance(context: Context): ToolCutsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ToolCutsDatabase::class.java,
                    "toolcuts_raft.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
