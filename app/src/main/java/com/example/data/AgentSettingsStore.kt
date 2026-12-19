package com.example.data

import android.content.Context
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AgentSettings(
    val maxSteps: Int = 30,
    val stepDelayMs: Long = 1600L,
    val useVisionScreenshots: Boolean = true,
    val safetyGuardEnabled: Boolean = true,
    val floatingOverlayEnabled: Boolean = true,
    val highSpeedMode: Boolean = false,
    val deepPlanningMode: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK
)

class AgentSettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "phone_agent_settings",
        Context.MODE_PRIVATE
    )

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AgentSettings> = _settings.asStateFlow()

    private fun load(): AgentSettings {
        val themeName = prefs.getString("theme_mode", ThemeMode.DARK.name)
        val theme = ThemeMode.entries.firstOrNull { it.name == themeName } ?: ThemeMode.DARK
        return AgentSettings(
            maxSteps = prefs.getInt("max_steps", 30).coerceIn(5, 80),
            stepDelayMs = prefs.getLong("step_delay_ms", 1600L).coerceIn(800L, 3500L),
            useVisionScreenshots = prefs.getBoolean("use_vision", true),
            safetyGuardEnabled = prefs.getBoolean("safety_guard", true),
            floatingOverlayEnabled = prefs.getBoolean("floating_overlay", true),
            highSpeedMode = prefs.getBoolean("high_speed_mode", false),
            deepPlanningMode = prefs.getBoolean("deep_planning_mode", true),
            themeMode = theme
        )
    }

    fun update(transform: (AgentSettings) -> AgentSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs.edit()
            .putInt("max_steps", updated.maxSteps)
            .putLong("step_delay_ms", updated.stepDelayMs)
            .putBoolean("use_vision", updated.useVisionScreenshots)
            .putBoolean("safety_guard", updated.safetyGuardEnabled)
            .putBoolean("floating_overlay", updated.floatingOverlayEnabled)
            .putBoolean("high_speed_mode", updated.highSpeedMode)
            .putBoolean("deep_planning_mode", updated.deepPlanningMode)
            .putString("theme_mode", updated.themeMode.name)
            .apply()
    }
}
