package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.ConfirmationGateDialog
import com.example.ui.screens.AutomationHubScreen
import com.example.ui.screens.HomeChatScreen
import com.example.ui.screens.LiveVoiceScreen
import com.example.ui.screens.McpProvidersScreen
import com.example.ui.screens.SettingsScreen

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val AETHER_DESTINATIONS = listOf(
    NavDestination("chat", "Aether", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavDestination("live", "Live", Icons.Rounded.GraphicEq, Icons.Outlined.GraphicEq),
    NavDestination("control", "Control", Icons.Rounded.Tune, Icons.Outlined.Tune),
    NavDestination("mcp", "AI & MCP", Icons.Rounded.Hub, Icons.Outlined.Hub),
    NavDestination("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
)

@Composable
fun AetherApp(
    viewModel: AetherViewModel,
    onRequestScreenShare: () -> Unit,
    onRequestMicThenListen: () -> Unit,
    onRequestDefaultAssistant: () -> Unit,
    onRequestPermissionAction: (String) -> Unit
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "chat"
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val providers by viewModel.providers.collectAsStateWithLifecycle()
    val activeProvider by viewModel.activeProvider.collectAsStateWithLifecycle()
    val mcpServers by viewModel.mcpServers.collectAsStateWithLifecycle()
    val discoveredTools by viewModel.discoveredTools.collectAsStateWithLifecycle()
    val openCodeModels by viewModel.discoveredOpenCodeModels.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val taskRuns by viewModel.taskRuns.collectAsStateWithLifecycle()
    val selectedTaskId by viewModel.selectedTaskId.collectAsStateWithLifecycle()
    val selectedTaskSteps by viewModel.selectedTaskSteps.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val assistantMode by viewModel.assistantMode.collectAsStateWithLifecycle()
    val statusLine by viewModel.statusLine.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val attachedBitmap by viewModel.attachedBitmap.collectAsStateWithLifecycle()
    val screenShareState by viewModel.screenShareState.collectAsStateWithLifecycle()
    val latestScreenFrame by viewModel.latestScreenFrame.collectAsStateWithLifecycle()
    val skippedFrames by viewModel.skippedFrames.collectAsStateWithLifecycle()
    val uiSnapshot by viewModel.accessibilitySnapshot.collectAsStateWithLifecycle()
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val orbRunning by viewModel.orbRunning.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val pendingConfirm by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val toastMsg by viewModel.toastMessage.collectAsStateWithLifecycle()
    val navTarget by viewModel.navigateTarget.collectAsStateWithLifecycle()

    LaunchedEffect(toastMsg) {
        toastMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(navTarget) {
        navTarget?.let { target ->
            navigateTo(target)
            viewModel.consumeNavigationTarget()
        }
    }

    pendingConfirm?.let { conf ->
        ConfirmationGateDialog(conf)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        AETHER_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${dest.route}")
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
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets(0))
                    ) {
                        AETHER_DESTINATIONS.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                        NavHost(navController = navController, startDestination = "chat") {
                            composable("chat") {
                                HomeChatScreen(
                                    messages = messages,
                                    conversations = conversations,
                                    activeProvider = activeProvider,
                                    assistantMode = assistantMode,
                                    statusLine = statusLine,
                                    streamingReply = streamingReply,
                                    errorBanner = errorBanner,
                                    attachedBitmap = attachedBitmap,
                                    screenShareState = screenShareState,
                                    rmsLevel = rmsLevel,
                                    onSendMessage = { viewModel.sendUserMessage(it, speakBack = false) },
                                    onNewChat = { viewModel.startNewConversation() },
                                    onSelectConversation = { viewModel.selectConversation(it) },
                                    onDeleteConversation = { viewModel.deleteConversation(it) },
                                    onAttachImageUri = { viewModel.attachImageFromUri(it) },
                                    onClearAttachment = { viewModel.clearAttachment() },
                                    onStartVoiceOrLive = {
                                        navigateTo("live")
                                        onRequestMicThenListen()
                                    },
                                    onRequestScreenShare = onRequestScreenShare,
                                    onStopScreenShare = { viewModel.stopScreenShare() },
                                    onOpenProviders = { navigateTo("mcp") },
                                    onInterrupt = { viewModel.interruptSpeech() },
                                    onDismissError = { viewModel.clearError() }
                                )
                            }

                            composable("live") {
                                LiveVoiceScreen(
                                    assistantMode = assistantMode,
                                    statusLine = statusLine,
                                    isListening = isListening,
                                    isSpeaking = isSpeaking,
                                    partialTranscript = partialTranscript,
                                    streamingReply = streamingReply,
                                    voiceError = voiceError,
                                    rmsLevel = rmsLevel,
                                    screenShareState = screenShareState,
                                    latestFrame = latestScreenFrame,
                                    skippedFrames = skippedFrames,
                                    uiSnapshot = uiSnapshot,
                                    accessibilityConnected = accessibilityConnected,
                                    providerName = activeProvider?.displayName ?: "Aether Cloud (Gemini)",
                                    onToggleListen = {
                                        if (isListening) viewModel.stopVoiceListening()
                                        else onRequestMicThenListen()
                                    },
                                    onInterrupt = { viewModel.interruptSpeech() },
                                    onRequestScreenShare = onRequestScreenShare,
                                    onTogglePauseShare = { viewModel.toggleScreenSharePause() },
                                    onStopScreenShare = { viewModel.stopScreenShare() },
                                    onAskAboutScreen = {
                                        viewModel.sendUserMessage(
                                            "Describe what is currently visible on my shared screen, highlight key interactive elements, and suggest what I can do next.",
                                            speakBack = true
                                        )
                                    }
                                )
                            }

                            composable("control") {
                                AutomationHubScreen(
                                    taskRuns = taskRuns,
                                    selectedTaskId = selectedTaskId,
                                    selectedTaskSteps = selectedTaskSteps,
                                    diagnostics = diagnostics,
                                    snapshot = uiSnapshot,
                                    permissions = permissions,
                                    onSelectTask = { viewModel.selectTaskRun(it) },
                                    onDeleteTask = { viewModel.deleteTaskRun(it) },
                                    onRefreshDiagnostics = { viewModel.refreshDiagnostics() },
                                    onInspectUiNow = { viewModel.inspectUiNow() },
                                    onOpenSettingsSection = { viewModel.backends.openSettingsScreen(it) },
                                    onRequestDefaultAssistant = onRequestDefaultAssistant,
                                    onRequestPermissionAction = onRequestPermissionAction,
                                    onTestAdb = { host, port -> viewModel.testAdbConnection(host, port) }
                                )
                            }

                            composable("mcp") {
                                McpProvidersScreen(
                                    providers = providers,
                                    activeProviderId = settings.activeProviderId,
                                    mcpServers = mcpServers,
                                    discoveredTools = discoveredTools,
                                    openCodeModels = openCodeModels,
                                    onSelectProvider = { viewModel.selectActiveProvider(it) },
                                    onSaveProvider = { viewModel.saveProvider(it) },
                                    onTestProvider = { viewModel.testProvider(it) },
                                    onFetchOpenCodeModels = { viewModel.fetchOpenCodeModels(it) },
                                    onSaveMcpServer = { viewModel.saveMcpServer(it) },
                                    onTestMcpServer = { viewModel.testMcpServer(it) },
                                    onToggleMcpServer = { srv, en -> viewModel.toggleMcpServer(srv, en) },
                                    onDeleteMcpServer = { viewModel.deleteMcpServer(it) },
                                    onImportMcpConfig = { viewModel.importMcpConfig(it) },
                                    onExportMcpConfig = { cb -> viewModel.exportMcpConfig(cb) }
                                )
                            }

                            composable("settings") {
                                SettingsScreen(
                                    settings = settings,
                                    memories = memories,
                                    logs = logs,
                                    orbRunning = orbRunning,
                                    isDefaultAssistant = diagnostics.isDefaultAssistant,
                                    onUpdateString = { k, v -> viewModel.updatePrefString(k, v) },
                                    onUpdateBoolean = { k, v -> viewModel.updatePrefBoolean(k, v) },
                                    onUpdateInt = { k, v -> viewModel.updatePrefInt(k, v) },
                                    onUpdateFloat = { k, v -> viewModel.updatePrefFloat(k, v) },
                                    onToggleOrb = { viewModel.setFloatingOrb(it) },
                                    onOpenSettingsSection = { viewModel.backends.openSettingsScreen(it) },
                                    onRequestDefaultAssistant = onRequestDefaultAssistant,
                                    onSaveMemory = { cat, title, body -> viewModel.saveMemory(cat, title, body) },
                                    onToggleMemory = { m, en -> viewModel.toggleMemory(m, en) },
                                    onDeleteMemory = { viewModel.deleteMemory(it) },
                                    onExportMemories = { viewModel.exportMemoriesToClipboard() },
                                    onClearLogs = { viewModel.clearLogs() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
