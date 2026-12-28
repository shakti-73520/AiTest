package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.AiProviderEngine
import com.example.core.control.ExecutionBackends
import com.example.core.jarvis.JarvisOrchestrator
import com.example.core.mcp.McpClientManager
import com.example.core.voice.VoiceEngine
import com.example.data.local.ActivityLogEntity
import com.example.data.local.AetherDatabase
import com.example.data.local.AetherPreferences
import com.example.data.local.AetherRepository
import com.example.data.local.AetherSettings
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.McpServerEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.ProviderConfigEntity
import com.example.data.local.TaskRunEntity
import com.example.data.local.TaskStepEntity
import com.example.data.model.AssistantMode
import com.example.data.model.BackendDiagnostics
import com.example.data.model.LiveScreenFrame
import com.example.data.model.LogLevel
import com.example.data.model.McpToolInfo
import com.example.data.model.PendingConfirmation
import com.example.data.model.PermissionItem
import com.example.data.model.ScreenShareState
import com.example.data.model.ScreenSnapshot
import com.example.service.AetherAccessibilityService
import com.example.service.FloatingOrbService
import com.example.service.ScreenShareService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class AetherViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AetherDatabase.getInstance(application)
    private val prefs = AetherPreferences(application)
    val repository = AetherRepository(db.dao(), prefs)
    val backends = ExecutionBackends(application)
    val mcpManager = McpClientManager(backends)
    private val aiEngine = AiProviderEngine()
    val voiceEngine = VoiceEngine(application)
    private val orchestrator = JarvisOrchestrator(repository, aiEngine, mcpManager)

    // Reactive persistent state
    val settings: StateFlow<AetherSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AetherSettings())

    val conversations: StateFlow<List<ConversationEntity>> = repository.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val providers: StateFlow<List<ProviderConfigEntity>> = repository.providers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mcpServers: StateFlow<List<McpServerEntity>> = repository.mcpServers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntryEntity>> = repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val taskRuns: StateFlow<List<TaskRunEntity>> = repository.taskRuns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logs: StateFlow<List<ActivityLogEntity>> = repository.logs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val messages: StateFlow<List<ChatMessageEntity>> = _activeConversationId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeMessages(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedTaskId = MutableStateFlow<String?>(null)
    val selectedTaskId: StateFlow<String?> = _selectedTaskId.asStateFlow()

    val selectedTaskSteps: StateFlow<List<TaskStepEntity>> = _selectedTaskId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeTaskSteps(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Live transient states
    private val _assistantMode = MutableStateFlow(AssistantMode.IDLE)
    val assistantMode: StateFlow<AssistantMode> = _assistantMode.asStateFlow()

    private val _statusLine = MutableStateFlow("Ready")
    val statusLine: StateFlow<String> = _statusLine.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _attachedBitmap = MutableStateFlow<Bitmap?>(null)
    val attachedBitmap: StateFlow<Bitmap?> = _attachedBitmap.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _diagnostics = MutableStateFlow(BackendDiagnostics())
    val diagnostics: StateFlow<BackendDiagnostics> = _diagnostics.asStateFlow()

    private val _permissions = MutableStateFlow<List<PermissionItem>>(emptyList())
    val permissions: StateFlow<List<PermissionItem>> = _permissions.asStateFlow()

    private val _discoveredTools = MutableStateFlow<List<McpToolInfo>>(mcpManager.builtInTools)
    val discoveredTools: StateFlow<List<McpToolInfo>> = _discoveredTools.asStateFlow()

    private val _discoveredOpenCodeModels = MutableStateFlow<List<String>>(emptyList())
    val discoveredOpenCodeModels: StateFlow<List<String>> = _discoveredOpenCodeModels.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _navigateTarget = MutableStateFlow<String?>(null)
    val navigateTarget: StateFlow<String?> = _navigateTarget.asStateFlow()

    // Live service state mirrors
    val screenShareState: StateFlow<ScreenShareState> = ScreenShareService.state
    val latestScreenFrame: StateFlow<LiveScreenFrame?> = ScreenShareService.latestFrame
    val skippedFrames: StateFlow<Int> = ScreenShareService.skippedFrames
    val accessibilitySnapshot: StateFlow<ScreenSnapshot> = AetherAccessibilityService.latestSnapshot
    val accessibilityConnected: StateFlow<Boolean> = AetherAccessibilityService.isConnected
    val orbRunning: StateFlow<Boolean> = FloatingOrbService.isRunning
    val isListening: StateFlow<Boolean> = voiceEngine.isListening
    val isSpeaking: StateFlow<Boolean> = voiceEngine.isSpeaking
    val partialTranscript: StateFlow<String> = voiceEngine.partialText
    val rmsLevel: StateFlow<Float> = voiceEngine.rmsLevel
    val voiceError: StateFlow<String?> = voiceEngine.voiceError

    val activeProvider: StateFlow<ProviderConfigEntity?> = combine(providers, settings) { list, s ->
        list.firstOrNull { it.id == s.activeProviderId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            repository.seedDefaults()
            refreshDiagnostics()
            refreshPermissions()
        }
        viewModelScope.launch {
            mcpServers.collect { list ->
                _discoveredTools.value = mcpManager.getAllDiscoveredTools(list)
            }
        }
        viewModelScope.launch {
            settings.collect { s ->
                voiceEngine.updateTtsParams(s.ttsRate, s.ttsPitch)
            }
        }
        voiceEngine.onFinalTranscript = { spoken ->
            sendUserMessage(spoken, speakBack = true)
        }
        voiceEngine.onSpeechFinished = {
            if (_assistantMode.value == AssistantMode.SPEAKING) {
                _assistantMode.value = AssistantMode.IDLE
                _statusLine.value = "Ready"
                if (settings.value.continuousConversation && _navigateTarget.value == "live") {
                    viewModelScope.launch { startVoiceListening() }
                }
            }
        }
    }

    fun consumeNavigationTarget() {
        _navigateTarget.value = null
    }

    fun requestNavigate(route: String) {
        _navigateTarget.value = route
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun clearError() {
        _errorBanner.value = null
    }

    fun startNewConversation() {
        _activeConversationId.value = null
        _streamingReply.value = ""
        _errorBanner.value = null
        _assistantMode.value = AssistantMode.IDLE
        _statusLine.value = "Ready"
    }

    fun selectConversation(id: String) {
        _activeConversationId.value = id
        _errorBanner.value = null
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            repository.deleteConversation(id)
            if (_activeConversationId.value == id) _activeConversationId.value = null
        }
    }

    fun attachImageFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.onSuccess { bmp ->
                _attachedBitmap.value = bmp
                _toastMessage.value = if (bmp != null) "Image attached" else "Could not decode image"
            }.onFailure {
                _toastMessage.value = "Unable to load selected image"
            }
        }
    }

    fun clearAttachment() {
        _attachedBitmap.value = null
    }

    fun startVoiceListening() {
        if (settings.value.bargeInInterrupt) voiceEngine.stopSpeaking()
        _assistantMode.value = AssistantMode.LISTENING
        _statusLine.value = "Listening…"
        voiceEngine.startListening()
    }

    fun stopVoiceListening() {
        voiceEngine.stopListening()
        if (_assistantMode.value == AssistantMode.LISTENING) {
            _assistantMode.value = AssistantMode.IDLE
            _statusLine.value = "Ready"
        }
    }

    fun interruptSpeech() {
        voiceEngine.stopSpeaking()
        orchestrator.requestCancel()
        _assistantMode.value = AssistantMode.IDLE
        _statusLine.value = "Interrupted"
    }

    fun sendUserMessage(rawText: String, speakBack: Boolean = false) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val provider = activeProvider.value ?: return
        val currentSettings = settings.value

        _errorBanner.value = null
        _streamingReply.value = ""
        _assistantMode.value = AssistantMode.THINKING
        _statusLine.value = "Thinking…"

        viewModelScope.launch {
            val convId = _activeConversationId.value ?: UUID.randomUUID().toString().also { newId ->
                _activeConversationId.value = newId
                repository.upsertConversation(
                    ConversationEntity(
                        id = newId,
                        title = text.take(44),
                        providerId = provider.id,
                        modelName = provider.modelName,
                        messageCount = 0
                    )
                )
            }

            val historyPairs = repository.getMessagesOnce(convId)
                .filter { it.role == "user" || it.role == "assistant" }
                .map { it.role to it.content }

            val frameBitmap = _attachedBitmap.value
                ?: if (screenShareState.value == ScreenShareState.SHARING) latestScreenFrame.value?.bitmap else null

            if (currentSettings.persistConversationHistory) {
                repository.addMessage(
                    ChatMessageEntity(
                        conversationId = convId,
                        role = "user",
                        content = text,
                        hasScreenContext = screenShareState.value == ScreenShareState.SHARING,
                        hasImageAttachment = _attachedBitmap.value != null
                    )
                )
            }
            _attachedBitmap.value = null

            val result = orchestrator.handleUserTurn(
                conversationId = convId,
                userText = text,
                provider = provider,
                settings = currentSettings,
                screenBitmap = frameBitmap,
                historyPairs = historyPairs,
                onStreamText = { partial -> _streamingReply.value = partial },
                onStatusChanged = { st ->
                    _statusLine.value = st
                    _assistantMode.value = when {
                        st.startsWith("Awaiting") -> AssistantMode.WAITING_CONFIRM
                        st.startsWith("Step") || st.startsWith("Planning") -> AssistantMode.EXECUTING
                        else -> AssistantMode.THINKING
                    }
                },
                onConfirmationNeeded = { pending -> _pendingConfirmation.value = pending },
                onAssistantMessageFinalized = { finalText ->
                    viewModelScope.launch {
                        if (currentSettings.persistConversationHistory) {
                            repository.addMessage(
                                ChatMessageEntity(
                                    conversationId = convId,
                                    role = "assistant",
                                    content = finalText,
                                    providerUsed = provider.displayName,
                                    modelUsed = provider.modelName,
                                    hasScreenContext = screenShareState.value == ScreenShareState.SHARING
                                )
                            )
                            val count = repository.getMessagesOnce(convId).size
                            repository.upsertConversation(
                                ConversationEntity(
                                    id = convId,
                                    title = conversations.value.firstOrNull { it.id == convId }?.title ?: text.take(44),
                                    providerId = provider.id,
                                    modelName = provider.modelName,
                                    updatedAt = System.currentTimeMillis(),
                                    messageCount = count
                                )
                            )
                        }
                    }
                }
            )

            _streamingReply.value = ""
            result.fold(
                onSuccess = { finalText ->
                    if (speakBack && currentSettings.ttsEnabled) {
                        _assistantMode.value = AssistantMode.SPEAKING
                        _statusLine.value = "Speaking…"
                        voiceEngine.speak(finalText)
                    } else {
                        _assistantMode.value = AssistantMode.IDLE
                        _statusLine.value = "Ready"
                    }
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "AI request failed."
                    _errorBanner.value = msg
                    _assistantMode.value = AssistantMode.ERROR
                    _statusLine.value = "Error"
                    repository.log(LogLevel.ERROR, provider.displayName, "Inference error", msg)
                }
            )
        }
    }

    // --- Live Screen Share ---
    fun startScreenShare(resultCode: Int, data: Intent) {
        val s = settings.value
        ScreenShareService.start(
            getApplication(),
            resultCode,
            data,
            s.screenSampleIntervalMs,
            s.screenChangeThreshold
        )
        viewModelScope.launch {
            repository.log(LogLevel.INFO, "ScreenShare", "Started live MediaProjection session")
        }
    }

    fun toggleScreenSharePause() {
        val next = if (screenShareState.value == ScreenShareState.PAUSED) ScreenShareService.ACTION_RESUME else ScreenShareService.ACTION_PAUSE
        ScreenShareService.sendAction(getApplication(), next)
    }

    fun stopScreenShare() {
        ScreenShareService.sendAction(getApplication(), ScreenShareService.ACTION_STOP)
        viewModelScope.launch {
            repository.log(LogLevel.INFO, "ScreenShare", "Stopped live screen sharing")
        }
    }

    // --- Providers & MCP ---
    fun selectActiveProvider(providerId: String) {
        viewModelScope.launch {
            prefs.updateString("active_provider_id", providerId)
            repository.log(LogLevel.INFO, "Providers", "Switched active provider to $providerId")
            _toastMessage.value = "Active provider updated"
        }
    }

    fun saveProvider(provider: ProviderConfigEntity) {
        viewModelScope.launch {
            repository.upsertProvider(provider)
            _toastMessage.value = "Saved ${provider.displayName}"
        }
    }

    fun testProvider(provider: ProviderConfigEntity) {
        viewModelScope.launch {
            repository.upsertProvider(provider.copy(lastStatus = "Testing…"))
            val (status, latency) = aiEngine.testProviderConnection(provider)
            repository.upsertProvider(
                provider.copy(
                    lastStatus = status,
                    lastLatencyMs = latency,
                    lastCheckedAt = System.currentTimeMillis()
                )
            )
            repository.log(LogLevel.INFO, provider.displayName, "Connection check: $status")
            _toastMessage.value = "${provider.displayName}: $status"
        }
    }

    fun fetchOpenCodeModels(provider: ProviderConfigEntity) {
        viewModelScope.launch {
            aiEngine.discoverOpenCodeModels(provider).fold(
                onSuccess = { list ->
                    _discoveredOpenCodeModels.value = list
                    _toastMessage.value = "Discovered ${list.size} models"
                },
                onFailure = { e -> _toastMessage.value = "Discovery failed: ${e.localizedMessage}" }
            )
        }
    }

    fun saveMcpServer(server: McpServerEntity) {
        viewModelScope.launch {
            repository.upsertMcpServer(server)
            val refreshed = mcpManager.probeAndDiscover(server)
            repository.upsertMcpServer(refreshed)
            repository.log(LogLevel.INFO, "MCP", "Server '${server.name}' -> ${refreshed.status} (${refreshed.toolCount} tools)")
        }
    }

    fun testMcpServer(server: McpServerEntity) {
        viewModelScope.launch {
            val refreshed = mcpManager.probeAndDiscover(server)
            repository.upsertMcpServer(refreshed)
            _toastMessage.value = "${server.name}: ${refreshed.status}"
        }
    }

    fun toggleMcpServer(server: McpServerEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.upsertMcpServer(server.copy(isEnabled = enabled))
        }
    }

    fun deleteMcpServer(id: String) {
        viewModelScope.launch { repository.deleteMcpServer(id) }
    }

    fun importMcpConfig(rawJson: String) {
        viewModelScope.launch {
            mcpManager.importMcpConfigJson(rawJson).fold(
                onSuccess = { list ->
                    list.forEach { repository.upsertMcpServer(it) }
                    _toastMessage.value = "Imported ${list.size} MCP server(s)"
                },
                onFailure = { e -> _toastMessage.value = "Import error: ${e.localizedMessage}" }
            )
        }
    }

    fun exportMcpConfig(onReady: (String) -> Unit) {
        val json = mcpManager.exportMcpConfigJson(mcpServers.value)
        backends.writeClipboard(json)
        onReady(json)
        _toastMessage.value = "mcp_config.json copied to clipboard"
    }

    // --- Automation & Diagnostics ---
    fun selectTaskRun(id: String?) {
        _selectedTaskId.value = id
    }

    fun deleteTaskRun(id: String) {
        viewModelScope.launch {
            repository.deleteTaskRun(id)
            if (_selectedTaskId.value == id) _selectedTaskId.value = null
        }
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            val s = settings.value
            _diagnostics.value = backends.collectDiagnostics(s.adbHost, s.adbPort)
            refreshPermissions()
        }
    }

    fun refreshPermissions() {
        _permissions.value = backends.evaluatePermissions()
    }

    fun inspectUiNow() {
        val acc = AetherAccessibilityService.current()
        if (acc == null) {
            _toastMessage.value = "Enable Accessibility Service first"
        } else {
            val snap = acc.captureSnapshot("ManualInspect")
            _toastMessage.value = "Captured ${snap.nodes.size} nodes in ${snap.packageName}"
        }
    }

    fun testAdbConnection(host: String, port: Int) {
        viewModelScope.launch {
            prefs.updateString("adb_host", host)
            prefs.updateInt("adb_port", port)
            val reachable = backends.probeTcpPort(host, port)
            _diagnostics.value = _diagnostics.value.copy(
                adbHost = host,
                adbPort = port,
                adbReachable = reachable,
                adbStatus = if (reachable) "TCP port reachable at $host:$port" else "Unreachable ($host:$port)"
            )
            repository.log(LogLevel.INFO, "ADB", "Probe $host:$port -> $reachable")
            _toastMessage.value = if (reachable) "ADB endpoint reachable!" else "ADB endpoint unreachable"
        }
    }

    fun setFloatingOrb(enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !android.provider.Settings.canDrawOverlays(getApplication())) {
                _toastMessage.value = "Grant 'Display over other apps' first"
                backends.openSettingsScreen("overlay")
                return@launch
            }
            prefs.updateBoolean("floating_orb_enabled", enabled)
            if (enabled) FloatingOrbService.show(getApplication()) else FloatingOrbService.hide(getApplication())
        }
    }

    // --- Memory & Logs ---
    fun saveMemory(category: String, title: String, content: String, id: String? = null) {
        viewModelScope.launch {
            repository.upsertMemory(
                MemoryEntryEntity(
                    id = id ?: UUID.randomUUID().toString(),
                    category = category,
                    title = title,
                    content = content
                )
            )
            _toastMessage.value = "Memory saved"
        }
    }

    fun toggleMemory(entry: MemoryEntryEntity, enabled: Boolean) {
        viewModelScope.launch { repository.upsertMemory(entry.copy(enabled = enabled)) }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch { repository.deleteMemory(id) }
    }

    fun exportMemoriesToClipboard() {
        viewModelScope.launch {
            val json = repository.exportMemoriesJson()
            backends.writeClipboard(json)
            _toastMessage.value = "Exported memory JSON to clipboard"
        }
    }

    fun clearLogs() {
        viewModelScope.launch { repository.clearLogs() }
    }

    // --- Preferences Updates ---
    fun updatePrefString(key: String, value: String) = viewModelScope.launch { prefs.updateString(key, value) }
    fun updatePrefBoolean(key: String, value: Boolean) = viewModelScope.launch { prefs.updateBoolean(key, value) }
    fun updatePrefInt(key: String, value: Int) = viewModelScope.launch { prefs.updateInt(key, value) }
    fun updatePrefFloat(key: String, value: Float) = viewModelScope.launch { prefs.updateFloat(key, value) }

    override fun onCleared() {
        voiceEngine.release()
        super.onCleared()
    }
}
