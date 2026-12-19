package com.example.data

import kotlinx.coroutines.flow.Flow

class AgentRepository(
    private val routineDao: RoutineDao,
    private val runHistoryDao: RunHistoryDao
) {
    val routines: Flow<List<RoutineEntity>> = routineDao.observeAll()
    val history: Flow<List<RunHistoryEntity>> = runHistoryDao.observeAll()

    suspend fun seedStarterRoutinesIfEmpty() {
        if (routineDao.count() > 0) return
        val starters = listOf(
            RoutineEntity(
                title = "Open Display Settings",
                goal = "Open Android Display settings so I can check brightness and dark theme options.",
                category = "System",
                iconKey = "display",
                isPinned = true
            ),
            RoutineEntity(
                title = "Check Battery & Usage",
                goal = "Open Battery settings and summarize the current battery level and top usage info.",
                category = "System",
                iconKey = "battery",
                isPinned = true
            ),
            RoutineEntity(
                title = "Manage Wi-Fi Networks",
                goal = "Open Wi-Fi settings and pause when the available networks list is visible.",
                category = "System",
                iconKey = "wifi"
            ),
            RoutineEntity(
                title = "Check Alarms",
                goal = "Open the Clock alarms screen so I can view or toggle my morning alarms.",
                category = "Productivity",
                iconKey = "alarm"
            ),
            RoutineEntity(
                title = "Search YouTube Rain",
                goal = "Open YouTube and search for relaxing rain sounds for focus.",
                category = "Media",
                iconKey = "media"
            ),
            RoutineEntity(
                title = "Review Storage Space",
                goal = "Open device Storage settings and report how much free storage is available.",
                category = "System",
                iconKey = "storage"
            )
        )
        routineDao.insertAll(starters)
    }

    suspend fun saveRoutine(
        title: String,
        goal: String,
        category: String,
        iconKey: String = "bolt",
        isPinned: Boolean = false
    ) {
        routineDao.insert(
            RoutineEntity(
                title = title.trim(),
                goal = goal.trim(),
                category = category,
                iconKey = iconKey,
                isPinned = isPinned
            )
        )
    }

    suspend fun togglePin(routine: RoutineEntity) {
        routineDao.update(routine.copy(isPinned = !routine.isPinned))
    }

    suspend fun deleteRoutine(routine: RoutineEntity) {
        routineDao.delete(routine)
    }

    suspend fun markRoutineRun(id: Long) {
        routineDao.markRun(id, System.currentTimeMillis())
    }

    suspend fun recordHistory(entry: RunHistoryEntity) {
        runHistoryDao.insert(entry)
    }

    suspend fun deleteHistoryItem(id: Long) {
        runHistoryDao.deleteById(id)
    }

    suspend fun clearHistory() {
        runHistoryDao.clearAll()
    }
}
