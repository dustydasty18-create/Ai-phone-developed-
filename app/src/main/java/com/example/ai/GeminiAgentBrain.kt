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
        private const val PRIMARY_TIMEOUT_MS = 28_000L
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
            "thought" to Schema.string(description = "Brief reasoning about the current screen, progress on plan, and why this action moves toward the goal"),
            "plan_steps" to Schema.array(
                items = Schema.string(),
                description = "Short 2-7 milestone checklist breaking down complex multi-app goals. Reuse or update the existing plan."
            ),
            "current_plan_index" to Schema.integer(description = "0-based index of the active milestone in plan_steps"),
            "memory_note" to Schema.string(description = "Optional concise fact, title, link, script, or data extracted from this screen to remember across app switches (empty string if nothing new)"),
            "action" to Schema.enumeration(
                values = listOf(
                    "tap_element",
                    "tap_xy",
                    "long_press",
                    "type_text",
                    "press_enter",
                    "copy_text",
                    "paste_clipboard",
                    "share_text",
                    "scroll_down",
                    "scroll_up",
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
            "text" to Schema.string(description = "Text payload for type_text, copy_text, or share_text"),
            "package_name" to Schema.string(description = "Android package name for launch_app"),
            "url" to Schema.string(description = "HTTPS URL for open_url"),
            "setting_key" to Schema.string(
                description = "One of: wifi, bluetooth, display, sound, battery, storage, apps, notifications, airplane, location, alarm, general"
            ),
            "message" to Schema.string(description = "Detailed summary/results for done, or specific question for ask_user"),
            "risk_level" to Schema.enumeration(
                values = listOf("low", "high"),
                description = "high if action pays, transfers, deletes, uninstalls, publishes publicly, or sends irreversible messages"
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
        maxOutputTokens = 8192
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

    private val primaryLowActionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = actionConfig(ThinkingLevel.LOW)
        )
    }

    private val primaryDeepActionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL_NAME,
            generationConfig = actionConfig(ThinkingLevel.MEDIUM)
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
        currentPlan: List<String>,
        currentPlanIndex: Int,
        scratchpadMemory: List<String>,
        stuckWarning: String?,
        safetyGuardEnabled: Boolean,
        highSpeedMode: Boolean,
        deepPlanningMode: Boolean
    ): Pair<AgentAction, String> {
        val systemInstructions = buildString {
            appendLine("You are PhoneAgent, an autonomous multi-step Android agent operating a real phone without root.")
            appendLine("Screen resolution: ${screenSize.first}x${screenSize.second} pixels.")
            if (installedApps.isNotBlank()) {
                appendLine("Installed launcher apps: $installedApps")
            }
            appendLine("Planning & persistence rules for hard tasks:")
            appendLine("- On step 1 (or when adapting), build a clear milestone checklist in plan_steps and track progress via current_plan_index.")
            appendLine("- Use memory_note to capture important facts, titles, links, scripts, or outputs from the screen so you never forget them when switching apps.")
            appendLine("- For complex writing/workflow tasks (e.g., drafting scripts, plans, or n8n guides), research on screen if helpful, save findings in memory_note, and use copy_text + paste_clipboard or share_text to deliver full drafts into Notes, Docs, Chrome, or another app.")
            appendLine("- Prefer shortcuts first: launch_app, open_url, open_settings, scroll_down, scroll_up, and press_enter.")
            appendLine("- Prefer tap_element with [ID] from the UI tree. Use tap_xy only when the target is missing from the UI tree.")
            appendLine("- After type_text inside a search bar, use press_enter or tap the search button.")
            appendLine("- If a screen fails to respond, adapt using scroll_down, press_back, paste_clipboard, or tap_xy—do not repeat failing actions.")
            if (safetyGuardEnabled) {
                appendLine("- Set risk_level='high' and action='ask_user' before paying, purchasing, transferring money, deleting data, uninstalling, publishing posts publicly, or sending irreversible messages.")
            }
            appendLine("- Never give up early with done on a hard task unless the goal is genuinely finished or blocked by login/2FA/CAPTCHA (in which case ask_user clearly so the user can step in and resume).")
        }

        val promptText = buildString {
            appendLine(systemInstructions)
            appendLine()
            appendLine("USER GOAL: $goal")
            appendLine()
            if (currentPlan.isNotEmpty()) {
                appendLine("CURRENT PLAN (active index $currentPlanIndex):")
                currentPlan.forEachIndexed { idx, step ->
                    val marker = when {
                        idx < currentPlanIndex -> "[DONE]"
                        idx == currentPlanIndex -> "[ACTIVE]"
                        else -> "[TODO]"
                    }
                    appendLine("$idx. $marker $step")
                }
                appendLine()
            }
            if (scratchpadMemory.isNotEmpty()) {
                appendLine("SCRATCHPAD MEMORY (persisted across apps):")
                scratchpadMemory.takeLast(12).forEach { appendLine("* $it") }
                appendLine()
            }
            if (!stuckWarning.isNullOrBlank()) {
                appendLine("RECOVERY ALERT: $stuckWarning")
                appendLine()
            }
            if (history.isNotEmpty()) {
                appendLine("RECENT ACTIONS:")
                history.takeLast(12).forEach { appendLine("- $it") }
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

        val chosenPrimary = if (deepPlanningMode) primaryDeepActionModel else primaryLowActionModel
        var usedModel = if (highSpeedMode) FALLBACK_MODEL_NAME else PRIMARY_MODEL_NAME
        val rawJson = runWithFallback(
            primary = chosenPrimary,
            fallback = fallbackActionModel,
            highSpeedMode = highSpeedMode
        ) { model ->
            usedModel = if (model === fallbackActionModel) FALLBACK_MODEL_NAME else PRIMARY_MODEL_NAME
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
        val planArray = json.optJSONArray("plan_steps")
        val planList = buildList {
            if (planArray != null) {
                for (i in 0 until planArray.length()) {
                    val item = planArray.optString(i, "").trim()
                    if (item.isNotBlank()) add(item)
                }
            }
        }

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
            riskLevel = json.optString("risk_level", "low"),
            planSteps = planList,
            currentPlanIndex = json.optInt("current_plan_index", 0).coerceAtLeast(0),
            memoryNote = json.optString("memory_note", "").trim()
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
