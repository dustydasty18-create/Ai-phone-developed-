package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AgentSettings
import com.example.ui.theme.PhoneAgentThemeTokens
import com.example.ui.theme.ThemeMode
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AgentSettings,
    isServiceConnected: Boolean,
    isOverlayGranted: Boolean,
    debugAppCheckToken: String?,
    onUpdateSettings: ((AgentSettings) -> AgentSettings) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenAppInfo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetry = PhoneAgentThemeTokens.telemetry

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Permissions, Gemini engine behavior, and safety guards.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Permissions Health Card
            item(key = "permissions") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, telemetry.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Device Control Permissions",
                            style = MaterialTheme.typography.titleMedium
                        )

                        PermissionRow(
                            icon = Icons.Rounded.AccessibilityNew,
                            title = "Accessibility Service",
                            subtitle = "Lets PhoneAgent read the screen, capture screenshots, and tap/type.",
                            granted = isServiceConnected,
                            buttonText = if (isServiceConnected) "Manage" else "Enable",
                            testTag = "settings_accessibility_button",
                            onClick = onOpenAccessibility
                        )

                        HorizontalDivider(color = telemetry.border)

                        PermissionRow(
                            icon = Icons.Rounded.Layers,
                            title = "Floating Stop Bubble",
                            subtitle = "Shows a draggable status pill and emergency Stop button over other apps.",
                            granted = isOverlayGranted,
                            buttonText = if (isOverlayGranted) "Manage" else "Allow",
                            testTag = "settings_overlay_button",
                            onClick = onOpenOverlay
                        )

                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Android 13+ Restricted Settings",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.restricted_settings_tip),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = onOpenAppInfo,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_app_info_button")
                                ) {
                                    Text("Open App Info")
                                }
                            }
                        }
                    }
                }
            }

            // AI Engine Status Card
            item(key = "ai_engine") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, telemetry.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Gemini AI Brain",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            StatusPill(
                                text = "Connected",
                                dotColor = telemetry.success,
                                containerColor = telemetry.successContainer,
                                contentColor = telemetry.onSuccessContainer
                            )
                        }
                        Text(
                            text = "Powered by Firebase AI Logic with App Check — no manual API key required. Uses Gemini 4 Hydrogen with automatic Gemini 3.5 Flash-Lite failover.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (!debugAppCheckToken.isNullOrBlank()) {
                            val clipboard = LocalClipboardManager.current
                            var copied by remember { mutableStateOf(false) }
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Phone Debug App Check Token",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = debugAppCheckToken,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "In Firebase Console → App Check → Apps → com.aistudio.phoneagent.zxqmkt → ⋮ Manage debug tokens, paste this once to authorize this phone.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(debugAppCheckToken))
                                            copied = true
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("copy_debug_token_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text(if (copied) "Token Copied!" else "Copy Debug Token")
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = telemetry.border)

                        SettingToggleRow(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Deep Planning Mode",
                            subtitle = "Use stronger Gemini reasoning for hard multi-app workflows.",
                            checked = settings.deepPlanningMode,
                            testTag = "toggle_deep_planning",
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(deepPlanningMode = enabled) }
                            }
                        )

                        SettingToggleRow(
                            icon = Icons.Rounded.Speed,
                            title = "High-Speed Mode",
                            subtitle = "Use Gemini 3.5 Flash-Lite directly for faster simple taps.",
                            checked = settings.highSpeedMode,
                            testTag = "toggle_high_speed",
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(highSpeedMode = enabled) }
                            }
                        )

                        SettingToggleRow(
                            icon = Icons.Rounded.Visibility,
                            title = "Vision Screenshots",
                            subtitle = "Send silent Android 11+ screenshots along with the UI tree.",
                            checked = settings.useVisionScreenshots,
                            testTag = "toggle_vision",
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(useVisionScreenshots = enabled) }
                            }
                        )

                        SettingToggleRow(
                            icon = Icons.Rounded.Shield,
                            title = "Safety Guard",
                            subtitle = "Pause and ask before payments, transfers, or destructive taps.",
                            checked = settings.safetyGuardEnabled,
                            testTag = "toggle_safety_guard",
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(safetyGuardEnabled = enabled) }
                            }
                        )

                        SettingToggleRow(
                            icon = Icons.Rounded.Layers,
                            title = "Floating Overlay Control",
                            subtitle = "Show the live Stop pill above other apps during automation.",
                            checked = settings.floatingOverlayEnabled,
                            testTag = "toggle_floating_overlay",
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(floatingOverlayEnabled = enabled) }
                            }
                        )
                    }
                }
            }

            // Execution Tuning Card
            item(key = "tuning") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, telemetry.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Execution Tuning",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Max Steps per Run", style = MaterialTheme.typography.bodyMedium)
                                MonoBadge(
                                    text = "${settings.maxSteps}",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Slider(
                                value = settings.maxSteps.toFloat(),
                                onValueChange = { value ->
                                    val snapped = ((value / 5f).roundToInt() * 5).coerceIn(5, 80)
                                    onUpdateSettings { it.copy(maxSteps = snapped) }
                                },
                                valueRange = 5f..80f,
                                modifier = Modifier.testTag("slider_max_steps")
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Delay Between Actions", style = MaterialTheme.typography.bodyMedium)
                                MonoBadge(
                                    text = "${settings.stepDelayMs}ms",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Slider(
                                value = settings.stepDelayMs.toFloat(),
                                onValueChange = { value ->
                                    val snapped = ((value / 100f).roundToInt() * 100L).coerceIn(800L, 3500L)
                                    onUpdateSettings { it.copy(stepDelayMs = snapped) }
                                },
                                valueRange = 800f..3500f,
                                modifier = Modifier.testTag("slider_step_delay")
                            )
                        }
                    }
                }
            }

            // Appearance Card
            item(key = "appearance") {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, telemetry.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onThemeChange(mode) },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    buttonText: String,
    testTag: String,
    onClick: () -> Unit
) {
    val telemetry = PhoneAgentThemeTokens.telemetry
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) telemetry.success else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.size(4.dp))
        Button(
            onClick = onClick,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(testTag)
        ) {
            Text(buttonText)
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
