package com.example.agent

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

data class UiElement(
    val id: Int,
    val label: String,
    val className: String,
    val viewId: String,
    val bounds: Rect,
    val centerX: Int,
    val centerY: Int,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val isScrollable: Boolean,
    val node: AccessibilityNodeInfo
)

data class AgentAction(
    val thought: String,
    val action: String,
    val elementId: Int = -1,
    val x: Float = 0f,
    val y: Float = 0f,
    val x2: Float = 0f,
    val y2: Float = 0f,
    val text: String = "",
    val packageName: String = "",
    val url: String = "",
    val settingKey: String = "",
    val message: String = "",
    val riskLevel: String = "low",
    val planSteps: List<String> = emptyList(),
    val currentPlanIndex: Int = 0,
    val memoryNote: String = ""
)

data class AgentStepLog(
    val id: Long = System.nanoTime(),
    val stepNumber: Int,
    val timestampMs: Long = System.currentTimeMillis(),
    val type: LogType,
    val title: String,
    val detail: String = "",
    val actionBadge: String = "",
    val latencyMs: Long = 0L
)

enum class LogType {
    INFO,
    OBSERVE,
    THINK,
    ACT,
    SAFETY,
    SUCCESS,
    ERROR
}

enum class RunStatus(val label: String) {
    IDLE("Idle"),
    RUNNING("Running"),
    PAUSED("Needs Approval"),
    COMPLETED("Completed"),
    STOPPED("Stopped"),
    FAILED("Failed")
}

data class PendingConfirmation(
    val action: AgentAction,
    val reason: String,
    val targetLabel: String
)

data class RefinedRoutineResult(
    val title: String,
    val improvedGoal: String,
    val category: String
)
