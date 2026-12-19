package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.agent.AgentStepLog
import com.example.agent.LogType
import com.example.agent.PendingConfirmation
import com.example.agent.RunStatus
import com.example.ui.theme.PhoneAgentThemeTokens

private val QUICK_PROMPTS = listOf(
    "Open Display settings",
    "Check battery level",
    "Open Wi-Fi networks",
    "Show my alarms",
    "Open YouTube and search lo-fi music"
)

@Composable
fun ConsoleScreen(
    uiState: ConsoleUiState,
    isServiceConnected: Boolean,
    highSpeedMode: Boolean,
    onGoalChange: (String) -> Unit,
    onRunClick: () -> Unit,
    onStopClick: () -> Unit,
    onEnableServiceClick: () -> Unit,
    onClearLogsClick: () -> Unit,
    onSaveAsRoutineClick: () -> Unit,
    onConfirmSafety: (Boolean) -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val telemetry = PhoneAgentThemeTokens.telemetry
    val isRunning = uiState.runStatus == RunStatus.RUNNING || uiState.runStatus == RunStatus.PAUSED

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Banner Card
            item(key = "hero") {
                AgentHeroBanner(
                    isServiceConnected = isServiceConnected,
                    highSpeedMode = highSpeedMode,
                    runStatus = uiState.runStatus,
                    onEnableServiceClick = onEnableServiceClick
                )
            }

            // Banners
            item(key = "banners") {
                AnimatedVisibility(visible = uiState.errorBanner != null || uiState.infoMessage != null) {
                    val isError = uiState.errorBanner != null
                    val message = uiState.errorBanner ?: uiState.infoMessage.orEmpty()
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isError) MaterialTheme.colorScheme.errorContainer
                        else telemetry.successContainer,
                        border = BorderStroke(
                            1.dp,
                            if (isError) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                            else telemetry.success.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (isError) MaterialTheme.colorScheme.onErrorContainer
                                else telemetry.onSuccessContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                                else telemetry.onSuccessContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissBanner,
                                modifier = Modifier.testTag("dismiss_banner_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss message",
                                    tint = if (isError) MaterialTheme.colorScheme.onErrorContainer
                                    else telemetry.onSuccessContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Safety Confirmation Gate Card
            if (uiState.pendingConfirmation != null) {
                item(key = "safety_gate") {
                    SafetyGateCard(
                        confirmation = uiState.pendingConfirmation,
                        onApprove = { onConfirmSafety(true) },
                        onCancel = { onConfirmSafety(false) }
                    )
                }
            }

            // Command Composer Card
            item(key = "composer") {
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
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Command Goal",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (uiState.goalInput.isNotBlank() && !isRunning) {
                                TextButton(
                                    onClick = onSaveAsRoutineClick,
                                    modifier = Modifier.testTag("save_as_routine_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(stringResource(R.string.action_save_routine))
                                }
                            }
                        }

                        OutlinedTextField(
                            value = uiState.goalInput,
                            onValueChange = onGoalChange,
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.prompt_hint),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            minLines = 2,
                            maxLines = 4,
                            enabled = !isRunning,
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = telemetry.border,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("goal_input")
                        )

                        // Quick prompts
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QUICK_PROMPTS.forEach { prompt ->
                                FilterChip(
                                    selected = uiState.goalInput == prompt,
                                    onClick = { if (!isRunning) onGoalChange(prompt) },
                                    label = {
                                        Text(
                                            text = prompt,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag("quick_prompt_chip")
                                )
                            }
                        }

                        // Action Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isRunning) {
                                Button(
                                    onClick = onStopClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError
                                    ),
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp)
                                        .testTag("stop_agent_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(stringResource(R.string.action_stop_agent))
                                }
                            } else {
                                Button(
                                    onClick = onRunClick,
                                    enabled = uiState.goalInput.isNotBlank(),
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp)
                                        .testTag("run_agent_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(stringResource(R.string.action_run_agent))
                                }
                            }
                        }

                        // Progress indicator when running
                        AnimatedVisibility(visible = isRunning) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = if (uiState.runStatus == RunStatus.PAUSED) {
                                                "Waiting for approval"
                                            } else {
                                                "Executing step ${uiState.currentStep} of ${uiState.maxSteps}"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = "${((uiState.currentStep.toFloat() / uiState.maxSteps.coerceAtLeast(1)) * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = {
                                        (uiState.currentStep.toFloat() / uiState.maxSteps.coerceAtLeast(1))
                                            .coerceIn(0f, 1f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                        }
                    }
                }
            }

            // Active Plan Checklist Card
            if (uiState.planSteps.isNotEmpty()) {
                item(key = "active_plan") {
                    ActivePlanCard(
                        planSteps = uiState.planSteps,
                        currentIndex = uiState.currentPlanIndex,
                        runStatus = uiState.runStatus
                    )
                }
            }

            // Cross-app Scratchpad Memory Card
            if (uiState.scratchpadMemory.isNotEmpty()) {
                item(key = "scratchpad_memory") {
                    ScratchpadMemoryCard(notes = uiState.scratchpadMemory)
                }
            }

            // Live Telemetry Log Header
            item(key = "log_header") {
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
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Live Telemetry",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (uiState.logs.isNotEmpty()) {
                            MonoBadge(
                                text = "${uiState.logs.size}",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (uiState.logs.isNotEmpty() && !isRunning) {
                        TextButton(
                            onClick = onClearLogsClick,
                            modifier = Modifier.testTag("clear_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.action_clear_logs))
                        }
                    }
                }
            }

            if (uiState.logs.isEmpty()) {
                item(key = "log_empty") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, telemetry.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Psychology,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "Ready to observe & act",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Enable Accessibility Service, type any goal above, and watch every Observe → Think → Act step live.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(items = uiState.logs.asReversed(), key = { it.id }) { log ->
                    StepLogCard(log = log)
                }
            }
        }
    }
}

@Composable
private fun AgentHeroBanner(
    isServiceConnected: Boolean,
    highSpeedMode: Boolean,
    runStatus: RunStatus,
    onEnableServiceClick: () -> Unit
) {
    val telemetry = PhoneAgentThemeTokens.telemetry
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(1.dp, telemetry.border),
        color = telemetry.heroScrim,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 156.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_agent_hero_1797686357063),
                contentDescription = stringResource(R.string.agent_hero_content_desc),
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                telemetry.heroScrim.copy(alpha = 0.94f),
                                telemetry.heroScrim.copy(alpha = 0.72f),
                                telemetry.heroScrim.copy(alpha = 0.25f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        text = if (isServiceConnected) {
                            stringResource(R.string.status_service_active)
                        } else {
                            stringResource(R.string.status_service_off)
                        },
                        dotColor = if (isServiceConnected) telemetry.success else MaterialTheme.colorScheme.error,
                        containerColor = if (isServiceConnected) {
                            telemetry.heroSuccessBg
                        } else {
                            telemetry.heroErrorBg
                        },
                        contentColor = if (isServiceConnected) telemetry.heroSuccessFg else telemetry.heroErrorFg
                    )
                    MonoBadge(
                        text = if (highSpeedMode) "FLASH-LITE" else "HYDROGEN",
                        containerColor = telemetry.heroModelBg,
                        contentColor = telemetry.heroModelFg
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "PhoneAgent",
                        style = MaterialTheme.typography.displaySmall,
                        color = telemetry.heroTextPrimary
                    )
                    Text(
                        text = if (isServiceConnected) {
                            "Gemini vision & Accessibility engine ready. State: ${runStatus.label}."
                        } else {
                            "No root required. Turn on Accessibility to let AI control any app."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = telemetry.heroTextSecondary,
                        modifier = Modifier.widthIn(max = 260.dp)
                    )
                }

                if (!isServiceConnected) {
                    Button(
                        onClick = onEnableServiceClick,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = telemetry.heroCtaBg,
                            contentColor = telemetry.heroCtaFg
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("enable_service_hero_button")
                    ) {
                        Text(
                            text = "Enable Accessibility",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SafetyGateCard(
    confirmation: PendingConfirmation,
    onApprove: () -> Unit,
    onCancel: () -> Unit
) {
    val telemetry = PhoneAgentThemeTokens.telemetry
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = telemetry.warningContainer),
        border = BorderStroke(1.5.dp, telemetry.warning),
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
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = telemetry.warning,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Safety Confirmation Required",
                    style = MaterialTheme.typography.titleMedium,
                    color = telemetry.onWarningContainer,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = confirmation.reason,
                style = MaterialTheme.typography.bodyMedium,
                color = telemetry.onWarningContainer
            )
            MonoBadge(
                text = "TARGET: ${confirmation.targetLabel}",
                containerColor = telemetry.warning.copy(alpha = 0.2f),
                contentColor = telemetry.onWarningContainer
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("safety_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = onApprove,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = telemetry.warning,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("safety_approve_button")
                ) {
                    Text(stringResource(R.string.action_approve))
                }
            }
        }
    }
}

@Composable
private fun StepLogCard(log: AgentStepLog) {
    val telemetry = PhoneAgentThemeTokens.telemetry
    val (accent, badgeBg, icon) = when (log.type) {
        LogType.OBSERVE -> Triple(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer,
            Icons.Rounded.Visibility
        )
        LogType.THINK -> Triple(
            telemetry.thinking,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            Icons.Rounded.Psychology
        )
        LogType.ACT -> Triple(
            telemetry.success,
            telemetry.successContainer,
            Icons.Rounded.TouchApp
        )
        LogType.SAFETY -> Triple(
            telemetry.warning,
            telemetry.warningContainer,
            Icons.Rounded.Shield
        )
        LogType.SUCCESS -> Triple(
            telemetry.success,
            telemetry.successContainer,
            Icons.Rounded.CheckCircle
        )
        LogType.ERROR -> Triple(
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer,
            Icons.Rounded.ErrorOutline
        )
        LogType.INFO -> Triple(
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceContainerHigh,
            Icons.Rounded.Terminal
        )
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, telemetry.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (log.stepNumber > 0) "Step ${log.stepNumber} · ${log.title}" else log.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (log.latencyMs > 0L) {
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = formatDuration(log.latencyMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (log.detail.isNotBlank()) {
                    Text(
                        text = log.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (log.actionBadge.isNotBlank()) {
                    MonoBadge(
                        text = log.actionBadge,
                        containerColor = badgeBg,
                        contentColor = accent
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivePlanCard(
    planSteps: List<String>,
    currentIndex: Int,
    runStatus: RunStatus
) {
    val telemetry = PhoneAgentThemeTokens.telemetry
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Checklist,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Active Plan",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                MonoBadge(
                    text = "${if (runStatus == RunStatus.COMPLETED) planSteps.size else currentIndex.coerceIn(0, planSteps.size)}/${planSteps.size}",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            planSteps.forEachIndexed { idx, stepText ->
                val isDone = runStatus == RunStatus.COMPLETED || idx < currentIndex
                val isActive = runStatus != RunStatus.COMPLETED && idx == currentIndex
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = when {
                            isDone -> telemetry.success
                            isActive -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp)
                    )
                    Text(
                        text = stepText,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            isActive -> MaterialTheme.colorScheme.onSurface
                            isDone -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        },
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScratchpadMemoryCard(notes: List<String>) {
    val telemetry = PhoneAgentThemeTokens.telemetry
    val clipboard = LocalClipboardManager.current
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, telemetry.success.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        imageVector = Icons.Rounded.StickyNote2,
                        contentDescription = null,
                        tint = telemetry.success,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Captured Notes",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(notes.joinToString("\n")))
                    },
                    modifier = Modifier.testTag("copy_notes_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(4.dp))
                    Text("Copy")
                }
            }
            notes.forEach { note ->
                Text(
                    text = "• $note",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
