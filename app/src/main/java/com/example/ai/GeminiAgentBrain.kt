package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.agent.AgentAction
import com.example.agent.RefinedRoutineResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class GeminiAgentBrain {

    companion object {
        private const val TAG = "GeminiAgentBrain"
        private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }

    private val actionSchema = Schema.obj(
        properties = mapOf(
            "thought" to Schema.string(description = "Brief reasoning about the current screen and next step"),
            "action" to Schema.enumeration(
                values = listOf(
                    "tap_element",
                    "tap_xy",
                    "long_press",
                    "type_text",
                    "swipe",
                    "press_back",
                    "press_home",
                    "open_recents",
                    "open_notifications",
                    "open_quick_settings",
                    "launch_app",
                    "open_url",
                    "open_settings",
                    "wait",
                    "ask_user",
                    "done"
                ),
                description = "Next automation action to execute"
            ),
            "element_id" to Schema.integer(description = "Target UI element ID from the list, or -1"),
            "x" to Schema.double(description = "Start/tap X pixel coordinate"),
            "y" to Schema.double(description = "Start/tap Y pixel coordinate"),
            "x2" to Schema.double(description = "End X pixel coordinate for swipe"),
            "y2" to Schema.double(description = "End Y pixel coordinate for swipe"),
            "text" to Schema.string(description = "Text to type for type_text"),
            "package_name" to Schema.string(description = "Android package name for launch_app"),
            "url" to Schema.string(description = "HTTPS URL for open_url"),
            "setting_key" to Schema.string(
                description = "One of: wifi, bluetooth, display, sound, battery, storage, apps, notifications, airplane, location, alarm, general"
            ),
            "message" to Schema.string(description = "Summary for done or question for ask_user"),
            "risk_level" to Schema.enumeration(
                values = listOf("low", "high"),
                description = "high if action pays, transfers, deletes, uninstalls, or sends irreversibly"
            )
        )
    )

    private val refineSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Concise 2-4 word routine title"),
            "improved_goal" to Schema.string(description = "Clear step-by-step natural language instruction for the phone agent"),
            "category" to Schema.enumeration(
                values = listOf("System", "Media", "Productivity", "Custom"),
                description = "Best matching category"
            )
        )
    )

    private fun actionConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = actionSchema
        maxOutputTokens = 4096
        temperature = 0.2f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun refineConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = refineSchema
        maxOutputTokens = 2048
        temperature = 0.3f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryActionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = actionConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackActionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = actionConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryRefineModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = refineConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackRefineModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = refineConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        highSpeedMode: Boolean,
        block: suspend (GenerativeModel) -> T
    ): T {
        if (highSpeedMode) {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to $FALLBACK_MODEL_NAME", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; failing over to $FALLBACK_MODEL_NAME", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun decideNextAction(
        goal: String,
        screenSize: Pair<Int, Int>,
        installedApps: String,
        uiTreeText: String,
        screenshot: Bitmap?,
        history: List<String>,
        safetyGuardEnabled: Boolean,
        highSpeedMode: Boolean
    ): Pair<AgentAction, String> {
        val systemInstructions = buildString {
            appendLine("You are PhoneAgent, a precision Android automation agent operating a real phone without root.")
            appendLine("Screen resolution: ${screenSize.first}x${screenSize.second} pixels.")
            if (installedApps.isNotBlank()) {
                appendLine("Installed launcher apps: $installedApps")
            }
            appendLine("Decision rules:")
            appendLine("- Prefer shortcuts first: use launch_app, open_url, or open_settings instead of hunting through menus.")
            appendLine("- Prefer tap_element with [ID] from the UI tree whenever available. Use tap_xy only when the target is missing from the UI tree.")
            appendLine("- For type_text, set element_id to the editable box ID (or -1 for focused field) and provide text.")
            appendLine("- For swipe, provide start (x,y) and end (x2,y2) pixel coordinates within screen bounds.")
            appendLine("- Do not repeat an identical failed action twice; adapt by scrolling, pressing back, or using tap_xy.")
            if (safetyGuardEnabled) {
                appendLine("- Mark risk_level='high' and use action='ask_user' before paying, purchasing, transferring money, deleting data, uninstalling, or sending irreversible messages.")
            }
            appendLine("- When the goal is complete, return action='done' with a concise summary in message.")
        }

        val promptText = buildString {
            appendLine(systemInstructions)
            appendLine()
            appendLine("USER GOAL: $goal")
            appendLine()
            if (history.isNotEmpty()) {
                appendLine("RECENT ACTIONS:")
                history.takeLast(10).forEach { appendLine("- $it") }
                appendLine()
            }
            appendLine("CURRENT SCREEN UI TREE:")
            appendLine(uiTreeText)
        }

        val inputContent = content {
            if (screenshot != null) {
                image(screenshot)
            }
            text(promptText)
        }

        var usedModel = if (highSpeedMode) FALLBACK_MODEL_NAME else PRIMARY_MODEL_NAME
        val rawJson = runWithFallback(
            primary = primaryActionModel,
            fallback = fallbackActionModel,
            highSpeedMode = highSpeedMode
        ) { model ->
            usedModel = if (model === primaryActionModel) PRIMARY_MODEL_NAME else FALLBACK_MODEL_NAME
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }

        val json = JSONObject(rawJson)
        val action = AgentAction(
            thought = json.optString("thought", "Analyzing screen"),
            action = json.optString("action", "wait"),
            elementId = json.optInt("element_id", -1),
            x = json.optDouble("x", 0.0).toFloat(),
            y = json.optDouble("y", 0.0).toFloat(),
            x2 = json.optDouble("x2", 0.0).toFloat(),
            y2 = json.optDouble("y2", 0.0).toFloat(),
            text = json.optString("text", ""),
            packageName = json.optString("package_name", ""),
            url = json.optString("url", ""),
            settingKey = json.optString("setting_key", "general"),
            message = json.optString("message", ""),
            riskLevel = json.optString("risk_level", "low")
        )
        return action to usedModel
    }

    suspend fun refineRoutineGoal(rawGoal: String): RefinedRoutineResult {
        val prompt = """
            Turn the user's rough phone automation request into a clean, reusable Android automation routine.
            Keep improved_goal concrete, concise (1-2 sentences), and actionable for an Accessibility-based phone agent.
            USER REQUEST: $rawGoal
        """.trimIndent()

        val rawJson = runWithFallback(
            primary = primaryRefineModel,
            fallback = fallbackRefineModel,
            highSpeedMode = false
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Could not refine routine.")
        }

        val json = JSONObject(rawJson)
        return RefinedRoutineResult(
            title = json.optString("title", "Custom Automation").take(40),
            improvedGoal = json.optString("improved_goal", rawGoal),
            category = json.optString("category", "Custom")
        )
    }
}
