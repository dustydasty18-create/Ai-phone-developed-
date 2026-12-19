package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [RoutineEntity::class, RunHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PhoneAgentDatabase : RoomDatabase() {
    abstract fun routineDao(): RoutineDao
    abstract fun runHistoryDao(): RunHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: PhoneAgentDatabase? = null

        fun getInstance(context: Context): PhoneAgentDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PhoneAgentDatabase::class.java,
                    "phone_agent.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
