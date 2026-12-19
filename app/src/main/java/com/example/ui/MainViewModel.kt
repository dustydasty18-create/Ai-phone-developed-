package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.agent.AgentAction
import com.example.agent.AgentStepLog
import com.example.agent.LogType
import com.example.agent.PendingConfirmation
import com.example.agent.PhoneAgentService
import com.example.agent.RefinedRoutineResult
import com.example.agent.RunStatus
import com.example.ai.GeminiAgentBrain
import com.example.ai.getDebugAppCheckToken
import com.example.data.AgentRepository
import com.example.data.AgentSettings
import com.example.data.AgentSettingsStore
import com.example.data.PhoneAgentDatabase
import com.example.data.RoutineEntity
import com.example.data.RunHistoryEntity
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppDestination(val label: String) {
    CONSOLE("Console"),
    ROUTINES("Routines"),
    HISTORY("History"),
    SETTINGS("Settings")
}

data class ConsoleUiState(
    val goalInput: String = "",
    val runStatus: RunStatus = RunStatus.IDLE,
    val currentStep: Int = 0,
    val maxSteps: Int = 30,
    val lastSummary: String = "",
    val errorBanner: String? = null,
    val infoMessage: String? = null,
    val logs: List<AgentStepLog> = emptyList(),
    val planSteps: List<String> = emptyList(),
    val currentPlanIndex: Int = 0,
    val scratchpadMemory: List<String> = emptyList(),
    val pendingConfirmation: PendingConfirmation? = null,
    val isOverlayGranted: Boolean = false,
    val isRefiningRoutine: Boolean = false,
    val refinedSuggestion: RefinedRoutineResult? = null,
    val refineError: String? = null,
    val currentDestination: AppDestination = AppDestination.CONSOLE
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "PhoneAgentVM"
    }

    private val database = PhoneAgentDatabase.getInstance(application)
    private val repository = AgentRepository(database.routineDao(), database.runHistoryDao())
    private val settingsStore = AgentSettingsStore(application)
    private val aiBrain = GeminiAgentBrain()

    val settings: StateFlow<AgentSettings> = settingsStore.settings
    val isServiceConnected: StateFlow<Boolean> = PhoneAgentService.isConnected
    val activePackage: StateFlow<String> = PhoneAgentService.activePackage

    val routines: StateFlow<List<RoutineEntity>> = repository.routines
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<RunHistoryEntity>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(ConsoleUiState())
    val uiState: StateFlow<ConsoleUiState> = _uiState.asStateFlow()

    private var activeRunJob: Job? = null
    private var confirmationDeferred: CompletableDeferred<Boolean>? = null

    init {
        refreshPermissions()
        viewModelScope.launch {
            repository.seedStarterRoutinesIfEmpty()
        }
    }

    fun refreshPermissions() {
        val overlayOk = Settings.canDrawOverlays(getApplication())
        _uiState.update { it.copy(isOverlayGranted = overlayOk) }
    }

    fun navigateTo(destination: AppDestination) {
        _uiState.update { it.copy(currentDestination = destination, errorBanner = null) }
    }

    fun updateGoalInput(value: String) {
        _uiState.update { it.copy(goalInput = value, errorBanner = null) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(errorBanner = null, infoMessage = null) }
    }

    fun clearLogs() {
        _uiState.update {
            it.copy(
                logs = emptyList(),
                planSteps = emptyList(),
                currentPlanIndex = 0,
                scratchpadMemory = emptyList(),
                lastSummary = "",
                currentStep = 0,
                errorBanner = null,
                runStatus = if (it.runStatus == RunStatus.RUNNING) RunStatus.RUNNING else RunStatus.IDLE
            )
        }
    }

    fun updateSettings(transform: (AgentSettings) -> AgentSettings) {
        settingsStore.update(transform)
    }

    fun setThemeMode(mode: ThemeMode) {
        settingsStore.update { it.copy(themeMode = mode) }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        getApplication<Application>().startActivity(intent)
    }

    fun openOverlaySettings() {
        val app = getApplication<Application>()
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${app.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(intent)
    }

    fun getLocalDebugToken(): String? = getDebugAppCheckToken(getApplication())

    fun openAppInfoSettings() {
        val app = getApplication<Application>()
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", app.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(intent)
    }

    fun saveRoutine(title: String, goal: String, category: String) {
        if (title.isBlank() || goal.isBlank()) return
        viewModelScope.launch {
            val iconKey = when (category) {
                "System" -> "settings"
                "Media" -> "media"
                "Productivity" -> "alarm"
                else -> "bolt"
            }
            repository.saveRoutine(title, goal, category, iconKey)
            _uiState.update {
                it.copy(
                    infoMessage = "Saved routine \"$title\"",
                    refinedSuggestion = null,
                    refineError = null
                )
            }
        }
    }

    fun clearRefinedSuggestion() {
        _uiState.update { it.copy(refinedSuggestion = null, refineError = null) }
    }

    fun refineRoutineWithAi(rawGoal: String) {
        if (rawGoal.isBlank()) {
            _uiState.update { it.copy(refineError = "Enter a goal description first.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRefiningRoutine = true, refineError = null) }
            try {
                val refined = aiBrain.refineRoutineGoal(rawGoal)
                _uiState.update {
                    it.copy(isRefiningRoutine = false, refinedSuggestion = refined)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Refine routine timed out", e)
                _uiState.update {
                    it.copy(
                        isRefiningRoutine = false,
                        refineError = "Gemini timed out while refining. Please try again."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Refine routine failed", e)
                _uiState.update {
                    it.copy(
                        isRefiningRoutine = false,
                        refineError = e.localizedMessage ?: "Failed to refine routine with AI."
                    )
                }
            }
        }
    }

    fun toggleRoutinePin(routine: RoutineEntity) {
        viewModelScope.launch { repository.togglePin(routine) }
    }

    fun deleteRoutine(routine: RoutineEntity) {
        viewModelScope.launch { repository.deleteRoutine(routine) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteHistoryItem(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { repository.clearHistory() }
    }

    fun runRoutine(routine: RoutineEntity) {
        viewModelScope.launch {
            repository.markRoutineRun(routine.id)
        }
        _uiState.update {
            it.copy(
                goalInput = routine.goal,
                currentDestination = AppDestination.CONSOLE
            )
        }
        startAutomation(routine.goal)
    }

    fun respondToConfirmation(approved: Boolean) {
        confirmationDeferred?.complete(approved)
        confirmationDeferred = null
        _uiState.update {
            it.copy(
                pendingConfirmation = null,
                runStatus = if (approved) RunStatus.RUNNING else RunStatus.STOPPED
            )
        }
    }

    fun stopAutomation() {
        confirmationDeferred?.complete(false)
        confirmationDeferred = null
        activeRunJob?.cancel()
        activeRunJob = null
        PhoneAgentService.instance?.hideOverlay()
        appendLog(
            step = _uiState.value.currentStep,
            type = LogType.INFO,
            title = "Automation stopped",
            detail = "Stopped manually by user."
        )
        _uiState.update {
            it.copy(
                runStatus = RunStatus.STOPPED,
                pendingConfirmation = null
            )
        }
    }

    fun startAutomation(goalOverride: String? = null) {
        val goal = (goalOverride ?: _uiState.value.goalInput).trim()
        if (goal.isBlank()) {
            _uiState.update { it.copy(errorBanner = "Enter an automation command first.") }
            return
        }

        val service = PhoneAgentService.instance
        if (service == null) {
            _uiState.update {
                it.copy(
                    errorBanner = "Enable PhoneAgent Accessibility Service in Settings before running."
                )
            }
            return
        }

        activeRunJob?.cancel()
        val cfg = settings.value
        val startTimeMs = System.currentTimeMillis()
        var stepsTaken = 0
        var lastModel = if (cfg.highSpeedMode) "gemini-3.5-flash-lite" else "gemini-4-hydrogen"
        var finalStatus = RunStatus.STOPPED
        var finalSummary = ""

        _uiState.update {
            it.copy(
                goalInput = goal,
                runStatus = RunStatus.RUNNING,
                currentStep = 0,
                maxSteps = cfg.maxSteps,
                lastSummary = "",
                errorBanner = null,
                infoMessage = null,
                pendingConfirmation = null,
                planSteps = emptyList(),
                currentPlanIndex = 0,
                scratchpadMemory = emptyList(),
                logs = listOf(
                    AgentStepLog(
                        stepNumber = 0,
                        type = LogType.INFO,
                        title = "Session started",
                        detail = goal
                    )
                )
            )
        }

        if (cfg.floatingOverlayEnabled && Settings.canDrawOverlays(getApplication())) {
            service.showOverlay("Starting…") { stopAutomation() }
        }

        activeRunJob = viewModelScope.launch {
            val actionHistory = mutableListOf<String>()
            val scratchpad = mutableListOf<String>()
            var activePlan = emptyList<String>()
            var activePlanIdx = 0
            var lastUiHash = 0
            var unchangedCount = 0
            val appsSummary = withContext(Dispatchers.IO) { service.getInstalledAppsSummary() }
            val screenSize = service.getScreenSize()

            try {
                for (step in 1..cfg.maxSteps) {
                    if (!isActive) break
                    stepsTaken = step
                    _uiState.update { it.copy(currentStep = step) }
                    service.updateOverlay("Step $step/${cfg.maxSteps}: Scanning")

                    val uiTree = service.scanScreenElements()
                    val currentUiHash = uiTree.hashCode()
                    if (step > 1 && currentUiHash == lastUiHash) {
                        unchangedCount++
                    } else {
                        unchangedCount = 0
                    }
                    lastUiHash = currentUiHash
                    val stuckWarning = when {
                        unchangedCount >= 2 ->
                            "Screen has not changed for $unchangedCount consecutive steps! Try a different approach: scroll_down, press_back, tap_xy, paste_clipboard, or launch_app."
                        actionHistory.lastOrNull()?.endsWith("-> false") == true ->
                            "The previous action (${actionHistory.last()}) failed! Adapt using tap_xy, scroll_down, copy_text + paste_clipboard, or press_back."
                        else -> null
                    }

                    val screenshot = if (cfg.useVisionScreenshots) {
                        service.takeScaledScreenshot()
                    } else {
                        null
                    }

                    appendLog(
                        step = step,
                        type = LogType.OBSERVE,
                        title = if (screenshot != null) "Screen captured + UI tree" else "UI tree scanned",
                        detail = "Resolution ${screenSize.first}x${screenSize.second}"
                    )

                    val stepStart = System.currentTimeMillis()
                    val (action, modelUsed) = try {
                        aiBrain.decideNextAction(
                            goal = goal,
                            screenSize = screenSize,
                            installedApps = appsSummary,
                            uiTreeText = uiTree,
                            screenshot = screenshot,
                            history = actionHistory,
                            currentPlan = activePlan,
                            currentPlanIndex = activePlanIdx,
                            scratchpadMemory = scratchpad,
                            stuckWarning = stuckWarning,
                            safetyGuardEnabled = cfg.safetyGuardEnabled,
                            highSpeedMode = cfg.highSpeedMode,
                            deepPlanningMode = cfg.deepPlanningMode
                        )
                    } finally {
                        screenshot?.recycle()
                    }
                    val latency = System.currentTimeMillis() - stepStart
                    lastModel = modelUsed

                    if (action.planSteps.isNotEmpty()) {
                        activePlan = action.planSteps
                        activePlanIdx = action.currentPlanIndex.coerceIn(0, activePlan.lastIndex)
                    }
                    if (action.memoryNote.isNotBlank() && scratchpad.lastOrNull() != action.memoryNote) {
                        scratchpad.add(action.memoryNote)
                    }
                    _uiState.update {
                        it.copy(
                            planSteps = activePlan,
                            currentPlanIndex = activePlanIdx,
                            scratchpadMemory = scratchpad.toList()
                        )
                    }

                    appendLog(
                        step = step,
                        type = LogType.THINK,
                        title = action.thought,
                        detail = "via $modelUsed",
                        actionBadge = action.action.uppercase(),
                        latencyMs = latency
                    )

                    if (action.action == "done") {
                        finalStatus = RunStatus.COMPLETED
                        finalSummary = action.message.ifBlank { "Automation goal completed." }
                        appendLog(
                            step = step,
                            type = LogType.SUCCESS,
                            title = "Goal complete",
                            detail = finalSummary,
                            actionBadge = "DONE"
                        )
                        break
                    }

                    // Safety Gate check (AI-requested ask_user, high risk, or risky label keyword)
                    val targetElement = if (action.elementId >= 0) {
                        service.getElementById(action.elementId)
                    } else {
                        null
                    }
                    val keywordTriggered = cfg.safetyGuardEnabled &&
                        action.action == "tap_element" &&
                        targetElement != null &&
                        PhoneAgentService.isRiskyLabel(targetElement.label)

                    val needsApproval = action.action == "ask_user" ||
                        (cfg.safetyGuardEnabled && action.riskLevel == "high") ||
                        keywordTriggered

                    if (needsApproval) {
                        val reason = when {
                            action.action == "ask_user" -> action.message.ifBlank { "The agent needs your confirmation to continue." }
                            keywordTriggered -> "About to tap \"${targetElement?.label}\" which looks like a sensitive action."
                            else -> "High-risk action (${action.action}) detected by Safety Guard."
                        }
                        appendLog(
                            step = step,
                            type = LogType.SAFETY,
                            title = "Paused for confirmation",
                            detail = reason,
                            actionBadge = "GUARD"
                        )
                        service.updateOverlay("Needs approval")
                        val deferred = CompletableDeferred<Boolean>()
                        confirmationDeferred = deferred
                        _uiState.update {
                            it.copy(
                                runStatus = RunStatus.PAUSED,
                                pendingConfirmation = PendingConfirmation(
                                    action = action,
                                    reason = reason,
                                    targetLabel = targetElement?.label ?: action.action
                                )
                            )
                        }
                        val approved = deferred.await()
                        if (!approved) {
                            finalStatus = RunStatus.STOPPED
                            finalSummary = "Cancelled by user at safety confirmation."
                            appendLog(
                                step = step,
                                type = LogType.INFO,
                                title = "Cancelled at safety gate",
                                detail = finalSummary
                            )
                            break
                        }
                        if (action.action == "ask_user") {
                            actionHistory.add("user_approved(${action.message})")
                            delay(cfg.stepDelayMs)
                            continue
                        }
                    }

                    // Execute action
                    service.updateOverlay("Step $step: ${action.action}")
                    val resultSummary = executeAction(service, action)
                    actionHistory.add(resultSummary)
                    appendLog(
                        step = step,
                        type = LogType.ACT,
                        title = "Executed ${action.action}",
                        detail = resultSummary,
                        actionBadge = action.action.uppercase()
                    )

                    if (step == cfg.maxSteps) {
                        finalStatus = RunStatus.STOPPED
                        finalSummary = "Reached max step limit (${cfg.maxSteps})."
                        appendLog(
                            step = step,
                            type = LogType.INFO,
                            title = "Max steps reached",
                            detail = finalSummary
                        )
                    } else {
                        delay(cfg.stepDelayMs)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Agent run timed out", e)
                finalStatus = RunStatus.FAILED
                finalSummary = "Gemini timed out while planning the next action. Please retry."
                appendLog(stepsTaken, LogType.ERROR, "Timed out", finalSummary, "TIMEOUT")
            } catch (e: CancellationException) {
                finalStatus = RunStatus.STOPPED
                finalSummary = "Stopped by user."
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Agent run failed", e)
                finalStatus = RunStatus.FAILED
                val rawMsg = e.localizedMessage.orEmpty()
                finalSummary = when {
                    rawMsg.contains("Default FirebaseApp is not initialized", ignoreCase = true) ->
                        "Firebase config (app/google-services.json) is missing from this APK build. Add it to your GitHub build and reinstall."
                    rawMsg.contains("App Check", ignoreCase = true) ->
                        "App Check token isn't registered for this phone. Open Settings → Copy Debug Token and add it in Firebase Console → App Check → Manage debug tokens."
                    else ->
                        rawMsg.ifBlank { "Automation failed unexpectedly." }
                }
                appendLog(stepsTaken, LogType.ERROR, "Execution error", finalSummary, "ERROR")
            } finally {
                service.hideOverlay()
                confirmationDeferred = null
                _uiState.update {
                    it.copy(
                        runStatus = finalStatus,
                        lastSummary = finalSummary,
                        pendingConfirmation = null,
                        errorBanner = if (finalStatus == RunStatus.FAILED) finalSummary else null
                    )
                }

                val trace = _uiState.value.logs.joinToString("\n") { log ->
                    "[S${log.stepNumber}][${log.type.name}] ${log.title}" +
                        if (log.detail.isNotBlank()) " — ${log.detail}" else ""
                }
                repository.recordHistory(
                    RunHistoryEntity(
                        goal = goal,
                        status = finalStatus.name,
                        stepsCount = stepsTaken,
                        durationMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(1L),
                        summary = finalSummary.ifBlank { finalStatus.label },
                        modelUsed = lastModel,
                        traceLog = trace
                    )
                )
            }
        }
    }

    private suspend fun executeAction(service: PhoneAgentService, action: AgentAction): String {
        return when (action.action) {
            "tap_element" -> {
                val ok = service.tapElement(action.elementId)
                "tap_element(${action.elementId}) -> $ok"
            }
            "tap_xy" -> {
                val ok = service.tapCoordinates(action.x, action.y)
                "tap_xy(${action.x.toInt()}, ${action.y.toInt()}) -> $ok"
            }
            "long_press" -> {
                val ok = service.longPress(action.x, action.y)
                "long_press(${action.x.toInt()}, ${action.y.toInt()}) -> $ok"
            }
            "type_text" -> {
                val id = action.elementId.takeIf { it >= 0 }
                val ok = service.typeText(id, action.text)
                "type_text(id=${id ?: "focus"}, \"${action.text.take(30)}\") -> $ok"
            }
            "press_enter" -> {
                val id = action.elementId.takeIf { it >= 0 }
                "press_enter(id=${id ?: "focus"}) -> ${service.pressEnter(id)}"
            }
            "copy_text" -> {
                val ok = service.copyToClipboard(action.text)
                "copy_text(${action.text.length} chars) -> $ok"
            }
            "paste_clipboard" -> {
                val id = action.elementId.takeIf { it >= 0 }
                "paste_clipboard(id=${id ?: "focus"}) -> ${service.pasteFromClipboard(id)}"
            }
            "share_text" -> {
                val ok = service.shareText(action.text)
                delay(800L)
                "share_text(${action.text.length} chars) -> $ok"
            }
            "scroll_down" -> "scroll_down() -> ${service.scrollDown()}"
            "scroll_up" -> "scroll_up() -> ${service.scrollUp()}"
            "swipe" -> {
                val ok = service.swipe(action.x, action.y, action.x2, action.y2)
                "swipe(${action.x.toInt()},${action.y.toInt()} -> ${action.x2.toInt()},${action.y2.toInt()}) -> $ok"
            }
            "press_back" -> "press_back() -> ${service.pressBack()}"
            "press_home" -> "press_home() -> ${service.pressHome()}"
            "open_recents" -> "open_recents() -> ${service.openRecents()}"
            "open_notifications" -> "open_notifications() -> ${service.openNotifications()}"
            "open_quick_settings" -> "open_quick_settings() -> ${service.openQuickSettings()}"
            "launch_app" -> {
                val ok = service.launchApp(action.packageName)
                delay(1200L)
                "launch_app(${action.packageName}) -> $ok"
            }
            "open_url" -> {
                val ok = service.openUrl(action.url)
                delay(1200L)
                "open_url(${action.url}) -> $ok"
            }
            "open_settings" -> {
                val ok = service.openSystemSettings(action.settingKey)
                delay(1000L)
                "open_settings(${action.settingKey}) -> $ok"
            }
            "wait" -> {
                delay(1500L)
                "wait(1500ms)"
            }
            else -> "unknown(${action.action})"
        }
    }

    private fun appendLog(
        step: Int,
        type: LogType,
        title: String,
        detail: String = "",
        actionBadge: String = "",
        latencyMs: Long = 0L
    ) {
        _uiState.update { state ->
            state.copy(
                logs = state.logs + AgentStepLog(
                    stepNumber = step,
                    type = type,
                    title = title,
                    detail = detail,
                    actionBadge = actionBadge,
                    latencyMs = latencyMs
                )
            )
        }
    }

    override fun onCleared() {
        activeRunJob?.cancel()
        confirmationDeferred?.complete(false)
        super.onCleared()
    }
}
