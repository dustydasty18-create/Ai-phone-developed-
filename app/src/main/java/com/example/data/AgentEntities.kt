package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val goal: String,
    val category: String,
    val iconKey: String = "bolt",
    val isPinned: Boolean = false,
    val runCount: Int = 0,
    val lastRunAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "run_history")
data class RunHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goal: String,
    val status: String,
    val stepsCount: Int,
    val durationMs: Long,
    val summary: String,
    val modelUsed: String,
    val traceLog: String,
    val timestamp: Long = System.currentTimeMillis()
)
