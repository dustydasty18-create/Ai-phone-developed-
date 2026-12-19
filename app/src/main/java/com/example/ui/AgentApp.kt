package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R

private fun iconFor(dest: AppDestination, selected: Boolean): ImageVector = when (dest) {
    AppDestination.CONSOLE -> if (selected) Icons.Rounded.Terminal else Icons.Outlined.Terminal
    AppDestination.ROUTINES -> if (selected) Icons.Rounded.Bolt else Icons.Outlined.Bolt
    AppDestination.HISTORY -> if (selected) Icons.Rounded.History else Icons.Outlined.History
    AppDestination.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
}

@Composable
fun PhoneAgentApp(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isServiceConnected by viewModel.isServiceConnected.collectAsStateWithLifecycle()
    val routines by viewModel.routines.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()

    var showQuickSaveDialog by rememberSaveable { mutableStateOf(false) }
    var quickSaveTitle by rememberSaveable { mutableStateOf("") }

    if (uiState.currentDestination != AppDestination.CONSOLE) {
        BackHandler {
            viewModel.navigateTo(AppDestination.CONSOLE)
        }
    }

    if (showQuickSaveDialog) {
        BackHandler { showQuickSaveDialog = false }
        AlertDialog(
            onDismissRequest = { showQuickSaveDialog = false },
            title = { Text("Save as Routine") },
            text = {
                OutlinedTextField(
                    value = quickSaveTitle,
                    onValueChange = { quickSaveTitle = it },
                    label = { Text("Routine Title") },
                    placeholder = { Text("e.g. Open Display Settings") },
                    singleLine = true,
                    modifier = Modifier.testTag("quick_save_title_input")
                )
            },
            dismissButton = {
                TextButton(onClick = { showQuickSaveDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveRoutine(
                            title = quickSaveTitle.ifBlank { uiState.goalInput.take(28) },
                            goal = uiState.goalInput,
                            category = "Custom"
                        )
                        quickSaveTitle = ""
                        showQuickSaveDialog = false
                    },
                    modifier = Modifier.testTag("confirm_quick_save_button")
                ) {
                    Text("Save")
                }
            }
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = uiState.currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(dest) },
                                icon = {
                                    Icon(
                                        imageVector = iconFor(dest, selected),
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = uiState.currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(dest) },
                                icon = {
                                    Icon(
                                        imageVector = iconFor(dest, selected),
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                            )
                        }
                    }
                }

                when (uiState.currentDestination) {
                    AppDestination.CONSOLE -> ConsoleScreen(
                        uiState = uiState,
                        isServiceConnected = isServiceConnected,
                        highSpeedMode = settings.highSpeedMode,
                        onGoalChange = viewModel::updateGoalInput,
                        onRunClick = { viewModel.startAutomation() },
                        onStopClick = viewModel::stopAutomation,
                        onEnableServiceClick = viewModel::openAccessibilitySettings,
                        onClearLogsClick = viewModel::clearLogs,
                        onSaveAsRoutineClick = {
                            quickSaveTitle = uiState.goalInput.take(28)
                            showQuickSaveDialog = true
                        },
                        onConfirmSafety = viewModel::respondToConfirmation,
                        onDismissBanner = viewModel::clearBanner,
                        modifier = Modifier.weight(1f)
                    )

                    AppDestination.ROUTINES -> RoutinesScreen(
                        routines = routines,
                        isRefining = uiState.isRefiningRoutine,
                        refinedSuggestion = uiState.refinedSuggestion,
                        refineError = uiState.refineError,
                        onRunRoutine = viewModel::runRoutine,
                        onTogglePin = viewModel::toggleRoutinePin,
                        onDeleteRoutine = viewModel::deleteRoutine,
                        onSaveRoutine = viewModel::saveRoutine,
                        onRefineWithAi = viewModel::refineRoutineWithAi,
                        onClearRefined = viewModel::clearRefinedSuggestion,
                        modifier = Modifier.weight(1f)
                    )

                    AppDestination.HISTORY -> HistoryScreen(
                        history = history,
                        onDeleteItem = viewModel::deleteHistoryItem,
                        onClearAll = viewModel::clearHistory,
                        modifier = Modifier.weight(1f)
                    )

                    AppDestination.SETTINGS -> SettingsScreen(
                        settings = settings,
                        isServiceConnected = isServiceConnected,
                        isOverlayGranted = uiState.isOverlayGranted,
                        debugAppCheckToken = viewModel.getLocalDebugToken(),
                        onUpdateSettings = viewModel::updateSettings,
                        onThemeChange = viewModel::setThemeMode,
                        onOpenAccessibility = viewModel::openAccessibilitySettings,
                        onOpenOverlay = viewModel::openOverlaySettings,
                        onOpenAppInfo = viewModel::openAppInfoSettings,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
