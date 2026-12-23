package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.ai.AiProviderFactory
import com.example.core.ai.ProviderTestResult
import com.example.core.automation.FreefallAccessibilityService
import com.example.core.database.ActionLogEntity
import com.example.core.database.ExcludedAppEntity
import com.example.core.database.ProviderConfigEntity
import com.example.core.database.TaskEntity
import com.example.core.database.TaskStepEntity
import com.example.core.datastore.FreefallSettings
import com.example.core.firebase.CloudTask
import com.example.core.firebase.FreefallCloudRepository
import com.example.core.model.AssistantState
import com.example.core.model.ExecutionMode
import com.example.core.model.ProviderType
import com.example.core.model.SpeechEngine
import com.example.core.model.SupportedLanguage
import com.example.core.model.VoiceInputMode
import com.example.core.screen.ScreenCaptureHub
import com.example.core.screen.ScreenCaptureService
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    application: Application,
    val userId: String = "",
    val currentUserEmail: String = "",
    val currentUserDisplayName: String = "",
    private val cloudRepo: FreefallCloudRepository? = null
) : AndroidViewModel(application) {
    val container = AppContainer(application)
    private val repo = container.repository
    private val prefs = container.preferences
    val eventBus = container.eventBus
    val voice = container.voiceManager
    val orchestrator = container.orchestrator

    val isFirebaseConfigured: Boolean = FirebaseApp.getApps(application).isNotEmpty()

    val settings: StateFlow<FreefallSettings> = prefs.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, FreefallSettings())

    val tasks: StateFlow<List<TaskEntity>> = repo.tasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSteps: StateFlow<List<TaskStepEntity>> = repo.recentSteps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logs: StateFlow<List<ActionLogEntity>> = repo.logs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val providers: StateFlow<List<ProviderConfigEntity>> = repo.providers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val excludedApps: StateFlow<List<ExcludedAppEntity>> = repo.excludedApps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val assistantState: StateFlow<AssistantState> = orchestrator.state
    val isAccessibilityConnected: StateFlow<Boolean> = FreefallAccessibilityService.isConnected
    val captureStats = ScreenCaptureHub.stats
    val previewBitmap = ScreenCaptureHub.latestPreviewBitmap
    val bridgeState = eventBus.bridgeState
    val bridgeMessage = eventBus.lastBridgeMessage
    val recentEvents = eventBus.recentEvents

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _whisperProbeStatus = MutableStateFlow("Not tested")
    val whisperProbeStatus: StateFlow<String> = _whisperProbeStatus.asStateFlow()

    private val _testingProviderId = MutableStateFlow<String?>(null)
    val testingProviderId: StateFlow<String?> = _testingProviderId.asStateFlow()

    private val _cloudSyncStatus = MutableStateFlow(if (cloudRepo != null && userId.isNotBlank()) "Connected" else "Local Only")
    val cloudSyncStatus: StateFlow<String> = _cloudSyncStatus.asStateFlow()

    private val _cloudTaskCount = MutableStateFlow(0)
    val cloudTaskCount: StateFlow<Int> = _cloudTaskCount.asStateFlow()

    private val _cloudExclusionCount = MutableStateFlow(0)
    val cloudExclusionCount: StateFlow<Int> = _cloudExclusionCount.asStateFlow()

    private val _cloudTasks = MutableStateFlow<List<CloudTask>>(emptyList())
    val cloudTasks: StateFlow<List<CloudTask>> = _cloudTasks.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    init {
        voice.initTts()
        orchestrator.onTaskChanged = { task ->
            mirrorTaskToCloud(task)
        }
        viewModelScope.launch {
            repo.ensureDefaultsSeeded()
            val current = prefs.settings.first()
            if (!current.exclusionsSeeded) {
                repo.seedInitialExclusionsIfNeeded(alreadySeeded = false)
                prefs.update { it.copy(exclusionsSeeded = true) }
            }
            repo.applyRetentionPolicy(current.retentionDays)
            syncCaptureConfig(current)
        }
        viewModelScope.launch {
            settings.collect { syncCaptureConfig(it) }
        }
        viewModelScope.launch {
            excludedApps.collect { list ->
                ScreenCaptureHub.excludedPackages = list
                    .filter { it.excludeCapture }
                    .map { it.packageName }
                    .toSet()
            }
        }
        viewModelScope.launch {
            voice.isSpeaking.collect { speaking -> orchestrator.setSpeaking(speaking) }
        }
        if (cloudRepo != null && userId.isNotBlank()) {
            viewModelScope.launch {
                hydratePreferencesFromCloud(cloudRepo, userId)
            }
            viewModelScope.launch {
                cloudRepo.observeTasks(userId)
                    .catch { e ->
                        if (e is CancellationException) throw e
                        Log.w("CloudSync", "Task listener warning: ${e.message}")
                        _cloudSyncStatus.value = "Sync paused"
                    }
                    .collect { cloudTasks ->
                        _cloudTasks.value = cloudTasks
                        _cloudTaskCount.value = cloudTasks.size
                        _cloudSyncStatus.value = "Synced"
                    }
            }
            viewModelScope.launch {
                cloudRepo.observeExclusions(userId)
                    .catch { e ->
                        if (e is CancellationException) throw e
                        Log.w("CloudSync", "Exclusion listener warning: ${e.message}")
                    }
                    .collect { cloudExclusions ->
                        _cloudExclusionCount.value = cloudExclusions.size
                        val existingPkgs = repo.excludedApps.first().map { it.packageName }.toSet()
                        cloudExclusions.forEach { ex ->
                            if (ex.packageName.isNotBlank() && ex.packageName !in existingPkgs) {
                                repo.addExcludedApp(
                                    packageName = ex.packageName,
                                    label = ex.appLabel,
                                    excludeCapture = ex.excludeCapture,
                                    maskContent = ex.maskContent
                                )
                            }
                        }
                    }
            }
        }
    }

    private suspend fun hydratePreferencesFromCloud(repoRef: FreefallCloudRepository, uid: String) {
        repoRef.fetchPreferences(uid).onSuccess { remote ->
            if (remote != null) {
                prefs.update { local ->
                    local.copy(
                        executionMode = ExecutionMode.entries.firstOrNull { it.name == remote.executionMode } ?: local.executionMode,
                        language = SupportedLanguage.entries.firstOrNull { it.code == remote.languageCode } ?: local.language,
                        voiceInputMode = VoiceInputMode.entries.firstOrNull { it.name == remote.voiceInputMode } ?: local.voiceInputMode,
                        ttsEnabled = remote.ttsEnabled,
                        privateMode = remote.privateMode,
                        retentionDays = remote.retentionDays.coerceIn(1, 365)
                    )
                }
            }
        }.onFailure { e ->
            if (e is CancellationException) throw e
            Log.w("CloudSync", "Preferences hydration skipped: ${e.message}")
        }
    }

    private fun mirrorTaskToCloud(task: TaskEntity) {
        val repoRef = cloudRepo ?: return
        if (userId.isBlank()) return
        viewModelScope.launch {
            repoRef.upsertTask(task)
                .onSuccess { _cloudSyncStatus.value = "Synced" }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    _cloudSyncStatus.value = "Sync retry pending"
                }
        }
    }

    private fun mirrorPreferencesToCloud(updated: FreefallSettings) {
        val repoRef = cloudRepo ?: return
        if (userId.isBlank()) return
        viewModelScope.launch {
            repoRef.savePreferences(updated)
                .onSuccess { _cloudSyncStatus.value = "Synced" }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    _cloudSyncStatus.value = "Sync retry pending"
                }
        }
    }

    fun syncNow() {
        val repoRef = cloudRepo ?: run {
            _statusBanner.value = "Cloud sync unavailable while signed out."
            return
        }
        if (userId.isBlank() || _isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            _cloudSyncStatus.value = "Syncing…"
            try {
                hydratePreferencesFromCloud(repoRef, userId)
                val currentSettings = prefs.settings.first()
                val localTasks = repo.tasks.first().take(50)
                val localExclusions = repo.excludedApps.first()

                var failures = 0
                repoRef.savePreferences(currentSettings).onFailure { failures++ }
                localTasks.forEach { task ->
                    repoRef.upsertTask(task).onFailure { failures++ }
                }
                localExclusions.forEach { ex ->
                    repoRef.saveExclusion(ex).onFailure { failures++ }
                }

                if (failures == 0) {
                    _cloudSyncStatus.value = "Synced"
                    _statusBanner.value = "Synced ${localTasks.size} tasks and ${localExclusions.size} privacy rules."
                } else {
                    _cloudSyncStatus.value = "Partial sync"
                    _statusBanner.value = "Sync completed with $failures pending item(s)."
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private fun syncCaptureConfig(s: FreefallSettings) {
        ScreenCaptureHub.intervalMs = s.captureIntervalMs
        ScreenCaptureHub.maxWidth = s.captureMaxWidth
        ScreenCaptureHub.jpegQuality = s.captureJpegQuality
        ScreenCaptureHub.diffThreshold = s.changeDiffThreshold
        ScreenCaptureHub.privateMode = s.privateMode
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun sendGoal(goal: String, forceDemo: Boolean = false) {
        if (goal.isBlank()) return
        orchestrator.runGoal(
            scope = viewModelScope,
            goal = goal,
            settings = settings.value,
            forceDemo = forceDemo,
            onSpeak = { text ->
                val s = settings.value
                if (s.ttsEnabled) {
                    voice.speak(text, s.language, s.ttsSpeechRate, s.ttsVoiceName)
                }
            }
        )
    }

    fun startVoiceCapture() {
        orchestrator.setListening()
        voice.startListening(
            language = settings.value.language,
            onFinal = { transcript ->
                sendGoal(transcript)
            },
            onStopDetected = {
                emergencyStop("Voice stop phrase detected")
            }
        )
    }

    fun stopVoiceCapture() {
        voice.stopListening()
        if (orchestrator.state.value == AssistantState.LISTENING) {
            orchestrator.emergencyStop(viewModelScope, "Voice session ended")
        }
    }

    fun emergencyStop(reason: String = "Emergency stop tapped") {
        voice.cancelListening()
        voice.stopSpeaking()
        orchestrator.emergencyStop(viewModelScope, reason)
        _statusBanner.value = "Stopped: $reason"
    }

    fun togglePause() = orchestrator.togglePause()
    fun resolveConfirmation(approved: Boolean) = orchestrator.resolveConfirmation(approved)

    fun setExecutionMode(mode: ExecutionMode) {
        viewModelScope.launch {
            prefs.update { it.copy(executionMode = mode) }
            repo.log("INFO", "MODE", "Switched mode to ${mode.label}")
            mirrorPreferencesToCloud(prefs.settings.first())
        }
    }

    fun setLanguage(lang: SupportedLanguage) {
        viewModelScope.launch {
            prefs.update { it.copy(language = lang) }
            mirrorPreferencesToCloud(prefs.settings.first())
        }
    }

    fun setVoiceMode(mode: VoiceInputMode) {
        viewModelScope.launch {
            prefs.update { it.copy(voiceInputMode = mode) }
            mirrorPreferencesToCloud(prefs.settings.first())
        }
    }

    fun setSpeechEngine(engine: SpeechEngine) {
        viewModelScope.launch { prefs.update { it.copy(speechEngine = engine) } }
    }

    fun updateSettings(block: suspend (FreefallSettings) -> FreefallSettings) {
        viewModelScope.launch {
            prefs.update(block)
            mirrorPreferencesToCloud(prefs.settings.first())
        }
    }

    fun saveProviderConfig(config: ProviderConfigEntity, plainKeyUpdate: String?) {
        viewModelScope.launch {
            repo.saveProvider(config, plainKeyUpdate)
            _statusBanner.value = "Saved ${config.displayName}"
        }
    }

    fun testProvider(config: ProviderConfigEntity) {
        viewModelScope.launch {
            _testingProviderId.value = config.providerId
            val provider = AiProviderFactory.create(
                config = config,
                plainApiKey = repo.decryptApiKey(config),
                allowLocalHttp = settings.value.allowLocalHttp
            )
            val result: ProviderTestResult = provider.testConnection()
            repo.saveProvider(
                config.copy(
                    lastTestStatus = if (result.ok) "OK" else "FAILED",
                    lastTestMessage = result.message,
                    lastLatencyMs = result.latencyMs
                )
            )
            _testingProviderId.value = null
            _statusBanner.value = "${config.displayName}: ${result.message}"
        }
    }

    fun clearLastError() = orchestrator.clearError()

    fun switchToDemoMode() {
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    activePlannerProviderId = ProviderType.DEMO.id,
                    activeDecisionProviderId = ProviderType.DEMO.id
                )
            }
            orchestrator.clearError()
            _statusBanner.value = "Switched to Demo Mode (Simulated offline sandbox)."
        }
    }

    fun setPlannerProvider(providerId: String) {
        viewModelScope.launch {
            prefs.update { it.copy(activePlannerProviderId = providerId) }
            orchestrator.clearError()
        }
    }

    fun setDecisionProvider(providerId: String) {
        viewModelScope.launch { prefs.update { it.copy(activeDecisionProviderId = providerId) } }
    }

    fun addExcludedApp(packageName: String, label: String) {
        if (packageName.isBlank()) return
        viewModelScope.launch {
            repo.addExcludedApp(packageName, label)
            val entity = ExcludedAppEntity(
                packageName = packageName.trim(),
                appLabel = label.trim().ifEmpty { packageName.trim() },
                excludeCapture = true,
                maskContent = true
            )
            cloudRepo?.saveExclusion(entity)
            _statusBanner.value = "Added exclusion: ${label.ifBlank { packageName }}"
        }
    }

    fun clearProviderApiKey(config: ProviderConfigEntity) {
        viewModelScope.launch {
            repo.saveProvider(config, plainApiKeyUpdate = "")
            _statusBanner.value = "Cleared stored API key for ${config.displayName}"
        }
    }

    fun updateExcludedAppFlags(
        app: ExcludedAppEntity,
        excludeCapture: Boolean = app.excludeCapture,
        maskContent: Boolean = app.maskContent
    ) {
        viewModelScope.launch {
            val updated = app.copy(excludeCapture = excludeCapture, maskContent = maskContent)
            repo.addExcludedApp(
                packageName = updated.packageName,
                label = updated.appLabel,
                excludeCapture = updated.excludeCapture,
                maskContent = updated.maskContent
            )
            cloudRepo?.saveExclusion(updated)
        }
    }

    fun removeExcludedApp(packageName: String) {
        viewModelScope.launch {
            repo.removeExcludedApp(packageName)
            cloudRepo?.deleteExclusion(packageName)
        }
    }

    fun retryTask(task: TaskEntity) {
        sendGoal(task.prompt, forceDemo = task.isSimulated)
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch {
            repo.deleteTask(taskId)
            cloudRepo?.deleteTask(taskId)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repo.clearHistory()
            _statusBanner.value = "Local task history and logs cleared."
        }
    }

    fun probeWhisper(url: String) {
        viewModelScope.launch {
            _whisperProbeStatus.value = "Checking…"
            val (_, msg) = voice.probeWhisperEndpoint(url, settings.value.allowLocalHttp)
            _whisperProbeStatus.value = msg
        }
    }

    fun connectWsBridge(url: String) {
        viewModelScope.launch { prefs.update { it.copy(wsBridgeUrl = url) } }
        eventBus.connectBridge(url, settings.value.allowLocalHttp)
    }

    fun disconnectWsBridge() = eventBus.disconnectBridge()

    fun toggleCapturePause() {
        ScreenCaptureHub.setPausedState(!ScreenCaptureHub.isPaused)
    }

    fun stopScreenCapture(context: Context) {
        val intent = Intent(context, ScreenCaptureService::class.java).apply {
            action = ScreenCaptureService.ACTION_STOP
        }
        context.startService(intent)
    }

    fun isHardwareKeystoreBacked(): Boolean = container.keyVault.isHardwareBacked()

    fun activePlannerName(): String {
        val id = settings.value.activePlannerProviderId
        return providers.value.firstOrNull { it.providerId == id }?.displayName
            ?: ProviderType.fromId(id).displayName
    }

    fun activePlannerModel(): String {
        val id = settings.value.activePlannerProviderId
        return providers.value.firstOrNull { it.providerId == id }?.plannerModel
            ?: ProviderType.fromId(id).defaultPlannerModel
    }

    override fun onCleared() {
        orchestrator.onTaskChanged = null
        voice.release()
        eventBus.disconnectBridge()
        super.onCleared()
    }

    companion object {
        fun factory(
            application: Application,
            userId: String,
            email: String,
            displayName: String
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val cloudRepository = if (userId.isNotBlank() && FirebaseApp.getApps(application).isNotEmpty()) {
                    runCatching { FreefallCloudRepository.create(application) }.getOrNull()
                } else {
                    null
                }
                return MainViewModel(
                    application = application,
                    userId = userId,
                    currentUserEmail = email,
                    currentUserDisplayName = displayName,
                    cloudRepo = cloudRepository
                ) as T
            }
        }
    }
}
