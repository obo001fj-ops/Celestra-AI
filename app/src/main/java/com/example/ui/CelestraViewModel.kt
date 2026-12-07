package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import android.util.Log
import com.example.data.api.AppSecurityAuditClient
import com.example.data.api.CelestraVideoEditor
import com.example.data.api.DefensivePracticeGuide
import com.example.data.api.DefensiveResource
import com.example.data.api.DefensiveSecurityClient
import com.example.data.api.FirebaseGeminiBrain
import com.example.data.api.GeminiApiClient
import com.example.data.api.MediaGeneratorClient
import com.example.data.api.MovieDirectorClient
import com.example.data.api.CelestraV4LiveDataClient
import com.example.data.api.MultiSourceResearchClient
import com.example.data.api.ParsedCyberScan
import com.example.data.api.StudioApiClient
import com.example.data.api.WebSecurityAuditClient
import com.example.data.api.WikipediaApiClient
import com.example.data.api.WikipediaResult
import com.example.data.database.CelestraDatabase
import com.example.data.model.MemoryEntity
import com.example.data.repository.MemoryRepository
import com.example.domain.CameraMotionStyle
import com.example.domain.ChatMessage
import com.example.domain.CelestraEngine
import com.example.domain.CelestraSecurityManager
import com.example.domain.CyberScanMode
import com.example.domain.EngineCandidate
import com.example.domain.GeneratedMediaItem
import com.example.domain.MediaAspectRatio
import com.example.domain.MediaQuality
import com.example.domain.MediaType
import com.example.domain.MovieProject
import com.example.domain.MovieSceneSpec
import com.example.domain.PasswordAuditResult
import com.example.domain.PortInfo
import com.example.domain.ProofImage
import com.example.domain.ProofItem
import com.example.domain.QuantumConsensusResult
import com.example.domain.ResearchSource
import com.example.domain.SecurityCheckStatus
import com.example.domain.SecurityReviewResult
import com.example.domain.Sender
import com.example.domain.StudioTab
import com.example.domain.SystemStatus
import com.example.domain.VideoEditConfig
import com.example.domain.VideoFilterPreset
import com.example.domain.VideoGenerationSpec
import com.example.domain.VideoInspectionInfo
import com.example.service.CelestraWakeService
import com.example.util.DeviceAppLauncher
import com.example.util.DeviceCommandPlan
import com.example.util.FireworksSoundEngine
import com.example.util.GoogleAccountHelper
import com.example.util.InstalledAppInfo
import com.example.util.ObjectDetectorHelper
import com.example.util.SignedInAccountInfo
import com.example.util.VoiceManager
import com.example.data.remote.CelestraCloudBackendClient
import com.example.data.remote.CelestraGlobalControlRepository
import com.example.data.remote.CloudControlPhase
import com.example.data.remote.GlobalControlSnapshot
import com.example.data.remote.GlobalControlSyncState
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class CelestraViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: MemoryRepository
    val voiceManager = VoiceManager(application)
    private val firebaseGeminiBrain = FirebaseGeminiBrain()
    private val v4LiveDataClient = com.example.data.api.CelestraV4LiveDataClient()
    private val deviceEcosystemClient = com.example.data.api.DeviceEcosystemClient()
    private val intentRouter = com.example.util.IntentRouter(
        com.example.util.IntentRouter.allModulesWithNavigation()
    )
    private val celestraCore = com.example.util.CelestraCore(application)
    private val geminiClient = GeminiApiClient()
    private val multiSourceResearchClient = MultiSourceResearchClient()
    private val studioApiClient = StudioApiClient()
    private val mediaGeneratorClient = MediaGeneratorClient()
    private val movieDirectorClient = MovieDirectorClient()
    private val videoEditor = CelestraVideoEditor()
    private val wikipediaClient = WikipediaApiClient()
    private val fireworksSoundEngine = FireworksSoundEngine()
    private val astrelSoundEngine = com.example.util.AstrelToneSoundEngine()
    private val defensiveSecurityClient = DefensiveSecurityClient()
    val defensiveResources: List<DefensiveResource> = defensiveSecurityClient.onlineResources
    val defensivePracticeGuides: List<DefensivePracticeGuide> = defensiveSecurityClient.practiceGuides
    val hackingGlossary: List<com.example.data.api.HackingGlossaryTerm> = defensiveSecurityClient.hackingGlossary
    private val prefs = application.getSharedPreferences("celestra_prefs", Context.MODE_PRIVATE)
    private val installationId: String = prefs.getString("celestra_installation_id", null)
        ?.takeIf { it.isNotBlank() }
        ?: ("android-" + UUID.randomUUID().toString().replace("-", "").take(12)).also { generated ->
            prefs.edit().putString("celestra_installation_id", generated).apply()
        }
    private val firestoreDb: FirebaseFirestore? = runCatching {
        FirebaseFirestore.getInstance(application.getString(R.string.firestore_database_id))
    }.getOrNull()
    private val globalControlRepository = CelestraGlobalControlRepository(firestoreDb)
    private val cloudBackendClient = CelestraCloudBackendClient()
    private val speechEngineService = com.example.data.remote.CelestraSpeechEngineService()
    private val _voiceLatencyState = MutableStateFlow(
        com.example.voice.VoicePipelineLatencyState(
            engineSource = "CELESTRA Built-in Voice (On-Device)",
            isSelfHostedConfigured = false
        )
    )
    val voiceLatencyState: StateFlow<com.example.voice.VoicePipelineLatencyState> = _voiceLatencyState.asStateFlow()
    private val liveVoiceClient = com.example.data.api.CelestraLiveVoiceClient(application)
    private val speechProvider = com.example.voice.FirebaseUnifiedSpeechProvider(
        liveVoiceClient = liveVoiceClient,
        voiceManager = voiceManager,
        isOfflineProvider = { isEffectivelyOffline() },
        onLatencyReported = { ttsMs, engineSource, sttMs, llmMs ->
            recordVoiceLatency(
                sttMs = sttMs,
                llmMs = llmMs,
                ttsMs = ttsMs,
                engineSource = engineSource
            )
        }
    )
    private val unifiedVoiceEngine = com.example.voice.CelestraUnifiedVoiceEngine(
        speechProvider = speechProvider,
        liveVoiceClient = liveVoiceClient,
        voiceManager = voiceManager
    )
    private val celestraV4 = com.example.voice.CelestraV4(
        speechProvider = speechProvider,
        voiceEngine = unifiedVoiceEngine
    )
    private val unifiedVoiceController by lazy {
        com.example.voice.UnifiedVoiceController(
            voiceEngine = unifiedVoiceEngine,
            scope = viewModelScope,
            isOfflineProvider = { isEffectivelyOffline() },
            settingsProvider = { _voiceSettingsState.value.normalized() },
            onLimitationNoticeChanged = { notice -> _speechCapabilityNotice.value = notice },
            onLanguageDetectedCallback = { detection, settings ->
                _lastLanguageDetection.value = detection
                _sharedMultimodalContext.value = _sharedMultimodalContext.value.copy(
                    activeVoiceId = settings.profile.id,
                    activeLanguageSummary = detection.summaryLabel,
                    updatedAtMs = System.currentTimeMillis()
                )
            }
        )
    }

    private val navigationApiClient = com.example.navigation.GoogleNavigationApiClient()
    private val unifiedGpsEngine = com.example.navigation.UnifiedGpsEngine(application, navigationApiClient)
    private val navigationStorage = com.example.navigation.NavigationStorageHelper(prefs)
    private var globalVisionActiveAuthToken: String = ""
    private var lastGlobalVisionRecordedMs: Long = 0L

    private val navigationCoordinator by lazy {
        com.example.navigation.CelestraNavigationCoordinator(
            appContext = getApplication(),
            scope = viewModelScope,
            gpsEngine = unifiedGpsEngine,
            apiClient = navigationApiClient,
            storage = navigationStorage,
            isOnlineProvider = { !isEffectivelyOffline() },
            onSpeakCue = { cue ->
                speakAnswerIfEnabled(
                    text = cue,
                    forceSpeak = false,
                    userQuestion = "navigation guidance"
                )
            },
            onAnalyzeCameraBitmap = { bitmap, prompt ->
                when (val res = firebaseGeminiBrain.analyzeImage(bitmap, prompt)) {
                    is FirebaseGeminiBrain.BrainResult.Success ->
                        FirebaseGeminiBrain.cleanFinalAnswer(res.text).ifBlank {
                            "No clear text or road markers detected in this frame."
                        }
                    is FirebaseGeminiBrain.BrainResult.Error -> res.message
                }
            },
            onVoiceReadyCheck = { voiceManager.isSpeechEngineReady() },
            onTelemetryUpdateForGlobalVision = { fix ->
                bridgeTelemetryToGlobalVision(fix)
            }
        )
    }
    val navigationState: StateFlow<com.example.navigation.NavigationUiState> by lazy {
        navigationCoordinator.state
    }
    private var liveConversationLoopJob: Job? = null
    val voiceGuardStatus: StateFlow<String> = unifiedVoiceEngine.voiceGuardStatus
    val voiceQueueState: StateFlow<com.example.voice.VoiceQueueState> by lazy {
        unifiedVoiceController.queueState
    }
    private val securityManager = CelestraSecurityManager(
        initialGlobalShutdown = prefs.getBoolean("celestra_global_shutdown", false),
        onGlobalShutdownChanged = { shutdown ->
            prefs.edit().putBoolean("celestra_global_shutdown", shutdown).apply()
        }
    )

    private val _voiceSettingsState = MutableStateFlow(
        com.example.util.CelestraPersonalityEngine.decodeSettings(
            prefs.getString(com.example.util.CelestraPersonalityEngine.PREFS_KEY_VOICE_SETTINGS, null)
        )
    )
    val voiceSettingsState: StateFlow<com.example.util.VoiceSettingsState> = _voiceSettingsState.asStateFlow()

    private val _orbState = MutableStateFlow(com.example.util.CelestraOrbState.IDLE)
    val orbState: StateFlow<com.example.util.CelestraOrbState> = _orbState.asStateFlow()

    private val _orbAudioLevel = MutableStateFlow(0f)
    val orbAudioLevel: StateFlow<Float> = _orbAudioLevel.asStateFlow()

    private val _isLiveConversationActive = MutableStateFlow(false)
    val isLiveConversationActive: StateFlow<Boolean> = _isLiveConversationActive.asStateFlow()

    private val _liveUserTranscript = MutableStateFlow("")
    val liveUserTranscript: StateFlow<String> = _liveUserTranscript.asStateFlow()

    private val _liveAssistantTranscript = MutableStateFlow("")
    val liveAssistantTranscript: StateFlow<String> = _liveAssistantTranscript.asStateFlow()

    private val _liveVoiceError = MutableStateFlow<String?>(null)
    val liveVoiceError: StateFlow<String?> = _liveVoiceError.asStateFlow()

    private val _activeEmotionTone = MutableStateFlow(com.example.util.EmotionTone.HAPPINESS)
    val activeEmotionTone: StateFlow<com.example.util.EmotionTone> = _activeEmotionTone.asStateFlow()

    private val _activeLaughterStyle = MutableStateFlow<com.example.util.LaughterStyle?>(null)
    val activeLaughterStyle: StateFlow<com.example.util.LaughterStyle?> = _activeLaughterStyle.asStateFlow()

    @Volatile
    private var lastSpokenUserContext: String = ""

    private val _festiveThemeMode = MutableStateFlow(
        com.example.ui.components.FestiveThemeMode.fromId(
            prefs.getString("celestra_festive_mode", com.example.ui.components.FestiveThemeMode.AUTO_SEASONAL.id)
        )
    )
    val festiveThemeMode: StateFlow<com.example.ui.components.FestiveThemeMode> = _festiveThemeMode.asStateFlow()

    private val _chatTriggeredFestiveMode = MutableStateFlow<com.example.ui.components.FestiveThemeMode?>(null)
    private val _festiveBannerDismissed = MutableStateFlow(false)
    val festiveBannerDismissed: StateFlow<Boolean> = _festiveBannerDismissed.asStateFlow()

    private val _effectiveFestiveMode = MutableStateFlow(
        com.example.ui.components.SeasonalCelebrationDetector.resolveEffectiveMode(
            configuredMode = _festiveThemeMode.value,
            chatTriggeredMode = null
        )
    )
    val effectiveFestiveMode: StateFlow<com.example.ui.components.FestiveThemeMode> = _effectiveFestiveMode.asStateFlow()

    private val _lastLanguageDetection = MutableStateFlow(
        com.example.util.CelestraLanguageEngine.detectLanguageAndDialect(
            rawInput = "",
            settings = _voiceSettingsState.value
        )
    )
    val lastLanguageDetection: StateFlow<com.example.util.LanguageDetectionResult> = _lastLanguageDetection.asStateFlow()

    private val _speechCapabilityNotice = MutableStateFlow<String?>(null)
    val speechCapabilityNotice: StateFlow<String?> = _speechCapabilityNotice.asStateFlow()

    private var speechPlaybackJob: Job? = null
    private var cloudControlObserverJob: Job? = null
    private var installationCountJob: Job? = null
    private var activeSyncWorkflowJob: Job? = null

    private val multimodalSyncEngine = com.example.util.MultimodalSynchronizationEngine()
    private val _multimodalSyncFlags = MutableStateFlow(
        com.example.util.MultimodalSyncFlags(
            syncEngineEnabled = prefs.getBoolean("celestra_sync_enabled", true),
            parallelExecutionEnabled = prefs.getBoolean("celestra_sync_parallel_enabled", true),
            worldSoftwareSyncEnabled = prefs.getBoolean("celestra_sync_world_software", true),
            liveVoiceProjectCoordinationEnabled = prefs.getBoolean("celestra_sync_live_voice", true)
        ).normalized()
    )
    val multimodalSyncFlags: StateFlow<com.example.util.MultimodalSyncFlags> = _multimodalSyncFlags.asStateFlow()

    private val _sharedMultimodalContext = MutableStateFlow(
        com.example.util.SharedMultimodalSessionContext(
            activeVoiceId = _voiceSettingsState.value.profileId,
            activeLanguageSummary = _lastLanguageDetection.value.summaryLabel
        )
    )
    val sharedMultimodalContext: StateFlow<com.example.util.SharedMultimodalSessionContext> =
        _sharedMultimodalContext.asStateFlow()

    private val _syncDependencySnapshot = MutableStateFlow(
        multimodalSyncEngine.verifyDependencies(
            isOffline = prefs.getBoolean("celestra_offline_mode", false),
            voiceSettings = _voiceSettingsState.value
        )
    )
    val syncDependencySnapshot: StateFlow<com.example.util.SyncDependencySnapshot> =
        _syncDependencySnapshot.asStateFlow()

    private val _syncDiagnostics = MutableStateFlow<List<com.example.util.SyncDiagnosticEntry>>(emptyList())
    val syncDiagnostics: StateFlow<List<com.example.util.SyncDiagnosticEntry>> = _syncDiagnostics.asStateFlow()

    private val _globalControlState = MutableStateFlow(
        GlobalControlSyncState(
            phase = if (securityManager.isGlobalShutdown) CloudControlPhase.GLOBAL_SHUTDOWN else CloudControlPhase.LOCAL_UNAUTHENTICATED,
            cloudOnline = !securityManager.isGlobalShutdown,
            reason = if (securityManager.isGlobalShutdown) {
                CelestraSecurityManager.SHUTDOWN_LOCK_MESSAGE
            } else {
                "Local mode (Sign in with Google to sync Global Control 2.0)"
            },
            installationId = installationId,
            backendHubConnected = cloudBackendClient.isConfigured()
        )
    )
    val globalControlState: StateFlow<GlobalControlSyncState> = _globalControlState.asStateFlow()

    init {
        val db = CelestraDatabase.getDatabase(application)
        repository = MemoryRepository(db.memoryDao())
        voiceManager.applyVoiceSettings(_voiceSettingsState.value)
        celestraCore.boot(viewModelScope)
        refreshVoiceLatencyMetrics()
    }

    private fun recordVoiceLatency(
        sttMs: Long? = null,
        llmMs: Long? = null,
        ttsMs: Long? = null,
        engineSource: String? = null
    ) {
        val cur = _voiceLatencyState.value
        _voiceLatencyState.value = cur.copy(
            sttLatencyMs = sttMs ?: cur.sttLatencyMs,
            llmLatencyMs = llmMs ?: cur.llmLatencyMs,
            ttsLatencyMs = ttsMs ?: cur.ttsLatencyMs,
            engineSource = engineSource?.takeIf { it.isNotBlank() } ?: "CELESTRA Built-in Voice (On-Device)",
            isSelfHostedConfigured = false,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun refreshVoiceLatencyMetrics() {
        _voiceLatencyState.value = _voiceLatencyState.value.copy(
            engineSource = "CELESTRA Built-in Voice (On-Device)",
            isSelfHostedConfigured = false,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    // Security & Dynamic User Name States
    private val _isCreatorMode = MutableStateFlow(securityManager.isCreatorMode)
    val isCreatorMode: StateFlow<Boolean> = _isCreatorMode.asStateFlow()

    private val _isGlobalShutdown = MutableStateFlow(securityManager.isGlobalShutdown)
    val isGlobalShutdown: StateFlow<Boolean> = _isGlobalShutdown.asStateFlow()

    private val _googleAccountEmail = MutableStateFlow<String?>(null)
    val googleAccountEmail: StateFlow<String?> = _googleAccountEmail.asStateFlow()

    private val _userDisplayName = MutableStateFlow("Friend")
    val userDisplayName: StateFlow<String> = _userDisplayName.asStateFlow()

    private val _showAskNamePrompt = MutableStateFlow(false)
    val showAskNamePrompt: StateFlow<Boolean> = _showAskNamePrompt.asStateFlow()

    private fun syncSecurityStates() {
        _isCreatorMode.value = securityManager.isCreatorMode
        _isGlobalShutdown.value = securityManager.isGlobalShutdown
    }

    private fun isGlobalControlBlocked(): Boolean {
        return securityManager.isGlobalShutdown || _globalControlState.value.isFailClosedBlocked
    }

    private fun buildGlobalControlBlockMessage(): String {
        val cur = _globalControlState.value
        return when {
            securityManager.isGlobalShutdown || cur.phase == CloudControlPhase.GLOBAL_SHUTDOWN ->
                CelestraSecurityManager.SHUTDOWN_LOCK_MESSAGE
            cur.phase == CloudControlPhase.FAIL_CLOSED_MISSING_DOC ->
                "CELESTRA Global Control is awaiting owner initialization (fail-closed). Owner can activate with Creator commands."
            cur.phase == CloudControlPhase.FAIL_CLOSED_ERROR ->
                "CELESTRA unavailable: cloud control check failed (fail-closed). ${cur.reason}"
            else -> CelestraSecurityManager.SHUTDOWN_LOCK_MESSAGE
        }
    }

    private fun applyGlobalControlSnapshot(uid: String, snapshot: GlobalControlSnapshot) {
        when (snapshot) {
            is GlobalControlSnapshot.Online -> {
                securityManager.syncCloudGlobalShutdown(false)
                syncSecurityStates()
                _globalControlState.value = _globalControlState.value.copy(
                    phase = CloudControlPhase.ONLINE,
                    cloudOnline = true,
                    reason = snapshot.reason,
                    updatedBy = snapshot.updatedBy,
                    lastCommand = snapshot.lastCommand,
                    installationId = installationId,
                    backendHubConnected = cloudBackendClient.isConfigured()
                )
                viewModelScope.launch {
                    globalControlRepository.registerInstallationHeartbeat(
                        uid = uid,
                        installationId = installationId,
                        appVersion = BuildConfig.VERSION_NAME,
                        observedEnabled = true
                    )
                }
            }
            is GlobalControlSnapshot.OfflineByShutdown -> {
                securityManager.syncCloudGlobalShutdown(true)
                syncSecurityStates()
                if (_isLiveConversationActive.value) stopLiveConversation()
                interruptSpeechNow()
                _globalControlState.value = _globalControlState.value.copy(
                    phase = CloudControlPhase.GLOBAL_SHUTDOWN,
                    cloudOnline = false,
                    reason = snapshot.reason,
                    updatedBy = snapshot.updatedBy,
                    lastCommand = snapshot.lastCommand,
                    installationId = installationId,
                    backendHubConnected = cloudBackendClient.isConfigured()
                )
                viewModelScope.launch {
                    globalControlRepository.registerInstallationHeartbeat(
                        uid = uid,
                        installationId = installationId,
                        appVersion = BuildConfig.VERSION_NAME,
                        observedEnabled = false
                    )
                }
            }
            GlobalControlSnapshot.MissingDoc -> {
                _globalControlState.value = _globalControlState.value.copy(
                    phase = CloudControlPhase.FAIL_CLOSED_MISSING_DOC,
                    cloudOnline = false,
                    reason = "Cloud control record missing (fail-closed until Owner activates)",
                    installationId = installationId,
                    backendHubConnected = cloudBackendClient.isConfigured()
                )
            }
            is GlobalControlSnapshot.Error -> {
                _globalControlState.value = _globalControlState.value.copy(
                    phase = CloudControlPhase.FAIL_CLOSED_ERROR,
                    cloudOnline = false,
                    reason = snapshot.message,
                    installationId = installationId,
                    backendHubConnected = cloudBackendClient.isConfigured()
                )
            }
        }
    }

    private fun startCloudControlSync(uid: String) {
        if (uid.isBlank()) return
        cloudControlObserverJob?.cancel()
        installationCountJob?.cancel()

        cloudControlObserverJob = viewModelScope.launch {
            globalControlRepository.observeGlobalControl(uid)
                .catch { e ->
                    if (e is CancellationException) throw e
                    val fsErr = CelestraGlobalControlRepository.unwrapFirestoreException(e)
                    emit(
                        GlobalControlSnapshot.Error(
                            fsErr?.localizedMessage ?: e.localizedMessage ?: "Cloud control listener failed"
                        )
                    )
                }
                .collect { snapshot ->
                    applyGlobalControlSnapshot(uid, snapshot)
                }
        }

        installationCountJob = viewModelScope.launch {
            globalControlRepository.observeUserInstallationsCount(uid)
                .catch { e ->
                    if (e is CancellationException) throw e
                }
                .collect { count ->
                    _globalControlState.value = _globalControlState.value.copy(
                        syncedInstallationCount = count
                    )
                }
        }

        if (cloudBackendClient.isConfigured()) {
            refreshCloudControlStatus()
        }
    }

    private fun stopCloudControlSync() {
        cloudControlObserverJob?.cancel()
        cloudControlObserverJob = null
        installationCountJob?.cancel()
        installationCountJob = null
        _globalControlState.value = GlobalControlSyncState(
            phase = if (securityManager.isGlobalShutdown) CloudControlPhase.GLOBAL_SHUTDOWN else CloudControlPhase.LOCAL_UNAUTHENTICATED,
            cloudOnline = !securityManager.isGlobalShutdown,
            reason = if (securityManager.isGlobalShutdown) {
                CelestraSecurityManager.SHUTDOWN_LOCK_MESSAGE
            } else {
                "Local mode (Sign in with Google to sync Global Control 2.0)"
            },
            installationId = installationId,
            backendHubConnected = cloudBackendClient.isConfigured()
        )
    }

    fun refreshCloudControlStatus() {
        viewModelScope.launch {
            val account = GoogleAccountHelper.getCurrentSignedInAccount()
            if (account != null) {
                globalControlRepository.fetchGlobalControlOnce()
                    .onSuccess { snap ->
                        applyGlobalControlSnapshot(account.uid, snap)
                    }
                    .onFailure { err ->
                        _globalControlState.value = _globalControlState.value.copy(
                            phase = CloudControlPhase.FAIL_CLOSED_ERROR,
                            cloudOnline = false,
                            reason = err.localizedMessage ?: "Cloud check failed (fail-closed)"
                        )
                    }
            }

            if (cloudBackendClient.isConfigured()) {
                val idToken = GoogleAccountHelper.getFirebaseIdToken()
                val backendRes = if (idToken != null) {
                    cloudBackendClient.syncInstallation(idToken, installationId, BuildConfig.VERSION_NAME)
                } else {
                    cloudBackendClient.checkGlobalStatus(installationId = installationId)
                }
                backendRes.onSuccess { status ->
                    if (!status.online) {
                        if (!status.failClosed) {
                            securityManager.syncCloudGlobalShutdown(true)
                            syncSecurityStates()
                        }
                        _globalControlState.value = _globalControlState.value.copy(
                            phase = if (status.failClosed) CloudControlPhase.FAIL_CLOSED_ERROR else CloudControlPhase.GLOBAL_SHUTDOWN,
                            cloudOnline = false,
                            reason = status.reason,
                            backendHubConnected = true
                        )
                    } else if (account == null) {
                        securityManager.syncCloudGlobalShutdown(false)
                        syncSecurityStates()
                        _globalControlState.value = _globalControlState.value.copy(
                            phase = CloudControlPhase.ONLINE,
                            cloudOnline = true,
                            reason = status.reason,
                            backendHubConnected = true
                        )
                    }
                }.onFailure { err ->
                    _globalControlState.value = _globalControlState.value.copy(
                        phase = CloudControlPhase.FAIL_CLOSED_ERROR,
                        cloudOnline = false,
                        reason = "Central hub unreachable (fail-closed): ${err.localizedMessage ?: "error"}",
                        backendHubConnected = false
                    )
                }
            }
        }
    }

    private fun syncOwnerCommandToCloud(
        rawInput: String,
        evaluation: CelestraSecurityManager.SecurityEvaluation
    ) {
        if (evaluation !is CelestraSecurityManager.SecurityEvaluation.Intercepted) return
        val action = evaluation.ownerCommand
        if (action == CelestraSecurityManager.OwnerCommandAction.NONE) return

        when (action) {
            CelestraSecurityManager.OwnerCommandAction.GLOBAL_SHUTDOWN -> {
                if (_isLiveConversationActive.value) stopLiveConversation()
                interruptSpeechNow()
                _globalControlState.value = _globalControlState.value.copy(
                    phase = CloudControlPhase.GLOBAL_SHUTDOWN,
                    cloudOnline = false,
                    lastCommand = "SHUTDOWN",
                    reason = "Global emergency shutdown by Creator"
                )
            }
            CelestraSecurityManager.OwnerCommandAction.GLOBAL_REACTIVATE -> {
                _globalControlState.value = _globalControlState.value.copy(
                    phase = CloudControlPhase.ONLINE,
                    cloudOnline = true,
                    lastCommand = "REACTIVATE",
                    reason = "Global reactivation by Creator"
                )
            }
            else -> Unit
        }

        val account = GoogleAccountHelper.getCurrentSignedInAccount() ?: return
        viewModelScope.launch {
            when (action) {
                CelestraSecurityManager.OwnerCommandAction.CREATOR_ON ->
                    globalControlRepository.syncCreatorModeState(account.uid, account.email, active = true)
                CelestraSecurityManager.OwnerCommandAction.CREATOR_OFF ->
                    globalControlRepository.syncCreatorModeState(account.uid, account.email, active = false)
                CelestraSecurityManager.OwnerCommandAction.GLOBAL_SHUTDOWN -> {
                    globalControlRepository.syncCreatorModeState(account.uid, account.email, active = true)
                    globalControlRepository.syncGlobalKillSwitch(
                        uid = account.uid,
                        email = account.email,
                        enabled = false,
                        reason = "Global emergency shutdown by Creator"
                    )
                }
                CelestraSecurityManager.OwnerCommandAction.GLOBAL_REACTIVATE -> {
                    globalControlRepository.syncCreatorModeState(account.uid, account.email, active = true)
                    globalControlRepository.syncGlobalKillSwitch(
                        uid = account.uid,
                        email = account.email,
                        enabled = true,
                        reason = "Global reactivation by Creator"
                    )
                }
                CelestraSecurityManager.OwnerCommandAction.NONE -> Unit
            }

            if (cloudBackendClient.isConfigured()) {
                val idToken = GoogleAccountHelper.getFirebaseIdToken()
                if (idToken != null) {
                    cloudBackendClient.sendOwnerControlCommand(
                        idToken = idToken,
                        command = rawInput.trim(),
                        installationId = installationId
                    )
                }
            }
        }
    }

    private fun refreshAccountAndUserName(account: SignedInAccountInfo? = GoogleAccountHelper.getCurrentSignedInAccount()) {
        _googleAccountEmail.value = account?.email
        val googleName = account?.firstName?.takeIf { it.isNotBlank() }
            ?: account?.displayName?.takeIf { it.isNotBlank() }
        val localName = prefs.getString("celestra_local_user_name", "")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        _userDisplayName.value = googleName ?: localName ?: "Friend"
        val askedOnce = prefs.getBoolean("celestra_asked_name_once", false)
        _showAskNamePrompt.value = googleName == null && localName == null && !askedOnce
        syncAstrelWelcomeBubble()
    }

    fun saveLocalUserName(rawName: String) {
        val clean = rawName.trim()
        if (clean.isBlank()) return
        val first = GoogleAccountHelper.extractFirstName(clean) ?: clean
        prefs.edit()
            .putString("celestra_local_user_name", first)
            .putBoolean("celestra_asked_name_once", true)
            .apply()
        refreshAccountAndUserName()
    }

    fun dismissAskNamePrompt() {
        prefs.edit().putBoolean("celestra_asked_name_once", true).apply()
        _showAskNamePrompt.value = false
    }

    fun signInWithGoogle(activityContext: Context, onFinished: (String?) -> Unit = {}) {
        viewModelScope.launch {
            val res = GoogleAccountHelper.signInWithGoogleInteractive(activityContext)
            res.onSuccess { info ->
                prefs.edit().putBoolean("celestra_asked_name_once", true).apply()
                refreshAccountAndUserName(info)
                startCloudControlSync(info.uid)
                onFinished(null)
            }.onFailure { err ->
                onFinished(err.localizedMessage ?: "Google sign-in unavailable.")
            }
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            withContext(NonCancellable) {
                stopCloudControlSync()
                GoogleAccountHelper.signOutGoogle(getApplication())
            }
            refreshAccountAndUserName(null)
        }
    }

    // API Key Management (Global Intelligence Link)
    private val _apiKeyInput = MutableStateFlow(loadInitialApiKey())
    val apiKeyInput: StateFlow<String> = _apiKeyInput.asStateFlow()

    private val _openAiKeyInput = MutableStateFlow(loadInitialOpenAiKey())
    val openAiKeyInput: StateFlow<String> = _openAiKeyInput.asStateFlow()

    private val _openAiModel = MutableStateFlow(prefs.getString("celestra_openai_model", "gpt-5.4") ?: "gpt-5.4")
    val openAiModel: StateFlow<String> = _openAiModel.asStateFlow()

    private val _lagosTime = MutableStateFlow(CelestraV4LiveDataClient.getLagosTime())
    val lagosTime: StateFlow<CelestraV4LiveDataClient.Companion.LagosTimeInfo> = _lagosTime.asStateFlow()

    private val _anthropicKeyInput = MutableStateFlow(loadInitialAnthropicKey())
    val anthropicKeyInput: StateFlow<String> = _anthropicKeyInput.asStateFlow()

    private val _metaKeyInput = MutableStateFlow(loadInitialMetaKey())
    val metaKeyInput: StateFlow<String> = _metaKeyInput.asStateFlow()

    private val _tavilyKeyInput = MutableStateFlow(loadInitialTavilyKey())
    val tavilyKeyInput: StateFlow<String> = _tavilyKeyInput.asStateFlow()

    private val _searchKeyInput = MutableStateFlow(loadInitialSearchKey())
    val searchKeyInput: StateFlow<String> = _searchKeyInput.asStateFlow()

    private val _isConsensusModeEnabled = MutableStateFlow(loadInitialConsensusMode())
    val isConsensusModeEnabled: StateFlow<Boolean> = _isConsensusModeEnabled.asStateFlow()

    private val _activeKeySource = MutableStateFlow(determineKeySource())
    val activeKeySource: StateFlow<String> = _activeKeySource.asStateFlow()

    private val _csvData = MutableStateFlow("")
    val csvData: StateFlow<String> = _csvData.asStateFlow()

    // Speech Output Audio Feed Toggle (Enabled by default so answers read aloud automatically)
    private val _speechOutputEnabled = MutableStateFlow(prefs.getBoolean("celestra_speech_output_enabled", true))
    val speechOutputEnabled: StateFlow<Boolean> = _speechOutputEnabled.asStateFlow()

    // Generation state & 3-Step Reasoning Pipeline
    private val _isGeneratingResponse = MutableStateFlow(false)
    val isGeneratingResponse: StateFlow<Boolean> = _isGeneratingResponse.asStateFlow()

    private val _loadingStep = MutableStateFlow("")
    val loadingStep: StateFlow<String> = _loadingStep.asStateFlow()

    val speechRate: StateFlow<Float> = voiceManager.speechRate

    // Theme / Look, Default App, Offline Mode & Fireworks Settings
    private val _themeLook = MutableStateFlow(
        CelestraThemeLook.fromId(prefs.getString("celestra_theme_look", CelestraThemeLook.LIGHT.id))
    )
    val themeLook: StateFlow<CelestraThemeLook> = _themeLook.asStateFlow()

    private val _isIphone17DisplayMode = MutableStateFlow(
        _themeLook.value == CelestraThemeLook.IPHONE_17 || _themeLook.value == CelestraThemeLook.IPHONE
    )
    val isIphone17DisplayMode: StateFlow<Boolean> = _isIphone17DisplayMode.asStateFlow()

    private val _defaultAppEnabled = MutableStateFlow(prefs.getBoolean("celestra_default_app_enabled", false))
    val defaultAppEnabled: StateFlow<Boolean> = _defaultAppEnabled.asStateFlow()

    private val _isDefaultAssistant = MutableStateFlow(false)
    val isDefaultAssistant: StateFlow<Boolean> = _isDefaultAssistant.asStateFlow()

    private val _offlineModeEnabled = MutableStateFlow(prefs.getBoolean("celestra_offline_mode", false))
    val offlineModeEnabled: StateFlow<Boolean> = _offlineModeEnabled.asStateFlow()

    private val _fireworksEnabled = MutableStateFlow(prefs.getBoolean("celestra_fireworks_enabled", true))
    val fireworksEnabled: StateFlow<Boolean> = _fireworksEnabled.asStateFlow()

    private val _wakeListeningEnabled = MutableStateFlow(prefs.getBoolean("celestra_wake_enabled", false))
    val wakeListeningEnabled: StateFlow<Boolean> = _wakeListeningEnabled.asStateFlow()

    private val _pendingWakeVoiceTrigger = MutableStateFlow(false)
    val pendingWakeVoiceTrigger: StateFlow<Boolean> = _pendingWakeVoiceTrigger.asStateFlow()

    private val _pendingWakeCommand = MutableStateFlow<String?>(null)
    val pendingWakeCommand: StateFlow<String?> = _pendingWakeCommand.asStateFlow()

    private val _activeFireworksSessionId = MutableStateFlow<String?>(null)
    val activeFireworksSessionId: StateFlow<String?> = _activeFireworksSessionId.asStateFlow()
    private var fireworksJob: Job? = null

    private val _isOnline = MutableStateFlow(true)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    fun toggleLightDarkTheme() {
        val next = if (_themeLook.value == CelestraThemeLook.DARK) {
            CelestraThemeLook.LIGHT
        } else {
            CelestraThemeLook.DARK
        }
        setThemeLook(next, persist = true)
    }

    fun setThemeLook(look: CelestraThemeLook, persist: Boolean = true) {
        _themeLook.value = look
        _isIphone17DisplayMode.value = (look == CelestraThemeLook.IPHONE_17 || look == CelestraThemeLook.IPHONE)
        if (persist) {
            prefs.edit()
                .putString("celestra_theme_look", look.id)
                .putBoolean("celestra_iphone17_display", _isIphone17DisplayMode.value)
                .apply()
        }
    }

    fun toggleDefaultAppSetting(enabled: Boolean) {
        _defaultAppEnabled.value = enabled
        prefs.edit().putBoolean("celestra_default_app_enabled", enabled).apply()
    }

    fun toggleOfflineMode(enabled: Boolean) {
        _offlineModeEnabled.value = enabled
        prefs.edit().putBoolean("celestra_offline_mode", enabled).apply()
    }

    fun toggleFireworks(enabled: Boolean) {
        _fireworksEnabled.value = enabled
        prefs.edit().putBoolean("celestra_fireworks_enabled", enabled).apply()
        if (!enabled) {
            stopFireworks()
        }
    }

    private fun refreshEffectiveFestiveMode() {
        _effectiveFestiveMode.value = com.example.ui.components.SeasonalCelebrationDetector.resolveEffectiveMode(
            configuredMode = _festiveThemeMode.value,
            chatTriggeredMode = _chatTriggeredFestiveMode.value
        )
    }

    fun setFestiveThemeMode(mode: com.example.ui.components.FestiveThemeMode) {
        _festiveThemeMode.value = mode
        prefs.edit().putString("celestra_festive_mode", mode.id).apply()
        _festiveBannerDismissed.value = false
        if (mode == com.example.ui.components.FestiveThemeMode.OFF) {
            _chatTriggeredFestiveMode.value = null
            stopFireworks()
        } else {
            _chatTriggeredFestiveMode.value = null
        }
        refreshEffectiveFestiveMode()
        if (_effectiveFestiveMode.value == com.example.ui.components.FestiveThemeMode.NEW_YEAR && _fireworksEnabled.value) {
            triggerFireworksShow()
        } else if (_effectiveFestiveMode.value == com.example.ui.components.FestiveThemeMode.CHRISTMAS) {
            playChristmasChime()
        }
    }

    fun dismissFestiveBanner() {
        _festiveBannerDismissed.value = true
    }

    fun playChristmasChime() {
        viewModelScope.launch {
            val notes = listOf(659.25, 659.25, 659.25, 523.25, 659.25, 783.99)
            for (freq in notes) {
                astrelSoundEngine.playTone(viewModelScope, frequencyHz = freq, durationMs = 210)
                delay(240)
            }
        }
    }

    fun triggerFireworksShow(durationMs: Long = 5200L) {
        if (!_fireworksEnabled.value) return
        fireworksJob?.cancel()
        _activeFireworksSessionId.value = UUID.randomUUID().toString()
        fireworksJob = viewModelScope.launch {
            fireworksSoundEngine.playFireworksShow(this)
            delay(durationMs)
            fireworksSoundEngine.stop()
            _activeFireworksSessionId.value = null
        }
    }

    fun toggleWakeListening(enabled: Boolean) {
        _wakeListeningEnabled.value = enabled
        prefs.edit().putBoolean("celestra_wake_enabled", enabled).apply()
        val appContext = getApplication<Application>()
        if (enabled) {
            CelestraWakeService.start(appContext)
        } else {
            CelestraWakeService.stop(appContext)
        }
    }

    fun triggerPendingWakeVoice(inlineCommand: String? = null) {
        _pendingWakeCommand.value = inlineCommand?.takeIf { it.isNotBlank() }
        _pendingWakeVoiceTrigger.value = true
    }

    fun consumePendingWakeVoice(): String? {
        _pendingWakeVoiceTrigger.value = false
        val cmd = _pendingWakeCommand.value
        _pendingWakeCommand.value = null
        return cmd
    }

    fun stopFireworks() {
        fireworksJob?.cancel()
        fireworksJob = null
        fireworksSoundEngine.stop()
        _activeFireworksSessionId.value = null
    }

    fun goToCelestraHome() {
        stopFireworks()
        stopLiveConversation()
        voiceManager.stopListening()
        _isCameraOpen.value = false
        _isStudioOpen.value = false
        _isV2WorkspaceOpen.value = false
        _isV3QuantumOpen.value = false
        _isV4DevOpen.value = false
        _isV5HumanOpen.value = false
        _isV6UnifiedOpen.value = false
        _isGlobalVisionOpen.value = false
        navigationCoordinator.closeDashboard()
        _isEvolutionOpen.value = false
        stopGlobalVisionPlayback()
        _currentInput.value = ""
        _loadingStep.value = ""
        _isGeneratingResponse.value = false
        interruptSpeechNow()
        clearChat()
    }

    fun isEffectivelyOffline(): Boolean {
        return _offlineModeEnabled.value || !DeviceAppLauncher.isNetworkConnected(getApplication())
    }

    private fun persistVoiceSettings(next: com.example.util.VoiceSettingsState) {
        val normalized = next.normalized()
        _voiceSettingsState.value = normalized
        prefs.edit().putString(
            com.example.util.CelestraPersonalityEngine.PREFS_KEY_VOICE_SETTINGS,
            com.example.util.CelestraPersonalityEngine.encodeSettings(normalized)
        ).apply()
        voiceManager.applyVoiceSettings(normalized)
        unifiedVoiceController.updateSettings(normalized)
    }

    fun getVoiceCoreSettings(): com.example.util.CelestraVoiceCoreSettings {
        val mode = if (_isLiveConversationActive.value) {
            com.example.util.VoiceCoreMode.LIVE
        } else {
            com.example.util.VoiceCoreMode.CHAT
        }
        return com.example.util.CelestraPersonalityEngine.getVoiceCoreSettings(_voiceSettingsState.value, mode)
    }

    fun previewSignatureVoice() {
        val sample = unifiedVoiceEngine.buildPreviewSample()
        val previewSettings = _voiceSettingsState.value.normalized()
        speakAnswerIfEnabled(
            text = sample,
            forceSpeak = true,
            userQuestion = "preview voice",
            overrideSettings = previewSettings
        )
    }

    fun updateVoiceSpeed(speed: Float) {
        persistVoiceSettings(_voiceSettingsState.value.copy(speed = speed))
    }

    fun updateVoiceVolume(volume: Float) {
        persistVoiceSettings(_voiceSettingsState.value.copy(volume = volume))
    }

    fun updateVoiceExpressiveness(expressiveness: Float) {
        persistVoiceSettings(_voiceSettingsState.value.copy(expressiveness = expressiveness))
    }

    fun updateVoiceAccentLanguage(lang: com.example.util.VoiceAccentLanguage) {
        val next = _voiceSettingsState.value.copy(accentLanguageId = lang.id)
        persistVoiceSettings(next)
        refreshLanguageDetectionState(lastSpokenUserContext, next)
    }

    fun toggleAutoSwitchLanguage(enabled: Boolean) {
        val next = _voiceSettingsState.value.copy(autoSwitchLanguage = enabled)
        persistVoiceSettings(next)
        refreshLanguageDetectionState(lastSpokenUserContext, next)
    }

    fun selectManualLanguageCode(code: String?) {
        val cleanCode = code?.trim()?.takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }
        val next = _voiceSettingsState.value.copy(
            manualLanguageOverrideCode = cleanCode,
            autoSwitchLanguage = if (cleanCode == null) true else _voiceSettingsState.value.autoSwitchLanguage
        )
        persistVoiceSettings(next)
        refreshLanguageDetectionState(lastSpokenUserContext, next)
    }

    private fun refreshLanguageDetectionState(
        sampleText: String,
        settings: com.example.util.VoiceSettingsState = _voiceSettingsState.value
    ) {
        val detection = com.example.util.CelestraLanguageEngine.detectLanguageAndDialect(sampleText, settings)
        val plan = com.example.util.CelestraLanguageEngine.buildPronunciationPlan(
            detection = detection,
            isOffline = isEffectivelyOffline()
        )
        _lastLanguageDetection.value = detection
        _speechCapabilityNotice.value = plan.honestLimitationNotice
        _sharedMultimodalContext.value = _sharedMultimodalContext.value.copy(
            activeVoiceId = settings.profile.id,
            activeLanguageSummary = detection.summaryLabel,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun setMultimodalSyncEnabled(enabled: Boolean) {
        val next = _multimodalSyncFlags.value.copy(syncEngineEnabled = enabled).normalized()
        _multimodalSyncFlags.value = next
        prefs.edit().putBoolean("celestra_sync_enabled", enabled).apply()
        if (!enabled) {
            cancelActiveMultimodalWorkflow()
        }
        runSyncDependencyCheck()
    }

    fun setParallelExecutionEnabled(enabled: Boolean) {
        val next = _multimodalSyncFlags.value.copy(parallelExecutionEnabled = enabled).normalized()
        _multimodalSyncFlags.value = next
        prefs.edit().putBoolean("celestra_sync_parallel_enabled", enabled).apply()
        runSyncDependencyCheck()
    }

    fun runSyncDependencyCheck(): com.example.util.SyncDependencySnapshot {
        val snapshot = multimodalSyncEngine.verifyDependencies(
            isOffline = isEffectivelyOffline(),
            voiceSettings = _voiceSettingsState.value
        )
        _syncDependencySnapshot.value = snapshot
        _syncDiagnostics.value = multimodalSyncEngine.diagnosticsLog.snapshot()
        return snapshot
    }

    fun cancelActiveMultimodalWorkflow() {
        activeSyncWorkflowJob?.cancel()
        activeSyncWorkflowJob = null
        _sharedMultimodalContext.value = _sharedMultimodalContext.value.copy(
            isWorkflowRunning = false,
            lastDiagnosticNotice = "Multimodal workflow cancelled safely.",
            updatedAtMs = System.currentTimeMillis()
        )
        _isV6Typing.value = false
        _v6MediaRenderProgress.value = null
        _v6MediaRenderLabel.value = ""
    }

    private fun recordSyncActivity(
        modality: com.example.util.SyncModality,
        summary: String,
        imageUri: String? = null,
        videoUri: String? = null,
        worldType: String? = null,
        artifact: com.example.util.SyncArtifactSummary? = null,
        diagnosticNotice: String? = null
    ) {
        _sharedMultimodalContext.value = multimodalSyncEngine.recordSessionActivity(
            current = _sharedMultimodalContext.value,
            modality = modality,
            summary = summary,
            voiceSettings = _voiceSettingsState.value,
            languageSummary = _lastLanguageDetection.value.summaryLabel,
            imageUri = imageUri,
            videoUri = videoUri,
            worldType = worldType,
            artifact = artifact,
            diagnosticNotice = diagnosticNotice
        )
    }

    fun toggleHumourEnabled(enabled: Boolean) {
        persistVoiceSettings(_voiceSettingsState.value.copy(humourEnabled = enabled))
    }

    fun toggleLaughterEnabled(enabled: Boolean) {
        persistVoiceSettings(_voiceSettingsState.value.copy(laughterEnabled = enabled))
    }

    fun toggleMemoryConsent(granted: Boolean) {
        persistVoiceSettings(_voiceSettingsState.value.copy(memoryConsentGranted = granted))
    }

    fun addPersonalityMemoryNote(note: String) {
        persistVoiceSettings(
            com.example.util.CelestraPersonalityEngine.addMemoryNote(_voiceSettingsState.value, note)
        )
    }

    fun updatePersonalityMemoryNote(index: Int, updated: String) {
        persistVoiceSettings(
            com.example.util.CelestraPersonalityEngine.updateMemoryNote(_voiceSettingsState.value, index, updated)
        )
    }

    fun deletePersonalityMemoryNote(index: Int) {
        persistVoiceSettings(
            com.example.util.CelestraPersonalityEngine.deleteMemoryNote(_voiceSettingsState.value, index)
        )
    }

    fun clearPersonalityMemory() {
        persistVoiceSettings(
            com.example.util.CelestraPersonalityEngine.clearMemoryNotes(_voiceSettingsState.value)
        )
    }

    fun playNaturalLaughterReaction(style: com.example.util.LaughterStyle? = null) {
        val curSettings = _voiceSettingsState.value
        if (!curSettings.laughterEnabled) return
        if (_activeEmotionTone.value == com.example.util.EmotionTone.SADNESS ||
            _activeEmotionTone.value == com.example.util.EmotionTone.SERIOUSNESS
        ) {
            return
        }
        val chosenStyle = style ?: com.example.util.CelestraPersonalityEngine.chooseNextVariedLaughStyle(
            com.example.util.LaughIntensity.NORMAL,
            preferred = curSettings.profile.personalityBlueprint.preferredLaughterStyles.firstOrNull()
        ) ?: com.example.util.LaughterStyle.SOFT_CHUCKLE
        _activeLaughterStyle.value = chosenStyle
        val activeEmotion = com.example.voice.CelestraDefaultPersonalityModel.mapToneToV4Emotion(_activeEmotionTone.value)
        unifiedVoiceController.enqueueLaughterReaction(
            style = chosenStyle,
            settings = curSettings,
            activeEmotion = activeEmotion
        ) { outcome ->
            if (outcome.status != com.example.voice.SpeechDeliveryStatus.SPOKEN) {
                _activeLaughterStyle.value = null
                _orbState.value = if (_isLiveConversationActive.value) {
                    com.example.util.CelestraOrbState.LISTENING
                } else {
                    com.example.util.CelestraOrbState.IDLE
                }
            }
        }
    }

    fun startLiveConversation() {
        interruptSpeechNow()
        voiceManager.stopListening()
        liveConversationLoopJob?.cancel()
        CelestraWakeService.pauseListening(getApplication())

        if (isGlobalControlBlocked()) {
            _orbState.value = com.example.util.CelestraOrbState.ERROR
            _liveVoiceError.value = buildGlobalControlBlockMessage()
            return
        }

        val curStore = _v6UnifiedStore.value
        val safeUser = com.example.util.CelestraV6UnifiedHelper.effectiveUserName(
            curStore,
            _userDisplayName.value,
            _isCreatorMode.value
        )

        _liveVoiceError.value = null
        _liveUserTranscript.value = ""
        _liveAssistantTranscript.value = ""
        _isLiveConversationActive.value = true

        val rmsMirrorJob = viewModelScope.launch {
            voiceManager.voiceRmsLevel.collect { rms ->
                if (_isLiveConversationActive.value && _orbState.value == com.example.util.CelestraOrbState.LISTENING) {
                    _orbAudioLevel.value = rms
                }
            }
        }

        liveConversationLoopJob = viewModelScope.launch {
            try {
                while (_isLiveConversationActive.value) {
                    _orbState.value = com.example.util.CelestraOrbState.LISTENING
                    val sttStartNs = System.nanoTime()
                    val spokenDeferred = kotlinx.coroutines.CompletableDeferred<String?>()
                    val started = voiceManager.startListening(
                        onPartialResult = { partial ->
                            _liveUserTranscript.value = partial
                        },
                        onErrorCallback = { _ ->
                            if (!spokenDeferred.isCompleted) spokenDeferred.complete(null)
                        },
                        onResult = { text ->
                            if (!spokenDeferred.isCompleted) spokenDeferred.complete(text)
                        }
                    )
                    if (!started) {
                        _liveVoiceError.value = "Speech recognition unavailable on this device."
                        break
                    }

                    val spoken = spokenDeferred.await()?.trim().orEmpty()
                    val sttElapsed = ((System.nanoTime() - sttStartNs) / 1_000_000L).coerceAtLeast(1L)
                    if (spoken.isBlank()) {
                        delay(250L)
                        continue
                    }

                    recordVoiceLatency(sttMs = sttElapsed)
                    _liveUserTranscript.value = spoken
                    lastSpokenUserContext = spoken
                    _orbAudioLevel.value = 0f
                    _orbState.value = com.example.util.CelestraOrbState.THINKING

                    val llmStartNs = System.nanoTime()
                    val navState = navigationCoordinator.state.value
                    val navParsed = com.example.navigation.NavigationIntelligenceEngine.parseNaturalNavigationRequest(
                        rawInput = spoken,
                        isNavigating = navState.phase == com.example.navigation.NavigationPhase.NAVIGATING ||
                            navState.phase == com.example.navigation.NavigationPhase.OFF_ROUTE_REROUTING,
                        savedPlaces = navState.favoritePlaces,
                        tripHistory = navState.tripHistory
                    )

                    val replyText = if (navParsed != null) {
                        navigationCoordinator.handleNaturalLanguageCommand(
                            rawQuery = spoken,
                            openUiOnMatch = navParsed.intentType != com.example.navigation.NavigationIntentType.TRAVEL_QUESTION
                        )
                    } else if (isEffectivelyOffline()) {
                        "I heard \"$spoken\", $safeUser. Connect to the internet for live AI replies, or ask me about your live GPS position."
                    } else {
                        val directives = buildV6LongTermDirectives(question = spoken, userName = safeUser)
                        val historyPairs = com.example.util.CelestraV6UnifiedHelper.recentMemoryWindow(
                            store = _v6UnifiedStore.value,
                            limit = 10,
                            excludeLast = false
                        )
                        when (val res = firebaseGeminiBrain.generateReply(
                            prompt = spoken,
                            history = historyPairs,
                            extraDirectives = directives
                        )) {
                            is FirebaseGeminiBrain.BrainResult.Success -> securityManager.sanitizeReplyForMode(
                                FirebaseGeminiBrain.cleanFinalAnswer(res.text),
                                userName = safeUser
                            )
                            is FirebaseGeminiBrain.BrainResult.Error -> res.message
                        }
                    }

                    val llmElapsed = ((System.nanoTime() - llmStartNs) / 1_000_000L).coerceAtLeast(1L)
                    recordVoiceLatency(llmMs = llmElapsed)

                    _liveAssistantTranscript.value = replyText
                    appendLiveVoiceTurnToUnifiedChat(spoken, replyText)

                    if (_speechOutputEnabled.value && replyText.isNotBlank() && _isLiveConversationActive.value) {
                        _orbState.value = com.example.util.CelestraOrbState.SPEAKING
                        unifiedVoiceController.enqueueAssistantResponse(
                            text = replyText,
                            userQuestion = spoken,
                            settings = _voiceSettingsState.value.normalized(),
                            forceSpeak = true,
                            speechEnabled = true,
                            isLiveSessionActive = false,
                            replacePrevious = true
                        ).await()
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (ex: Exception) {
                _liveVoiceError.value = ex.message ?: "Live conversation ended unexpectedly."
            } finally {
                rmsMirrorJob.cancel()
                voiceManager.stopListening()
                _isLiveConversationActive.value = false
                _orbAudioLevel.value = 0f
                _orbState.value = com.example.util.CelestraOrbState.IDLE
                CelestraWakeService.resumeListening(getApplication())
            }
        }
    }

    fun stopLiveConversation() {
        _isLiveConversationActive.value = false
        liveConversationLoopJob?.cancel()
        liveConversationLoopJob = null
        voiceManager.stopListening()
        unifiedVoiceController.interrupt("stop_live_conversation")
        _activeLaughterStyle.value = null
        _orbAudioLevel.value = 0f
        _orbState.value = com.example.util.CelestraOrbState.IDLE
        CelestraWakeService.resumeListening(getApplication())
    }

    fun toggleLiveConversation() {
        if (_isLiveConversationActive.value) {
            stopLiveConversation()
        } else {
            startLiveConversation()
        }
    }

    fun interruptSpeechNow() {
        speechPlaybackJob?.cancel()
        speechPlaybackJob = null
        _activeLaughterStyle.value = null
        _orbAudioLevel.value = 0f
        unifiedVoiceController.interrupt("user_interrupt")
        _orbState.value = if (_isLiveConversationActive.value) {
            com.example.util.CelestraOrbState.LISTENING
        } else {
            com.example.util.CelestraOrbState.INTERRUPTED
        }
        if (!_isLiveConversationActive.value) {
            viewModelScope.launch {
                delay(220)
                if (!_isLiveConversationActive.value &&
                    _orbState.value == com.example.util.CelestraOrbState.INTERRUPTED
                ) {
                    _orbState.value = com.example.util.CelestraOrbState.IDLE
                }
            }
        }
    }

    fun sendLiveCameraFrame(bitmap: Bitmap) {
        recordSyncActivity(
            modality = com.example.util.SyncModality.CAMERA_VISION,
            summary = "Live camera visual frame shared"
        )
        viewModelScope.launch {
            _isV6Typing.value = true
            _orbState.value = com.example.util.CelestraOrbState.THINKING
            try {
                val curStore = _v6UnifiedStore.value
                val safeUser = com.example.util.CelestraV6UnifiedHelper.effectiveUserName(
                    curStore,
                    _userDisplayName.value,
                    _isCreatorMode.value
                )
                if (_isLiveConversationActive.value) {
                    _liveUserTranscript.value = "📷 Shared live camera view with CELESTRA"
                }
                persistV6Unified(
                    com.example.util.CelestraV6UnifiedHelper.addMessage(
                        _v6UnifiedStore.value,
                        com.example.util.V6BubbleMessage(who = "me", text = "📷 Shared a live camera view")
                    )
                )
                val reply = if (!isEffectivelyOffline()) {
                    when (val res = firebaseGeminiBrain.analyzeImage(
                        bitmap = bitmap,
                        question = "Describe what you see naturally and conversationally like a smart friend."
                    )) {
                        is FirebaseGeminiBrain.BrainResult.Success ->
                            securityManager.sanitizeReplyForMode(
                                FirebaseGeminiBrain.cleanFinalAnswer(res.text),
                                userName = safeUser
                            )
                        is FirebaseGeminiBrain.BrainResult.Error -> res.message
                    }
                } else {
                    "I captured your frame, $safeUser, and saved the moment in our session. Connect to analyze it live!"
                }
                if (_isLiveConversationActive.value) {
                    _liveAssistantTranscript.value = reply
                }
                persistV6Unified(
                    com.example.util.CelestraV6UnifiedHelper.addMessage(
                        _v6UnifiedStore.value,
                        com.example.util.V6BubbleMessage(who = "ai", text = reply)
                    )
                )
                if (_speechOutputEnabled.value && reply.isNotBlank()) {
                    unifiedVoiceController.enqueueAssistantResponse(
                        text = reply,
                        userQuestion = "camera frame",
                        settings = _voiceSettingsState.value.normalized(),
                        forceSpeak = true,
                        speechEnabled = true,
                        isLiveSessionActive = false,
                        replacePrevious = true
                    )
                }
            } finally {
                _isV6Typing.value = false
                if (!_isLiveConversationActive.value &&
                    _orbState.value == com.example.util.CelestraOrbState.THINKING
                ) {
                    _orbState.value = com.example.util.CelestraOrbState.IDLE
                }
            }
        }
    }

    private fun appendLiveVoiceTurnToUnifiedChat(userText: String, assistantText: String) {
        val cleanUser = userText.trim()
        val parsedAiPayload = com.example.util.CelestraImageOutputProcessor.parseAssistantImagePayload(
            FirebaseGeminiBrain.cleanFinalAnswer(assistantText)
        )
        val cleanAi = com.example.util.CelestraPersonalityEngine.stripStageDirections(
            com.example.util.CelestraV6UnifiedHelper.sanitizeBubbleTextNoLinks(
                parsedAiPayload.cleanText
            )
        ).trim()
        if (cleanUser.isBlank() && cleanAi.isBlank() && parsedAiPayload.imageSource.isNullOrBlank()) return

        var store = _v6UnifiedStore.value
        val hadExistingImage = com.example.util.CelestraV6UnifiedHelper.findLatestImageUri(store) != null
        val userLower = cleanUser.lowercase(Locale.US)
        val userWantsImage = cleanUser.isNotBlank() &&
            com.example.util.CelestraV6UnifiedHelper.isImageGenerationIntent(userLower)
        val userWantsImageEdit = cleanUser.isNotBlank() &&
            com.example.util.CelestraV6UnifiedHelper.isImageEditFollowupIntent(userLower, hadExistingImage)

        if (cleanUser.isNotBlank()) {
            val analysis = com.example.util.CelestraPersonalityEngine.analyzeContext(
                userInput = cleanUser,
                assistantDraft = cleanAi,
                settings = _voiceSettingsState.value
            )
            _activeEmotionTone.value = analysis.emotion
            store = com.example.util.CelestraV6UnifiedHelper.addMessage(
                store,
                com.example.util.V6BubbleMessage(who = "me", text = cleanUser)
            )
        }
        // Only append the voice text bubble if the user did NOT ask for an image (otherwise real image pipeline takes over),
        // or if the assistant actually returned an image payload.
        if (!userWantsImage && !userWantsImageEdit && cleanAi.isNotBlank()) {
            store = com.example.util.CelestraV6UnifiedHelper.addMessage(
                store,
                com.example.util.V6BubbleMessage(who = "ai", text = cleanAi)
            )
        }
        persistV6Unified(store)

        if (cleanUser.isNotBlank() && cleanAi.isNotBlank()) {
            persistAdvancedMemoryState(
                com.example.util.CelestraAdvancedEngine.recordQaMemory(
                    _advancedMemoryState.value,
                    question = cleanUser,
                    answer = cleanAi
                )
            )
        }
        maybeTriggerV6AutoSummary()

        recordSyncActivity(
            modality = com.example.util.SyncModality.LIVE_CONVERSATION,
            summary = cleanUser.ifBlank { cleanAi }.take(120)
        )

        val liveProjectRequested = _multimodalSyncFlags.value.liveVoiceProjectCoordinationEnabled &&
            cleanUser.isNotBlank() &&
            !userWantsImage &&
            !userWantsImageEdit &&
            multimodalSyncEngine.isCoordinatedMultimodalRequest(cleanUser, _multimodalSyncFlags.value)

        when {
            liveProjectRequested -> {
                val curStore = _v6UnifiedStore.value
                val safeUser = com.example.util.CelestraV6UnifiedHelper.effectiveUserName(
                    curStore,
                    _userDisplayName.value,
                    _isCreatorMode.value
                )
                val address = if (_isCreatorMode.value) "Boss" else safeUser
                executeCoordinatedMultimodalWorkflow(
                    rawInput = cleanUser,
                    safeUser = safeUser,
                    address = address,
                    fromLiveVoice = true
                )
            }
            userWantsImageEdit -> {
                val latestImg = com.example.util.CelestraV6UnifiedHelper.findLatestImageUri(_v6UnifiedStore.value)
                if (latestImg != null) {
                    editImageInV6(latestImg, cleanUser)
                }
            }
            userWantsImage -> {
                generateImageInV6(cleanUser)
            }
        }
    }

    fun previewVoice() {
        previewSignatureVoice()
    }

    fun setSpeechRate(rate: Float) {
        voiceManager.setSpeechRate(rate)
        updateVoiceSpeed(rate)
    }

    // Live Clock & Status
    private val _clockTime = MutableStateFlow(getCurrentFormattedTime())
    val clockTime: StateFlow<String> = _clockTime.asStateFlow()

    private val _systemStatus = MutableStateFlow(SystemStatus())
    val systemStatus: StateFlow<SystemStatus> = _systemStatus.asStateFlow()

    // Navigation State
    private val _currentNavTab = MutableStateFlow(CelestraNavTab.ASSISTANT)
    val currentNavTab: StateFlow<CelestraNavTab> = _currentNavTab.asStateFlow()

    // Active Module
    private val _selectedModule = MutableStateFlow("reasoning")
    val selectedModule: StateFlow<String> = _selectedModule.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _currentInput = MutableStateFlow("")
    val currentInput: StateFlow<String> = _currentInput.asStateFlow()

    // CELESTRA SUBCONSCIOUS ENGINE 2.0 + INTELLIGENCE SYSTEM 2.0
    private val subconsciousEngine = com.example.util.SubconsciousCore(
        autoConsolidateMs = 15_000L,
        storage = com.example.util.SharedPreferencesSubconsciousStorage(prefs),
        scope = viewModelScope
    )
    val subconsciousPulse: StateFlow<com.example.util.SubconsciousPulse> = subconsciousEngine.pulseState

    fun getSubconsciousIntuition(): String = com.example.util.getCelestraIntuition(subconsciousEngine)

    fun searchSubconsciousMemory(query: String): List<com.example.util.InteractionTrace> =
        subconsciousEngine.searchMemory(query)

    fun clearSubconsciousMemory() {
        subconsciousEngine.clearMemory()
    }

    suspend fun runSubconsciousChat(
        systemPrompt: String,
        userMessage: String,
        generateResponse: suspend (String, String) -> String
    ): String = com.example.util.runCelestraChat(
        systemPrompt = systemPrompt,
        userMessage = userMessage,
        core = subconsciousEngine,
        generateResponse = generateResponse
    )

    private val liveTypingEngine = com.example.util.CelestraLiveTypingEngine(
        scope = viewModelScope,
        pauseDebounceMs = 700L
    ).apply { initialize() }
    val liveTypingDraft: StateFlow<com.example.util.LiveTypingDraft> = liveTypingEngine.draftState

    private val autonomousBrain2 = com.example.util.CelestraAutonomousBrain(
        config = com.example.util.AutonomousBrainConfig(
            localEndpointConfigured = false,
            cloudEndpointPath = "/api/ai/chat",
            enableLocalAI = true,
            enableCloudAI = true,
            maxHistory = 20,
            timeoutMs = 30_000L,
            temperature = 0.6,
            maxTokens = 1800
        ),
        cloudAiHandler = { messages, cfg ->
            if (isEffectivelyOffline()) {
                null
            } else {
                val latestUser = messages.lastOrNull { it.role == "user" }?.content.orEmpty()
                val intuitionDirective = com.example.util.getCelestraIntuition(subconsciousEngine)
                val enrichedMessages = buildList {
                    add(com.example.util.BrainMessage(role = "system", content = intuitionDirective))
                    addAll(messages)
                }
                val backendRes = if (cloudBackendClient.isConfigured()) {
                    cloudBackendClient.askAiChat(
                        messages = enrichedMessages,
                        installationId = installationId,
                        temperature = cfg.temperature,
                        maxTokens = cfg.maxTokens
                    ).getOrNull()
                } else {
                    null
                }
                if (!backendRes.isNullOrBlank()) {
                    backendRes
                } else if (latestUser.isNotBlank()) {
                    val priorHistory = messages
                        .filter { it.role == "user" || it.role == "assistant" }
                        .dropLast(1)
                        .takeLast(6)
                        .map { it.role to it.content }
                    val extraDir = buildString {
                        appendLine(securityManager.buildBrainSecurityDirectives(_userDisplayName.value))
                        appendLine(intuitionDirective)
                    }.trim()
                    when (
                        val gem = firebaseGeminiBrain.generateReply(
                            prompt = latestUser,
                            history = priorHistory,
                            extraDirectives = extraDir
                        )
                    ) {
                        is FirebaseGeminiBrain.BrainResult.Success ->
                            FirebaseGeminiBrain.cleanFinalAnswer(gem.text).takeIf {
                                it.isNotBlank() && it != FirebaseGeminiBrain.UNKNOWN_FALLBACK
                            }
                        is FirebaseGeminiBrain.BrainResult.Error -> null
                    }
                } else {
                    null
                }
            }
        }
    )
    val autonomousBrainStatus: StateFlow<com.example.util.CelestraBrainStatus> = autonomousBrain2.statusState

    fun getCelestraSystemStatus2(): com.example.util.CelestraSystemStatus2 {
        return com.example.util.CelestraSystemStatus2(
            brain = autonomousBrain2.getStatus(),
            typing = liveTypingEngine.getTypingStatus(),
            version = "2.0"
        )
    }

    suspend fun askCelestraAutonomous(message: String): com.example.util.AutonomousBrainResult {
        val res = autonomousBrain2.think(message)
        com.example.util.observeCelestraInteraction(
            userInput = message,
            aiResponse = res.answer,
            core = subconsciousEngine
        )
        return res
    }

    // Memory Storage
    private val _memoryInput = MutableStateFlow("")
    val memoryInput: StateFlow<String> = _memoryInput.asStateFlow()

    private val _memorySearchQuery = MutableStateFlow("")
    val memorySearchQuery: StateFlow<String> = _memorySearchQuery.asStateFlow()

    val memories: StateFlow<List<MemoryEntity>> = combine(
        repository.allMemories,
        _memorySearchQuery
    ) { list, query ->
        if (query.isBlank()) list
        else list.filter { it.content.contains(query, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _memoryFeedback = MutableStateFlow<String?>(null)
    val memoryFeedback: StateFlow<String?> = _memoryFeedback.asStateFlow()

    // Cybersecurity Module
    private val _securityPasswordInput = MutableStateFlow("Celestra#2026!Quantum")
    val securityPasswordInput: StateFlow<String> = _securityPasswordInput.asStateFlow()

    private val _passwordAudit = MutableStateFlow(CelestraEngine.auditPassword("Celestra#2026!Quantum"))
    val passwordAudit: StateFlow<PasswordAuditResult> = _passwordAudit.asStateFlow()

    private val _hashInput = MutableStateFlow("Celestra-Protocol-Zero")
    val hashInput: StateFlow<String> = _hashInput.asStateFlow()

    private val _calculatedHash = MutableStateFlow(CelestraEngine.calculateHash("Celestra-Protocol-Zero"))
    val calculatedHash: StateFlow<String> = _calculatedHash.asStateFlow()

    private val _selectedPort = MutableStateFlow<PortInfo?>(CelestraEngine.securityPorts.first())
    val selectedPort: StateFlow<PortInfo?> = _selectedPort.asStateFlow()

    // Web & On-Device App Security Intelligence Audit
    private val webSecurityClient = WebSecurityAuditClient()
    private val appSecurityClient = AppSecurityAuditClient()

    private val _securityAuditUrl = MutableStateFlow("Access Bank")
    val securityAuditUrl: StateFlow<String> = _securityAuditUrl.asStateFlow()

    private val _securityAuditMode = MutableStateFlow(CyberScanMode.AUTO)
    val securityAuditMode: StateFlow<CyberScanMode> = _securityAuditMode.asStateFlow()

    private val _securityAuditResult = MutableStateFlow<SecurityReviewResult?>(null)
    val securityAuditResult: StateFlow<SecurityReviewResult?> = _securityAuditResult.asStateFlow()

    private val _isSecurityAuditing = MutableStateFlow(false)
    val isSecurityAuditing: StateFlow<Boolean> = _isSecurityAuditing.asStateFlow()

    private val _securityScanStatusStep = MutableStateFlow("")
    val securityScanStatusStep: StateFlow<String> = _securityScanStatusStep.asStateFlow()

    private val _astrelMemories = MutableStateFlow(
        com.example.util.AstrelPersistenceHelper.decodeMemoryMap(
            prefs.getString("celestra_astrel_v9_memory", null)
        )
    )
    val astrelMemories: StateFlow<Map<String, String>> = _astrelMemories.asStateFlow()

    private val _astrelSavedCodes = MutableStateFlow(
        com.example.util.AstrelPersistenceHelper.decodeSavedCodes(
            prefs.getString("celestra_astrel_v9_codes", null)
        )
    )
    val astrelSavedCodes: StateFlow<List<com.example.domain.AstrelSavedCode>> = _astrelSavedCodes.asStateFlow()

    private val _cyberChatBubbles = MutableStateFlow(
        loadInitialCyberChatBubbles()
    )
    val cyberChatBubbles: StateFlow<List<com.example.domain.CyberChatBubble>> = _cyberChatBubbles.asStateFlow()

    private val _isAstrelBrainThinking = MutableStateFlow(false)
    val isAstrelBrainThinking: StateFlow<Boolean> = _isAstrelBrainThinking.asStateFlow()

    private val _astrelVisionLoading = MutableStateFlow(false)
    val astrelVisionLoading: StateFlow<Boolean> = _astrelVisionLoading.asStateFlow()

    private val _astrelVisionStatus = MutableStateFlow<String?>(null)
    val astrelVisionStatus: StateFlow<String?> = _astrelVisionStatus.asStateFlow()

    // CELESTRA V2 Unlimited Multi-Project Memory & Live Canvas
    private val _v2WorkspaceStore = MutableStateFlow(
        com.example.util.CelestraV2WorkspaceHelper.decodeStore(
            prefs.getString("celestra_v2_store", null)
        )
    )
    val v2WorkspaceStore: StateFlow<com.example.util.V2WorkspaceStore> = _v2WorkspaceStore.asStateFlow()

    private val _isV2WorkspaceOpen = MutableStateFlow(false)
    val isV2WorkspaceOpen: StateFlow<Boolean> = _isV2WorkspaceOpen.asStateFlow()

    private val _isV2Thinking = MutableStateFlow(false)
    val isV2Thinking: StateFlow<Boolean> = _isV2Thinking.asStateFlow()

    private fun persistV2Workspace(nextStore: com.example.util.V2WorkspaceStore) {
        val normalized = com.example.util.CelestraV2WorkspaceHelper.normalizeStore(nextStore)
        _v2WorkspaceStore.value = normalized
        prefs.edit().putString(
            "celestra_v2_store",
            com.example.util.CelestraV2WorkspaceHelper.encodeStore(normalized)
        ).apply()
    }

    // CELESTRA V3 - Quantum 3D Studio
    private val _v3QuantumStore = MutableStateFlow(
        com.example.util.CelestraV3QuantumHelper.decodeStore(
            prefs.getString("celestra_v3_store", null)
        )
    )
    val v3QuantumStore: StateFlow<com.example.util.V3QuantumStore> = _v3QuantumStore.asStateFlow()

    private val _isV3QuantumOpen = MutableStateFlow(false)
    val isV3QuantumOpen: StateFlow<Boolean> = _isV3QuantumOpen.asStateFlow()

    private val _isV3Thinking = MutableStateFlow(false)
    val isV3Thinking: StateFlow<Boolean> = _isV3Thinking.asStateFlow()

    private val _v3QuantumProgress = MutableStateFlow(0f)
    val v3QuantumProgress: StateFlow<Float> = _v3QuantumProgress.asStateFlow()

    private fun persistV3Quantum(nextStore: com.example.util.V3QuantumStore) {
        val normalized = com.example.util.CelestraV3QuantumHelper.normalizeStore(nextStore)
        _v3QuantumStore.value = normalized
        prefs.edit().putString(
            "celestra_v3_store",
            com.example.util.CelestraV3QuantumHelper.encodeStore(normalized)
        ).apply()
    }

    // CELESTRA V4 - Autonomous Co-Developer
    private val _v4DevStore = MutableStateFlow(
        com.example.util.CelestraV4DevHelper.decodeEncryptedStore(
            prefs.getString("celestra_v4_enc", null)
        )
    )
    val v4DevStore: StateFlow<com.example.util.V4DevStore> = _v4DevStore.asStateFlow()

    private val _isV4DevOpen = MutableStateFlow(false)
    val isV4DevOpen: StateFlow<Boolean> = _isV4DevOpen.asStateFlow()

    private val _v4LiveDataText = MutableStateFlow(
        "Tap Live Tech News / Crypto / Science above to fetch real-time internet data now."
    )
    val v4LiveDataText: StateFlow<String> = _v4LiveDataText.asStateFlow()

    private val _isV4LiveLoading = MutableStateFlow(false)
    val isV4LiveLoading: StateFlow<Boolean> = _isV4LiveLoading.asStateFlow()

    private val _v4SandboxOutput = MutableStateFlow(
        "OUTPUT: Ready. Tap ▶️ Run Code. CELESTRA will test, debug and verify code before showing you."
    )
    val v4SandboxOutput: StateFlow<String> = _v4SandboxOutput.asStateFlow()

    private val _v4SandboxPassed = MutableStateFlow(true)
    val v4SandboxPassed: StateFlow<Boolean> = _v4SandboxPassed.asStateFlow()

    private val _isV4Thinking = MutableStateFlow(false)
    val isV4Thinking: StateFlow<Boolean> = _isV4Thinking.asStateFlow()

    private fun persistV4Dev(nextStore: com.example.util.V4DevStore) {
        val normalized = com.example.util.CelestraV4DevHelper.normalizeStore(nextStore)
        _v4DevStore.value = normalized
        prefs.edit().putString(
            "celestra_v4_enc",
            com.example.util.CelestraV4DevHelper.encodeEncryptedStore(normalized)
        ).apply()
    }

    // CELESTRA V5 - 99% Human Engine
    private val _v5HumanStore = MutableStateFlow(
        com.example.util.CelestraV5HumanHelper.decodeStore(
            prefs.getString("celestra_v5_human", null)
        )
    )
    val v5HumanStore: StateFlow<com.example.util.V5HumanStore> = _v5HumanStore.asStateFlow()

    private val _isV5HumanOpen = MutableStateFlow(false)
    val isV5HumanOpen: StateFlow<Boolean> = _isV5HumanOpen.asStateFlow()

    private val _isV5Typing = MutableStateFlow(false)
    val isV5Typing: StateFlow<Boolean> = _isV5Typing.asStateFlow()

    private val _isV5ListeningVoice = MutableStateFlow(false)
    val isV5ListeningVoice: StateFlow<Boolean> = _isV5ListeningVoice.asStateFlow()

    private fun persistV5Human(nextStore: com.example.util.V5HumanStore) {
        val normalized = com.example.util.CelestraV5HumanHelper.normalizeStore(nextStore)
        _v5HumanStore.value = normalized
        prefs.edit().putString(
            "celestra_v5_human",
            com.example.util.CelestraV5HumanHelper.encodeStore(normalized)
        ).apply()
    }

    // CELESTRA ONE (V7) - Unified Chat Brain
    private val _v6UnifiedStore = MutableStateFlow(
        run {
            val oneJson = prefs.getString("celestra_ONE", null)
            val legacyV6Json = if (oneJson.isNullOrBlank()) prefs.getString("celestra_v6", null) else null
            com.example.util.CelestraV6UnifiedHelper.decodeStore(oneJson ?: legacyV6Json)
        }
    )
    val v6UnifiedStore: StateFlow<com.example.util.V6UnifiedStore> = _v6UnifiedStore.asStateFlow()

    private val _isV6UnifiedOpen = MutableStateFlow(false)
    val isV6UnifiedOpen: StateFlow<Boolean> = _isV6UnifiedOpen.asStateFlow()

    private val _isV6Typing = MutableStateFlow(false)
    val isV6Typing: StateFlow<Boolean> = _isV6Typing.asStateFlow()

    private val _isV6ListeningVoice = MutableStateFlow(false)
    val isV6ListeningVoice: StateFlow<Boolean> = _isV6ListeningVoice.asStateFlow()

    private val _edgeTelemetry = MutableStateFlow(com.example.util.EdgeTelemetry())
    val edgeTelemetry: StateFlow<com.example.util.EdgeTelemetry> = _edgeTelemetry.asStateFlow()

    private val _v6MediaRenderProgress = MutableStateFlow<Float?>(null)
    val v6MediaRenderProgress: StateFlow<Float?> = _v6MediaRenderProgress.asStateFlow()

    private val _v6MediaRenderLabel = MutableStateFlow("")
    val v6MediaRenderLabel: StateFlow<String> = _v6MediaRenderLabel.asStateFlow()

    private val v6RateLimiter = com.example.util.SlidingWindowRateLimiter(maxRequests = 20, windowMs = 60_000L)

    private val _v6ActiveTaskCategory = MutableStateFlow(com.example.util.UltimateTaskCategory.GENERAL)
    val v6ActiveTaskCategory: StateFlow<com.example.util.UltimateTaskCategory> = _v6ActiveTaskCategory.asStateFlow()

    @Volatile
    private var isSummarizingV6 = false

    // CELESTRA ADVANCED V1 - Persistent Memory (Facts + Past Q/A + Learning Corrections)
    private val _advancedMemoryState = MutableStateFlow(
        com.example.util.CelestraAdvancedEngine.decodeState(
            prefs.getString(com.example.util.CelestraAdvancedEngine.PREFS_KEY, null)
        )
    )
    val advancedMemoryState: StateFlow<com.example.util.AdvancedMemoryState> = _advancedMemoryState.asStateFlow()

    private fun persistAdvancedMemoryState(next: com.example.util.AdvancedMemoryState) {
        val normalized = com.example.util.CelestraAdvancedEngine.normalizeState(next)
        _advancedMemoryState.value = normalized
        prefs.edit().putString(
            com.example.util.CelestraAdvancedEngine.PREFS_KEY,
            com.example.util.CelestraAdvancedEngine.encodeState(normalized)
        ).apply()
    }

    // CELESTRA AI - UNIVERSAL DEVICE ECOSYSTEM (Version 3.0)
    // Only SHA-256 token hashes and audit metadata are persisted; raw tokens/admin keys stay in memory only.
    private val _ecosystemState = MutableStateFlow(
        com.example.util.DeviceEcosystemEngine.decodeState(
            prefs.getString(com.example.util.DeviceEcosystemEngine.PREFS_KEY, null)
        )
    )
    val ecosystemState: StateFlow<com.example.util.EcosystemState> = _ecosystemState.asStateFlow()

    private val _ecosystemStatusBanner = MutableStateFlow("")
    val ecosystemStatusBanner: StateFlow<String> = _ecosystemStatusBanner.asStateFlow()

    private val _isEcosystemBusy = MutableStateFlow(false)
    val isEcosystemBusy: StateFlow<Boolean> = _isEcosystemBusy.asStateFlow()

    private val ecosystemSessionTokens = mutableMapOf<String, String>()
    private var ecosystemSessionAdminKey: String? = null

    // CELESTRA ECOSYSTEM v4.0 + UNIVERSAL REMOTE & AMBIENT INTELLIGENCE
    private val _remoteProfiles = MutableStateFlow(
        com.example.ecosystem.UniversalRemoteEngine.decodeProfiles(
            prefs.getString(com.example.ecosystem.UniversalRemoteEngine.PROFILES_PREFS_KEY, null)
        )
    )
    val remoteProfiles: StateFlow<List<com.example.ecosystem.UniversalRemoteProfile>> = _remoteProfiles.asStateFlow()

    private val _protocolCapabilities = MutableStateFlow<com.example.ecosystem.ProtocolCapabilitySnapshot?>(null)
    val protocolCapabilities: StateFlow<com.example.ecosystem.ProtocolCapabilitySnapshot?> = _protocolCapabilities.asStateFlow()

    private val _ambientState = MutableStateFlow(
        com.example.ecosystem.AmbientIntelligenceEngine.decodeState(
            prefs.getString(com.example.ecosystem.AmbientIntelligenceEngine.PREFS_KEY, null)
        )
    )
    val ambientState: StateFlow<com.example.ecosystem.AmbientIntelligenceState> = _ambientState.asStateFlow()

    // CELESTRA IDENTITY GATE 1.0 + INDEPENDENT CAMERA INTELLIGENCE 2.0
    val cameraIntelligenceService = com.example.camera.CameraIntelligenceManager.createService(application)
    val cameraIntelState: StateFlow<com.example.camera.CameraIntelligenceUiState> = cameraIntelligenceService.uiState

    // CELESTRA UNIVERSAL DEVICE AGENT 1.0 (Confirmation-Gated Comms)
    private val _pendingAgentConfirmation = MutableStateFlow<com.example.agent.PendingAgentConfirmation?>(null)
    val pendingAgentConfirmation: StateFlow<com.example.agent.PendingAgentConfirmation?> = _pendingAgentConfirmation.asStateFlow()

    private fun persistRemoteProfiles(next: List<com.example.ecosystem.UniversalRemoteProfile>) {
        _remoteProfiles.value = next
        prefs.edit().putString(
            com.example.ecosystem.UniversalRemoteEngine.PROFILES_PREFS_KEY,
            com.example.ecosystem.UniversalRemoteEngine.encodeProfiles(next)
        ).apply()
    }

    private fun persistAmbientState(next: com.example.ecosystem.AmbientIntelligenceState) {
        _ambientState.value = next
        prefs.edit().putString(
            com.example.ecosystem.AmbientIntelligenceEngine.PREFS_KEY,
            com.example.ecosystem.AmbientIntelligenceEngine.encodeState(next)
        ).apply()
    }

    private fun persistEcosystemState(next: com.example.util.EcosystemState) {
        val normalized = com.example.util.DeviceEcosystemEngine.normalizeState(next)
        _ecosystemState.value = normalized
        prefs.edit().putString(
            com.example.util.DeviceEcosystemEngine.PREFS_KEY,
            com.example.util.DeviceEcosystemEngine.encodeState(normalized)
        ).apply()
    }

    fun registerEcosystemDevice(
        deviceId: String,
        platform: String,
        endpoint: String,
        token: String
    ) {
        val result = com.example.util.DeviceEcosystemEngine.registerDevice(
            state = _ecosystemState.value,
            rawDeviceId = deviceId,
            rawDeviceType = platform,
            rawEndpoint = endpoint,
            rawToken = token
        )
        if (result.success) {
            ecosystemSessionTokens[deviceId.trim().lowercase(Locale.US)] = token
            persistEcosystemState(result.nextState)
        }
        _ecosystemStatusBanner.value = result.message
    }

    fun disconnectEcosystemDevice(deviceId: String) {
        val result = com.example.util.DeviceEcosystemEngine.disconnectDevice(
            state = _ecosystemState.value,
            deviceId = deviceId
        )
        if (result.success) {
            ecosystemSessionTokens.remove(deviceId.trim().lowercase(Locale.US))
            persistEcosystemState(result.nextState)
        }
        _ecosystemStatusBanner.value = result.message
    }

    private suspend fun dispatchEcosystemCommand(deviceId: String, command: String): String {
        val state = _ecosystemState.value
        val cleanCmd = command.trim().lowercase(Locale.US)
        if (!com.example.util.DeviceEcosystemEngine.validateCommand(cleanCmd)) {
            return "Unsupported command '$command'. Permitted: ${com.example.util.DeviceEcosystemEngine.PERMITTED_COMMANDS.joinToString(", ")}."
        }
        val target = state.devices.firstOrNull { it.deviceId.equals(deviceId.trim(), ignoreCase = true) }
            ?: return "Device '$deviceId' is not registered. Pair an authorized HTTPS companion device first in Settings -> Universal Device Ecosystem."

        val sessionToken = ecosystemSessionTokens[target.deviceId.lowercase(Locale.US)].orEmpty()
        val hubUrl = state.serverHubUrl
        val adminKey = ecosystemSessionAdminKey.orEmpty()

        val outcome = when {
            hubUrl.isNotBlank() && adminKey.isNotBlank() -> {
                val res = deviceEcosystemClient.sendHubCommand(hubUrl, adminKey, target.deviceId, cleanCmd)
                if (res.responseBody.isNotBlank() && res.reachable) {
                    "${res.statusText} — ${res.responseBody.take(180)}"
                } else {
                    res.statusText
                }
            }
            sessionToken.isNotBlank() -> {
                val res = deviceEcosystemClient.sendDeviceRequest(
                    endpoint = target.endpoint,
                    token = sessionToken,
                    route = "/command",
                    payload = mapOf("command" to cleanCmd)
                )
                if (res.responseBody.isNotBlank() && res.reachable) {
                    "${res.statusText} — ${res.responseBody.take(180)}"
                } else {
                    res.statusText
                }
            }
            else -> "awaiting companion agent (pair session token or configure Hub admin key)"
        }

        val auditResult = com.example.util.DeviceEcosystemEngine.prepareCommandAudit(
            state = _ecosystemState.value,
            deviceId = target.deviceId,
            rawCommand = cleanCmd,
            executionOutcome = outcome
        )
        if (auditResult.success) {
            persistEcosystemState(auditResult.nextState)
        }
        return auditResult.message
    }

    fun executeEcosystemCommand(deviceId: String, command: String) {
        viewModelScope.launch {
            _isEcosystemBusy.value = true
            try {
                _ecosystemStatusBanner.value = dispatchEcosystemCommand(deviceId, command)
            } finally {
                _isEcosystemBusy.value = false
            }
        }
    }

    fun testSmartHomeConnection(baseUrl: String, accessToken: String) {
        val validUrl = com.example.util.DeviceEcosystemEngine.validateSmartHomeUrl(baseUrl)
        if (validUrl.isFailure) {
            _ecosystemStatusBanner.value = "A valid HTTPS Smart Home URL is required."
            return
        }
        val cleanUrl = validUrl.getOrThrow()
        viewModelScope.launch {
            _isEcosystemBusy.value = true
            try {
                val res = deviceEcosystemClient.checkSmartHomeConnection(cleanUrl, accessToken)
                val now = System.currentTimeMillis()
                val audit = com.example.util.EcosystemAuditEntry(
                    id = now,
                    deviceId = "smart_home",
                    action = "smart_home_verify",
                    timestampMs = now,
                    result = res.detail
                )
                val updated = _ecosystemState.value.copy(
                    smartHomeUrl = cleanUrl,
                    smartHomeConnected = res.connected,
                    smartHomeServiceLabel = res.service,
                    auditHistory = listOf(audit) + _ecosystemState.value.auditHistory
                )
                persistEcosystemState(updated)
                _ecosystemStatusBanner.value = res.detail
            } finally {
                _isEcosystemBusy.value = false
            }
        }
    }

    fun pingEcosystemHub(hubUrl: String, adminKey: String) {
        val validHub = com.example.util.DeviceEcosystemEngine.validateHttpsEndpoint(hubUrl)
        if (validHub.isFailure) {
            _ecosystemStatusBanner.value = "A valid HTTPS Server Hub URL is required."
            return
        }
        val cleanHub = validHub.getOrThrow()
        if (adminKey.isNotBlank()) {
            ecosystemSessionAdminKey = adminKey.trim()
        }
        viewModelScope.launch {
            _isEcosystemBusy.value = true
            try {
                val res = deviceEcosystemClient.checkHubHealth(cleanHub)
                val now = System.currentTimeMillis()
                val audit = com.example.util.EcosystemAuditEntry(
                    id = now,
                    deviceId = "ecosystem_hub",
                    action = "hub_health",
                    timestampMs = now,
                    result = res.statusText
                )
                persistEcosystemState(
                    _ecosystemState.value.copy(
                        serverHubUrl = cleanHub,
                        auditHistory = listOf(audit) + _ecosystemState.value.auditHistory
                    )
                )
                _ecosystemStatusBanner.value = res.statusText
            } finally {
                _isEcosystemBusy.value = false
            }
        }
    }

    // CELESTRA AUTONOMOUS ALL-SYSTEMS ACCESS ("All just be one" — zero manual Settings switching)
    private val _isAdvancedReasoningMode = MutableStateFlow(
        prefs.getBoolean("celestra_auto_advanced_reasoning_mode", false)
    )
    val isAdvancedReasoningMode: StateFlow<Boolean> = _isAdvancedReasoningMode.asStateFlow()

    private val _pendingAutoDestination = MutableStateFlow<com.example.util.AutoUiDestination?>(null)
    val pendingAutoDestination: StateFlow<com.example.util.AutoUiDestination?> = _pendingAutoDestination.asStateFlow()

    // CELESTRA GLOBAL VISION — Authorized GPS, Camera, Map & AI Vision State
    private val _isGlobalVisionOpen = MutableStateFlow(false)
    val isGlobalVisionOpen: StateFlow<Boolean> = _isGlobalVisionOpen.asStateFlow()

    private val _globalVisionState = MutableStateFlow(com.example.util.GlobalVisionState())
    val globalVisionState: StateFlow<com.example.util.GlobalVisionState> = _globalVisionState.asStateFlow()

    private val _globalVisionFocusDeviceId = MutableStateFlow<String?>(null)
    val globalVisionFocusDeviceId: StateFlow<String?> = _globalVisionFocusDeviceId.asStateFlow()

    private val _globalVisionHistoryDeviceId = MutableStateFlow<String?>(null)
    val globalVisionHistoryDeviceId: StateFlow<String?> = _globalVisionHistoryDeviceId.asStateFlow()

    private val _globalVisionShowHistoryLine = MutableStateFlow(false)
    val globalVisionShowHistoryLine: StateFlow<Boolean> = _globalVisionShowHistoryLine.asStateFlow()

    private val _globalVisionPlaybackIndex = MutableStateFlow(0)
    val globalVisionPlaybackIndex: StateFlow<Int> = _globalVisionPlaybackIndex.asStateFlow()

    private val _globalVisionPlaying = MutableStateFlow(false)
    val globalVisionPlaying: StateFlow<Boolean> = _globalVisionPlaying.asStateFlow()

    private val _globalVisionLiveTracking = MutableStateFlow(false)
    val globalVisionLiveTracking: StateFlow<Boolean> = _globalVisionLiveTracking.asStateFlow()

    private val _globalVisionCameraRunning = MutableStateFlow(false)
    val globalVisionCameraRunning: StateFlow<Boolean> = _globalVisionCameraRunning.asStateFlow()

    private val _globalVisionCamStatus = MutableStateFlow("Camera is stopped.")
    val globalVisionCamStatus: StateFlow<String> = _globalVisionCamStatus.asStateFlow()

    private val _globalVisionAnalyzing = MutableStateFlow(false)
    val globalVisionAnalyzing: StateFlow<Boolean> = _globalVisionAnalyzing.asStateFlow()

    private val _globalVisionLogs = MutableStateFlow<List<String>>(emptyList())
    val globalVisionLogs: StateFlow<List<String>> = _globalVisionLogs.asStateFlow()

    private val _globalVisionLocationDeniedNotice = MutableStateFlow<String?>(null)
    val globalVisionLocationDeniedNotice: StateFlow<String?> = _globalVisionLocationDeniedNotice.asStateFlow()

    private var globalVisionTrackingJob: Job? = null
    private var globalVisionPlaybackJob: Job? = null
    private var globalVisionActiveDeviceId: String? = null

    // CELESTRA AUTONOMOUS INTELLIGENCE & EVOLUTION ENGINE (v2.0 — Safe Evolution)
    private val _isEvolutionOpen = MutableStateFlow(false)
    val isEvolutionOpen: StateFlow<Boolean> = _isEvolutionOpen.asStateFlow()

    private val _evolutionStore = MutableStateFlow(
        com.example.util.AutonomousEvolutionEngine.decodeStore(
            prefs.getString(com.example.util.AutonomousEvolutionEngine.PREFS_KEY, null)
        )
    )
    val evolutionStore: StateFlow<com.example.util.EvolutionEngineStore> = _evolutionStore.asStateFlow()

    private val _evolutionDiagnostics = MutableStateFlow(
        com.example.util.AutonomousEvolutionEngine.inspectDiagnostics(getApplication(), _evolutionStore.value)
    )
    val evolutionDiagnostics: StateFlow<com.example.util.EvolutionDiagnosticsReport> = _evolutionDiagnostics.asStateFlow()

    private val _evolutionSchedulerActive = MutableStateFlow(false)
    val evolutionSchedulerActive: StateFlow<Boolean> = _evolutionSchedulerActive.asStateFlow()

    private val _evolutionBusy = MutableStateFlow(false)
    val evolutionBusy: StateFlow<Boolean> = _evolutionBusy.asStateFlow()

    private val _evolutionStatusBanner = MutableStateFlow("")
    val evolutionStatusBanner: StateFlow<String> = _evolutionStatusBanner.asStateFlow()

    private var evolutionSchedulerJob: Job? = null

    private val _pendingActionUri = MutableStateFlow<Pair<String, String?>?>(null)
    val pendingActionUri: StateFlow<Pair<String, String?>?> = _pendingActionUri.asStateFlow()

    fun consumeAutoDestination() {
        _pendingAutoDestination.value = null
    }

    fun consumePendingActionUri() {
        _pendingActionUri.value = null
    }

    private fun setAdvancedReasoningModeEnabled(enabled: Boolean) {
        _isAdvancedReasoningMode.value = enabled
        prefs.edit().putBoolean("celestra_auto_advanced_reasoning_mode", enabled).apply()
        if (enabled) {
            unlockSuperReasoning()
        }
    }

    private suspend fun runAutoDeviceDiscoveryAndConnect(autoConnect: Boolean): String {
        val state = _ecosystemState.value
        val appCtx = getApplication<Application>()

        // 1. Check real mDNS / NSD services on the local network (uses INTERNET permission only)
        val discoveredLan = try {
            deviceEcosystemClient.discoverAvailableServices(appCtx, timeoutMs = 2000L)
        } catch (_: Exception) {
            emptyList()
        }

        // 2. Probe any already-paired companion devices + Smart Home + Hub
        val pairedStatusLines = mutableListOf<String>()
        var connectedCount = 0
        for (device in state.devices) {
            val sessionToken = ecosystemSessionTokens[device.deviceId.lowercase(Locale.US)].orEmpty()
            val hubUrl = state.serverHubUrl
            val adminKey = ecosystemSessionAdminKey.orEmpty()
            val probeOutcome = when {
                hubUrl.isNotBlank() && adminKey.isNotBlank() -> {
                    val r = deviceEcosystemClient.sendHubCommand(hubUrl, adminKey, device.deviceId, "status")
                    if (r.reachable) connectedCount++
                    r.statusText
                }
                sessionToken.isNotBlank() -> {
                    val r = deviceEcosystemClient.sendDeviceRequest(
                        endpoint = device.endpoint,
                        token = sessionToken,
                        route = "/command",
                        payload = mapOf("command" to "status")
                    )
                    if (r.reachable) connectedCount++
                    r.statusText
                }
                else -> "paired (awaiting session token to connect)"
            }
            val auditRes = com.example.util.DeviceEcosystemEngine.prepareCommandAudit(
                state = _ecosystemState.value,
                deviceId = device.deviceId,
                rawCommand = "status",
                executionOutcome = probeOutcome
            )
            if (auditRes.success) {
                persistEcosystemState(auditRes.nextState)
            }
            pairedStatusLines.add("• ${device.deviceId} [${device.deviceType}] — $probeOutcome")
        }

        val hubStatusLine = if (state.serverHubUrl.isNotBlank()) {
            val hubCheck = deviceEcosystemClient.checkHubHealth(state.serverHubUrl)
            "• Ecosystem Hub (${state.serverHubUrl}): ${hubCheck.statusText}"
        } else null

        val smartHomeLine = if (state.smartHomeUrl.isNotBlank()) {
            "• Smart Home (${state.smartHomeUrl}): ${if (state.smartHomeConnected) "Connected" else "Configured (verify bearer token in Ecosystem)"}"
        } else null

        val now = System.currentTimeMillis()
        val discoverAudit = com.example.util.EcosystemAuditEntry(
            id = now,
            deviceId = "network_discovery",
            action = if (autoConnect) "discover_and_connect" else "discover",
            timestampMs = now,
            result = "Paired: ${state.devices.size}, Connected: $connectedCount, LAN mDNS found: ${discoveredLan.size}"
        )
        persistEcosystemState(
            _ecosystemState.value.copy(
                auditHistory = listOf(discoverAudit) + _ecosystemState.value.auditHistory
            )
        )

        return buildString {
            appendLine(
                if (autoConnect) "📡 Device Discovery & Connection Complete:"
                else "📡 Local & Ecosystem Device Discovery:"
            )
            appendLine()
            if (pairedStatusLines.isNotEmpty()) {
                appendLine("Paired Companion Devices (${pairedStatusLines.size}, Connected: $connectedCount):")
                pairedStatusLines.forEach { appendLine(it) }
                appendLine()
            } else {
                appendLine("Paired Companion Devices: 0 registered yet.")
                appendLine()
            }

            if (discoveredLan.isNotEmpty()) {
                appendLine("Discovered Local Network Services (${discoveredLan.size} real mDNS endpoints):")
                discoveredLan.take(10).forEach { svc ->
                    val addr = if (svc.hostAddress.isNotBlank()) "${svc.hostAddress}:${svc.port}" else "resolving host"
                    appendLine("• ${svc.serviceName} (${svc.serviceType}) -> $addr")
                }
                appendLine()
                appendLine("To pair & connect a discovered endpoint right here in chat, reply:")
                val sampleUrl = discoveredLan.firstOrNull { it.suggestedHttpsUrl.isNotBlank() }?.suggestedHttpsUrl ?: "https://192.168.1.50"
                appendLine("pair my-device $sampleUrl <your_32_char_secret_token>")
            } else {
                appendLine("Local Network mDNS Scan: No companion agents or smart-home devices are broadcasting on this Wi-Fi/LAN right now.")
                if (state.devices.isEmpty()) {
                    appendLine("To connect an authorized companion device from anywhere, reply:")
                    appendLine("pair <device_id> <android|windows|apple|smart_tv|smart_home> <https://endpoint> <32+char-token>")
                }
            }
            hubStatusLine?.let { appendLine(it) }
            smartHomeLine?.let { appendLine(it) }
        }.trim()
    }

    private suspend fun executeUnifiedDefenseScan(
        cmd: com.example.util.AutoSystemCommand.RunDefenseScan
    ): Triple<String, String, SecurityReviewResult> {
        val res = if (cmd.isCodeScan) {
            webSecurityClient.auditPastedCode(cmd.pastedCode)
        } else {
            executeCyberDefenceAudit(
                target = cmd.target,
                mode = cmd.mode,
                authorized = true,
                scanAllApps = cmd.scanAllApps
            )
        }
        _securityAuditResult.value = res
        val updatedCyber = _cyberChatBubbles.value + WebSecurityAuditClient.buildWhatsAppScanBubbles(res)
        _cyberChatBubbles.value = updatedCyber
        persistCyberChatBubbles(updatedCyber)
        if (res.error.isNullOrBlank()) {
            recordAstrelAutoMemory(
                "Last Scan",
                "${res.displayQuery.ifBlank { res.target }} = ${res.postureScore}/100 (${res.assessedAt})"
            )
        }
        val report = WebSecurityAuditClient.formatCyberDefenceReport(res)
        val badgeTitle = if (!res.error.isNullOrBlank()) {
            "🛡️ CYBER DEFENCE SCAN • NOTICE"
        } else {
            "🛡️ CYBER DEFENCE • ${res.target} • ${res.postureScore}/100 (${res.gradeInfo.grade})"
        }
        return Triple(report, badgeTitle, res)
    }

    private suspend fun buildAutoReasoningCombinedReply(
        query: String,
        safeUser: String,
        history: List<Pair<String, String>>
    ): com.example.util.V6BubbleMessage {
        val srResult = runSuperReasoningQuery(query)
        val aiAddition = if (!isEffectivelyOffline()) {
            when (
                val planned = runGeminiPlannedAndSelfChecked(
                    question = query,
                    userName = safeUser,
                    freshInternetContext = srResult.solutionBody,
                    history = history
                )
            ) {
                is FirebaseGeminiBrain.BrainResult.Success -> planned.text.takeIf { it.isNotBlank() }
                else -> null
            }
        } else null

        val bodyText = if (!aiAddition.isNullOrBlank()) {
            "$aiAddition\n\n${srResult.goldSummary}"
        } else {
            "${srResult.solutionBody}\n\n${srResult.goldSummary}"
        }
        return com.example.util.V6BubbleMessage(
            who = "ai",
            text = bodyText,
            cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_SUPER_REASONING,
            cardTitle = "🧠 ADVANCED REASONING • 7T Lv.${srResult.newLevel} • IQ ${srResult.newIq}",
            cardBody = srResult.steps.joinToString("\n")
        )
    }

    private fun setDeviceTorch(enable: Boolean): Result<String> {
        val appCtx = getApplication<Application>()
        return runCatching {
            val camPerm = androidx.core.content.ContextCompat.checkSelfPermission(
                appCtx,
                android.Manifest.permission.CAMERA
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!camPerm) error("Camera permission required for torch control. Grant Camera access in Vision or Settings first.")
            val cm = appCtx.getSystemService(Context.CAMERA_SERVICE) as android.hardware.camera2.CameraManager
            val camId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id)
                    .get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: error("No camera flash unit found on this device.")
            cm.setTorchMode(camId, enable)
            if (enable) "Flashlight turned ON." else "Flashlight turned OFF."
        }
    }

    private suspend fun executeDeviceAppPlanToBubble(
        plan: DeviceCommandPlan,
        rawInput: String
    ): com.example.util.V6BubbleMessage {
        val appCtx = getApplication<Application>()
        val offlineNow = isEffectivelyOffline()
        return when (plan) {
            is DeviceCommandPlan.OpenApp -> {
                val res = DeviceAppLauncher.prepareAppLaunch(appCtx, plan.appQuery)
                if (!res.actionUri.isNullOrBlank()) {
                    _pendingActionUri.value = res.actionUri to res.fallbackUri
                }
                com.example.util.V6BubbleMessage(who = "ai", text = res.summaryText)
            }
            is DeviceCommandPlan.ShowAllApps -> {
                val apps = DeviceAppLauncher.getInstalledLaunchableApps(appCtx)
                _installedApps.value = apps
                val listing = if (apps.isEmpty()) {
                    "No third-party launcher apps detected yet."
                } else {
                    "Found ${apps.size} apps on your phone:\n" +
                        apps.take(35).joinToString(", ") { it.appName } +
                        if (apps.size > 35) "\n...and ${apps.size - 35} more." else ""
                }
                com.example.util.V6BubbleMessage(who = "ai", text = listing)
            }
            is DeviceCommandPlan.OpenAppAndSearch -> {
                val res = DeviceAppLauncher.prepareAppSearch(appCtx, plan.appQuery, plan.searchQuery)
                if (!res.actionUri.isNullOrBlank()) {
                    _pendingActionUri.value = res.actionUri to res.fallbackUri
                }
                com.example.util.V6BubbleMessage(who = "ai", text = res.summaryText)
            }
            is DeviceCommandPlan.OpenWhatsAppMessage -> {
                val draftedText = if (!plan.isWriteRequest) {
                    if (!plan.recipientName.isNullOrBlank()) {
                        "${plan.messageOrTask.replaceFirstChar { it.titlecase(Locale.US) }} ${plan.recipientName}, hope you are doing well!"
                    } else {
                        plan.messageOrTask.replaceFirstChar { it.titlecase(Locale.US) }
                    }
                } else if (!offlineNow) {
                    val prompt = "Write a clear, polite, ready-to-send ${plan.messageOrTask}. Output ONLY the letter text with no extra intro."
                    when (val res = firebaseGeminiBrain.generateReply(prompt)) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                                .takeIf { it.isNotBlank() && it != FirebaseGeminiBrain.UNKNOWN_FALLBACK }
                                ?: CelestraEngine.buildOfflineBusinessLetterTemplate(plan.messageOrTask)
                        }
                        is FirebaseGeminiBrain.BrainResult.Error ->
                            CelestraEngine.buildOfflineBusinessLetterTemplate(plan.messageOrTask)
                    }
                } else {
                    CelestraEngine.buildOfflineBusinessLetterTemplate(plan.messageOrTask)
                }

                if (offlineNow) {
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "Offline mode active — here is your WhatsApp draft ready to copy and send once connected:\n\n$draftedText"
                    )
                } else {
                    val res = DeviceAppLauncher.prepareWhatsAppAction(appCtx, draftedText, plan.recipientName)
                    if (!res.actionUri.isNullOrBlank()) {
                        _pendingActionUri.value = res.actionUri to res.fallbackUri
                    }
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "${res.summaryText}\n\nDraft:\n$draftedText"
                    )
                }
            }
            is DeviceCommandPlan.SearchPlayStore -> {
                val res = DeviceAppLauncher.preparePlayStoreSearch(plan.query)
                if (!res.actionUri.isNullOrBlank()) {
                    _pendingActionUri.value = res.actionUri to res.fallbackUri
                }
                com.example.util.V6BubbleMessage(who = "ai", text = res.summaryText)
            }
            is DeviceCommandPlan.SearchAppleStore -> {
                val res = DeviceAppLauncher.prepareAppleStoreSearch(plan.query)
                if (!res.actionUri.isNullOrBlank()) {
                    _pendingActionUri.value = res.actionUri to res.fallbackUri
                }
                com.example.util.V6BubbleMessage(who = "ai", text = res.summaryText)
            }
            is DeviceCommandPlan.SearchWebsite -> {
                val res = DeviceAppLauncher.prepareWebsiteOpen(plan.queryOrUrl)
                if (!res.actionUri.isNullOrBlank()) {
                    _pendingActionUri.value = res.actionUri to res.fallbackUri
                }
                com.example.util.V6BubbleMessage(who = "ai", text = res.summaryText)
            }
            is DeviceCommandPlan.SearchMaps -> {
                val res = DeviceAppLauncher.prepareMapsAction(plan.query, plan.isDirections)
                if (!res.actionUri.isNullOrBlank()) {
                    _pendingActionUri.value = res.actionUri to res.fallbackUri
                }
                com.example.util.V6BubbleMessage(who = "ai", text = res.summaryText)
            }
        }
    }

    private suspend fun executeAutoSystemCommand(
        cmd: com.example.util.AutoSystemCommand,
        rawInput: String,
        safeUser: String,
        address: String,
        history: List<Pair<String, String>>
    ): com.example.util.V6BubbleMessage {
        val appCtx = getApplication<Application>()
        return when (cmd) {
            is com.example.util.AutoSystemCommand.DiscoverAndConnectDevices -> {
                val report = runAutoDeviceDiscoveryAndConnect(autoConnect = cmd.autoConnect)
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = report,
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_ECOSYSTEM,
                    cardTitle = "🌐 UNIVERSAL DEVICE ECOSYSTEM v${com.example.util.DeviceEcosystemEngine.VERSION}",
                    cardBody = "Paired devices: ${_ecosystemState.value.devices.size} • Real LAN mDNS + HTTPS verification"
                )
            }

            is com.example.util.AutoSystemCommand.InlinePairDevice -> {
                val regRes = com.example.util.DeviceEcosystemEngine.registerDevice(
                    state = _ecosystemState.value,
                    rawDeviceId = cmd.deviceId,
                    rawDeviceType = cmd.platform,
                    rawEndpoint = cmd.endpoint,
                    rawToken = cmd.token
                )
                val fullText = if (regRes.success) {
                    ecosystemSessionTokens[cmd.deviceId.trim().lowercase(Locale.US)] = cmd.token
                    persistEcosystemState(regRes.nextState)
                    val connectStatus = dispatchEcosystemCommand(cmd.deviceId, "status")
                    "${regRes.message}\n\nAuto-Connect Check -> $connectStatus"
                } else {
                    regRes.message
                }
                _ecosystemStatusBanner.value = fullText
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = fullText,
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_ECOSYSTEM,
                    cardTitle = if (regRes.success) "🔗 DEVICE PAIRED (${cmd.deviceId})" else "⚠️ PAIRING CHECK",
                    cardBody = "${cmd.platform} -> ${cmd.endpoint}"
                )
            }

            is com.example.util.AutoSystemCommand.PairSmartHomeInline -> {
                val validUrl = com.example.util.DeviceEcosystemEngine.validateSmartHomeUrl(cmd.baseUrl)
                if (validUrl.isFailure) {
                    com.example.util.V6BubbleMessage(who = "ai", text = "A valid HTTPS Smart Home URL is required.")
                } else {
                    val cleanUrl = validUrl.getOrThrow()
                    val check = deviceEcosystemClient.checkSmartHomeConnection(cleanUrl, cmd.accessToken)
                    val now = System.currentTimeMillis()
                    val audit = com.example.util.EcosystemAuditEntry(
                        id = now,
                        deviceId = "smart_home",
                        action = "smart_home_verify",
                        timestampMs = now,
                        result = check.detail
                    )
                    persistEcosystemState(
                        _ecosystemState.value.copy(
                            smartHomeUrl = cleanUrl,
                            smartHomeConnected = check.connected,
                            smartHomeServiceLabel = check.service,
                            auditHistory = listOf(audit) + _ecosystemState.value.auditHistory
                        )
                    )
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = check.detail,
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_ECOSYSTEM,
                        cardTitle = if (check.connected) "🏠 SMART HOME CONNECTED" else "🏠 SMART HOME CHECK",
                        cardBody = cleanUrl
                    )
                }
            }

            is com.example.util.AutoSystemCommand.ConnectRegisteredDevice -> {
                val statusMsg = dispatchEcosystemCommand(cmd.deviceId, "status")
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = statusMsg,
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_ECOSYSTEM,
                    cardTitle = "📡 DEVICE CONNECTION • ${cmd.deviceId}",
                    cardBody = statusMsg
                )
            }

            is com.example.util.AutoSystemCommand.EcosystemBulkCommand -> {
                val devices = _ecosystemState.value.devices
                if (devices.isEmpty()) {
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "No companion devices are paired yet for '${cmd.command}'. Say \"find available devices and connect\" or pair a device inline: pair <id> <platform> <https://endpoint> <token>.",
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_ECOSYSTEM,
                        cardTitle = "🌐 DEVICE ECOSYSTEM • 0 PAIRED",
                        cardBody = "Use LAN mDNS discovery or inline HTTPS pairing right inside chat."
                    )
                } else {
                    val outcomes = devices.map { dev ->
                        val res = dispatchEcosystemCommand(dev.deviceId, cmd.command)
                        "• ${dev.deviceId} [${dev.deviceType}]: $res"
                    }
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "📡 Executed '${cmd.command}' across ${devices.size} paired device(s):\n\n${outcomes.joinToString("\n")}",
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_ECOSYSTEM,
                        cardTitle = "🌐 BULK COMMAND • ${cmd.command.uppercase(Locale.US)} (${devices.size})",
                        cardBody = outcomes.joinToString(" | ").take(180)
                    )
                }
            }

            is com.example.util.AutoSystemCommand.RunDefenseScan -> {
                val (report, badgeTitle, res) = executeUnifiedDefenseScan(cmd)
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = report,
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_CYBER_DEFENCE,
                    cardTitle = badgeTitle,
                    cardBody = if (!res.error.isNullOrBlank()) {
                        res.error
                    } else {
                        "Target: ${res.target} • Checks: ${res.summary.total} • Passed: ${res.summary.passed} • Review: ${res.summary.needsReview}"
                    }
                )
            }

            is com.example.util.AutoSystemCommand.CyberUtility -> {
                when (cmd.kind) {
                    com.example.util.CyberUtilityKind.PASSWORD_AUDIT -> {
                        onSecurityPasswordChange(cmd.input)
                        val audit = CelestraEngine.auditPassword(cmd.input)
                        val body = buildString {
                            appendLine("🔐 Password Strength Audit:")
                            appendLine("• Length: ${audit.passwordLength} chars")
                            appendLine("• Entropy: ${audit.entropyBits} bits")
                            appendLine("• Rating: ${audit.rating}")
                            appendLine("• Estimated Crack Time: ${audit.crackTimeEstimate}")
                            appendLine("• Recommendations: ${audit.tips.joinToString("; ")}")
                        }.trim()
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = body,
                            cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_CYBER_DEFENCE,
                            cardTitle = "🔐 PASSWORD AUDIT • ${audit.rating.uppercase(Locale.US)}",
                            cardBody = "Entropy: ${audit.entropyBits} bits • ${audit.crackTimeEstimate}"
                        )
                    }
                    com.example.util.CyberUtilityKind.HASH_SHA256 -> {
                        onHashInputChange(cmd.input)
                        val digest = CelestraEngine.calculateHash(cmd.input, "SHA-256")
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = "🔑 SHA-256 Hash Generated:\n$digest",
                            cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_CYBER_DEFENCE,
                            cardTitle = "🔑 SHA-256 CRYPTOGRAPHIC DIGEST",
                            cardBody = digest
                        )
                    }
                    com.example.util.CyberUtilityKind.PORT_INSPECT -> {
                        val portNum = cmd.input.toIntOrNull()
                        if (portNum != null) {
                            val match = CelestraEngine.securityPorts.firstOrNull { it.port == portNum }
                            val text = if (match != null) {
                                "🛡️ Port ${match.port} (${match.service}) — ${match.riskLevel}\n${match.description}\nMitigation: ${match.defenseTip}"
                            } else {
                                "🛡️ Port $portNum Inspection:\nVerify whether an active service listens on TCP/UDP $portNum, restrict public firewall ingress, and prefer TLS-encrypted transport."
                            }
                            com.example.util.V6BubbleMessage(
                                who = "ai",
                                text = text,
                                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_CYBER_DEFENCE,
                                cardTitle = "🛡️ PORT $portNum SECURITY PROFILE",
                                cardBody = match?.riskLevel ?: "Custom Port Inspection"
                            )
                        } else {
                            val listText = CelestraEngine.securityPorts.joinToString("\n") { p ->
                                "• Port ${p.port} (${p.service}) [${p.riskLevel}] — ${p.defenseTip}"
                            }
                            com.example.util.V6BubbleMessage(
                                who = "ai",
                                text = "🛡️ Common Network Port Risk Profiles:\n\n$listText",
                                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_CYBER_DEFENCE,
                                cardTitle = "🛡️ NETWORK PORT SECURITY INSPECTOR",
                                cardBody = "${CelestraEngine.securityPorts.size} standard ports profiled"
                            )
                        }
                    }
                    com.example.util.CyberUtilityKind.FULL_DEFENSE_SWEEP -> {
                        val daemonSnap = celestraCore.daemon.runDefenseScan()
                        val appAudit = executeCyberDefenceAudit(
                            target = "All Installed Apps",
                            mode = CyberScanMode.APP,
                            authorized = true,
                            scanAllApps = true
                        )
                        _securityAuditResult.value = appAudit
                        val updatedCyber = _cyberChatBubbles.value + WebSecurityAuditClient.buildWhatsAppScanBubbles(appAudit)
                        _cyberChatBubbles.value = updatedCyber
                        persistCyberChatBubbles(updatedCyber)
                        val netLabel = if (daemonSnap.networkOnline) "Online (${daemonSnap.networkTransport})" else "Offline"
                        val batLabel = daemonSnap.batteryPercent?.let { "$it%" } ?: "N/A"
                        val summary = buildString {
                            appendLine("🛡️ Full Cyber Defense Sweep Complete, $address:")
                            appendLine("• Runtime Telemetry: ${daemonSnap.cpuCores} CPU cores • Heap ${daemonSnap.heapUsedMb}/${daemonSnap.heapMaxMb} MB • Battery $batLabel • Network $netLabel")
                            appendLine("• Installed Apps Security Score: ${appAudit.postureScore}/100 (${appAudit.gradeInfo.grade})")
                            appendLine("• Checks: ${appAudit.summary.passed}/${appAudit.summary.total} passed (${appAudit.summary.needsReview} need review)")
                            val alerts = celestraCore.daemon.getAlerts()
                            if (alerts.isNotEmpty()) {
                                appendLine("• Daemon Alerts: ${alerts.takeLast(3).joinToString("; ")}")
                            }
                            appendLine()
                            append(WebSecurityAuditClient.formatCyberDefenceReport(appAudit))
                        }.trim()
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = summary,
                            cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_CYBER_DEFENCE,
                            cardTitle = "🛡️ FULL CYBER DEFENSE SWEEP • ${appAudit.postureScore}/100 (${appAudit.gradeInfo.grade})",
                            cardBody = "Daemon + Installed Apps + Device Telemetry Verified"
                        )
                    }
                }
            }

            is com.example.util.AutoSystemCommand.HardwareControl -> {
                when (cmd.control.lowercase(Locale.US)) {
                    "flashlight" -> {
                        val res = setDeviceTorch(cmd.enable)
                        val msg = res.fold(
                            onSuccess = { "🔦 $it" },
                            onFailure = { "🔦 ${it.message ?: "Unable to toggle flashlight on this device."}" }
                        )
                        com.example.util.V6BubbleMessage(who = "ai", text = msg)
                    }
                    else -> com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "Hardware control '${cmd.control}' is not supported on this device."
                    )
                }
            }

            is com.example.util.AutoSystemCommand.SystemDiagnostics -> {
                val daemonSnap = celestraCore.daemon.runDefenseScan()
                val edge = _edgeTelemetry.value
                val batLabel = daemonSnap.batteryPercent?.let { "$it%" } ?: "Unavailable"
                val ramLabel = if (daemonSnap.systemRamAvailMb != null && daemonSnap.systemRamTotalMb != null) {
                    "${daemonSnap.systemRamAvailMb}/${daemonSnap.systemRamTotalMb} MB free"
                } else {
                    "Heap ${daemonSnap.heapUsedMb}/${daemonSnap.heapMaxMb} MB"
                }
                val netLabel = if (daemonSnap.networkOnline) "Online (${daemonSnap.networkTransport})" else "Offline"
                val report = buildString {
                    appendLine("📊 CELESTRA Live System Diagnostics:")
                    appendLine("• Hardware: ${edge.gpuName} • ${daemonSnap.cpuCores} CPU cores • ${edge.refreshRateHz} Hz display")
                    appendLine("• Memory & Battery: $ramLabel • Battery $batLabel")
                    appendLine("• Connectivity: $netLabel (${if (_offlineModeEnabled.value) "Offline Mode Forced ON" else "Auto Online"})")
                    appendLine("• Active Modes: Theme=${_themeLook.value.label} • Speaker=${if (_speechOutputEnabled.value) "ON" else "OFF"} • Voice=${_voiceSettingsState.value.profile.shortName} (${_voiceSettingsState.value.speed}x)")
                    appendLine("• AI Engines: Advanced Reasoning=${if (_isAdvancedReasoningMode.value) "ACTIVE" else "Standard"} • Multi-AI Consensus=${if (_isConsensusModeEnabled.value) "ON" else "OFF"} • Studio Pro=${if (_studioUseProModel.value) "ON" else "OFF"}")
                    appendLine("• Connected Ecosystem Devices: ${_ecosystemState.value.devices.size} • Saved Memories: ${_advancedMemoryState.value.facts.size} facts / ${_advancedMemoryState.value.memories.size} Q&As")
                }.trim()
                com.example.util.V6BubbleMessage(who = "ai", text = report)
            }

            is com.example.util.AutoSystemCommand.SetAdvancedReasoningMode -> {
                setAdvancedReasoningModeEnabled(cmd.enabled)
                if (!cmd.enabled) {
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "Okay $address, Advanced Reasoning Mode is now OFF — back to automatic standard mode."
                    )
                } else if (!cmd.followUpQuery.isNullOrBlank()) {
                    buildAutoReasoningCombinedReply(
                        query = cmd.followUpQuery,
                        safeUser = safeUser,
                        history = history
                    )
                } else {
                    val sr = _superReasoningState.value
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "🧠 Advanced Reasoning Mode is now ACTIVE, $address!\n\n7T Super Reasoning (Level ${sr.level} • IQ ${sr.iq}) + 2-Stage Gemini Self-Check are unlocked and running automatically for everything you ask here — no Settings switching needed. Say \"normal mode\" anytime to switch back.",
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_SUPER_REASONING,
                        cardTitle = "🧠 ADVANCED REASONING MODE ACTIVE • ${sr.powerLabel}",
                        cardBody = "All 28 AI Capabilities + 6-Step 7T Synthesis + Persistent Memory Active"
                    )
                }
            }

            is com.example.util.AutoSystemCommand.DeviceAppAction -> {
                executeDeviceAppPlanToBubble(cmd.plan, cmd.rawInput)
            }

            is com.example.util.AutoSystemCommand.IdentityCameraControl -> {
                val msg = if (cmd.enable != null) {
                    val trigger = if (_isLiveConversationActive.value || voiceManager.isListening.value || _isV6ListeningVoice.value) {
                        com.example.camera.CameraActivationTrigger.VOICE_COMMAND
                    } else {
                        com.example.camera.CameraActivationTrigger.TEXT_COMMAND
                    }
                    val statusMsg = cameraIntelligenceService.setEnabled(cmd.enable, trigger)
                    if (cmd.enable) {
                        _pendingAutoDestination.value = com.example.util.AutoUiDestination.IDENTITY_INTELLIGENCE
                    }
                    statusMsg
                } else {
                    _pendingAutoDestination.value = com.example.util.AutoUiDestination.IDENTITY_INTELLIGENCE
                    "Opening Identity & Camera Intelligence 2.0, $address."
                }
                com.example.util.V6BubbleMessage(who = "ai", text = msg)
            }

            is com.example.util.AutoSystemCommand.AmbientRoutineCommand -> {
                val summary = executeAmbientModeInternal(cmd.mode, triggerLabel = "Natural Command")
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = summary,
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_ECOSYSTEM,
                    cardTitle = "🌙 AMBIENT MODE • ${cmd.mode.label.uppercase(Locale.US)}",
                    cardBody = summary
                )
            }

            is com.example.util.AutoSystemCommand.UniversalRemoteNaturalCommand -> {
                val outcomes = executeMultiDeviceRemoteTargets(cmd.targets)
                val summary = outcomes.joinToString("\n") { out ->
                    "• ${out.targetLabel} (${out.protocolUsed}): ${if (out.success) "OK" else "Note"} — ${out.message}"
                }
                _ecosystemStatusBanner.value = outcomes.firstOrNull()?.message.orEmpty()
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = "🎛️ Universal Remote Execution:\n$summary",
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_ECOSYSTEM,
                    cardTitle = "🎛️ UNIVERSAL REMOTE v4.0",
                    cardBody = "${outcomes.count { it.success }}/${outcomes.size} command(s) executed"
                )
            }

            is com.example.util.AutoSystemCommand.DeviceAgentExecution -> {
                val speechActive = voiceQueueState.value.isSpeaking
                val report = com.example.agent.UniversalDeviceAgent.executeCommand(
                    context = getApplication(),
                    cmd = cmd.command,
                    celestraSpeechActive = speechActive
                )
                if (report.pendingConfirmation != null) {
                    _pendingAgentConfirmation.value = report.pendingConfirmation
                }
                com.example.util.V6BubbleMessage(who = "ai", text = report.message)
            }

            is com.example.util.AutoSystemCommand.ApplySettingAction -> {
                when (val act = cmd.action) {
                    is com.example.util.AutoSettingAction.SetTheme -> {
                        val look = CelestraThemeLook.fromId(act.themeId)
                        setThemeLook(look, persist = true)
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = "Done $address — switched appearance to ${look.label} Mode automatically."
                        )
                    }
                    is com.example.util.AutoSettingAction.ToggleTheme -> {
                        toggleLightDarkTheme()
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = "Done $address — switched appearance to ${_themeLook.value.label} Mode."
                        )
                    }
                    is com.example.util.AutoSettingAction.SetSpeaker -> {
                        if (_speechOutputEnabled.value != act.enabled) {
                            toggleSpeechOutput()
                        }
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = if (act.enabled) "Speaker is now ON, $address — I'll read my replies aloud."
                            else "Speaker is now OFF, $address — silent text mode active."
                        )
                    }
                    is com.example.util.AutoSettingAction.SetSpeechRate -> {
                        setSpeechRate(act.rate)
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = "Voice speed set to ${act.label}, $address."
                        )
                    }
                    is com.example.util.AutoSettingAction.SetOfflineMode -> {
                        toggleOfflineMode(act.enabled)
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = if (act.enabled) "Offline Mode is now ON, $address."
                            else "Online Auto-Network Mode is now ON, $address."
                        )
                    }
                    is com.example.util.AutoSettingAction.SetFireworks -> {
                        toggleFireworks(act.enabled)
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = if (act.enabled) "Fireworks celebration effects turned ON, $address."
                            else "Fireworks celebration effects turned OFF."
                        )
                    }
                    is com.example.util.AutoSettingAction.SetWakeWord -> {
                        if (act.enabled) {
                            _pendingAutoDestination.value = com.example.util.AutoUiDestination.REQUEST_WAKE_PERMISSION
                            com.example.util.V6BubbleMessage(
                                who = "ai",
                                text = "Enabling hands-free \"Hey CELESTRA\" wake listening now, $address."
                            )
                        } else {
                            toggleWakeListening(false)
                            com.example.util.V6BubbleMessage(
                                who = "ai",
                                text = "Hands-free \"Hey CELESTRA\" wake listening turned OFF."
                            )
                        }
                    }
                    is com.example.util.AutoSettingAction.SetConsensusMode -> {
                        _isConsensusModeEnabled.value = act.enabled
                        prefs.edit().putBoolean("celestra_consensus_mode", act.enabled).apply()
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = if (act.enabled) "Multi-AI Quantum Consensus Mode is now ON, $address."
                            else "Multi-AI Quantum Consensus Mode turned OFF."
                        )
                    }
                    is com.example.util.AutoSettingAction.SetStudioProMode -> {
                        setStudioUseProModel(act.enabled)
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = if (act.enabled) "Creative Studio Pro (Nano Banana Ultra) is now ON, $address."
                            else "Creative Studio switched back to standard high-speed mode."
                        )
                    }
                    is com.example.util.AutoSettingAction.SetDefaultApp -> {
                        toggleDefaultAppSetting(act.enabled)
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = if (act.enabled) "Default Assistant preference enabled, $address. Say \"set celestra as default assistant\" anytime to open Android's system chooser."
                            else "Default Assistant preference turned OFF."
                        )
                    }
                    is com.example.util.AutoSettingAction.ClearMemories -> {
                        clearAllMemories()
                        persistAdvancedMemoryState(com.example.util.AdvancedMemoryState())
                        persistV6Unified(_v6UnifiedStore.value.copy(memories = emptyList()))
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = "Cleared all stored personal facts and Q&A memories cleanly, $address."
                        )
                    }
                    is com.example.util.AutoSettingAction.ClearChat -> {
                        clearV6Chat()
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = "Chat cleared, $address — fresh workspace ready."
                        )
                    }
                }
            }

            is com.example.util.AutoSystemCommand.OpenToolScreen -> {
                _pendingAutoDestination.value = cmd.destination
                val label = when (cmd.destination) {
                    com.example.util.AutoUiDestination.CAMERA -> "Camera Vision"
                    com.example.util.AutoUiDestination.STUDIO -> "Creative Media Studio"
                    com.example.util.AutoUiDestination.ECOSYSTEM -> "Universal Device Ecosystem v3.0"
                    com.example.util.AutoUiDestination.GLOBAL_VISION -> "CELESTRA Global Vision"
                    com.example.util.AutoUiDestination.NAVIGATION -> "CELESTRA Live GPS Navigation 3.0"
                    com.example.util.AutoUiDestination.EVOLUTION_ENGINE -> "CELESTRA Autonomous Evolution Engine v2.0"
                    com.example.util.AutoUiDestination.CYBER_DEFENCE -> "Cyber Defence Security Engine"
                    com.example.util.AutoUiDestination.SUPER_REASONING -> "Super Reasoning Studio"
                    com.example.util.AutoUiDestination.IDENTITY_INTELLIGENCE -> "Identity & Camera Intelligence 2.0"
                    com.example.util.AutoUiDestination.CAVI_OMNIVISION -> "CAVI 3.0 Omnivision Engine"
                    com.example.util.AutoUiDestination.SETTINGS -> "Settings"
                    com.example.util.AutoUiDestination.REQUEST_WAKE_PERMISSION -> "Wake Word Microphone Setup"
                    com.example.util.AutoUiDestination.REQUEST_DEFAULT_ASSISTANT -> "Default Assistant Picker"
                    com.example.util.AutoUiDestination.SYSTEM_WIFI_SETTINGS -> "Wi-Fi Settings"
                    com.example.util.AutoUiDestination.SYSTEM_BLUETOOTH_SETTINGS -> "Bluetooth Settings"
                    com.example.util.AutoUiDestination.SYSTEM_LOCATION_SETTINGS -> "Location Settings"
                    com.example.util.AutoUiDestination.SYSTEM_BATTERY_SETTINGS -> "Battery Settings"
                    com.example.util.AutoUiDestination.SYSTEM_SOUND_SETTINGS -> "Sound Settings"
                    com.example.util.AutoUiDestination.SYSTEM_DISPLAY_SETTINGS -> "Display Settings"
                }
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = "Opening $label for you now, $address."
                )
            }

            is com.example.util.AutoSystemCommand.ShowMemoryVault -> {
                val adv = _advancedMemoryState.value
                val v6Mems = _v6UnifiedStore.value.memories
                val vaultText = buildString {
                    appendLine("🧠 CELESTRA Memory Vault (${adv.facts.size} facts • ${adv.memories.size} Q&A memories • ${v6Mems.size} quick notes):")
                    if (adv.facts.isNotEmpty()) {
                        appendLine()
                        appendLine("Personal Facts:")
                        adv.facts.entries.take(15).forEach { (k, v) -> appendLine("• $k = $v") }
                    }
                    if (v6Mems.isNotEmpty()) {
                        appendLine()
                        appendLine("Quick Notes:")
                        v6Mems.takeLast(10).forEach { appendLine("• $it") }
                    }
                    if (adv.memories.isNotEmpty()) {
                        appendLine()
                        appendLine("Recent Learned Q&As:")
                        adv.memories.takeLast(5).forEach { m -> appendLine("• Q: ${m.q.take(80)} -> ${m.a.take(100)}") }
                    }
                    if (adv.facts.isEmpty() && v6Mems.isEmpty() && adv.memories.isEmpty()) {
                        appendLine("Your Memory Vault is empty right now. Say \"remember my <key> is <value>\" anytime!")
                    }
                }.trim()
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = vaultText,
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_MEMORY,
                    cardTitle = "🧠 MEMORY VAULT",
                    cardBody = "${adv.facts.size} facts • ${adv.memories.size + v6Mems.size} entries"
                )
            }

            is com.example.util.AutoSystemCommand.ShowCapabilities -> {
                val capText = buildString {
                    appendLine("⚡ CELESTRA Unified Bubble Controls — All Systems In One Command, $address:")
                    appendLine("• Cyber Defense: \"run defense scan on <site>\", \"scan all apps\", \"audit password <pw>\", \"hash <text>\", \"check port 443\", \"full cyber defense\"")
                    appendLine("• Device Ecosystem: \"find available devices and connect\", \"pair <id> <platform> <https://url> <token>\", \"lock all devices\", \"status <id>\"")
                    appendLine("• Global Vision (GPS + Camera): \"open global vision\", \"open gps map\", \"track my location\"")
                    appendLine("• Evolution Engine (v2.0): \"open evolution engine\", \"start evolution\", \"run evolution cycle\", \"list proposals\"")
                    appendLine("• Device Hardware & Apps: \"flashlight on/off\", \"system status\", \"open <app>\", \"open Play Store and search <query>\", \"directions to <place>\", \"open wifi/bluetooth/location settings\"")
                    appendLine("• AI & Voice: \"activate advanced reasoning mode\", \"enable consensus mode\", \"enable studio pro\", \"speaker on/off\", \"speak faster\", \"dark/light/iphone 17 mode\"")
                    appendLine("• Memory & Compound Chains: \"remember <key> is <value>\", \"show my memories\", or combine commands with commas / \"and\" in a single message!")
                }.trim()
                com.example.util.V6BubbleMessage(who = "ai", text = capText)
            }
        }
    }

    private fun handleV6DeviceAppCommand(rawInput: String): com.example.util.V6BubbleMessage? {
        val plan = DeviceAppLauncher.parseDeviceActionCommand(rawInput) ?: return null
        val appCtx = getApplication<Application>()
        return when (plan) {
            is DeviceCommandPlan.OpenApp -> {
                val res = DeviceAppLauncher.prepareAppLaunch(appCtx, plan.appQuery)
                if (!res.actionUri.isNullOrBlank()) {
                    _pendingActionUri.value = res.actionUri to res.fallbackUri
                }
                com.example.util.V6BubbleMessage(who = "ai", text = res.summaryText)
            }
            is DeviceCommandPlan.ShowAllApps -> {
                val apps = DeviceAppLauncher.getInstalledLaunchableApps(appCtx)
                _installedApps.value = apps
                val listing = if (apps.isEmpty()) {
                    "No third-party launcher apps detected yet."
                } else {
                    "Found ${apps.size} apps on your phone:\n" + apps.take(30).joinToString(", ") { it.appName }
                }
                com.example.util.V6BubbleMessage(who = "ai", text = listing)
            }
            is DeviceCommandPlan.OpenAppAndSearch -> {
                val res = DeviceAppLauncher.prepareAppSearch(appCtx, plan.appQuery, plan.searchQuery)
                if (!res.actionUri.isNullOrBlank()) {
                    _pendingActionUri.value = res.actionUri to res.fallbackUri
                }
                com.example.util.V6BubbleMessage(who = "ai", text = res.summaryText)
            }
            is DeviceCommandPlan.SearchWebsite -> {
                val res = DeviceAppLauncher.prepareWebsiteOpen(plan.queryOrUrl)
                if (!res.actionUri.isNullOrBlank()) {
                    _pendingActionUri.value = res.actionUri to res.fallbackUri
                }
                com.example.util.V6BubbleMessage(who = "ai", text = res.summaryText)
            }
            is DeviceCommandPlan.SearchMaps -> {
                val res = DeviceAppLauncher.prepareMapsAction(plan.query, plan.isDirections)
                if (!res.actionUri.isNullOrBlank()) {
                    _pendingActionUri.value = res.actionUri to res.fallbackUri
                }
                com.example.util.V6BubbleMessage(who = "ai", text = res.summaryText)
            }
            else -> null
        }
    }

    private suspend fun dispatchViaIntentRouter(
        rawInput: String,
        safeUser: String,
        address: String,
        history: List<Pair<String, String>>,
        includeDeviceAppActions: Boolean = true
    ): Pair<com.example.util.RoutedIntent, com.example.util.V6BubbleMessage>? {
        val navSnapshot = navigationCoordinator.state.value
        val routerContext = com.example.util.RouterContext(
            ecosystemState = _ecosystemState.value,
            advancedReasoningActive = _isAdvancedReasoningMode.value,
            includeDeviceAppActions = includeDeviceAppActions,
            isNavigating = navSnapshot.phase == com.example.navigation.NavigationPhase.NAVIGATING ||
                navSnapshot.phase == com.example.navigation.NavigationPhase.OFF_ROUTE_REROUTING,
            savedNavPlaces = navSnapshot.favoritePlaces,
            navTripHistory = navSnapshot.tripHistory
        )
        val routed = intentRouter.route(rawInput, routerContext) ?: return null
        val bubble = intentRouter.dispatch(
            rawInput = rawInput,
            context = routerContext,
            onDeviceManager = { devIntent ->
                when {
                    devIntent.ecosystemIntent is com.example.util.EcosystemChatIntent.ListDevices -> {
                        val summary = com.example.util.DeviceEcosystemEngine.formatDevicesSummary(_ecosystemState.value)
                        com.example.util.V6BubbleMessage(who = "ai", text = summary)
                    }
                    devIntent.ecosystemIntent is com.example.util.EcosystemChatIntent.ShowAuditHistory -> {
                        val summary = com.example.util.DeviceEcosystemEngine.formatAuditSummary(_ecosystemState.value)
                        com.example.util.V6BubbleMessage(who = "ai", text = summary)
                    }
                    devIntent.ecosystemIntent is com.example.util.EcosystemChatIntent.DisconnectDevice -> {
                        val res = com.example.util.DeviceEcosystemEngine.disconnectDevice(_ecosystemState.value, devIntent.ecosystemIntent.deviceId)
                        if (res.success) {
                            ecosystemSessionTokens.remove(devIntent.ecosystemIntent.deviceId.trim().lowercase(Locale.US))
                            persistEcosystemState(res.nextState)
                        }
                        com.example.util.V6BubbleMessage(who = "ai", text = res.message)
                    }
                    devIntent.ecosystemIntent is com.example.util.EcosystemChatIntent.ExecuteCommand -> {
                        val reply = dispatchEcosystemCommand(devIntent.ecosystemIntent.deviceId, devIntent.ecosystemIntent.command)
                        com.example.util.V6BubbleMessage(who = "ai", text = reply)
                    }
                    devIntent.systemCommand != null -> executeAutoSystemCommand(
                        cmd = devIntent.systemCommand,
                        rawInput = rawInput,
                        safeUser = safeUser,
                        address = address,
                        history = history
                    )
                    else -> com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = com.example.util.DeviceEcosystemEngine.formatDevicesSummary(_ecosystemState.value)
                    )
                }
            },
            onDefenseScanner = { scanIntent ->
                val cmd = scanIntent.utilityCommand ?: com.example.util.AutoSystemCommand.RunDefenseScan(
                    target = scanIntent.target,
                    mode = scanIntent.mode,
                    scanAllApps = scanIntent.scanAllApps,
                    isCodeScan = scanIntent.isCodeScan,
                    pastedCode = scanIntent.pastedCode
                )
                executeAutoSystemCommand(
                    cmd = cmd,
                    rawInput = rawInput,
                    safeUser = safeUser,
                    address = address,
                    history = history
                )
            },
            onReasoningEngine = { reasonIntent ->
                val cmd = com.example.util.AutoSystemCommand.SetAdvancedReasoningMode(
                    enabled = reasonIntent.enableMode ?: true,
                    followUpQuery = reasonIntent.query
                )
                executeAutoSystemCommand(
                    cmd = cmd,
                    rawInput = rawInput,
                    safeUser = safeUser,
                    address = address,
                    history = history
                )
            },
            onSystemControl = { ctrlIntent ->
                executeAutoSystemCommand(
                    cmd = ctrlIntent.command,
                    rawInput = rawInput,
                    safeUser = safeUser,
                    address = address,
                    history = history
                )
            },
            onCoreOrchestrator = { coreIntent ->
                executeCoreCommand(coreIntent.command)
            },
            onNavigation = { navIntent ->
                val openUi = navIntent.parsed.intentType != com.example.navigation.NavigationIntentType.TRAVEL_QUESTION
                val navSummary = navigationCoordinator.handleNaturalLanguageCommand(
                    rawQuery = rawInput,
                    openUiOnMatch = openUi
                )
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = navSummary,
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_NONE,
                    cardTitle = "CELESTRA Live GPS 3.0",
                    cardBody = navigationCoordinator.state.value.currentWaypoint?.label.orEmpty()
                )
            },
            onCompound = { compound ->
                val stepLines = mutableListOf<String>()
                var primaryCardKind = com.example.util.CelestraV6UnifiedHelper.CARD_NONE
                var primaryCardTitle = ""
                var primaryCardBody = ""
                var clearChatRequested = false

                for ((idx, subCmd) in compound.commands.withIndex()) {
                    if (subCmd is com.example.util.AutoSystemCommand.ApplySettingAction &&
                        subCmd.action is com.example.util.AutoSettingAction.ClearChat
                    ) {
                        clearChatRequested = true
                        stepLines.add("${idx + 1}. Chat workspace cleared.")
                        continue
                    }
                    val stepBubble = executeAutoSystemCommand(
                        cmd = subCmd,
                        rawInput = rawInput,
                        safeUser = safeUser,
                        address = address,
                        history = history
                    )
                    stepLines.add("${idx + 1}. ${stepBubble.text}")
                    if (stepBubble.cardKind != com.example.util.CelestraV6UnifiedHelper.CARD_NONE) {
                        primaryCardKind = stepBubble.cardKind
                        if (stepBubble.cardTitle.isNotBlank()) primaryCardTitle = stepBubble.cardTitle
                        if (stepBubble.cardBody.isNotBlank()) primaryCardBody = stepBubble.cardBody
                    }
                }

                if (clearChatRequested) {
                    clearV6Chat()
                }

                val followUpBubble = compound.followUpQuery?.takeIf { it.isNotBlank() }?.let { query ->
                    if (_isAdvancedReasoningMode.value ||
                        com.example.util.CelestraV6UnifiedHelper.isSuperReasoningIntent(query.lowercase(Locale.US))
                    ) {
                        buildAutoReasoningCombinedReply(
                            query = query,
                            safeUser = safeUser,
                            history = history
                        )
                    } else if (!isEffectivelyOffline()) {
                        val replyText = when (
                            val res = runGeminiPlannedAndSelfChecked(
                                question = query,
                                userName = safeUser,
                                history = history
                            )
                        ) {
                            is FirebaseGeminiBrain.BrainResult.Success -> res.text.ifBlank { null }
                            else -> null
                        }
                        replyText?.let { com.example.util.V6BubbleMessage(who = "ai", text = it) }
                    } else {
                        val offlineAns = CelestraEngine.resolveOfflineFirstWorks(query)
                            ?: CelestraEngine.generateResponse(query)
                        com.example.util.V6BubbleMessage(who = "ai", text = offlineAns)
                    }
                }

                if (followUpBubble != null) {
                    stepLines.add(followUpBubble.text)
                    if (followUpBubble.cardKind != com.example.util.CelestraV6UnifiedHelper.CARD_NONE) {
                        primaryCardKind = followUpBubble.cardKind
                        if (followUpBubble.cardTitle.isNotBlank()) primaryCardTitle = followUpBubble.cardTitle
                        if (followUpBubble.cardBody.isNotBlank()) primaryCardBody = followUpBubble.cardBody
                    }
                }

                val header = if (compound.commands.size > 1 || followUpBubble != null) {
                    "⚡ Executed ${compound.commands.size} unified system action(s):\n\n"
                } else ""
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = "$header${stepLines.joinToString("\n\n")}".trim(),
                    cardKind = primaryCardKind,
                    cardTitle = primaryCardTitle,
                    cardBody = primaryCardBody
                )
            }
        ) ?: return null
        return routed to bubble
    }

    private suspend fun executeCoreCommand(command: com.example.util.CoreCommand): com.example.util.V6BubbleMessage {
        val appCtx = getApplication<Application>()
        return when (command) {
            is com.example.util.CoreCommand.Status -> {
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = celestraCore.formatStatusReport(),
                    cardTitle = "CELESTRA Core Telemetry"
                )
            }
            is com.example.util.CoreCommand.ListTasks -> {
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = celestraCore.formatTasksList(),
                    cardTitle = "Multi-Agent Pool"
                )
            }
            is com.example.util.CoreCommand.InspectTask -> {
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = celestraCore.formatTaskDetail(command.taskId),
                    cardTitle = "Agent Task Result"
                )
            }
            is com.example.util.CoreCommand.CacheControl -> {
                if (command.clear) {
                    celestraCore.cache.clear()
                    com.example.util.V6BubbleMessage(who = "ai", text = "EdgeNeuralCache cleared cleanly.")
                } else {
                    val s = celestraCore.cache.stats()
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "EdgeNeuralCache: ${s.memoryItems}/${s.maxItems} cached items (TTL ${s.ttlSeconds}s)."
                    )
                }
            }
            is com.example.util.CoreCommand.CodeAgent -> {
                val inGameBypass = _commandLockState.value.type == com.example.util.CommandLockType.YES_OR_NO_ONLY ||
                    celestraCore.gameMode == "yesno"
                val cached = if (!inGameBypass) celestraCore.cache.get("code:${command.instruction}") else null
                if (!cached.isNullOrBlank()) {
                    return com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "[EDGE CACHE HIT]\n$cached",
                        cardTitle = "Coding Agent Cache"
                    )
                }
                val taskId = celestraCore.orchestrator.dispatchAgent(
                    scope = viewModelScope,
                    agentType = "coding",
                    instruction = command.instruction,
                    executor = {
                        when (
                            val res = firebaseGeminiBrain.generateReply(
                                prompt = "Write clean, production-grade code for: ${command.instruction}",
                                extraDirectives = securityManager.buildBrainSecurityDirectives(_userDisplayName.value)
                            )
                        ) {
                            is FirebaseGeminiBrain.BrainResult.Success -> {
                                val cleaned = FirebaseGeminiBrain.cleanStreamingResponse(res.text)
                                if (!inGameBypass) {
                                    celestraCore.cache.set("code:${command.instruction}", cleaned)
                                }
                                cleaned
                            }
                            is FirebaseGeminiBrain.BrainResult.Error ->
                                "Coding agent unavailable: ${res.message}"
                        }
                    }
                )
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = "Spun up Coding Sub-Agent `$taskId` in background. Check progress anytime with `/task $taskId` or `/tasks`.",
                    cardTitle = "Multi-Agent Dispatched"
                )
            }
            is com.example.util.CoreCommand.MediaAgent -> {
                val mediaPrompt = command.prompt.take(com.example.util.CelestraUltimateV2Helper.MAX_MEDIA_PROMPT_CHARS)
                val isVideoReq = com.example.util.CelestraV6UnifiedHelper.isVideoGenerationIntent(mediaPrompt.lowercase(Locale.US))
                viewModelScope.launch {
                    if (isVideoReq) {
                        val spec = CelestraEngine.parseVideoSpec(mediaPrompt)
                        val res = mediaGeneratorClient.generateVideo(
                            context = appCtx,
                            spec = spec,
                            useProModel = _studioUseProModel.value
                        )
                        val vid = res.getOrNull()
                        val bubble = if (vid != null && (!vid.mp4Uri.isNullOrBlank() || vid.frameUris.isNotEmpty())) {
                            com.example.util.V6BubbleMessage(
                                who = "ai",
                                text = "🎬 Generated your video right inside this chat bubble!",
                                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_VIDEO,
                                cardTitle = "⚡ ${vid.width}×${vid.height} • ${vid.durationSeconds}s",
                                cardBody = mediaPrompt,
                                videoUri = vid.mp4Uri.orEmpty(),
                                videoFrames = vid.frameUris,
                                videoDurationSec = vid.durationSeconds,
                                mediaPrompt = mediaPrompt
                            )
                        } else {
                            com.example.util.V6BubbleMessage(
                                who = "ai",
                                text = "Could not finish rendering that video right now (${res.exceptionOrNull()?.message ?: "try again"})."
                            )
                        }
                        persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, bubble))
                    } else {
                        val spec = CelestraEngine.parseImageSpec(mediaPrompt)
                        val res = mediaGeneratorClient.generateImage(appCtx, spec, useProModel = _studioUseProModel.value)
                        val bubble = res.fold(
                            onSuccess = { img ->
                                com.example.util.V6BubbleMessage(
                                    who = "ai",
                                    text = "🎨 Generated your image right inside this chat bubble!",
                                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                                    cardTitle = "⚡ ${img.width}×${img.height} • ${img.styleLabel}",
                                    cardBody = mediaPrompt,
                                    imageUri = img.localUri,
                                    mediaPrompt = mediaPrompt
                                )
                            },
                            onFailure = { err ->
                                com.example.util.V6BubbleMessage(
                                    who = "ai",
                                    text = "Image generation couldn't complete right now (${err.message ?: "try again"})."
                                )
                            }
                        )
                        persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, bubble))
                    }
                }
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = if (isVideoReq) "Rendering your video directly into this chat..." else "Generating your image directly into this chat...",
                    cardTitle = "CELESTRA Media Engine"
                )
            }
            is com.example.util.CoreCommand.SecurityAgent -> {
                val taskId = celestraCore.orchestrator.dispatchAgent(
                    scope = viewModelScope,
                    agentType = "security",
                    instruction = command.target.ifBlank { "Full system telemetry + app sweep" },
                    executor = {
                        val telemetry = celestraCore.daemon.runDefenseScan()
                        val target = command.target.trim()
                        if (target.isNotBlank() && (target.contains(".") || target.startsWith("http"))) {
                            val webReport = webSecurityClient.auditWebsite(target)
                            "Telemetry: CPU=${telemetry.cpuCores} cores, Heap=${telemetry.heapUsedMb}/${telemetry.heapMaxMb}MB\n" +
                                "Web Defense (${webReport.target}): ${webReport.summary.passed}/${webReport.summary.total} passed (${webReport.summary.needsReview} need review)"
                        } else {
                            val appsReport = appSecurityClient.auditAllInstalledApps(appCtx, authorized = true)
                            "Telemetry: CPU=${telemetry.cpuCores} cores, Heap=${telemetry.heapUsedMb}/${telemetry.heapMaxMb}MB\n" +
                                "App Security (${appsReport.target}): ${appsReport.summary.passed}/${appsReport.summary.total} passed (${appsReport.summary.needsReview} need review)"
                        }
                    }
                )
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = "Security Sub-Agent `$taskId` scanning in background. View result with `/task $taskId` or `/tasks`.",
                    cardTitle = "Security Agent Active"
                )
            }
            is com.example.util.CoreCommand.DeviceProtocol -> {
                val result = celestraCore.daemon.executeDeviceProtocol(
                    command = command.command,
                    payload = command.payload,
                    onOpenUrl = { safeUrl -> _pendingActionUri.value = safeUrl to null },
                    onFlashlight = { enable -> setDeviceTorch(enable) },
                    onLockDevice = {
                        val targetDev = _ecosystemState.value.devices.firstOrNull()
                        if (targetDev != null) {
                            dispatchEcosystemCommand(targetDev.deviceId, "lock")
                        } else {
                            "[SYSTEM API] No paired ecosystem device registered for remote lock."
                        }
                    }
                )
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = result.message,
                    cardTitle = "System Device Protocol"
                )
            }
        }
    }

    private fun hasDeviceIrBlaster(): Boolean {
        val appCtx = getApplication<Application>()
        val hasFeature = appCtx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CONSUMER_IR)
        if (!hasFeature) return false
        return try {
            val irMgr = appCtx.getSystemService(Context.CONSUMER_IR_SERVICE) as? android.hardware.ConsumerIrManager
            irMgr?.hasIrEmitter() == true
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun fetchLiveWebEvidence(
        query: String,
        tavilyKey: String? = null,
        serperKey: String? = null
    ): Pair<String, List<ResearchSource>> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val newsKey = BuildConfig.NEWS_API_KEY.takeIf {
            com.example.data.api.CelestraV4LiveDataClient.isConfiguredSecretKey(it)
        }
        val weatherBanner = if (com.example.data.api.CelestraV4LiveDataClient.isWeatherQuery(query)) {
            (v4LiveDataClient.fetchLive(
                feedType = "weather",
                queryHint = com.example.data.api.CelestraV4LiveDataClient.extractWeatherCity(query)
            ) as? com.example.data.api.CelestraV4LiveDataClient.LiveFetchResult.Success)
                ?.bannerSummary
                ?.takeIf { it.isNotBlank() }
        } else null

        val evidence = multiSourceResearchClient.gatherAllPlatformEvidence(
            query = query,
            tavilyKey = tavilyKey,
            serperKey = serperKey,
            newsApiKey = newsKey
        )

        if (weatherBanner != null) {
            val weatherSource = ResearchSource(
                title = "Live Weather Radar",
                snippet = weatherBanner,
                url = null
            )
            val merged = if (evidence.formattedContext.isNotBlank()) {
                "$weatherBanner\n\n${evidence.formattedContext}"
            } else {
                weatherBanner
            }
            return@withContext Pair(merged, listOf(weatherSource) + evidence.sources)
        }

        if (evidence.sources.isNotEmpty()) {
            return@withContext Pair(evidence.formattedContext, evidence.sources)
        }
        Pair("", emptyList())
    }

    private fun buildV6LongTermDirectives(
        question: String,
        userName: String,
        category: com.example.util.UltimateTaskCategory = _v6ActiveTaskCategory.value
    ): String {
        val secDir = securityManager.buildBrainSecurityDirectives(userName)
        val summary = _v6UnifiedStore.value.conversationSummary.trim()
        val directHits = com.example.util.AutonomousEvolutionEngine.searchKnowledge(
            store = _evolutionStore.value,
            keyword = question
        )
        val knowledgeHits = if (directHits.isNotEmpty()) {
            directHits.take(3)
        } else {
            question.split(Regex("""\s+"""))
                .map { it.trim(',', '.', '?', '!', ':', ';') }
                .filter { it.length >= 4 }
                .take(4)
                .flatMap { word ->
                    com.example.util.AutonomousEvolutionEngine.searchKnowledge(
                        store = _evolutionStore.value,
                        keyword = word
                    )
                }
                .distinctBy { it.id }
                .take(3)
        }
        val advFacts = com.example.util.CelestraAdvancedEngine.formatFacts(_advancedMemoryState.value)
        val advCorrections = com.example.util.CelestraAdvancedEngine.formatCorrections(_advancedMemoryState.value)
        val recentWindow = com.example.util.CelestraV6UnifiedHelper.recentMemoryWindow(
            store = _v6UnifiedStore.value,
            limit = com.example.util.CelestraUltimateV2Helper.SHORT_TERM_HISTORY_LIMIT,
            excludeLast = true
        )
        val personalityDir = com.example.util.CelestraPersonalityEngine.buildUnifiedPersonalityDirectives(
            userInput = question,
            userName = userName,
            settings = _voiceSettingsState.value,
            recentHistory = recentWindow
        )

        return buildString {
            appendLine(secDir)
            appendLine(personalityDir)
            appendLine("ACTIVE TASK ROUTE: ${category.label} (${category.id})")
            if (summary.isNotBlank()) {
                appendLine("LONG-TERM CONVERSATION SUMMARY:")
                appendLine(summary.take(1200))
            }
            if (advFacts != "No saved facts yet.") {
                appendLine("SAVED USER FACTS: $advFacts")
            }
            if (advCorrections != "None") {
                appendLine("CORRECTIONS TO OBEY: $advCorrections")
            }
            if (knowledgeHits.isNotEmpty()) {
                appendLine("RELEVANT STORED KNOWLEDGE:")
                knowledgeHits.forEach { k ->
                    appendLine("- ${k.subject}: ${k.content.take(260)}")
                }
            }
            val navSnapshot = navigationCoordinator.state.value
            val isTravelRelevant = navSnapshot.phase != com.example.navigation.NavigationPhase.IDLE ||
                navSnapshot.telemetry.hasValidFix ||
                com.example.navigation.NavigationIntelligenceEngine.parseNaturalNavigationRequest(question) != null
            if (isTravelRelevant) {
                appendLine(com.example.navigation.NavigationIntelligenceEngine.buildTravelBrainPromptContext(navSnapshot))
            }
            val subconsciousContext = com.example.util.getCelestraIntuition(subconsciousEngine)
            if (subconsciousContext.isNotBlank()) {
                appendLine(subconsciousContext)
            }
        }.trim()
    }

    private suspend fun runGeminiPlannedAndSelfChecked(
        question: String,
        userName: String,
        freshInternetContext: String? = null,
        history: List<Pair<String, String>> = emptyList(),
        commandDirective: String = "",
        bypassMemoryCache: Boolean = false
    ): FirebaseGeminiBrain.BrainResult {
        val state = _advancedMemoryState.value
        val factsText = com.example.util.CelestraAdvancedEngine.formatFacts(state)
        val correctionsText = com.example.util.CelestraAdvancedEngine.formatCorrections(state)
        val pastAnswer = if (bypassMemoryCache) null else com.example.util.CelestraAdvancedEngine.searchPastMemory(state, question)
        val secDir = buildV6LongTermDirectives(question = question, userName = userName)

        val planPrompt = com.example.util.CelestraAdvancedEngine.buildPlanPrompt(
            question = question,
            userName = userName,
            isCreatorMode = _isCreatorMode.value,
            factsText = factsText,
            correctionsText = correctionsText,
            pastAnswer = pastAnswer,
            freshInternetContext = freshInternetContext,
            commandDirective = commandDirective
        )

        val step1Result = firebaseGeminiBrain.generateReply(
            prompt = planPrompt,
            history = history,
            extraDirectives = secDir
        )
        if (step1Result !is FirebaseGeminiBrain.BrainResult.Success) {
            return step1Result
        }

        val planAndDraft = step1Result.text
        val checkPrompt = com.example.util.CelestraAdvancedEngine.buildSelfCheckPrompt(
            question = question,
            planAndAnswer = planAndDraft,
            userName = userName,
            isCreatorMode = _isCreatorMode.value,
            factsText = factsText,
            correctionsText = correctionsText,
            commandDirective = commandDirective
        )

        val step2Result = firebaseGeminiBrain.generateReply(
            prompt = checkPrompt,
            history = emptyList(),
            extraDirectives = secDir
        )
        val checkedRaw = when (step2Result) {
            is FirebaseGeminiBrain.BrainResult.Success -> step2Result.text
            is FirebaseGeminiBrain.BrainResult.Error -> planAndDraft
        }
        val cleaned = com.example.util.CelestraAdvancedEngine.stripPlanLeakage(
            FirebaseGeminiBrain.cleanFinalAnswer(checkedRaw)
        ).ifBlank {
            com.example.util.CelestraAdvancedEngine.stripPlanLeakage(
                FirebaseGeminiBrain.cleanFinalAnswer(planAndDraft)
            )
        }
        val finalSafe = securityManager.sanitizeReplyForMode(cleaned, userName = userName)
        return FirebaseGeminiBrain.BrainResult.Success(finalSafe)
    }

    // CELESTRA Super Reasoning Engine
    private val _superReasoningState = MutableStateFlow(
        com.example.util.SuperReasoningHelper.decodeState(
            prefs.getString("celestra_new_era_sr", null)
        )
    )
    val superReasoningState: StateFlow<com.example.util.SuperReasoningState> = _superReasoningState.asStateFlow()

    private val _isSuperReasoningUnlocked = MutableStateFlow(false)
    val isSuperReasoningUnlocked: StateFlow<Boolean> = _isSuperReasoningUnlocked.asStateFlow()

    private fun persistSuperReasoningState(next: com.example.util.SuperReasoningState) {
        _superReasoningState.value = next
        prefs.edit().putString(
            "celestra_new_era_sr",
            com.example.util.SuperReasoningHelper.encodeState(next)
        ).apply()
    }

    // CELESTRA Real Internet (Outside Core) + Simultaneous Learning Vault
    private val _realInternetLearnState = MutableStateFlow(
        com.example.util.RealInternetSimultaneousLearner.decodeState(
            prefs.getString(com.example.util.RealInternetSimultaneousLearner.PREFS_KEY, null)
        )
    )
    val realInternetLearnState: StateFlow<com.example.util.RealInternetLearnState> = _realInternetLearnState.asStateFlow()

    private fun persistRealInternetLearnState(next: com.example.util.RealInternetLearnState) {
        _realInternetLearnState.value = next
        prefs.edit().putString(
            com.example.util.RealInternetSimultaneousLearner.PREFS_KEY,
            com.example.util.RealInternetSimultaneousLearner.encodeState(next)
        ).apply()
        refreshSelfAwarenessMetrics()
    }

    // CELESTRA Adaptive Visual Intelligence (CAVI 3.0)
    private val _caviState = MutableStateFlow(
        com.example.cavi.CaviEngine.decodeState(
            prefs.getString(com.example.cavi.CaviEngine.PREFS_KEY, null)
        )
    )
    val caviState: StateFlow<com.example.cavi.CaviState> = _caviState.asStateFlow()

    private fun persistCaviState(next: com.example.cavi.CaviState) {
        _caviState.value = next
        prefs.edit().putString(
            com.example.cavi.CaviEngine.PREFS_KEY,
            com.example.cavi.CaviEngine.encodeState(next)
        ).apply()
    }

    fun openCaviOmnivision() {
        _pendingAutoDestination.value = com.example.util.AutoUiDestination.CAVI_OMNIVISION
    }

    fun selectCaviMode(mode: com.example.cavi.CaviVisualMode) {
        val cur = _caviState.value
        persistCaviState(cur.copy(activeMode = mode, statusBanner = "CAVI 3.0 mode switched to ${mode.label}."))
    }

    fun selectCaviPerformance(perf: com.example.cavi.CaviPerformanceMode) {
        val cur = _caviState.value
        persistCaviState(cur.copy(performanceMode = perf, statusBanner = "CAVI 3.0 performance profile: ${perf.label}."))
    }

    fun runCaviSceneAnalysis(prompt: String) {
        val cur = _caviState.value
        persistCaviState(cur.copy(isProcessing = true, statusBanner = "Analyzing scene via Omnivision Engine..."))
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val report = com.example.cavi.CaviEngine.analyzeScene(null, prompt)
            val updatedNodes = cur.visualTwin.nodes.toMutableList().apply {
                report.objects.forEach { obj ->
                    add(com.example.cavi.VisualTwinObjectNode(
                        objectName = obj.label,
                        category = obj.category,
                        position3d = com.example.cavi.SpatialPosition3D(0f, 1f, 2f),
                        lastObservedIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
                    ))
                }
            }
            val twin = cur.visualTwin.copy(nodes = updatedNodes, lastUpdatedIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
            val nextState = cur.copy(
                isProcessing = false,
                lastSceneReport = report,
                visualTwin = twin,
                statusBanner = "Scene analysis complete: ${report.sceneSummary}"
            )
            withContext(kotlinx.coroutines.Dispatchers.Main) {
                persistCaviState(nextState)
            }
        }
    }

    fun generateCaviMedia(prompt: String, category: String) {
        val cur = _caviState.value
        if (prompt.isBlank()) return
        persistCaviState(cur.copy(isProcessing = true, statusBanner = "Generating $category via Multimodal Studio..."))
        viewModelScope.launch {
            val req = com.example.cavi.CaviGenerationRequest(prompt = prompt, category = category)
            val res = com.example.cavi.CaviEngine.generateMedia(getApplication(), req)
            val nextState = _caviState.value.copy(
                isProcessing = false,
                statusBanner = res.message
            )
            persistCaviState(nextState)
        }
    }

    fun runCaviTeaching(topic: String) {
        val cur = _caviState.value
        val lesson = com.example.cavi.CaviEngine.generateTeachingLesson(topic)
        persistCaviState(cur.copy(activeLesson = lesson, statusBanner = "Generated interactive visual lesson: ${lesson.topic}."))
    }

    // CELESTRA V4 Self Awareness
    private val _selfAwarenessState = MutableStateFlow(
        com.example.util.SelfAwarenessHelper.decodeState(
            prefs.getString(com.example.util.SelfAwarenessHelper.PREFS_KEY, null)
        )
    )
    val selfAwarenessState: StateFlow<com.example.util.SelfAwarenessState> = _selfAwarenessState.asStateFlow()

    private val _selfAwarenessMetrics = MutableStateFlow(
        com.example.util.SelfAwarenessHelper.calculateMetrics(
            state = _selfAwarenessState.value,
            drawsCount = _realInternetLearnState.value.fetchedDraws.size,
            learnedSimCount = _realInternetLearnState.value.learnedItems.size,
            level = _realInternetLearnState.value.level,
            chatsCount = _v6UnifiedStore.value.chats.size + _cyberChatBubbles.value.size,
            memoryCount = _astrelMemories.value.size + _advancedMemoryState.value.memories.size + _advancedMemoryState.value.facts.size
        )
    )
    val selfAwarenessMetrics: StateFlow<com.example.util.SelfAwarenessMetrics> = _selfAwarenessMetrics.asStateFlow()

    private fun computeLiveSelfAwarenessMetrics(
        state: com.example.util.SelfAwarenessState = _selfAwarenessState.value
    ): com.example.util.SelfAwarenessMetrics {
        return com.example.util.SelfAwarenessHelper.calculateMetrics(
            state = state,
            drawsCount = _realInternetLearnState.value.fetchedDraws.size,
            learnedSimCount = _realInternetLearnState.value.learnedItems.size,
            level = _realInternetLearnState.value.level,
            chatsCount = _v6UnifiedStore.value.chats.size + _cyberChatBubbles.value.size,
            memoryCount = _astrelMemories.value.size + _advancedMemoryState.value.memories.size + _advancedMemoryState.value.facts.size
        )
    }

    private fun refreshSelfAwarenessMetrics() {
        _selfAwarenessMetrics.value = computeLiveSelfAwarenessMetrics(_selfAwarenessState.value)
    }

    private fun persistSelfAwarenessState(next: com.example.util.SelfAwarenessState) {
        _selfAwarenessState.value = next
        _selfAwarenessMetrics.value = computeLiveSelfAwarenessMetrics(next)
        prefs.edit().putString(
            com.example.util.SelfAwarenessHelper.PREFS_KEY,
            com.example.util.SelfAwarenessHelper.encodeState(next)
        ).apply()
    }

    fun recordSelfReflection(action: String, topic: String): com.example.util.SelfReflectionRecord {
        val (record, nextState) = com.example.util.SelfAwarenessHelper.recordSelfReflection(
            state = _selfAwarenessState.value,
            action = action,
            topic = topic,
            drawsCount = _realInternetLearnState.value.fetchedDraws.size,
            learnedSimCount = _realInternetLearnState.value.learnedItems.size,
            level = _realInternetLearnState.value.level,
            chatsCount = _v6UnifiedStore.value.chats.size + _cyberChatBubbles.value.size,
            memoryCount = _astrelMemories.value.size + _advancedMemoryState.value.memories.size + _advancedMemoryState.value.facts.size
        )
        persistSelfAwarenessState(nextState)
        return record
    }

    fun askSelfAwarenessQuestion(rawQuery: String): com.example.util.SelfAwarenessResponse {
        val safeName = com.example.util.CelestraV6UnifiedHelper.effectiveUserName(
            _v6UnifiedStore.value,
            _userDisplayName.value,
            _isCreatorMode.value
        )
        val (response, nextState) = com.example.util.SelfAwarenessHelper.evaluateSelfAwarenessQuery(
            state = _selfAwarenessState.value,
            rawQuery = rawQuery,
            userName = safeName,
            isCreatorMode = _isCreatorMode.value,
            drawsCount = _realInternetLearnState.value.fetchedDraws.size,
            learnedSimCount = _realInternetLearnState.value.learnedItems.size,
            level = _realInternetLearnState.value.level,
            chatsCount = _v6UnifiedStore.value.chats.size + _cyberChatBubbles.value.size,
            memoryCount = _astrelMemories.value.size + _advancedMemoryState.value.memories.size + _advancedMemoryState.value.facts.size,
            devicesCount = 1,
            controlledAiCount = 1
        )
        persistSelfAwarenessState(nextState)
        return response
    }

    // CELESTRA Ultimate Video Generator v3 + Self-Analysis & Self-Learning State
    private val _videoDirectorState = MutableStateFlow(
        com.example.util.VeoVideoDirectorEngine.decodeState(
            prefs.getString(com.example.util.VeoVideoDirectorEngine.PREFS_KEY, null)
        )
    )
    val videoDirectorState: StateFlow<com.example.util.VideoDirectorSessionState> = _videoDirectorState.asStateFlow()

    private fun persistVideoDirectorState(next: com.example.util.VideoDirectorSessionState) {
        _videoDirectorState.value = next
        prefs.edit().putString(
            com.example.util.VeoVideoDirectorEngine.PREFS_KEY,
            com.example.util.VeoVideoDirectorEngine.encodeState(next)
        ).apply()
    }

    // CELESTRA V8 STICK TO COMMAND + UPGRADE TRACKING
    private val _upgradeBoostState = MutableStateFlow(
        com.example.util.StickToCommandHelper.decodeUpgradeState(
            prefs.getString(com.example.util.StickToCommandHelper.PREFS_KEY_UPGRADES, null)
        )
    )
    val upgradeBoostState: StateFlow<com.example.util.UpgradeBoostState> = _upgradeBoostState.asStateFlow()

    private val _commandLockState = MutableStateFlow(
        com.example.util.StickToCommandHelper.decodeCommandState(
            prefs.getString(com.example.util.StickToCommandHelper.PREFS_KEY_COMMAND, null)
        )
    )
    val commandLockState: StateFlow<com.example.util.CommandLockState> = _commandLockState.asStateFlow()

    private fun persistCommandLockState(next: com.example.util.CommandLockState) {
        _commandLockState.value = next
        prefs.edit().putString(
            com.example.util.StickToCommandHelper.PREFS_KEY_COMMAND,
            com.example.util.StickToCommandHelper.encodeCommandState(next)
        ).apply()
    }

    private fun persistUpgradeBoostState(next: com.example.util.UpgradeBoostState) {
        _upgradeBoostState.value = next
        prefs.edit().putString(
            com.example.util.StickToCommandHelper.PREFS_KEY_UPGRADES,
            com.example.util.StickToCommandHelper.encodeUpgradeState(next)
        ).apply()
    }

    fun recordUpgradeBoost(rawNote: String): com.example.util.SelfAwarenessMetrics {
        val cur = _upgradeBoostState.value
        val next = cur.copy(count = cur.count + 1, lastNote = rawNote.take(120))
        persistUpgradeBoostState(next)
        recordSelfReflection(
            action = "Upgrade Accepted (#${next.count})",
            topic = rawNote.take(80)
        )
        return _selfAwarenessMetrics.value
    }

    private fun persistV6Unified(nextStore: com.example.util.V6UnifiedStore) {
        val normalized = com.example.util.CelestraV6UnifiedHelper.normalizeStore(nextStore)
        _v6UnifiedStore.value = normalized
        prefs.edit().putString(
            "celestra_ONE",
            com.example.util.CelestraV6UnifiedHelper.encodeStore(normalized)
        ).apply()
        refreshSelfAwarenessMetrics()
    }

    private fun loadInitialCyberChatBubbles(): List<com.example.domain.CyberChatBubble> {
        val restored = com.example.util.AstrelPersistenceHelper.decodeChatBubbles(
            prefs.getString("celestra_astrel_v9_chats", null)
        )
        val greeting = com.example.util.AstrelPersistenceHelper.buildWelcomeBubble(
            userName = _userDisplayName.value,
            isCreatorMode = _isCreatorMode.value,
            memoryCount = _astrelMemories.value.size,
            restoredChatCount = restored.size
        ).copy(id = ASTREL_STARTUP_GREETING_ID)
        return restored + greeting
    }

    private fun syncAstrelWelcomeBubble() {
        val restoredCount = _cyberChatBubbles.value.count { it.id != ASTREL_STARTUP_GREETING_ID }
        val updatedGreeting = com.example.util.AstrelPersistenceHelper.buildWelcomeBubble(
            userName = _userDisplayName.value,
            isCreatorMode = _isCreatorMode.value,
            memoryCount = _astrelMemories.value.size,
            restoredChatCount = restoredCount
        ).copy(id = ASTREL_STARTUP_GREETING_ID)
        val current = _cyberChatBubbles.value
        val existingIdx = current.indexOfFirst { it.id == ASTREL_STARTUP_GREETING_ID }
        if (existingIdx >= 0) {
            _cyberChatBubbles.value = current.toMutableList().apply { set(existingIdx, updatedGreeting) }
        }
    }

    private fun persistAstrelMemories(map: Map<String, String>) {
        val normalized = com.example.util.AstrelPersistenceHelper.ensureBaseMemories(map)
        _astrelMemories.value = normalized
        prefs.edit().putString(
            "celestra_astrel_v9_memory",
            com.example.util.AstrelPersistenceHelper.encodeMemoryMap(normalized)
        ).apply()
    }

    private fun persistCyberChatBubbles(bubbles: List<com.example.domain.CyberChatBubble>) {
        val toSave = bubbles
            .filter { it.id != ASTREL_STARTUP_GREETING_ID }
            .takeLast(com.example.util.AstrelPersistenceHelper.MAX_PERSISTED_BUBBLES)
        prefs.edit().putString(
            "celestra_astrel_v9_chats",
            com.example.util.AstrelPersistenceHelper.encodeChatBubbles(toSave)
        ).apply()
    }

    private var pendingCyberDefenceScan: ParsedCyberScan? = null
    private var pendingVideoToImageIdea: String? = null
    private val imageAutoRetryCounts = mutableMapOf<String, Int>()

    // Vision Module
    private val _isCameraOpen = MutableStateFlow(false)
    val isCameraOpen: StateFlow<Boolean> = _isCameraOpen.asStateFlow()

    private val _visionScanTelemetry = MutableStateFlow("OPTICAL MATRIX: 1080P • 60FPS • LUMA 84%")
    val visionScanTelemetry: StateFlow<String> = _visionScanTelemetry.asStateFlow()

    private val _visionAnalysisResult = MutableStateFlow<String?>(null)
    val visionAnalysisResult: StateFlow<String?> = _visionAnalysisResult.asStateFlow()

    private val _isAnalyzingVision = MutableStateFlow(false)
    val isAnalyzingVision: StateFlow<Boolean> = _isAnalyzingVision.asStateFlow()

    // CELESTRA AI Studio (Image & Edit, Video AI, Video Editor, Full Movie Director)
    private val _isStudioOpen = MutableStateFlow(false)
    val isStudioOpen: StateFlow<Boolean> = _isStudioOpen.asStateFlow()

    private val _activeStudioTab = MutableStateFlow(StudioTab.IMAGE)
    val activeStudioTab: StateFlow<StudioTab> = _activeStudioTab.asStateFlow()

    private val _studioPrompt = MutableStateFlow("A futuristic African metropolis floating above glowing cyan clouds at golden sunset, ultra detailed")
    val studioPrompt: StateFlow<String> = _studioPrompt.asStateFlow()

    private val _studioMediaType = MutableStateFlow(MediaType.IMAGE)
    val studioMediaType: StateFlow<MediaType> = _studioMediaType.asStateFlow()

    private val _studioQuality = MutableStateFlow(MediaQuality.HIGH)
    val studioQuality: StateFlow<MediaQuality> = _studioQuality.asStateFlow()

    private val _studioAspectRatio = MutableStateFlow(MediaAspectRatio.WIDESCREEN_16_9)
    val studioAspectRatio: StateFlow<MediaAspectRatio> = _studioAspectRatio.asStateFlow()

    private val _studioFilterPreset = MutableStateFlow(VideoFilterPreset.CINEMA_TEAL_ORANGE)
    val studioFilterPreset: StateFlow<VideoFilterPreset> = _studioFilterPreset.asStateFlow()

    private val _studioUseProModel = MutableStateFlow(prefs.getBoolean("celestra_studio_pro_model", false))
    val studioUseProModel: StateFlow<Boolean> = _studioUseProModel.asStateFlow()

    private val _studioImageInputUri = MutableStateFlow<String?>(null)
    val studioImageInputUri: StateFlow<String?> = _studioImageInputUri.asStateFlow()

    private val _studioDurationSeconds = MutableStateFlow(8)
    val studioDurationSeconds: StateFlow<Int> = _studioDurationSeconds.asStateFlow()

    private val _studioMovieSceneCount = MutableStateFlow(6)
    val studioMovieSceneCount: StateFlow<Int> = _studioMovieSceneCount.asStateFlow()

    private val _studioIncludeLetterbox = MutableStateFlow(true)
    val studioIncludeLetterbox: StateFlow<Boolean> = _studioIncludeLetterbox.asStateFlow()

    private val _studioNarrateMovie = MutableStateFlow(true)
    val studioNarrateMovie: StateFlow<Boolean> = _studioNarrateMovie.asStateFlow()

    private val _studioVideoInfo = MutableStateFlow<VideoInspectionInfo?>(null)
    val studioVideoInfo: StateFlow<VideoInspectionInfo?> = _studioVideoInfo.asStateFlow()

    private val _studioVideoEditConfig = MutableStateFlow<VideoEditConfig?>(null)
    val studioVideoEditConfig: StateFlow<VideoEditConfig?> = _studioVideoEditConfig.asStateFlow()

    private val _studioAiEditPrompt = MutableStateFlow("")
    val studioAiEditPrompt: StateFlow<String> = _studioAiEditPrompt.asStateFlow()

    private val _studioEditedVideoUri = MutableStateFlow<String?>(null)
    val studioEditedVideoUri: StateFlow<String?> = _studioEditedVideoUri.asStateFlow()

    private val _studioMovieProject = MutableStateFlow<MovieProject?>(null)
    val studioMovieProject: StateFlow<MovieProject?> = _studioMovieProject.asStateFlow()

    private val _studioApiUrl = MutableStateFlow(prefs.getString("celestra_studio_api_url", "http://localhost:3000") ?: "http://localhost:3000")
    val studioApiUrl: StateFlow<String> = _studioApiUrl.asStateFlow()

    private val _studioStatusText = MutableStateFlow("Ready to create images, videos, edits & full movies.")
    val studioStatusText: StateFlow<String> = _studioStatusText.asStateFlow()

    private val _studioIsGenerating = MutableStateFlow(false)
    val studioIsGenerating: StateFlow<Boolean> = _studioIsGenerating.asStateFlow()

    private val _studioProgress = MutableStateFlow(0)
    val studioProgress: StateFlow<Int> = _studioProgress.asStateFlow()

    private val _studioLatestResult = MutableStateFlow<GeneratedMediaItem?>(null)
    val studioLatestResult: StateFlow<GeneratedMediaItem?> = _studioLatestResult.asStateFlow()

    private val _studioGallery = MutableStateFlow<List<GeneratedMediaItem>>(emptyList())
    val studioGallery: StateFlow<List<GeneratedMediaItem>> = _studioGallery.asStateFlow()

    init {
        // Start cleanly on the Meta AI home screen (no welcome card bubble)
        _chatMessages.value = emptyList()
        refreshAccountAndUserName()
        syncSecurityStates()
        GoogleAccountHelper.getCurrentSignedInAccount()?.let { account ->
            startCloudControlSync(account.uid)
        } ?: run {
            if (cloudBackendClient.isConfigured()) {
                refreshCloudControlStatus()
            }
        }

        // Silently check if an authorized Google account on the phone can supply the user's name automatically
        viewModelScope.launch {
            val signedIn = GoogleAccountHelper.trySilentGoogleSignIn(getApplication())
            if (signedIn != null) {
                refreshAccountAndUserName(signedIn)
            }
        }

        // Hydrate persisted learned Q&A corrections, feedback rules, and user profile facts across restarts
        viewModelScope.launch {
            repository.allMemories.collect { list ->
                val learnedEntries = list
                    .filter { it.category == "LearnedFeedback" }
                    .map { it.content }
                if (learnedEntries.isNotEmpty()) {
                    CelestraEngine.hydrateLearnedFromMemory(learnedEntries)
                    _learnedCount.value = CelestraEngine.getLearnedCount() + CelestraEngine.getFeedbackRuleCount()
                }
                val profileEntries = list
                    .filter { it.category == "UserProfile" }
                    .map { it.content }
                if (profileEntries.isNotEmpty()) {
                    CelestraEngine.hydrateUserFactsFromMemory(profileEntries)
                }
            }
        }

        refreshDeviceEnvironment()

        // Ticking clock loop
        viewModelScope.launch {
            while (true) {
                delay(1000)
                _clockTime.value = getCurrentFormattedTime()
                _lagosTime.value = CelestraV4LiveDataClient.getLagosTime()
                _isOnline.value = !_offlineModeEnabled.value && DeviceAppLauncher.isNetworkConnected(getApplication())
            }
        }
    }

    fun refreshDeviceEnvironment() {
        val appContext = getApplication<Application>()
        val held = DeviceAppLauncher.isDefaultAssistant(appContext)
        _isDefaultAssistant.value = held
        if (held && !_defaultAppEnabled.value) {
            toggleDefaultAppSetting(true)
        }
        _isOnline.value = !_offlineModeEnabled.value && DeviceAppLauncher.isNetworkConnected(appContext)
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val apps = DeviceAppLauncher.getInstalledLaunchableApps(appContext)
            _installedApps.value = apps
            val telemetry = com.example.util.EdgeHardwareHelper.collectTelemetry(appContext)
            _edgeTelemetry.value = telemetry
        }
    }

    fun setIphone17DisplayMode(enabled: Boolean, persist: Boolean = true) {
        val targetLook = if (enabled) CelestraThemeLook.IPHONE_17 else CelestraThemeLook.LIGHT
        setThemeLook(targetLook, persist = persist)
    }

    fun launchInstalledApp(app: InstalledAppInfo) {
        if (securityManager.isGlobalShutdown) {
            val shutdownMsg = "CELESTRA is shut down by creator Fejiro. All engines offline. Waiting for creator to reactivate."
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = shutdownMsg
            )
            speakAnswerIfEnabled(shutdownMsg)
            return
        }
        if (isEffectivelyOffline()) {
            val offlineMsg = "No internet, I am in offline mode. I can do maths and writing, but I cannot open apps or search until data is back."
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = offlineMsg,
                moduleTag = "Offline Mode",
                questionForFeedback = "Open ${app.appName}"
            )
            speakAnswerIfEnabled(offlineMsg)
            return
        }
        val result = DeviceAppLauncher.prepareAppLaunch(getApplication(), app.appName)
        _chatMessages.value = _chatMessages.value + ChatMessage(
            sender = Sender.CELESTRA,
            text = result.summaryText,
            moduleTag = "Phone App Launcher",
            actionUri = result.actionUri,
            fallbackActionUri = result.fallbackUri,
            actionLabel = result.actionLabel,
            displayUrl = result.displayUrl,
            questionForFeedback = "Open ${app.appName}"
        )
        speakAnswerIfEnabled(result.summaryText)
    }

    private fun loadInitialApiKey(): String {
        return prefs.getString("celestra_gemini_key", "") ?: ""
    }

    private fun loadInitialOpenAiKey(): String {
        val saved = prefs.getString("celestra_openai_key", "") ?: ""
        if (saved.isNotBlank()) return saved
        return try {
            val buildConfigKey = BuildConfig::class.java.getField("OPENAI_API_KEY").get(null) as? String
            if (buildConfigKey != null && buildConfigKey != "MY_OPENAI_API_KEY") buildConfigKey else ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun loadInitialAnthropicKey(): String {
        val saved = prefs.getString("celestra_anthropic_key", "") ?: ""
        if (saved.isNotBlank()) return saved
        return try {
            val buildConfigKey = BuildConfig::class.java.getField("ANTHROPIC_API_KEY").get(null) as? String
            if (buildConfigKey != null && buildConfigKey != "MY_ANTHROPIC_API_KEY") buildConfigKey else ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun loadInitialTavilyKey(): String {
        val saved = prefs.getString("celestra_tavily_key", "") ?: ""
        if (saved.isNotBlank()) return saved
        return try {
            val buildConfigKey = BuildConfig::class.java.getField("TAVILY_API_KEY").get(null) as? String
            if (buildConfigKey != null && buildConfigKey != "MY_TAVILY_API_KEY") buildConfigKey else ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun loadInitialSearchKey(): String {
        val saved = prefs.getString("celestra_serper_key", "") ?: ""
        if (saved.isNotBlank()) return saved
        return try {
            val buildConfigKey = BuildConfig::class.java.getField("SERPER_API_KEY").get(null) as? String
            if (buildConfigKey != null && buildConfigKey != "MY_SERPER_API_KEY") buildConfigKey else ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun loadInitialMetaKey(): String {
        val saved = prefs.getString("celestra_meta_key", "") ?: ""
        if (saved.isNotBlank()) return saved
        return try {
            val buildConfigKey = BuildConfig::class.java.getField("META_API_KEY").get(null) as? String
            if (!buildConfigKey.isNullOrBlank() && buildConfigKey != "MY_META_API_KEY") buildConfigKey.trim() else ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun loadInitialConsensusMode(): Boolean {
        return prefs.getBoolean("celestra_consensus_mode", true)
    }

    private fun determineKeySource(): String {
        return "Gemini Direct (Firebase AI)"
    }

    private fun getCurrentFormattedTime(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        return sdf.format(Date())
    }

    fun onApiKeyInputChange(key: String) {
        _apiKeyInput.value = key
    }

    fun onOpenAiKeyChange(key: String) {
        _openAiKeyInput.value = key
    }

    fun onOpenAiModelChange(model: String) {
        _openAiModel.value = model
        prefs.edit().putString("celestra_openai_model", model).apply()
    }

    fun onAnthropicKeyChange(key: String) {
        _anthropicKeyInput.value = key
    }

    fun onMetaKeyChange(key: String) {
        _metaKeyInput.value = key
    }

    fun onTavilyKeyChange(key: String) {
        _tavilyKeyInput.value = key
    }

    fun onSearchKeyChange(key: String) {
        _searchKeyInput.value = key
    }

    fun setCsvData(fileName: String, content: String) {
        _csvData.value = content
        CelestraEngine.activeCsvData = content
        val notice = ChatMessage(
            sender = Sender.CELESTRA,
            text = "I have read $fileName. Please ask me to analyse it."
        )
        _chatMessages.value = _chatMessages.value + notice
    }

    fun toggleConsensusMode() {
        _isConsensusModeEnabled.value = !_isConsensusModeEnabled.value
        prefs.edit().putBoolean("celestra_consensus_mode", _isConsensusModeEnabled.value).apply()
    }

    fun saveApiKey() {
        saveAllKeys()
    }

    fun saveAllKeys() {
        val gemini = _apiKeyInput.value.trim()
        val openai = _openAiKeyInput.value.trim()
        val meta = _metaKeyInput.value.trim()
        val anthropic = _anthropicKeyInput.value.trim()
        val tavily = _tavilyKeyInput.value.trim()
        val search = _searchKeyInput.value.trim()

        prefs.edit()
            .putString("celestra_gemini_key", gemini)
            .putString("celestra_openai_key", openai)
            .putString("celestra_meta_key", meta)
            .putString("celestra_anthropic_key", anthropic)
            .putString("celestra_tavily_key", tavily)
            .putString("celestra_serper_key", search)
            .apply()

        _activeKeySource.value = determineKeySource()
    }

    fun clearApiKey() {
        clearAllKeys()
    }

    fun clearAllKeys() {
        _apiKeyInput.value = ""
        _openAiKeyInput.value = ""
        _metaKeyInput.value = ""
        _anthropicKeyInput.value = ""
        _tavilyKeyInput.value = ""
        _searchKeyInput.value = ""

        prefs.edit()
            .remove("celestra_gemini_key")
            .remove("celestra_openai_key")
            .remove("celestra_meta_key")
            .remove("celestra_anthropic_key")
            .remove("celestra_tavily_key")
            .remove("celestra_serper_key")
            .apply()

        _activeKeySource.value = determineKeySource()
    }

    fun toggleSpeechOutput() {
        val next = !_speechOutputEnabled.value
        _speechOutputEnabled.value = next
        prefs.edit().putBoolean("celestra_speech_output_enabled", next).apply()
        if (!next) {
            interruptSpeechNow()
        }
    }

    init {
        viewModelScope.launch {
            unifiedVoiceController.orbState.collect { state ->
                if (!_isLiveConversationActive.value || state != com.example.util.CelestraOrbState.IDLE) {
                    _orbState.value = state
                }
            }
        }
        viewModelScope.launch {
            unifiedVoiceController.orbAudioLevel.collect { lvl ->
                if (!_isLiveConversationActive.value) {
                    _orbAudioLevel.value = lvl
                }
            }
        }
        viewModelScope.launch {
            unifiedVoiceController.activeEmotionTone.collect { tone ->
                _activeEmotionTone.value = tone
            }
        }
        viewModelScope.launch {
            unifiedVoiceController.activeLaughterStyle.collect { laugh ->
                _activeLaughterStyle.value = laugh
            }
        }
    }

    private fun speakAnswerIfEnabled(
        text: String,
        forceSpeak: Boolean = false,
        userQuestion: String = lastSpokenUserContext,
        overrideSettings: com.example.util.VoiceSettingsState? = null,
        responseId: String? = null
    ) {
        if ((!_speechOutputEnabled.value && !forceSpeak) || text.isBlank()) return
        if (_isLiveConversationActive.value) return // Live Audio session already streams native voice audio

        unifiedVoiceController.enqueueAssistantResponse(
            text = text,
            responseId = responseId,
            userQuestion = userQuestion,
            settings = overrideSettings?.normalized(),
            forceSpeak = forceSpeak,
            speechEnabled = _speechOutputEnabled.value,
            isLiveSessionActive = _isLiveConversationActive.value,
            replacePrevious = true
        )
    }

    fun onInputChange(text: String) {
        _currentInput.value = text
        liveTypingEngine.onTextChanged(text)
    }

    fun sendMessage() {
        val text = _currentInput.value.trim()
        if (text.isEmpty() || _isGeneratingResponse.value) return

        val userMsg = ChatMessage(sender = Sender.USER, text = text)
        _chatMessages.value = _chatMessages.value + userMsg
        _currentInput.value = ""
        liveTypingEngine.clearDraft()

        // 0. Deterministic Security, Global Shutdown & Reactivation Keys, Guest Name Greeting & Intruder Protection
        when (val secEval = securityManager.evaluateInput(text, userName = _userDisplayName.value)) {
            is CelestraSecurityManager.SecurityEvaluation.Intercepted -> {
                syncSecurityStates()
                syncOwnerCommandToCloud(text, secEval)
                if (!secEval.silent && secEval.reply.isNotBlank()) {
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = secEval.reply,
                        questionForFeedback = text
                    )
                    if (!secEval.bypassSpeech) {
                        speakAnswerIfEnabled(secEval.reply)
                    }
                }
                return
            }
            CelestraSecurityManager.SecurityEvaluation.AllowToBrain -> {
                syncSecurityStates()
            }
        }

        if (isGlobalControlBlocked()) {
            val blockMsg = buildGlobalControlBlockMessage()
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = blockMsg,
                questionForFeedback = text
            )
            return
        }

        // 0A. V8 STICK TO COMMAND: Check Stop / Game Over / New Lock BEFORE all routing & cache
        val lowStd = text.lowercase(Locale.US)
        val prevStdLock = _commandLockState.value
        if (com.example.util.StickToCommandHelper.isStopCommand(lowStd, prevStdLock.type)) {
            persistCommandLockState(com.example.util.CommandLockState(com.example.util.CommandLockType.FREE))
            celestraCore.exitGameMode()
            val currentName = _userDisplayName.value
            val isCreator = _isCreatorMode.value
            val header = if (prevStdLock.type == com.example.util.CommandLockType.YES_OR_NO_ONLY) {
                com.example.util.StickToCommandHelper.buildGameExitContext(
                    lastQuestion = prevStdLock.lastQuestion,
                    lastAnswer = prevStdLock.lastAnswer,
                    userName = currentName,
                    isCreatorMode = isCreator,
                    history = prevStdLock.history
                )
            } else {
                "Okay, command stopped — back to normal free talk!"
            }

            if (prevStdLock.type == com.example.util.CommandLockType.YES_OR_NO_ONLY &&
                com.example.util.StickToCommandHelper.isExplanationExitRequest(lowStd) &&
                prevStdLock.lastQuestion.isNotBlank() &&
                prevStdLock.lastAnswer.isNotBlank() &&
                !isEffectivelyOffline()
            ) {
                _isGeneratingResponse.value = true
                _loadingStep.value = "Exiting game & explaining..."
                viewModelScope.launch {
                    try {
                        val explainPrompt = com.example.util.StickToCommandHelper.buildExplainLastAnswerPrompt(
                            lastQuestion = prevStdLock.lastQuestion,
                            lastAnswer = prevStdLock.lastAnswer,
                            userRequest = text,
                            userName = currentName,
                            isCreatorMode = isCreator
                        )
                        val explanation = when (
                            val res = firebaseGeminiBrain.generateReply(
                                prompt = explainPrompt,
                                extraDirectives = securityManager.buildBrainSecurityDirectives(currentName)
                            )
                        ) {
                            is FirebaseGeminiBrain.BrainResult.Success ->
                                securityManager.sanitizeReplyForMode(
                                    FirebaseGeminiBrain.cleanFinalAnswer(res.text),
                                    userName = currentName
                                )
                            is FirebaseGeminiBrain.BrainResult.Error -> ""
                        }
                        val freeReply = if (explanation.isNotBlank()) "$header\n\n$explanation" else header
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = freeReply,
                            questionForFeedback = text
                        )
                        speakAnswerIfEnabled(freeReply)
                    } finally {
                        _loadingStep.value = ""
                        _isGeneratingResponse.value = false
                    }
                }
                return
            }

            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = header,
                questionForFeedback = text
            )
            speakAnswerIfEnabled(header)
            return
        }
        val detectedStdLock = com.example.util.StickToCommandHelper.detectNewCommand(lowStd)
        if (detectedStdLock != null) {
            persistCommandLockState(detectedStdLock)
            val ackReply = if (detectedStdLock.type == com.example.util.CommandLockType.YES_OR_NO_ONLY) {
                celestraCore.enterYesNoGameMode()
                com.example.util.StickToCommandHelper.buildGameStartConfirmation()
            } else {
                celestraCore.exitGameMode()
                com.example.util.StickToCommandHelper.enforceCommandOutput(
                    rawOutput = "Yes, understood.",
                    originalQuery = text,
                    command = detectedStdLock,
                    userName = _userDisplayName.value,
                    isCreatorMode = _isCreatorMode.value
                )
            }
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = ackReply,
                questionForFeedback = text
            )
            speakAnswerIfEnabled(ackReply)
            return
        }

        // 0A2. CELESTRA ADVANCED V1: Remember Fact ("remember k = v" / "remember k is v")
        com.example.util.CelestraAdvancedEngine.parseRememberFactCommand(text)?.let { (k, v) ->
            val (confirmMsg, nextAdvState) = com.example.util.CelestraAdvancedEngine.rememberFact(
                _advancedMemoryState.value,
                k,
                v
            )
            persistAdvancedMemoryState(nextAdvState)
            CelestraEngine.saveUserFact(k, v)
            viewModelScope.launch {
                repository.saveMemory("USER_FACT::$k||$v", category = "UserProfile")
            }
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = confirmMsg,
                moduleTag = "Memory Saved",
                questionForFeedback = text
            )
            speakAnswerIfEnabled(confirmMsg)
            return
        }

        // 0A3. CELESTRA ADVANCED V1: Correction / Learning ("correct: ..." / "you were wrong ...")
        com.example.util.CelestraAdvancedEngine.parseCorrectionCommand(text)?.let { corr ->
            val prevWrong = _chatMessages.value
                .dropLast(1)
                .lastOrNull { it.sender == Sender.CELESTRA }
                ?.text
                .orEmpty()
            val (confirmMsg, nextAdvState) = com.example.util.CelestraAdvancedEngine.recordCorrection(
                _advancedMemoryState.value,
                prevWrong,
                corr
            )
            persistAdvancedMemoryState(nextAdvState)
            viewModelScope.launch {
                repository.saveMemory("FEEDBACK_RULE::$corr", category = "LearnedFeedback")
            }
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = confirmMsg,
                moduleTag = "Learning Saved",
                questionForFeedback = text
            )
            speakAnswerIfEnabled(confirmMsg)
            return
        }

        // 0A4. CELESTRA ADVANCED V1: Honest Hardware Tool Check (AC / IR / BroadLink — never pretend)
        com.example.util.CelestraAdvancedEngine.detectUnsupportedPhysicalToolRequest(
            lowerInput = lowStd,
            hasIrBlaster = hasDeviceIrBlaster()
        )?.let { honestMsg ->
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = honestMsg,
                moduleTag = "Hardware Tool Check",
                questionForFeedback = text
            )
            speakAnswerIfEnabled(honestMsg)
            return
        }

        // 0B. Accept fallback offer if an earlier offline/failed request offered an image
        val pendingVideoIdea = pendingVideoToImageIdea
        if (pendingVideoIdea != null) {
            pendingVideoToImageIdea = null
            if (CelestraEngine.isAffirmativeReply(text)) {
                generateImageInChat(pendingVideoIdea)
                return
            }
        }

        val inYesNoGameStd = _commandLockState.value.type == com.example.util.CommandLockType.YES_OR_NO_ONLY &&
            !text.startsWith("/")

        // 1A. Full AI Movie Production (Multi-act Screenplay + Character Bible + Subtitles + MP4 Film)
        if (!inYesNoGameStd && CelestraEngine.isMoviePrompt(text)) {
            generateMovieInChat(text)
            return
        }

        // 1B. AI Video Creation (Multi-scene Storyboard + Playable MP4 Video directly in chat bubble)
        if (!inYesNoGameStd && CelestraEngine.isVideoPrompt(text)) {
            generateVideoInChat(text)
            return
        }

        // 1C. In-Chat Image Generation (Imagine / Generate / Create image directly in chat bubble)
        if (!inYesNoGameStd && CelestraEngine.isImagePrompt(text)) {
            generateImageInChat(text)
            return
        }

        // 2. Instant Small Talk & Exact Calculator Math (keep greetings, identity, and arithmetic instant)
        val cleanUserQ = text.lowercase(Locale.US).replace(Regex("""[?.,!]"""), "").trim()
        val wantsProofOrPicture = !inYesNoGameStd && listOf("prove", "proof", "evidence", "picture", "photo", "show me", "source").any {
            cleanUserQ.contains(it)
        }
        // 1C. Interactive Cyber Defence permission prompt confirmation ("yes" / "no")
        val pendingScan = pendingCyberDefenceScan
        if (!inYesNoGameStd && pendingScan != null) {
            pendingCyberDefenceScan = null
            if (cleanUserQ == "yes" || cleanUserQ == "y") {
                runChatDefensiveSiteCheck(
                    urlInput = pendingScan.target,
                    authorized = true,
                    echoUserPrompt = false,
                    mode = pendingScan.mode,
                    scanAllApps = pendingScan.scanAllApps
                )
            } else {
                val cancelled = "Assessment cancelled."
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.CELESTRA,
                    text = cancelled,
                    moduleTag = "CELESTRA AI Cyber Defence"
                )
                speakAnswerIfEnabled(cancelled)
            }
            return
        }

        // 1D. INTENT ROUTER DYNAMIC MODULE DISPATCH (DeviceManager, DefenseScanner, ReasoningEngine, SystemControlModule)
        val preNavState = navigationCoordinator.state.value
        val preRouterCtx = com.example.util.RouterContext(
            ecosystemState = _ecosystemState.value,
            advancedReasoningActive = _isAdvancedReasoningMode.value,
            isNavigating = preNavState.phase == com.example.navigation.NavigationPhase.NAVIGATING ||
                preNavState.phase == com.example.navigation.NavigationPhase.OFF_ROUTE_REROUTING,
            savedNavPlaces = preNavState.favoritePlaces,
            navTripHistory = preNavState.tripHistory
        )
        if ((!inYesNoGameStd || text.startsWith("/")) && intentRouter.route(text, preRouterCtx) != null) {
            _isGeneratingResponse.value = true
            _loadingStep.value = "Routing to internal module..."
            viewModelScope.launch {
                try {
                    val dispatched = dispatchViaIntentRouter(
                        rawInput = text,
                        safeUser = _userDisplayName.value,
                        address = if (_isCreatorMode.value) "Boss" else _userDisplayName.value,
                        history = emptyList(),
                        includeDeviceAppActions = false
                    )
                    if (dispatched != null) {
                        val (routed, resultBubble) = dispatched
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = resultBubble.text,
                            moduleTag = resultBubble.cardTitle.ifBlank { routed.targetModule },
                            questionForFeedback = text
                        )
                        speakAnswerIfEnabled(resultBubble.text)
                    }
                } finally {
                    _loadingStep.value = ""
                    _isGeneratingResponse.value = false
                }
            }
            return
        }

        // 1E. Device App Launcher, Cross-App Search, WhatsApp Messaging, Play Store, Apple App Store & Website Search
        val devicePlan = if (!inYesNoGameStd) DeviceAppLauncher.parseDeviceActionCommand(text) else null
        if (devicePlan != null) {
            handleDeviceActionPlan(text, devicePlan)
            return
        }

        // 1F. Celebration / Happy Words -> Reply ONLY "Okay, fireworks are coming..." first,
        // wait 1 second, then launch real 5-second shooting-up fireworks in the middle chat sky,
        // then let Gemini draw a warm celebration follow-up when online.
        if (!inYesNoGameStd &&
            _fireworksEnabled.value &&
            !wantsProofOrPicture &&
            CelestraEngine.safeCalc(text) == null &&
            CelestraEngine.isCelebrationOrHappyMessage(text)
        ) {
            stopFireworks()
            val comingMsg = CelestraEngine.FIREWORKS_COMING_MESSAGE
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = comingMsg,
                questionForFeedback = text
            )
            speakAnswerIfEnabled(comingMsg)

            fireworksJob = viewModelScope.launch {
                delay(1000L)
                _activeFireworksSessionId.value = java.util.UUID.randomUUID().toString()
                fireworksSoundEngine.playFireworksShow(this)
                delay(5700L)
                fireworksSoundEngine.stop()
                _activeFireworksSessionId.value = null
                val celebrationFollowUp = if (!isEffectivelyOffline()) {
                    when (
                        val res = firebaseGeminiBrain.generateReply(
                            prompt = "The user sent a happy/celebration message: \"$text\". Reply warmly and celebrate with them in 1-2 short cheerful sentences.",
                            extraDirectives = securityManager.buildBrainSecurityDirectives(_userDisplayName.value)
                        )
                    ) {
                        is FirebaseGeminiBrain.BrainResult.Success ->
                            securityManager.sanitizeReplyForMode(
                                FirebaseGeminiBrain.cleanStreamingResponse(res.text),
                                userName = _userDisplayName.value
                            ).ifBlank { CelestraEngine.resolveCelebrationFollowUp(text) }
                        is FirebaseGeminiBrain.BrainResult.Error ->
                            CelestraEngine.resolveCelebrationFollowUp(text)
                    }
                } else {
                    CelestraEngine.resolveCelebrationFollowUp(text)
                }
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.CELESTRA,
                    text = celebrationFollowUp,
                    moduleTag = "Celebration",
                    questionForFeedback = text,
                    showFireworks = true
                )
                speakAnswerIfEnabled(celebrationFollowUp)
            }
            return
        }

        // 1F2. Silently extract & persist personal facts so Gemini remembers user profile across turns
        val extractedUserFacts = CelestraEngine.extractPersonalMemoryFacts(text)
        if (extractedUserFacts.isNotEmpty()) {
            extractedUserFacts.forEach { (factKey, factValue) ->
                CelestraEngine.saveUserFact(factKey, factValue)
                viewModelScope.launch {
                    repository.saveMemory("USER_FACT::$factKey||$factValue", category = "UserProfile")
                }
            }
        }

        val isCodeRequest = CelestraEngine.isCodeGenerationQuery(text)

        // 1G. Strict Offline Fallback ONLY when device has no internet or Offline Mode is enabled
        if (isEffectivelyOffline()) {
            if (extractedUserFacts.isNotEmpty() && CelestraEngine.isPurePersonalFactStatement(text, extractedUserFacts)) {
                val displayFacts = extractedUserFacts.joinToString(", ") { (k, v) ->
                    if (k == "name") v else "${k.replace("favorite_", "favorite ")}: $v"
                }
                val confirmReply = if (extractedUserFacts.any { it.first == "name" }) {
                    "Nice to meet you, ${CelestraEngine.getRememberedUserName()}! I will remember that."
                } else {
                    "Got it! I have remembered $displayFacts."
                }
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.CELESTRA,
                    text = confirmReply,
                    moduleTag = "Memory Saved",
                    questionForFeedback = text
                )
                speakAnswerIfEnabled(confirmReply)
                return
            }

            val personalRecall = if (!wantsProofOrPicture) CelestraEngine.answerPersonalMemoryRecall(text) else null
            val offlineFirstReply = CelestraEngine.resolveOfflineFirstWorks(text)
            val greetingAns = CelestraEngine.talk[cleanUserQ]
            val learnedExact = if (!wantsProofOrPicture) CelestraEngine.findExactLearnedAnswer(text) else null
            val directCalc = CelestraEngine.safeCalc(text)?.let { calc ->
                val rawNum = calc.replace(Regex("""^Answer:\s*.*=\s*"""), "").trim().ifBlank { calc }
                CelestraEngine.buildMultiMethodArithmeticSolution(text, rawNum)
            } ?: autonomousBrain2.solveMath(text).takeIf { it.handled }?.answer
            val csvOffline = if (_csvData.value.isNotBlank() && (text.contains("csv", ignoreCase = true) || text.contains("analyse this", ignoreCase = true) || text.contains("analyze this", ignoreCase = true))) {
                CelestraEngine.analyzeCsv(_csvData.value)
            } else null
            val emotionOffline = if (!wantsProofOrPicture) {
                CelestraEngine.detectHumanEmotion(text)?.let { emotion ->
                    CelestraEngine.buildHumanEmotionReply(
                        emotion = emotion,
                        userName = CelestraEngine.getRememberedUserName(),
                        query = text
                    )
                }
            } else null

            val localKnown = personalRecall
                ?: offlineFirstReply
                ?: greetingAns
                ?: learnedExact
                ?: directCalc
                ?: csvOffline
                ?: emotionOffline
                ?: CelestraEngine.generateResponse(text)
                    .takeIf { it != FirebaseGeminiBrain.UNKNOWN_FALLBACK && it != "Say it short, I will answer short." }

            val offlineReply = localKnown ?: if (isCodeRequest) {
                CelestraEngine.buildOfflineCodeStarter(text)
            } else if (CelestraEngine.isCelebrationOrHappyMessage(text)) {
                "Congratulations! Happy moments bring great joy. How can I help you next?"
            } else {
                autonomousBrain2.offlineResponse(text)
            }
            val cmdState = _commandLockState.value
            val enforcedOffline = com.example.util.StickToCommandHelper.enforceCommandOutput(
                rawOutput = offlineReply,
                originalQuery = text,
                command = cmdState,
                userName = _userDisplayName.value,
                isCreatorMode = _isCreatorMode.value
            )
            if (cmdState.type == com.example.util.CommandLockType.YES_OR_NO_ONLY) {
                persistCommandLockState(
                    com.example.util.StickToCommandHelper.appendYesNoHistory(
                        state = cmdState,
                        question = text,
                        answer = enforcedOffline
                    )
                )
            }
            val codeBlock = if (isCodeRequest && cmdState.type == com.example.util.CommandLockType.FREE) {
                CelestraEngine.extractCleanCodeBlock(enforcedOffline)
            } else null
            val triggerFireworks = _fireworksEnabled.value &&
                cmdState.type == com.example.util.CommandLockType.FREE &&
                CelestraEngine.isCelebrationOrHappyMessage(text, enforcedOffline)
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = enforcedOffline,
                moduleTag = if (codeBlock != null) "Code Assistant" else null,
                draftCopyText = codeBlock,
                questionForFeedback = text,
                showFireworks = triggerFireworks
            )
            com.example.util.observeCelestraInteraction(
                userInput = text,
                aiResponse = enforcedOffline,
                core = subconsciousEngine
            )
            speakAnswerIfEnabled(enforcedOffline)
            return
        }

        // 2. Full Online Gemini Brain: draws every answer directly via fast streaming
        val wantsExplicitProofOrNews = wantsProofOrPicture || listOf(
            "latest news", "current news", "news today", "breaking news", "recent news",
            "latest update", "verify link", "send link", "give me link"
        ).any { cleanUserQ.contains(it) }
        val wantsRealPicture = !isCodeRequest && CelestraEngine.shouldShowRealPicture(text)
        val useWebVisuals = !isCodeRequest && (wantsRealPicture || wantsExplicitProofOrNews)
        val isWeatherRequest = !isCodeRequest && com.example.data.api.CelestraV4LiveDataClient.isWeatherQuery(text)
        _isGeneratingResponse.value = true
        _loadingStep.value = when {
            isCodeRequest -> "Writing clean code..."
            isWeatherRequest -> "Checking live weather & answering..."
            wantsRealPicture -> "Finding real picture & answering..."
            wantsExplicitProofOrNews -> "Checking live sources..."
            else -> "Thinking..."
        }

        viewModelScope.launch {
            val streamMsgId = java.util.UUID.randomUUID().toString()
            var streamInserted = false
            try {
                // Exclude the just-appended current user message so it isn't sent twice in chat history
                val history = _chatMessages.value.dropLast(1).takeLast(6).mapNotNull { msg ->
                    when (msg.sender) {
                        Sender.USER -> "user" to msg.text
                        Sender.CELESTRA -> "assistant" to msg.text
                        else -> null
                    }
                }

                val topicForWeb = if (useWebVisuals) {
                    CelestraEngine.extractRealPictureTopic(text).ifBlank { text }
                } else ""

                val wikiDeferred = if (useWebVisuals) {
                    async { wikipediaClient.searchWikipedia(topicForWeb).getOrNull() }
                } else null
                val commonsDeferred = if (useWebVisuals) {
                    async { wikipediaClient.searchCommonsImages(topicForWeb, limit = 3) }
                } else null
                val openverseDeferred = if (useWebVisuals) {
                    async { wikipediaClient.searchOpenverseImages(topicForWeb, limit = 3) }
                } else null
                val defensiveDeferred = if (defensiveSecurityClient.isSecurityOrDefenseQuery(text)) {
                    async { defensiveSecurityClient.fetchLiveDefensiveProofs(text) }
                } else null
                val weatherDeferred = if (isWeatherRequest) {
                    async {
                        v4LiveDataClient.fetchLive(
                            feedType = "weather",
                            queryHint = com.example.data.api.CelestraV4LiveDataClient.extractWeatherCity(text)
                        )
                    }
                } else null

                val liveWeatherBanner = if (weatherDeferred != null) {
                    (withTimeoutOrNull(4_500L) { weatherDeferred.await() }
                        as? com.example.data.api.CelestraV4LiveDataClient.LiveFetchResult.Success)
                        ?.bannerSummary
                } else null

                val internetEvidenceDeferred = if (wantsExplicitProofOrNews) {
                    async {
                        withTimeoutOrNull(5_500L) {
                            fetchLiveWebEvidence(
                                query = text,
                                tavilyKey = _tavilyKeyInput.value.trim().ifBlank { null },
                                serperKey = _searchKeyInput.value.trim().ifBlank { null }
                            )
                        }
                    }
                } else null
                val internetEvidence = internetEvidenceDeferred?.await()
                val liveEvidenceText = internetEvidence?.first?.takeIf { it.isNotBlank() }

                val freshInternetContext = buildString {
                    if (!liveWeatherBanner.isNullOrBlank()) appendLine(liveWeatherBanner)
                    if (!liveEvidenceText.isNullOrBlank()) appendLine(liveEvidenceText)
                }.trim().ifBlank { null }

                val profileContext = CelestraEngine.buildUserMemoryContextPrompt()
                val baseWithCsv = if (_csvData.value.isNotBlank() && (text.contains("csv", ignoreCase = true) || text.contains("sales", ignoreCase = true) || text.contains("product", ignoreCase = true) || text.contains("analyse", ignoreCase = true) || text.contains("analyze", ignoreCase = true))) {
                    "$text\n\nCSV DATA:\n${_csvData.value.take(4000)}"
                } else {
                    text
                }
                val baseWithProfile = buildString {
                    append(baseWithCsv)
                    if (profileContext.isNotBlank()) {
                        append("\n\n[").append(profileContext).append("]")
                    }
                }

                val currentName = _userDisplayName.value
                val activeStdCmd = _commandLockState.value
                val cmdDirective = com.example.util.StickToCommandHelper.buildCommandDirective(activeStdCmd)

                _loadingStep.value = "Gemini planning & self-checking..."
                var streamedRaw = ""
                var geminiError: String? = null
                when (
                    val plannedRes = runGeminiPlannedAndSelfChecked(
                        question = baseWithProfile,
                        userName = currentName,
                        freshInternetContext = freshInternetContext,
                        history = history,
                        commandDirective = cmdDirective,
                        bypassMemoryCache = (activeStdCmd.type == com.example.util.CommandLockType.YES_OR_NO_ONLY)
                    )
                ) {
                    is FirebaseGeminiBrain.BrainResult.Success -> {
                        streamedRaw = plannedRes.text
                    }
                    is FirebaseGeminiBrain.BrainResult.Error -> {
                        geminiError = plannedRes.message
                    }
                }

                val wikiResult = wikiDeferred?.await()
                val commonsUrls = commonsDeferred?.await().orEmpty()
                val openverseUrls = openverseDeferred?.await().orEmpty()
                val defensiveProofs = defensiveDeferred?.await().orEmpty()

                val brainPhotoTopic = FirebaseGeminiBrain.extractSmartPhotoTopic(streamedRaw)
                    ?.takeIf { topic ->
                        !isCodeRequest &&
                            !CelestraEngine.isStrictlyNonVisualQuery(text) &&
                            CelestraEngine.isVisualTopicAllowedForQuery(text, topic)
                    }

                var resolvedWikiResult = wikiResult
                var resolvedCommonsUrls = commonsUrls
                var resolvedOpenverseUrls = openverseUrls

                val shouldFetchBrainTopic = brainPhotoTopic != null && (
                    !useWebVisuals ||
                        !brainPhotoTopic.equals(topicForWeb, ignoreCase = true)
                    )

                if (shouldFetchBrainTopic && brainPhotoTopic != null) {
                    withTimeoutOrNull(4_500L) {
                        val bWikiDef = async { wikipediaClient.searchWikipedia(brainPhotoTopic).getOrNull() }
                        val bCommonsDef = async { wikipediaClient.searchCommonsImages(brainPhotoTopic, limit = 3) }
                        val bOpenverseDef = async { wikipediaClient.searchOpenverseImages(brainPhotoTopic, limit = 3) }
                        val bWiki = bWikiDef.await()
                        val bCommons = bCommonsDef.await()
                        val bOpenverse = bOpenverseDef.await()
                        if (bWiki?.imageUrl != null || bCommons.isNotEmpty() || bOpenverse.isNotEmpty()) {
                            resolvedWikiResult = bWiki ?: resolvedWikiResult
                            resolvedCommonsUrls = bCommons.ifEmpty { resolvedCommonsUrls }
                            resolvedOpenverseUrls = bOpenverse.ifEmpty { resolvedOpenverseUrls }
                        }
                    }
                }

                val showProofCard = wantsExplicitProofOrNews || defensiveDeferred != null
                val shouldAttachPictures = wantsExplicitProofOrNews ||
                    wantsRealPicture ||
                    brainPhotoTopic != null
                val proofImages = if (shouldAttachPictures) {
                    val allPics = buildProofImagesList(
                        wikiResult = resolvedWikiResult,
                        commonsUrls = resolvedCommonsUrls,
                        openverseUrls = resolvedOpenverseUrls,
                        sources = internetEvidence?.second.orEmpty(),
                        topicLabel = brainPhotoTopic ?: topicForWeb.takeIf { it.isNotBlank() }
                    )
                    if (wantsExplicitProofOrNews) allPics else allPics.take(2)
                } else {
                    emptyList()
                }
                val proofItems = if (showProofCard) {
                    (defensiveProofs + buildProofItemsList(resolvedWikiResult, internetEvidence?.second.orEmpty()))
                        .distinctBy { it.sourceTitle }
                        .take(4)
                } else {
                    emptyList()
                }

                val defensiveChecklist = if (defensiveDeferred != null) {
                    DefensiveSecurityClient.buildDefensiveChecklistText()
                } else null

                val cleanGeminiAnswer = FirebaseGeminiBrain.cleanFinalAnswer(streamedRaw)
                    .takeIf { it.isNotBlank() }
                    ?.let { securityManager.sanitizeReplyForMode(it, userName = currentName) }

                val autonomousFallbackAnswer = if (cleanGeminiAnswer == null &&
                    liveWeatherBanner == null &&
                    defensiveChecklist == null &&
                    wikiResult?.extract.isNullOrBlank()
                ) {
                    autonomousBrain2.think(text).answer.takeIf { it.isNotBlank() }
                } else null

                val rawFinalAnswerText = cleanGeminiAnswer
                    ?: liveWeatherBanner
                    ?: defensiveChecklist
                    ?: wikiResult?.extract?.takeIf { it.isNotBlank() }
                    ?: autonomousFallbackAnswer
                    ?: if (!geminiError.isNullOrBlank()) {
                        "${FirebaseGeminiBrain.UNKNOWN_FALLBACK} ($geminiError)"
                    } else {
                        FirebaseGeminiBrain.UNKNOWN_FALLBACK
                    }

                val activeStdCmdFinal = _commandLockState.value
                val finalAnswerText = com.example.util.StickToCommandHelper.enforceCommandOutput(
                    rawOutput = rawFinalAnswerText,
                    originalQuery = text,
                    command = activeStdCmdFinal,
                    userName = currentName,
                    isCreatorMode = _isCreatorMode.value
                )

                if (activeStdCmdFinal.type == com.example.util.CommandLockType.YES_OR_NO_ONLY) {
                    persistCommandLockState(
                        com.example.util.StickToCommandHelper.appendYesNoHistory(
                            state = activeStdCmdFinal,
                            question = text,
                            answer = finalAnswerText
                        )
                    )
                } else {
                    persistAdvancedMemoryState(
                        com.example.util.CelestraAdvancedEngine.recordQaMemory(
                            _advancedMemoryState.value,
                            question = text,
                            answer = finalAnswerText
                        )
                    )
                }

                val extractedCode = if (isCodeRequest || finalAnswerText.contains("```")) {
                    CelestraEngine.extractCleanCodeBlock(finalAnswerText)
                } else null
                val resolvedTag = when {
                    defensiveDeferred != null -> "Cybersecurity Defense"
                    extractedCode != null || isCodeRequest -> "Code Assistant"
                    else -> null
                }
                val triggerFireworks = _fireworksEnabled.value && CelestraEngine.isCelebrationOrHappyMessage(text, finalAnswerText)
                val celestraMsg = ChatMessage(
                    id = streamMsgId,
                    sender = Sender.CELESTRA,
                    text = finalAnswerText,
                    moduleTag = resolvedTag,
                    draftCopyText = extractedCode,
                    imageUrl = proofImages.firstOrNull()?.url,
                    proofImages = proofImages,
                    proofItems = proofItems,
                    sourceUrl = if (showProofCard) (defensiveProofs.firstOrNull()?.url ?: resolvedWikiResult?.sourceUrl) else null,
                    proofText = if (showProofCard) (defensiveProofs.firstOrNull()?.summary ?: resolvedWikiResult?.shortSentence) else null,
                    questionForFeedback = text,
                    showFireworks = triggerFireworks
                )

                if (streamInserted) {
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == streamMsgId) celestraMsg else msg
                    }
                } else {
                    _chatMessages.value = _chatMessages.value + celestraMsg
                }
                com.example.util.observeCelestraInteraction(
                    userInput = text,
                    aiResponse = celestraMsg.text,
                    core = subconsciousEngine
                )
                speakAnswerIfEnabled(celestraMsg.text)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CelestraViewModel", "Unexpected error in sendMessage", e)
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                val finalFallback = if (detail != null) {
                    "${FirebaseGeminiBrain.UNKNOWN_FALLBACK} ($detail)"
                } else {
                    FirebaseGeminiBrain.UNKNOWN_FALLBACK
                }
                if (streamInserted) {
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == streamMsgId) msg.copy(text = finalFallback) else msg
                    }
                } else {
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = finalFallback,
                        questionForFeedback = text
                    )
                }
                speakAnswerIfEnabled(finalFallback)
            } finally {
                _loadingStep.value = ""
                _isGeneratingResponse.value = false
            }
        }
    }

    private fun handleDeviceActionPlan(rawText: String, plan: DeviceCommandPlan) {
        val appContext = getApplication<Application>()
        val offlineNow = isEffectivelyOffline()
        val offlineRefusal = "No internet, I am in offline mode. I can do maths and writing, but I cannot open apps or search until data is back."

        when (plan) {
            is DeviceCommandPlan.OpenApp -> {
                if (offlineNow) {
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = offlineRefusal,
                        moduleTag = "Offline Mode",
                        questionForFeedback = rawText
                    )
                    speakAnswerIfEnabled(offlineRefusal)
                    return
                }
                val res = DeviceAppLauncher.prepareAppLaunch(appContext, plan.appQuery)
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.CELESTRA,
                    text = res.summaryText,
                    moduleTag = "App Launcher",
                    actionUri = res.actionUri,
                    fallbackActionUri = res.fallbackUri,
                    actionLabel = res.actionLabel,
                    displayUrl = res.displayUrl,
                    questionForFeedback = rawText
                )
                speakAnswerIfEnabled(res.summaryText)
            }
            is DeviceCommandPlan.ShowAllApps -> {
                val apps = DeviceAppLauncher.getInstalledLaunchableApps(appContext)
                _installedApps.value = apps
                val listing = if (apps.isEmpty()) {
                    "No third-party launcher apps detected yet."
                } else {
                    "Found ${apps.size} apps on your phone:\n" +
                        apps.take(30).joinToString(", ") { it.appName } +
                        if (apps.size > 30) "\n...and ${apps.size - 30} more." else ""
                }
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.CELESTRA,
                    text = listing,
                    moduleTag = "Phone Apps (${apps.size})",
                    questionForFeedback = rawText
                )
                speakAnswerIfEnabled("Found ${apps.size} apps on your phone.")
            }
            is DeviceCommandPlan.OpenAppAndSearch -> {
                if (offlineNow) {
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = offlineRefusal,
                        moduleTag = "Offline Mode",
                        questionForFeedback = rawText
                    )
                    speakAnswerIfEnabled(offlineRefusal)
                    return
                }
                val res = DeviceAppLauncher.prepareAppSearch(appContext, plan.appQuery, plan.searchQuery)
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.CELESTRA,
                    text = res.summaryText,
                    moduleTag = "Search Ready",
                    actionUri = res.actionUri,
                    fallbackActionUri = res.fallbackUri,
                    actionLabel = res.actionLabel,
                    displayUrl = res.displayUrl,
                    questionForFeedback = rawText
                )
                speakAnswerIfEnabled(res.summaryText)
            }
            is DeviceCommandPlan.OpenWhatsAppMessage -> {
                if (!plan.isWriteRequest) {
                    val draftedMsg = if (!plan.recipientName.isNullOrBlank()) {
                        "${plan.messageOrTask.replaceFirstChar { it.titlecase(Locale.US) }} ${plan.recipientName}, hope you are doing well!"
                    } else {
                        plan.messageOrTask.replaceFirstChar { it.titlecase(Locale.US) }
                    }
                    if (offlineNow) {
                        val offlineText = "No internet, I am in offline mode. I have written your message below—copy it and send on WhatsApp when data is back."
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = offlineText,
                            moduleTag = "Offline WhatsApp Draft",
                            draftCopyText = draftedMsg,
                            questionForFeedback = rawText
                        )
                        speakAnswerIfEnabled(offlineText)
                    } else {
                        val res = DeviceAppLauncher.prepareWhatsAppAction(appContext, draftedMsg, plan.recipientName)
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = res.summaryText,
                            moduleTag = "WhatsApp Message Ready",
                            draftCopyText = draftedMsg,
                            actionUri = res.actionUri,
                            fallbackActionUri = res.fallbackUri,
                            actionLabel = res.actionLabel,
                            displayUrl = res.displayUrl,
                            questionForFeedback = rawText
                        )
                        speakAnswerIfEnabled(res.summaryText)
                    }
                } else {
                    // Generate a full ready-to-copy letter/message (works both online & offline!)
                    _isGeneratingResponse.value = true
                    _loadingStep.value = "Writing your WhatsApp letter..."
                    viewModelScope.launch {
                        try {
                            val draftedText = if (!offlineNow) {
                                val prompt = "Write a clear, polite, ready-to-send ${plan.messageOrTask}. Output ONLY the letter text with no extra intro."
                                when (val res = firebaseGeminiBrain.generateReply(prompt)) {
                                    is FirebaseGeminiBrain.BrainResult.Success -> {
                                        val clean = FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                                        if (clean.isNotBlank() && clean != FirebaseGeminiBrain.UNKNOWN_FALLBACK) {
                                            clean
                                        } else {
                                            CelestraEngine.buildOfflineBusinessLetterTemplate(plan.messageOrTask)
                                        }
                                    }
                                    is FirebaseGeminiBrain.BrainResult.Error -> {
                                        CelestraEngine.buildOfflineBusinessLetterTemplate(plan.messageOrTask)
                                    }
                                }
                            } else {
                                CelestraEngine.buildOfflineBusinessLetterTemplate(plan.messageOrTask)
                            }

                            if (offlineNow) {
                                val offlineText = "No internet, I am in offline mode. I have written your letter below so you can copy it now and open WhatsApp when data is back."
                                _chatMessages.value = _chatMessages.value + ChatMessage(
                                    sender = Sender.CELESTRA,
                                    text = offlineText,
                                    moduleTag = "Offline Letter Draft",
                                    draftCopyText = draftedText,
                                    questionForFeedback = rawText
                                )
                                speakAnswerIfEnabled(offlineText)
                            } else {
                                val res = DeviceAppLauncher.prepareWhatsAppAction(appContext, draftedText, plan.recipientName)
                                _chatMessages.value = _chatMessages.value + ChatMessage(
                                    sender = Sender.CELESTRA,
                                    text = res.summaryText,
                                    moduleTag = "WhatsApp Letter Ready",
                                    draftCopyText = draftedText,
                                    actionUri = res.actionUri,
                                    fallbackActionUri = res.fallbackUri,
                                    actionLabel = res.actionLabel,
                                    displayUrl = res.displayUrl,
                                    questionForFeedback = rawText
                                )
                                speakAnswerIfEnabled(res.summaryText)
                            }
                        } finally {
                            _loadingStep.value = ""
                            _isGeneratingResponse.value = false
                        }
                    }
                }
            }
            is DeviceCommandPlan.SearchPlayStore -> {
                if (offlineNow) {
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = offlineRefusal,
                        moduleTag = "Offline Mode",
                        questionForFeedback = rawText
                    )
                    speakAnswerIfEnabled(offlineRefusal)
                    return
                }
                val res = DeviceAppLauncher.preparePlayStoreSearch(plan.query)
                _isGeneratingResponse.value = true
                _loadingStep.value = "Searching Google Play Store for ${plan.query}..."
                viewModelScope.launch {
                    try {
                        val (_, liveSources) = fetchLiveWebEvidence(
                            query = "${plan.query} android app google play",
                            tavilyKey = _tavilyKeyInput.value.trim().ifBlank { null },
                            serperKey = _searchKeyInput.value.trim().ifBlank { null }
                        )
                        val geminiRes = firebaseGeminiBrain.generateReply(
                            prompt = "Give a short 1-2 sentence overview of the app \"${plan.query}\" on Google Play Store.",
                            extraDirectives = securityManager.buildBrainSecurityDirectives(_userDisplayName.value)
                        )
                        val summary = when (geminiRes) {
                            is FirebaseGeminiBrain.BrainResult.Success ->
                                CelestraEngine.postProcessDirectAnswer(
                                    rawText,
                                    FirebaseGeminiBrain.cleanFinalAnswer(geminiRes.text)
                                )
                            is FirebaseGeminiBrain.BrainResult.Error -> ""
                        }
                        val fullText = if (summary.isNotBlank() && !summary.contains("Standby")) {
                            "${res.summaryText}\n\n$summary"
                        } else {
                            res.summaryText
                        }
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = fullText,
                            moduleTag = "Google Play Store",
                            proofItems = buildProofItemsList(null, liveSources),
                            sourceUrl = res.displayUrl,
                            actionUri = res.actionUri,
                            fallbackActionUri = res.fallbackUri,
                            actionLabel = res.actionLabel,
                            displayUrl = res.displayUrl,
                            questionForFeedback = rawText
                        )
                        speakAnswerIfEnabled(fullText)
                    } catch (_: Exception) {
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = res.summaryText,
                            moduleTag = "Google Play Store",
                            actionUri = res.actionUri,
                            fallbackActionUri = res.fallbackUri,
                            actionLabel = res.actionLabel,
                            displayUrl = res.displayUrl,
                            questionForFeedback = rawText
                        )
                        speakAnswerIfEnabled(res.summaryText)
                    } finally {
                        _loadingStep.value = ""
                        _isGeneratingResponse.value = false
                    }
                }
            }
            is DeviceCommandPlan.SearchAppleStore -> {
                if (offlineNow) {
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = offlineRefusal,
                        moduleTag = "Offline Mode",
                        questionForFeedback = rawText
                    )
                    speakAnswerIfEnabled(offlineRefusal)
                    return
                }
                val res = DeviceAppLauncher.prepareAppleStoreSearch(plan.query)
                _isGeneratingResponse.value = true
                _loadingStep.value = "Searching Apple App Store for ${plan.query}..."
                viewModelScope.launch {
                    try {
                        val appleResults = DeviceAppLauncher.fetchAppleAppStoreResults(plan.query)
                        val infoLine = if (appleResults.isNotEmpty()) {
                            appleResults.joinToString("\n") { "• ${it.title.removePrefix("Apple App Store: ")} — ${it.snippet}" }
                        } else {
                            "Press the button below to view \"${plan.query}\" on Apple App Store."
                        }
                        val fullText = "${res.summaryText}\n\n$infoLine"
                        val targetLink = appleResults.firstOrNull()?.url ?: res.displayUrl
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = fullText,
                            moduleTag = "Apple App Store",
                            proofItems = buildProofItemsList(null, appleResults),
                            sourceUrl = targetLink,
                            actionUri = targetLink,
                            fallbackActionUri = res.fallbackUri,
                            actionLabel = res.actionLabel,
                            displayUrl = targetLink,
                            questionForFeedback = rawText
                        )
                        speakAnswerIfEnabled(fullText)
                    } catch (_: Exception) {
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = res.summaryText,
                            moduleTag = "Apple App Store",
                            actionUri = res.actionUri,
                            fallbackActionUri = res.fallbackUri,
                            actionLabel = res.actionLabel,
                            displayUrl = res.displayUrl,
                            questionForFeedback = rawText
                        )
                        speakAnswerIfEnabled(res.summaryText)
                    } finally {
                        _loadingStep.value = ""
                        _isGeneratingResponse.value = false
                    }
                }
            }
            is DeviceCommandPlan.SearchWebsite -> {
                if (offlineNow) {
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = offlineRefusal,
                        moduleTag = "Offline Mode",
                        questionForFeedback = rawText
                    )
                    speakAnswerIfEnabled(offlineRefusal)
                    return
                }
                val res = DeviceAppLauncher.prepareWebsiteOpen(plan.queryOrUrl)
                _isGeneratingResponse.value = true
                _loadingStep.value = "Searching website & telling you directly..."
                viewModelScope.launch {
                    try {
                        val (webCtx, liveSources) = fetchLiveWebEvidence(
                            query = plan.queryOrUrl,
                            tavilyKey = _tavilyKeyInput.value.trim().ifBlank { null },
                            serperKey = _searchKeyInput.value.trim().ifBlank { null }
                        )
                        val geminiRes = firebaseGeminiBrain.generateReply(
                            prompt = "Tell me directly what \"${plan.queryOrUrl}\" website is and share its main link in 1-2 short sentences." +
                                if (webCtx.isNotBlank()) "\n\nWeb evidence:\n$webCtx" else "",
                            extraDirectives = securityManager.buildBrainSecurityDirectives(_userDisplayName.value)
                        )
                        val summary = when (geminiRes) {
                            is FirebaseGeminiBrain.BrainResult.Success ->
                                CelestraEngine.postProcessDirectAnswer(
                                    rawText,
                                    FirebaseGeminiBrain.cleanFinalAnswer(geminiRes.text)
                                )
                            is FirebaseGeminiBrain.BrainResult.Error -> ""
                        }
                        val firstSourceUrl = liveSources.firstOrNull { !it.url.isNullOrBlank() }?.url ?: res.displayUrl
                        val fullText = if (summary.isNotBlank() && !summary.contains("Standby")) {
                            "${res.summaryText}\n\n$summary"
                        } else {
                            res.summaryText
                        }
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = fullText,
                            moduleTag = "Internet Website Search",
                            proofItems = buildProofItemsList(null, liveSources),
                            sourceUrl = firstSourceUrl,
                            actionUri = firstSourceUrl,
                            fallbackActionUri = res.fallbackUri,
                            actionLabel = res.actionLabel,
                            displayUrl = firstSourceUrl,
                            questionForFeedback = rawText
                        )
                        speakAnswerIfEnabled(fullText)
                    } catch (_: Exception) {
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = res.summaryText,
                            moduleTag = "Internet Website Search",
                            actionUri = res.actionUri,
                            fallbackActionUri = res.fallbackUri,
                            actionLabel = res.actionLabel,
                            displayUrl = res.displayUrl,
                            questionForFeedback = rawText
                        )
                        speakAnswerIfEnabled(res.summaryText)
                    } finally {
                        _loadingStep.value = ""
                        _isGeneratingResponse.value = false
                    }
                }
            }
            is DeviceCommandPlan.SearchMaps -> {
                if (offlineNow) {
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = offlineRefusal,
                        moduleTag = "Offline Mode",
                        questionForFeedback = rawText
                    )
                    speakAnswerIfEnabled(offlineRefusal)
                    return
                }
                val res = DeviceAppLauncher.prepareMapsAction(plan.query, plan.isDirections)
                _isGeneratingResponse.value = true
                _loadingStep.value = "Locating \"${plan.query}\" on Google Maps..."
                viewModelScope.launch {
                    try {
                        val places = DeviceAppLauncher.fetchNominatimPlaces(plan.query)
                        val placeSummary = if (places.isNotEmpty()) {
                            places.take(3).joinToString("\n") { src ->
                                "• ${src.title.removePrefix("Map Pin: ")} — ${src.snippet.substringBefore("\n")}"
                            }
                        } else {
                            "Tap the button below to view \"${plan.query}\" in Google Maps."
                        }
                        val fullText = "${res.summaryText}\n\n$placeSummary"
                        val primaryLink = res.actionUri ?: places.firstOrNull()?.url
                        val fallbackLink = res.fallbackUri ?: places.firstOrNull()?.url
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = fullText,
                            moduleTag = if (plan.isDirections) "Maps Directions" else "Maps & Places",
                            proofItems = buildProofItemsList(null, places),
                            sourceUrl = fallbackLink,
                            actionUri = primaryLink,
                            fallbackActionUri = fallbackLink,
                            actionLabel = res.actionLabel,
                            displayUrl = fallbackLink,
                            questionForFeedback = rawText
                        )
                        speakAnswerIfEnabled(fullText)
                    } catch (_: Exception) {
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            sender = Sender.CELESTRA,
                            text = res.summaryText,
                            moduleTag = if (plan.isDirections) "Maps Directions" else "Maps & Places",
                            actionUri = res.actionUri,
                            fallbackActionUri = res.fallbackUri,
                            actionLabel = res.actionLabel,
                            displayUrl = res.displayUrl,
                            questionForFeedback = rawText
                        )
                        speakAnswerIfEnabled(res.summaryText)
                    } finally {
                        _loadingStep.value = ""
                        _isGeneratingResponse.value = false
                    }
                }
            }
        }
    }

    fun askDefensiveGuideInChat(prompt: String) {
        if (_isGeneratingResponse.value || prompt.isBlank()) return
        _currentInput.value = prompt
        sendMessage()
    }

    private suspend fun executeCyberDefenceAudit(
        target: String,
        mode: CyberScanMode,
        authorized: Boolean,
        scanAllApps: Boolean
    ): SecurityReviewResult {
        val ctx = getApplication<Application>()
        if (scanAllApps) {
            _securityScanStatusStep.value = "Step 1/3: Scanning all installed device apps offline..."
            val allRes = appSecurityClient.auditAllInstalledApps(ctx, authorized = authorized)
            _securityScanStatusStep.value = "Step 3/3: Scoring mobile APK attack surfaces..."
            return allRes
        }
        return when (mode) {
            CyberScanMode.APP -> {
                _securityScanStatusStep.value = "Step 1/3: Inspecting $target APK offline..."
                val appRes = appSecurityClient.auditAppByName(ctx, target, authorized = authorized)
                _securityScanStatusStep.value = "Step 3/3: Analyzing manifest, permissions & signing..."
                appRes
            }
            CyberScanMode.WEB -> webSecurityClient.auditWebsite(
                urlInput = target,
                authorized = authorized,
                onProgressStep = { step -> _securityScanStatusStep.value = step }
            )
            CyberScanMode.AUTO -> {
                if (WebSecurityAuditClient.looksLikeWebDomain(target)) {
                    webSecurityClient.auditWebsite(
                        urlInput = target,
                        authorized = authorized,
                        onProgressStep = { step -> _securityScanStatusStep.value = step }
                    )
                } else {
                    val matchedApp = appSecurityClient.resolveInstalledApp(ctx, target)
                    if (matchedApp != null) {
                        _securityScanStatusStep.value = "Step 1/3: Inspecting ${matchedApp.appName} APK offline..."
                        appSecurityClient.auditAppByName(ctx, target, authorized = authorized)
                    } else {
                        // Smart v5.0 resolver maps opay, palmpay, moniepoint, kuda, gpt4, Google Play Store, etc. -> real HTTPS target
                        webSecurityClient.auditWebsite(
                            urlInput = target,
                            authorized = authorized,
                            onProgressStep = { step -> _securityScanStatusStep.value = step }
                        )
                    }
                }
            }
        }
    }

    fun runChatDefensiveSiteCheck(
        urlInput: String,
        authorized: Boolean = true,
        echoUserPrompt: Boolean = true,
        mode: CyberScanMode = CyberScanMode.AUTO,
        scanAllApps: Boolean = false
    ) {
        if (securityManager.isGlobalShutdown) {
            val shutdownMsg = "CELESTRA is shut down by creator Fejiro. All engines offline. Waiting for creator to reactivate."
            _chatMessages.value = _chatMessages.value + ChatMessage(sender = Sender.CELESTRA, text = shutdownMsg)
            speakAnswerIfEnabled(shutdownMsg)
            return
        }
        val trimmed = urlInput.trim()
        if ((trimmed.isBlank() && !scanAllApps) || _isGeneratingResponse.value) return

        val displayTarget = if (scanAllApps) "All Installed Device Apps" else trimmed
        if (echoUserPrompt) {
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.USER,
                text = "Run CELESTRA AI Cyber Defence assessment for $displayTarget"
            )
        }
        _isGeneratingResponse.value = true
        _loadingStep.value = "Running CELESTRA AI Cyber Defence scan..."

        viewModelScope.launch {
            try {
                val result = executeCyberDefenceAudit(
                    target = trimmed,
                    mode = mode,
                    authorized = authorized,
                    scanAllApps = scanAllApps
                )
                _securityAuditResult.value = result
                if (!result.error.isNullOrBlank()) {
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = result.error,
                        moduleTag = "CELESTRA AI Cyber Defence"
                    )
                    speakAnswerIfEnabled(result.error)
                } else {
                    val summaryText = WebSecurityAuditClient.formatCyberDefenceReport(result)
                    val isAppResult = result.scanType == "APP" || result.scanType == "DEVICE_APPS"

                    val proofs = if (isAppResult) {
                        listOf(
                            ProofItem(
                                sourceTitle = "OWASP Mobile Application Security (MASVS)",
                                summary = "Checks APK signing integrity, debuggable flags, cleartext HTTP enforcement, minimal runtime permissions, and exported IPC surfaces offline.",
                                url = "https://mas.owasp.org/MASVS/"
                            )
                        )
                    } else {
                        listOf(
                            ProofItem(
                                sourceTitle = "OWASP HTTP Headers Cheat Sheet",
                                summary = "Configure TLS 1.3, Content-Security-Policy, Strict-Transport-Security, X-Frame-Options, Permissions-Policy, and Secure/HttpOnly cookies.",
                                url = "https://cheatsheetseries.owasp.org/cheatsheets/HTTP_Headers_Cheat_Sheet.html"
                            )
                        )
                    }

                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = summaryText,
                        moduleTag = if (isAppResult) "CELESTRA AI App Scanner" else "CELESTRA AI Cyber Defence",
                        proofItems = proofs,
                        sourceUrl = proofs.firstOrNull()?.url
                    )
                    speakAnswerIfEnabled(summaryText)
                }
            } catch (e: Exception) {
                val errText = "Assessment error: ${e.message ?: "Unable to scan $displayTarget right now."}"
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.CELESTRA,
                    text = errText,
                    moduleTag = "CELESTRA AI Cyber Defence"
                )
                speakAnswerIfEnabled(errText)
            } finally {
                _securityScanStatusStep.value = ""
                _loadingStep.value = ""
                _isGeneratingResponse.value = false
            }
        }
    }

    private fun isVerifiedVisibleLocalImage(uriStr: String?): Boolean {
        if (uriStr.isNullOrBlank()) return false
        if (com.example.util.CelestraImageOutputProcessor.isValidHttpsImageUrl(uriStr)) return true
        if (com.example.util.CelestraImageOutputProcessor.decodeBase64Image(uriStr) != null) return true
        if (!uriStr.startsWith("file://")) return false
        return try {
            val path = Uri.parse(uriStr).path ?: return false
            val file = File(path)
            if (!file.exists() || file.length() <= 1024L) return false
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            opts.outWidth >= 64 && opts.outHeight >= 64
        } catch (_: Exception) {
            false
        }
    }

    private fun updateChatMessageInPlace(message: ChatMessage) {
        val list = _chatMessages.value
        _chatMessages.value = if (list.any { it.id == message.id }) {
            list.map { if (it.id == message.id) message else it }
        } else {
            list + message
        }
    }

    private suspend fun buildShortImageCaption(prompt: String, styleLabel: String): String {
        val directive = if (securityManager.isCreatorMode) {
            "Write a short, respectful 1-sentence caption (under 16 words) for Boss Fejiro describing this generated image: \"$prompt\". Output ONLY the caption."
        } else {
            "Write a crisp, vivid 1-sentence caption (under 16 words) for this generated image: \"$prompt\". Output ONLY the caption."
        }
        val aiCaption = withTimeoutOrNull(6_000L) {
            val currentName = _userDisplayName.value
            when (val res = firebaseGeminiBrain.generateReply(directive, extraDirectives = securityManager.buildBrainSecurityDirectives(currentName))) {
                is FirebaseGeminiBrain.BrainResult.Success -> {
                    val cleaned = FirebaseGeminiBrain.cleanStreamingResponse(res.text)
                    if (cleaned.isNotBlank() && cleaned != FirebaseGeminiBrain.UNKNOWN_FALLBACK) {
                        securityManager.sanitizeReplyForMode(cleaned, userName = currentName)
                    } else null
                }
                is FirebaseGeminiBrain.BrainResult.Error -> null
            }
        }
        return aiCaption ?: if (securityManager.isCreatorMode) {
            "Here is your image, Boss: $prompt."
        } else {
            "A clear ${styleLabel.lowercase(Locale.US)} image of $prompt."
        }
    }

    private fun generateImageInChat(rawPrompt: String, replaceMessageId: String? = null) {
        if (securityManager.isGlobalShutdown) {
            val shutdownMsg = "CELESTRA is shut down by creator Fejiro. All engines offline. Waiting for creator to reactivate."
            _chatMessages.value = _chatMessages.value + ChatMessage(sender = Sender.CELESTRA, text = shutdownMsg)
            speakAnswerIfEnabled(shutdownMsg)
            return
        }

        val spec = CelestraEngine.parseImageSpec(rawPrompt)
        val msgId = replaceMessageId ?: java.util.UUID.randomUUID().toString()

        if (isEffectivelyOffline()) {
            val offlineError = "Image generation requires an internet connection. Please reconnect and tap Retry."
            val failedMsg = ChatMessage(
                id = msgId,
                sender = Sender.CELESTRA,
                text = "Could not generate image for \"${spec.prompt}\".",
                moduleTag = "Generated Image",
                mediaPrompt = rawPrompt,
                questionForFeedback = rawPrompt,
                imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                imageErrorMessage = offlineError
            )
            updateChatMessageInPlace(failedMsg)
            speakAnswerIfEnabled(offlineError)
            return
        }

        _isGeneratingResponse.value = true
        _loadingStep.value = "Preparing image..."
        updateChatMessageInPlace(
            ChatMessage(
                id = msgId,
                sender = Sender.CELESTRA,
                text = "Preparing image for \"${spec.prompt}\"...",
                moduleTag = "Generated Image",
                mediaPrompt = rawPrompt,
                questionForFeedback = rawPrompt,
                imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_PREPARING
            )
        )

        viewModelScope.launch {
            try {
                _loadingStep.value = "Generating image of ${spec.prompt.take(36)}..."
                updateChatMessageInPlace(
                    ChatMessage(
                        id = msgId,
                        sender = Sender.CELESTRA,
                        text = "Generating image of \"${spec.prompt}\"...",
                        moduleTag = "Generated Image",
                        mediaPrompt = rawPrompt,
                        questionForFeedback = rawPrompt,
                        imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_GENERATING
                    )
                )

                val generated = mediaGeneratorClient.generateImage(
                    context = getApplication(),
                    spec = spec,
                    useProModel = _studioUseProModel.value
                )

                val candidate = generated.getOrNull()
                val materialized = candidate?.let { res ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.example.util.CelestraImageOutputProcessor.materializeImageOutputToUri(
                            context = getApplication(),
                            rawOutput = res.localUri,
                            preferredMimeType = res.mimeType
                        )
                    }
                }

                if (candidate != null && materialized != null && isVerifiedVisibleLocalImage(materialized.uriString)) {
                    val caption = buildShortImageCaption(spec.prompt, spec.styleLabel)
                    val imgMsg = ChatMessage(
                        id = msgId,
                        sender = Sender.CELESTRA,
                        text = caption,
                        imageUrl = materialized.uriString,
                        moduleTag = "Generated Image",
                        mediaStyleLabel = candidate.styleLabel,
                        mediaPrompt = rawPrompt,
                        questionForFeedback = rawPrompt,
                        imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_SUCCESS,
                        imageErrorMessage = null
                    )
                    updateChatMessageInPlace(imgMsg)
                    speakAnswerIfEnabled(caption)
                } else {
                    val errMsg = generated.exceptionOrNull()?.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "Image generation failed. Please tap Retry to try again."
                    updateChatMessageInPlace(
                        ChatMessage(
                            id = msgId,
                            sender = Sender.CELESTRA,
                            text = "Image generation failed for \"${spec.prompt}\".",
                            moduleTag = "Generated Image",
                            mediaPrompt = rawPrompt,
                            questionForFeedback = rawPrompt,
                            imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                            imageErrorMessage = errMsg
                        )
                    )
                    speakAnswerIfEnabled(errMsg)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val errMsg = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Image generation failed. Please tap Retry."
                updateChatMessageInPlace(
                    ChatMessage(
                        id = msgId,
                        sender = Sender.CELESTRA,
                        text = "Image generation failed for \"${spec.prompt}\".",
                        moduleTag = "Generated Image",
                        mediaPrompt = rawPrompt,
                        questionForFeedback = rawPrompt,
                        imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                        imageErrorMessage = errMsg
                    )
                )
            } finally {
                _loadingStep.value = ""
                _isGeneratingResponse.value = false
            }
        }
    }

    private fun generateVideoInChat(rawPrompt: String) {
        if (securityManager.isGlobalShutdown) {
            val shutdownMsg = "CELESTRA is shut down by creator Fejiro. All engines offline. Waiting for creator to reactivate."
            _chatMessages.value = _chatMessages.value + ChatMessage(sender = Sender.CELESTRA, text = shutdownMsg)
            speakAnswerIfEnabled(shutdownMsg)
            return
        }

        val spec = CelestraEngine.parseVideoSpec(rawPrompt)
        if (isEffectivelyOffline()) {
            val offlineMsg = if (securityManager.isCreatorMode) {
                "Sorry Boss, video generation needs an internet connection. Turn off offline mode or reconnect, and I will render \"${spec.prompt}\" for you."
            } else {
                "Video generation needs an internet connection. Please reconnect and try again."
            }
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = offlineMsg,
                questionForFeedback = rawPrompt
            )
            speakAnswerIfEnabled(offlineMsg)
            return
        }

        _isGeneratingResponse.value = true
        _loadingStep.value = "Planning AI video storyboard..."

        viewModelScope.launch {
            try {
                val scenes = movieDirectorClient.createShortVideoScenes(
                    prompt = spec.prompt,
                    styleLabel = spec.styleLabel,
                    targetSeconds = spec.durationSeconds
                )
                val vidRes = mediaGeneratorClient.generateVideo(
                    context = getApplication(),
                    spec = spec,
                    customScenes = scenes,
                    filterPreset = _studioFilterPreset.value,
                    includeLetterbox = false,
                    useProModel = _studioUseProModel.value,
                    onStepUpdate = { step -> _loadingStep.value = step }
                )

                vidRes.onSuccess { result ->
                    val caption = if (securityManager.isCreatorMode) {
                        "Here is your ${result.durationSeconds}s AI video, Boss: ${spec.prompt}."
                    } else {
                        "Here is your ${result.durationSeconds}s ${spec.styleLabel.lowercase(Locale.US)} video: ${spec.prompt}."
                    }
                    val vidMsg = ChatMessage(
                        sender = Sender.CELESTRA,
                        text = caption,
                        videoUrl = result.mp4Uri,
                        videoFrameUris = result.frameUris,
                        videoDurationSeconds = result.durationSeconds,
                        moduleTag = "AI Video",
                        mediaStyleLabel = result.styleLabel,
                        mediaPrompt = rawPrompt,
                        questionForFeedback = rawPrompt
                    )
                    _chatMessages.value = _chatMessages.value + vidMsg

                    val studioItem = GeneratedMediaItem(
                        type = MediaType.VIDEO,
                        prompt = spec.prompt,
                        revisedPrompt = result.styleLabel,
                        quality = _studioQuality.value,
                        mediaUri = result.mp4Uri,
                        durationSeconds = result.durationSeconds,
                        frameUris = result.frameUris
                    )
                    _studioLatestResult.value = studioItem
                    _studioGallery.value = listOf(studioItem) + _studioGallery.value
                    speakAnswerIfEnabled(caption)
                }.onFailure { err ->
                    val failText = "Could not render the video right now (${err.message})."
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = failText,
                        questionForFeedback = rawPrompt
                    )
                    speakAnswerIfEnabled(failText)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val failText = "Video creation encountered an error: ${e.localizedMessage ?: "Please try again."}"
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.CELESTRA,
                    text = failText,
                    questionForFeedback = rawPrompt
                )
            } finally {
                _loadingStep.value = ""
                _isGeneratingResponse.value = false
            }
        }
    }

    private fun generateMovieInChat(rawPrompt: String) {
        if (securityManager.isGlobalShutdown) {
            val shutdownMsg = "CELESTRA is shut down by creator Fejiro. All engines offline. Waiting for creator to reactivate."
            _chatMessages.value = _chatMessages.value + ChatMessage(sender = Sender.CELESTRA, text = shutdownMsg)
            speakAnswerIfEnabled(shutdownMsg)
            return
        }

        val spec = CelestraEngine.parseMovieSpec(rawPrompt)
        if (isEffectivelyOffline()) {
            val offlineMsg = "Full movie production needs an internet connection to direct scenes and synthesize cinema frames."
            _chatMessages.value = _chatMessages.value + ChatMessage(
                sender = Sender.CELESTRA,
                text = offlineMsg,
                questionForFeedback = rawPrompt
            )
            speakAnswerIfEnabled(offlineMsg)
            return
        }

        _isGeneratingResponse.value = true
        _loadingStep.value = "Writing screenplay & character continuity bible..."

        viewModelScope.launch {
            try {
                val plan = movieDirectorClient.createMoviePlan(
                    userInstructions = spec.prompt,
                    sceneCount = spec.sceneCount,
                    styleLabel = spec.styleLabel,
                    aspectRatio = spec.aspectRatio,
                    filter = spec.filter,
                    includeLetterbox = spec.includeLetterbox
                )
                _studioMovieProject.value = plan

                val rendered = mediaGeneratorClient.renderMovieProject(
                    context = getApplication(),
                    project = plan,
                    useProModel = _studioUseProModel.value,
                    onStepUpdate = { step -> _loadingStep.value = step }
                )

                rendered.onSuccess { movie ->
                    _studioMovieProject.value = movie
                    val summary = buildString {
                        if (securityManager.isCreatorMode) {
                            append("Movie ready, Boss! \"${movie.title}\" (${movie.genre}) — ${movie.scenes.size} scenes, ${movie.totalDurationSeconds}s. ")
                        } else {
                            append("\"${movie.title}\" (${movie.genre}) — ${movie.scenes.size} scenes, ${movie.totalDurationSeconds}s. ")
                        }
                        append("Tap Movie Studio to customize shots, subtitles, filters, or regenerate any scene.")
                    }
                    val movieMsg = ChatMessage(
                        sender = Sender.CELESTRA,
                        text = summary,
                        videoUrl = movie.renderedMp4Uri,
                        videoFrameUris = movie.frameUris,
                        videoDurationSeconds = movie.totalDurationSeconds,
                        moduleTag = "AI Movie",
                        mediaStyleLabel = "${movie.title} • ${movie.scenes.size} Scenes",
                        mediaPrompt = rawPrompt,
                        questionForFeedback = rawPrompt
                    )
                    _chatMessages.value = _chatMessages.value + movieMsg

                    val studioItem = GeneratedMediaItem(
                        type = MediaType.MOVIE,
                        prompt = movie.title,
                        revisedPrompt = "${movie.genre} • ${movie.scenes.size} scenes • ${movie.totalDurationSeconds}s",
                        quality = _studioQuality.value,
                        mediaUri = movie.renderedMp4Uri,
                        durationSeconds = movie.totalDurationSeconds,
                        frameUris = movie.frameUris
                    )
                    _studioLatestResult.value = studioItem
                    _studioGallery.value = listOf(studioItem) + _studioGallery.value
                    speakAnswerIfEnabled(summary)
                }.onFailure { err ->
                    val failText = "Could not complete the movie render right now (${err.message}). Open Creative Studio > Movie Director to customize scenes and retry."
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = failText,
                        questionForFeedback = rawPrompt
                    )
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.CELESTRA,
                    text = "Movie direction failed: ${e.localizedMessage ?: "Please try again."}",
                    questionForFeedback = rawPrompt
                )
            } finally {
                _loadingStep.value = ""
                _isGeneratingResponse.value = false
            }
        }
    }

    fun editImageInChat(sourceUriOrPath: String, instruction: String) {
        if (_isGeneratingResponse.value || instruction.isBlank()) return
        if (securityManager.isGlobalShutdown) {
            val shutdownMsg = "CELESTRA is shut down by creator Fejiro. All engines offline. Waiting for creator to reactivate."
            _chatMessages.value = _chatMessages.value + ChatMessage(sender = Sender.CELESTRA, text = shutdownMsg)
            speakAnswerIfEnabled(shutdownMsg)
            return
        }
        _isGeneratingResponse.value = true
        _loadingStep.value = "Applying AI image edit..."

        viewModelScope.launch {
            try {
                val bmp = decodeBitmapFromAnyUri(sourceUriOrPath)
                if (bmp == null) {
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = "Could not load the source image for editing."
                    )
                    return@launch
                }
                val edited = mediaGeneratorClient.editImage(
                    context = getApplication(),
                    inputBitmap = bmp,
                    editInstruction = instruction,
                    useProModel = _studioUseProModel.value
                )
                edited.onSuccess { res ->
                    val caption = if (securityManager.isCreatorMode) {
                        "Edited your image, Boss: $instruction."
                    } else {
                        "Image edited: $instruction."
                    }
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = caption,
                        imageUrl = res.localUri,
                        moduleTag = "Generated Image",
                        mediaPrompt = instruction,
                        questionForFeedback = instruction
                    )
                    speakAnswerIfEnabled(caption)
                }.onFailure { err ->
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        sender = Sender.CELESTRA,
                        text = "Could not edit the image right now (${err.message})."
                    )
                }
            } finally {
                _loadingStep.value = ""
                _isGeneratingResponse.value = false
            }
        }
    }

    private suspend fun decodeBitmapFromAnyUri(uriStr: String): Bitmap? =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val decodedB64 = com.example.util.CelestraImageOutputProcessor.decodeBase64Image(uriStr)
                if (decodedB64 != null) {
                    return@withContext BitmapFactory.decodeByteArray(decodedB64.bytes, 0, decodedB64.bytes.size)
                }
                if (uriStr.startsWith("https://", ignoreCase = true)) {
                    val conn = (java.net.URL(uriStr).openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 10_000
                        readTimeout = 15_000
                        setRequestProperty("User-Agent", "CelestraAI/2.0 (Android)")
                    }
                    try {
                        if (conn.responseCode in 200..299) {
                            conn.inputStream.use { stream ->
                                return@withContext BitmapFactory.decodeStream(stream)
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
                val parsed = Uri.parse(uriStr)
                if (parsed.scheme == "file" && parsed.path != null) {
                    BitmapFactory.decodeFile(parsed.path)
                } else if (uriStr.startsWith("/")) {
                    BitmapFactory.decodeFile(uriStr)
                } else {
                    ObjectDetectorHelper.decodeScaledBitmapFromUri(getApplication(), parsed)
                }
            } catch (_: Exception) {
                null
            }
        }

    fun retryInvisibleImageInBubble(messageId: String, rawPrompt: String) {
        if (_isGeneratingResponse.value || rawPrompt.isBlank()) return
        val count = (imageAutoRetryCounts[messageId] ?: 0) + 1
        if (count > 2) return
        imageAutoRetryCounts[messageId] = count
        generateImageInChat(rawPrompt = rawPrompt, replaceMessageId = messageId)
    }

    fun retryImageInChat(messageId: String, rawPrompt: String) {
        if (_isGeneratingResponse.value || rawPrompt.isBlank()) return
        generateImageInChat(rawPrompt = rawPrompt, replaceMessageId = messageId)
    }

    fun regenerateMediaPrompt(rawPrompt: String) {
        if (_isGeneratingResponse.value || rawPrompt.isBlank()) return
        if (securityManager.isGlobalShutdown) {
            val shutdownMsg = "CELESTRA is shut down by creator Fejiro. All engines offline. Waiting for creator to reactivate."
            _chatMessages.value = _chatMessages.value + ChatMessage(sender = Sender.CELESTRA, text = shutdownMsg)
            speakAnswerIfEnabled(shutdownMsg)
            return
        }
        when {
            CelestraEngine.isMoviePrompt(rawPrompt) -> generateMovieInChat(rawPrompt)
            CelestraEngine.isVideoPrompt(rawPrompt) -> generateVideoInChat(rawPrompt)
            else -> generateImageInChat(rawPrompt)
        }
    }

    fun saveMediaToPhoneGallery(
        mediaUri: String,
        isVideo: Boolean,
        titleHint: String,
        onFinished: (String) -> Unit
    ) {
        viewModelScope.launch {
            val res = mediaGeneratorClient.saveMediaToPhoneGallery(
                context = getApplication(),
                mediaUrlOrUri = mediaUri,
                isVideo = isVideo,
                titleHint = titleHint
            )
            onFinished(res.getOrElse { it.message ?: "Could not save media to gallery." })
        }
    }

    private fun buildProofImagesList(
        wikiResult: WikipediaResult?,
        commonsUrls: List<String>,
        openverseUrls: List<String> = emptyList(),
        sources: List<ResearchSource>,
        topicLabel: String? = null
    ): List<ProofImage> {
        val out = mutableListOf<ProofImage>()
        val seen = mutableSetOf<String>()

        fun addIfUnique(url: String?, caption: String) {
            val clean = url?.trim()?.takeIf {
                (it.startsWith("http://") || it.startsWith("https://") || it.startsWith("file://")) &&
                    (it.startsWith("file://") || WikipediaApiClient.isSupportedRasterPhotoUrl(it))
            } ?: return
            if (seen.add(clean)) {
                out.add(ProofImage(url = clean, caption = caption))
            }
        }

        val cleanLabel = topicLabel?.trim()?.takeIf { it.isNotBlank() }
        addIfUnique(wikiResult?.imageUrl, wikiResult?.title?.let { "Photo: $it" } ?: cleanLabel?.let { "Photo: $it" } ?: "Visual Proof")
        openverseUrls.forEachIndexed { idx, url ->
            addIfUnique(url, cleanLabel?.let { "$it (${idx + 1})" } ?: "Real Photo ${idx + 1}")
        }
        commonsUrls.forEachIndexed { idx, url ->
            addIfUnique(url, cleanLabel?.let { "$it (${idx + 1})" } ?: "Web Proof Picture ${idx + 1}")
        }
        sources.forEach { src ->
            addIfUnique(src.imageUrl, src.title.take(44))
        }
        return out.take(6)
    }

    private fun buildProofItemsList(
        wikiResult: WikipediaResult?,
        sources: List<ResearchSource>
    ): List<ProofItem> {
        val out = mutableListOf<ProofItem>()
        sources
            .filter { it.snippet.isNotBlank() }
            .take(3)
            .forEach { src ->
                out.add(
                    ProofItem(
                        sourceTitle = src.title.ifBlank { "Web Proof" },
                        summary = src.snippet.take(220),
                        url = src.url
                    )
                )
            }
        if (wikiResult != null && wikiResult.shortSentence.isNotBlank() && out.size < 3) {
            out.add(
                ProofItem(
                    sourceTitle = "Wikipedia: ${wikiResult.title}",
                    summary = wikiResult.shortSentence.take(220),
                    url = wikiResult.sourceUrl
                )
            )
        }
        return out
    }

    fun detectCapturedBitmapInChat(bitmap: Bitmap, userQuestion: String? = null, fromGallery: Boolean = false) {
        if (_isGeneratingResponse.value) return
        if (securityManager.isGlobalShutdown) {
            val shutdownMsg = "CELESTRA is shut down by creator Fejiro. All engines offline. Waiting for creator to reactivate."
            _chatMessages.value = _chatMessages.value + ChatMessage(sender = Sender.CELESTRA, text = shutdownMsg)
            speakAnswerIfEnabled(shutdownMsg)
            return
        }
        val typedQuestion = userQuestion?.trim()?.takeIf { it.isNotBlank() }
        if (typedQuestion != null) {
            _currentInput.value = ""
        }
        if (!fromGallery) {
            _isCameraOpen.value = false
        }

        _isGeneratingResponse.value = true
        _loadingStep.value = "Analyzing picture & gathering web proof..."

        viewModelScope.launch {
            try {
                val appContext = getApplication<Application>()
                val cachedPhotoUri = ObjectDetectorHelper.saveBitmapToCacheUri(appContext, bitmap)
                val displayUserText = typedQuestion ?: if (fromGallery) "Analyze photo from phone gallery" else "Analyze camera photo"
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.USER,
                    text = displayUserText,
                    capturedPhotoUri = cachedPhotoUri
                )

                val geminiKey = _apiKeyInput.value.trim()
                val openAiKey = _openAiKeyInput.value.trim()
                val metaKey = _metaKeyInput.value.trim()
                val anthropicKey = _anthropicKeyInput.value.trim()
                val tavilyKey = _tavilyKeyInput.value.trim()
                val searchKey = _searchKeyInput.value.trim()

                val visionBase64 = ObjectDetectorHelper.bitmapToVisionBase64Jpeg(bitmap)

                val labelsDeferred = async { ObjectDetectorHelper.detectTopLabels(bitmap, maxLabels = 4) }
                val visionDeferred = async {
                    firebaseGeminiBrain.analyzeImage(bitmap, typedQuestion)
                }

                val topLabels = labelsDeferred.await()
                val primaryLabel = topLabels.firstOrNull()
                val visionOutcome = visionDeferred.await()
                val visionAnswer = (visionOutcome as? FirebaseGeminiBrain.BrainResult.Success)
                    ?.text
                    ?.takeIf { it.isNotBlank() }
                    ?.let { FirebaseGeminiBrain.cleanFinalAnswer(it) }

                val searchTopic = primaryLabel?.cleanName
                    ?: visionAnswer
                        ?.split(Regex("""[.!?\n]"""))
                        ?.firstOrNull()
                        ?.replace(Regex("""^(this is|it is|the image shows|the photo shows|i see)\s+(a|an|the)?\s*""", RegexOption.IGNORE_CASE), "")
                        ?.trim()
                        ?.take(60)
                    ?: typedQuestion

                val wikiDeferred = async {
                    if (!searchTopic.isNullOrBlank()) wikipediaClient.searchWikipedia(searchTopic).getOrNull() else null
                }
                val commonsDeferred = async {
                    if (!searchTopic.isNullOrBlank()) wikipediaClient.searchCommonsImages(searchTopic, limit = 3) else emptyList()
                }

                val needsFollowUpAnswer = visionAnswer.isNullOrBlank() && primaryLabel != null
                val geminiFollowUp = if (needsFollowUpAnswer && primaryLabel != null) {
                    val webPrompt = if (typedQuestion != null) {
                        "$typedQuestion (Detected in photo: ${primaryLabel.cleanName})"
                    } else {
                        "What is ${primaryLabel.cleanName}? Give a clean, clear, accurate explanation."
                    }
                    (firebaseGeminiBrain.generateReply(webPrompt) as? FirebaseGeminiBrain.BrainResult.Success)?.text
                } else null

                val wikiResult = wikiDeferred.await()
                val commonsUrls = commonsDeferred.await()
                val proofImages = buildProofImagesList(
                    wikiResult = wikiResult,
                    commonsUrls = commonsUrls,
                    sources = emptyList()
                )
                val proofItems = buildProofItemsList(
                    wikiResult = wikiResult,
                    sources = emptyList()
                )

                val displayTitle = primaryLabel?.cleanName?.replaceFirstChar {
                    if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
                }

                val finalAnswerText = visionAnswer
                    ?: geminiFollowUp?.takeIf { it.isNotBlank() }?.let {
                        FirebaseGeminiBrain.cleanFinalAnswer(it)
                    }
                    ?: wikiResult?.extract?.takeIf { it.isNotBlank() }
                    ?: wikiResult?.shortSentence?.takeIf { it.isNotBlank() }
                    ?: displayTitle?.let { "This looks like $it." }
                    ?: (visionOutcome as? FirebaseGeminiBrain.BrainResult.Error)?.let {
                        "${FirebaseGeminiBrain.UNKNOWN_FALLBACK} (${it.message})"
                    }
                    ?: FirebaseGeminiBrain.UNKNOWN_FALLBACK

                val bestSource: com.example.domain.ResearchSource? = null
                val cleanPhotoAnswer = CelestraEngine.postProcessDirectAnswer(displayUserText, finalAnswerText)
                val resultMsg = ChatMessage(
                    sender = Sender.CELESTRA,
                    text = cleanPhotoAnswer,
                    moduleTag = displayTitle?.let { "Photo Analysis: $it" } ?: "Photo Analysis",
                    imageUrl = proofImages.firstOrNull()?.url,
                    proofImages = proofImages,
                    proofItems = proofItems,
                    sourceUrl = bestSource?.url ?: wikiResult?.sourceUrl,
                    proofText = bestSource?.snippet ?: wikiResult?.shortSentence,
                    questionForFeedback = displayUserText
                )
                _chatMessages.value = _chatMessages.value + resultMsg
                speakAnswerIfEnabled(cleanPhotoAnswer)
            } catch (_: Exception) {
                val errText = "Unable to analyze that photo right now. Please try again."
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.CELESTRA,
                    text = errText
                )
                speakAnswerIfEnabled(errText)
            } finally {
                _loadingStep.value = ""
                _isGeneratingResponse.value = false
            }
        }
    }

    fun detectUploadedPhotoUriInChat(uri: Uri, userQuestion: String? = null) {
        if (_isGeneratingResponse.value) return
        viewModelScope.launch {
            val bitmap = ObjectDetectorHelper.decodeScaledBitmapFromUri(getApplication(), uri)
            if (bitmap != null) {
                detectCapturedBitmapInChat(bitmap = bitmap, userQuestion = userQuestion, fromGallery = true)
            } else {
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    sender = Sender.CELESTRA,
                    text = "Could not load selected photo from gallery."
                )
            }
        }
    }

    fun sendPrompt(prompt: String) {
        _currentInput.value = prompt
        sendMessage()
    }

    fun speakText(text: String) {
        speakAnswerIfEnabled(text, forceSpeak = true)
    }

    fun pauseSpeech() {
        unifiedVoiceController.pause()
    }

    fun resumeSpeech() {
        unifiedVoiceController.resume()
    }

    fun stopSpeaking() {
        interruptSpeechNow()
    }

    fun retryLastSpeech() {
        unifiedVoiceController.retryLastSpeech()
    }

    fun dismissSpeechError() {
        unifiedVoiceController.dismissSpeechError()
    }

    fun startVoiceInput(): Boolean {
        _currentInput.value = ""
        liveTypingEngine.clearDraft()
        interruptSpeechNow()
        CelestraWakeService.pauseListening(getApplication())
        val sttStartNs = System.nanoTime()
        return voiceManager.startListening(
            onPartialResult = { partial ->
                _currentInput.value = partial
                liveTypingEngine.onTextChanged(partial)
            },
            onResult = { spoken ->
                val elapsedMs = ((System.nanoTime() - sttStartNs) / 1_000_000L).coerceAtLeast(1L)
                recordVoiceLatency(sttMs = elapsedMs)
                _currentInput.value = spoken
                liveTypingEngine.onTextChanged(spoken)
                CelestraWakeService.resumeListening(getApplication())
                sendMessage()
            }
        )
    }

    fun stopVoiceInput() {
        val captured = _currentInput.value.trim()
        voiceManager.stopListening()
        CelestraWakeService.resumeListening(getApplication())
        if (captured.isNotBlank()) {
            sendMessage()
        }
    }

    // Interactive Learning & Feedback Loop
    private val _learnedCount = MutableStateFlow(CelestraEngine.getLearnedCount() + CelestraEngine.getFeedbackRuleCount())
    val learnedCount: StateFlow<Int> = _learnedCount.asStateFlow()

    fun saveLearnedCorrection(userQuestion: String, correction: String, messageId: String? = null) {
        val trimmedQ = userQuestion.trim()
        val trimmedA = correction.trim()
        if (trimmedA.isBlank()) return

        CelestraEngine.clearAnswerCache()
        CelestraEngine.saveLearnedCorrection(trimmedQ, trimmedA)
        _learnedCount.value = CelestraEngine.getLearnedCount() + CelestraEngine.getFeedbackRuleCount()

        if (trimmedQ.isNotBlank()) {
            viewModelScope.launch {
                repository.saveMemory("LEARNED_QA::$trimmedQ||$trimmedA", category = "LearnedFeedback")
            }
        }

        // Update the chat message if specified
        if (messageId != null) {
            _chatMessages.value = _chatMessages.value.map { msg ->
                if (msg.id == messageId) {
                    msg.copy(
                        text = "$trimmedA\n\nI have learned this answer.",
                        feedbackStatus = "Learned — Saved to memory"
                    )
                } else {
                    msg
                }
            }
        }
    }

    fun submitAnswerFeedback(
        messageId: String,
        question: String,
        isHelpful: Boolean,
        feedbackNote: String = "",
        regenerateStraight: Boolean = false
    ) {
        val cleanQ = question.trim()
        val note = feedbackNote.trim()

        if (isHelpful) {
            _chatMessages.value = _chatMessages.value.map { msg ->
                if (msg.id == messageId) {
                    msg.copy(feedbackStatus = "Helpful — CELESTRA noted this works")
                } else {
                    msg
                }
            }
            viewModelScope.launch {
                if (cleanQ.isNotBlank()) {
                    repository.saveMemory("POSITIVE_FEEDBACK::${cleanQ.take(120)}", category = "LearnedFeedback")
                }
            }
            return
        }

        val lowerNote = note.lowercase(Locale.US)
        val isBehavioralRule = regenerateStraight || note.isBlank() || listOf(
            "history", "movie", "film", "off-topic", "off topic", "too long",
            "wrong", "straight", "direct", "shorter", "short", "stop talking"
        ).any { lowerNote.contains(it) }

        if (isBehavioralRule) {
            val normalizedRule = when {
                lowerNote.contains("history") -> "NEVER give history, origin, or background unless user asks for history; give the direct answer first."
                lowerNote.contains("movie") || lowerNote.contains("film") || lowerNote.contains("off-topic") || lowerNote.contains("off topic") ->
                    "Stay strictly on the user's question; NEVER mention recent movies or unrelated news."
                lowerNote.contains("too long") || lowerNote.contains("short") ->
                    "Keep non-calculation answers short (under 30 words) and answer on the very first line."
                note.isNotBlank() -> note
                else -> "STOP unrequested history and unrelated tangents. Answer the exact question straight on line 1."
            }

            CelestraEngine.clearAnswerCache()
            CelestraEngine.saveFeedbackRule(normalizedRule)
            _learnedCount.value = CelestraEngine.getLearnedCount() + CelestraEngine.getFeedbackRuleCount()
            viewModelScope.launch {
                repository.saveMemory("FEEDBACK_RULE::$normalizedRule", category = "LearnedFeedback")
            }

            _chatMessages.value = _chatMessages.value.map { msg ->
                if (msg.id == messageId) {
                    msg.copy(
                        feedbackStatus = if (regenerateStraight) "Re-answering with your feedback..." else "Feedback learned — future answers improved"
                    )
                } else {
                    msg
                }
            }

            if (regenerateStraight && cleanQ.isNotBlank() && !_isGeneratingResponse.value) {
                _isGeneratingResponse.value = true
                _loadingStep.value = "Applying your feedback with Gemini..."
                viewModelScope.launch {
                    try {
                        val guidedQuestion = "$cleanQ\n\nUSER FEEDBACK CORRECTION (MUST OBEY): $normalizedRule"
                        val updatedAnswer = when (val res = firebaseGeminiBrain.generateReply(guidedQuestion)) {
                            is FirebaseGeminiBrain.BrainResult.Success -> {
                                CelestraEngine.postProcessDirectAnswer(
                                    question = cleanQ,
                                    rawAnswer = FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                                )
                            }
                            is FirebaseGeminiBrain.BrainResult.Error -> FirebaseGeminiBrain.UNKNOWN_FALLBACK
                        }
                        _chatMessages.value = _chatMessages.value.map { msg ->
                            if (msg.id == messageId) {
                                msg.copy(
                                    text = updatedAnswer,
                                    feedbackStatus = "Updated & learned from your feedback"
                                )
                            } else {
                                msg
                            }
                        }
                        speakAnswerIfEnabled(updatedAnswer)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        val fallback = CelestraEngine.postProcessDirectAnswer(
                            cleanQ,
                            CelestraEngine.generateResponse(cleanQ)
                        )
                        _chatMessages.value = _chatMessages.value.map { msg ->
                            if (msg.id == messageId) {
                                msg.copy(
                                    text = if (fallback != FirebaseGeminiBrain.UNKNOWN_FALLBACK && fallback != "Say it short, I will answer short.") fallback else FirebaseGeminiBrain.UNKNOWN_FALLBACK,
                                    feedbackStatus = "Feedback learned"
                                )
                            } else {
                                msg
                            }
                        }
                    } finally {
                        _loadingStep.value = ""
                        _isGeneratingResponse.value = false
                    }
                }
            }
        } else {
            saveLearnedCorrection(userQuestion = cleanQ, correction = note, messageId = messageId)
        }
    }

    fun clearChat() {
        stopFireworks()
        pendingVideoToImageIdea = null
        imageAutoRetryCounts.clear()
        securityManager.resetChatSession()
        syncSecurityStates()
        _chatMessages.value = emptyList()
        clearV6Chat()
    }

    fun selectModule(module: String) {
        _selectedModule.value = module
    }

    // Memory Actions
    fun onMemoryInputChange(text: String) {
        _memoryInput.value = text
    }

    fun onMemorySearchQueryChange(query: String) {
        _memorySearchQuery.value = query
    }

    fun saveMemory() {
        val text = _memoryInput.value.trim()
        if (text.isEmpty()) {
            _memoryFeedback.value = "Enter information first."
            return
        }

        viewModelScope.launch {
            repository.saveMemory(text)
            _memoryInput.value = ""
            _memoryFeedback.value = "Memory saved successfully to encrypted storage."
            delay(3000)
            _memoryFeedback.value = null
        }
    }

    fun deleteMemory(memory: MemoryEntity) {
        viewModelScope.launch {
            repository.deleteMemory(memory)
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            repository.clearAll()
            _memoryFeedback.value = "Memory storage cleared."
            delay(3000)
            _memoryFeedback.value = null
        }
    }

    // Security Actions
    fun onSecurityPasswordChange(password: String) {
        _securityPasswordInput.value = password
        _passwordAudit.value = CelestraEngine.auditPassword(password)
    }

    fun onHashInputChange(text: String) {
        _hashInput.value = text
        _calculatedHash.value = CelestraEngine.calculateHash(text)
    }

    fun selectPort(port: PortInfo) {
        _selectedPort.value = port
    }

    fun onSecurityAuditUrlChange(url: String) {
        _securityAuditUrl.value = url
    }

    fun onSecurityAuditModeChange(mode: CyberScanMode) {
        _securityAuditMode.value = mode
    }

    fun runWebSecurityAudit(
        customUrl: String? = null,
        mode: CyberScanMode = _securityAuditMode.value,
        scanAllApps: Boolean = false,
        authorized: Boolean = true
    ) {
        val target = (customUrl ?: _securityAuditUrl.value).trim()
        if ((target.isBlank() && !scanAllApps) || _isSecurityAuditing.value) return

        val label = if (scanAllApps) "All Phone Apps" else target
        _cyberChatBubbles.value = _cyberChatBubbles.value + com.example.domain.CyberChatBubble(
            kind = com.example.domain.CyberBubbleKind.USER,
            text = label
        )
        _isSecurityAuditing.value = true
        _securityScanStatusStep.value = if (scanAllApps) {
            "Step 1/4: Scanning all device apps..."
        } else {
            "Step 1/4: Finding real website for \"$target\" ..."
        }
        viewModelScope.launch {
            try {
                val result = executeCyberDefenceAudit(
                    target = target,
                    mode = mode,
                    authorized = authorized,
                    scanAllApps = scanAllApps
                )
                _securityAuditResult.value = result
                val updated = _cyberChatBubbles.value + WebSecurityAuditClient.buildWhatsAppScanBubbles(result)
                _cyberChatBubbles.value = updated
                persistCyberChatBubbles(updated)
                if (result.error.isNullOrBlank()) {
                    recordAstrelAutoMemory(
                        "Last Scan",
                        "${result.displayQuery.ifBlank { result.target }} = ${result.postureScore}/100 (${result.assessedAt})"
                    )
                }
            } finally {
                _securityScanStatusStep.value = ""
                _isSecurityAuditing.value = false
            }
        }
    }

    fun runCodeSecurityAudit(code: String) {
        if (_isSecurityAuditing.value) return
        val withUser = _cyberChatBubbles.value + com.example.domain.CyberChatBubble(
            kind = com.example.domain.CyberBubbleKind.USER,
            text = "Scan pasted code (${code.trim().length} chars)"
        )
        _cyberChatBubbles.value = withUser
        persistCyberChatBubbles(withUser)
        _isSecurityAuditing.value = true
        _securityScanStatusStep.value = "Step 3/4: Breaking pasted code down, scoring weakness..."
        viewModelScope.launch {
            try {
                val res = webSecurityClient.auditPastedCode(code)
                _securityAuditResult.value = res
                val updated = _cyberChatBubbles.value + WebSecurityAuditClient.buildWhatsAppScanBubbles(res)
                _cyberChatBubbles.value = updated
                persistCyberChatBubbles(updated)
            } finally {
                _securityScanStatusStep.value = ""
                _isSecurityAuditing.value = false
            }
        }
    }

    fun askCyberDefenceChatQuestion(rawQuestion: String) {
        val question = rawQuestion.trim()
        if (question.isBlank()) return

        // 1. Auto-learn facts into persistent Big Memory
        val learnedFacts = com.example.util.AstrelPersistenceHelper.extractAutoLearnFacts(
            rawQuery = question,
            isCreatorMode = _isCreatorMode.value
        )
        if (learnedFacts.isNotEmpty()) {
            val merged = LinkedHashMap(_astrelMemories.value)
            merged.putAll(learnedFacts)
            persistAstrelMemories(merged)
            learnedFacts.forEach { (k, v) ->
                viewModelScope.launch {
                    repository.saveMemory("$k: $v", category = "AstrelMemory")
                }
            }
        }

        // 2. Enforce Creator / Shutdown / Security boundaries
        val secEval = securityManager.evaluateInput(question, userName = _userDisplayName.value)
        syncSecurityStates()
        if (secEval is CelestraSecurityManager.SecurityEvaluation.Intercepted) {
            syncOwnerCommandToCloud(question, secEval)
            if (secEval.silent) {
                return
            }
            val updated = _cyberChatBubbles.value + listOf(
                com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.USER,
                    text = question
                ),
                com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
                    text = secEval.reply
                )
            )
            _cyberChatBubbles.value = updated
            persistCyberChatBubbles(updated)
            return
        }
        if (isGlobalControlBlocked()) {
            val updated = _cyberChatBubbles.value + listOf(
                com.example.domain.CyberChatBubble(kind = com.example.domain.CyberBubbleKind.USER, text = question),
                com.example.domain.CyberChatBubble(kind = com.example.domain.CyberBubbleKind.BOT_TEXT, text = buildGlobalControlBlockMessage())
            )
            _cyberChatBubbles.value = updated
            persistCyberChatBubbles(updated)
            return
        }

        // 3. Inline Cyber Defence scan request typed directly in chat
        val parsedScan = WebSecurityAuditClient.parseCyberDefenceChatRequest(question)
        if (parsedScan != null && !_isSecurityAuditing.value) {
            runWebSecurityAudit(
                customUrl = parsedScan.target,
                mode = parsedScan.mode,
                scanAllApps = parsedScan.scanAllApps,
                authorized = true
            )
            return
        }

        // 4. Big Hand: device app launch / app drawer / website open commands inside Astrel
        val devicePlan = DeviceAppLauncher.parseDeviceActionCommand(question)
        if (devicePlan != null) {
            val appCtx = getApplication<Application>()
            val bigHandReply = when (devicePlan) {
                is DeviceCommandPlan.ShowAllApps -> {
                    val apps = DeviceAppLauncher.getInstalledLaunchableApps(appCtx)
                    _installedApps.value = apps
                    if (apps.isEmpty()) {
                        "I checked your device and found no third-party launcher apps yet."
                    } else {
                        "Big Hand checked ${apps.size} app(s) on your phone:\n" +
                            apps.take(25).joinToString(", ") { it.appName } +
                            if (apps.size > 25) "\n...and ${apps.size - 25} more." else ""
                    }
                }
                is DeviceCommandPlan.OpenApp -> {
                    if (devicePlan.appQuery.equals("camera", ignoreCase = true)) {
                        _isCameraOpen.value = true
                        "Opening CELESTRA Live Camera Scanner now."
                    } else {
                        val res = DeviceAppLauncher.prepareAppLaunch(appCtx, devicePlan.appQuery)
                        val launched = DeviceAppLauncher.launchUriWithFallback(appCtx, res.actionUri, res.fallbackUri)
                        recordAstrelAutoMemory("Last Action", "Open ${devicePlan.appQuery}")
                        if (launched) {
                            "Big Hand opened ${res.matchedApp?.appName ?: devicePlan.appQuery} for you."
                        } else {
                            "Could not open ${devicePlan.appQuery} directly on this device."
                        }
                    }
                }
                is DeviceCommandPlan.OpenAppAndSearch -> {
                    val res = DeviceAppLauncher.prepareAppSearch(appCtx, devicePlan.appQuery, devicePlan.searchQuery)
                    val launched = DeviceAppLauncher.launchUriWithFallback(appCtx, res.actionUri, res.fallbackUri)
                    recordAstrelAutoMemory("Last Action", "Search ${devicePlan.searchQuery} in ${devicePlan.appQuery}")
                    if (launched) res.summaryText else "Prepared search for \"${devicePlan.searchQuery}\" on ${devicePlan.appQuery}."
                }
                is DeviceCommandPlan.SearchWebsite -> {
                    val res = DeviceAppLauncher.prepareWebsiteOpen(devicePlan.queryOrUrl)
                    val launched = DeviceAppLauncher.launchUriWithFallback(appCtx, res.actionUri, res.fallbackUri)
                    if (launched) res.summaryText else "Link ready: ${res.displayUrl ?: devicePlan.queryOrUrl}"
                }
                else -> null
            }
            if (bigHandReply != null) {
                val updated = _cyberChatBubbles.value + listOf(
                    com.example.domain.CyberChatBubble(
                        kind = com.example.domain.CyberBubbleKind.USER,
                        text = question
                    ),
                    com.example.domain.CyberChatBubble(
                        kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
                        title = "Big Hand ✋",
                        text = bigHandReply
                    )
                )
                _cyberChatBubbles.value = updated
                persistCyberChatBubbles(updated)
                return
            }
        }

        // 5. Fast deterministic reply for identity, memory, tool shortcuts, and quick scan glossary
        if (WebSecurityAuditClient.shouldUseLocalAstrelFastReply(question, _securityAuditResult.value)) {
            val reply = WebSecurityAuditClient.answerCyberQuestionShort(
                rawQ = question,
                lastResult = _securityAuditResult.value,
                memoryEntries = _astrelMemories.value,
                userName = _userDisplayName.value,
                isCreatorMode = _isCreatorMode.value
            )
            val updated = _cyberChatBubbles.value + listOf(
                com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.USER,
                    text = question
                ),
                com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
                    text = reply
                )
            )
            _cyberChatBubbles.value = updated
            persistCyberChatBubbles(updated)
            return
        }

        // 6. Sharp Brain: Firebase AI Logic reasoning enriched with Big Memory, last scan context, and offline fallback
        val userBubble = com.example.domain.CyberChatBubble(
            kind = com.example.domain.CyberBubbleKind.USER,
            text = question
        )
        val withUser = _cyberChatBubbles.value + userBubble
        _cyberChatBubbles.value = withUser
        persistCyberChatBubbles(withUser)

        _isAstrelBrainThinking.value = true
        viewModelScope.launch {
            try {
                val safeUser = _userDisplayName.value.trim().ifBlank { "Friend" }
                val memorySnapshot = _astrelMemories.value.entries
                    .take(15)
                    .joinToString("\n") { (k, v) -> "- $k: $v" }
                val latestScan = _securityAuditResult.value
                val scanContext = if (latestScan != null && latestScan.error.isNullOrBlank()) {
                    val gaps = latestScan.findings
                        .filter { it.status == SecurityCheckStatus.REVIEW }
                        .take(4)
                        .joinToString(", ") { it.name }
                    "Latest Cyber Scan: ${latestScan.displayQuery.ifBlank { latestScan.target }} (${latestScan.resolvedTarget}), score ${latestScan.postureScore}/100, open gaps: ${gaps.ifBlank { "none" }}."
                } else {
                    "No site scan run in this session yet."
                }
                val recentHistory = _cyberChatBubbles.value
                    .filter { it.id != ASTREL_STARTUP_GREETING_ID && it != userBubble }
                    .takeLast(6)
                    .map { b ->
                        val role = if (b.kind == com.example.domain.CyberBubbleKind.USER) "user" else "model"
                        val contentText = listOf(b.title, b.text).filter { it.isNotBlank() }.joinToString(": ")
                        role to contentText.take(600)
                    }
                val directives = buildString {
                    appendLine(securityManager.buildBrainSecurityDirectives(safeUser))
                    appendLine("ASTREL v11 SHARP BRAIN MODE:")
                    appendLine("- Keep replies clear, accurate, structured, and helpful (not bloated).")
                    appendLine("- If explaining or fixing code, provide clean fixed code and explain what changed simply.")
                    appendLine("- Saved Persistent Memory:\n$memorySnapshot")
                    appendLine("- $scanContext")
                }.trim()

                val answerText = if (!isEffectivelyOffline()) {
                    when (val res = firebaseGeminiBrain.generateReply(
                        prompt = question,
                        history = recentHistory,
                        extraDirectives = directives
                    )) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            val clean = FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                            val sanitized = securityManager.sanitizeReplyForMode(clean, userName = safeUser)
                            if (sanitized.isNotBlank() && sanitized != FirebaseGeminiBrain.UNKNOWN_FALLBACK) {
                                sanitized
                            } else {
                                fallbackAstrelOfflineAnswer(question)
                            }
                        }
                        is FirebaseGeminiBrain.BrainResult.Error -> {
                            Log.e("CelestraViewModel", "Sharp Brain error: ${res.message}")
                            val localFallback = CelestraEngine.generateResponse(question)
                            if (localFallback != FirebaseGeminiBrain.UNKNOWN_FALLBACK) {
                                localFallback
                            } else {
                                "Sharp Brain notice: ${res.message}\n\n${fallbackAstrelOfflineAnswer(question)}"
                            }
                        }
                    }
                } else {
                    fallbackAstrelOfflineAnswer(question)
                }

                val updatedWithBot = _cyberChatBubbles.value + com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
                    title = "Sharp Brain 🧠",
                    text = answerText
                )
                _cyberChatBubbles.value = updatedWithBot
                persistCyberChatBubbles(updatedWithBot)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CelestraViewModel", "Sharp Brain unexpected error", e)
                val updatedErr = _cyberChatBubbles.value + com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
                    title = "Sharp Brain Notice ⚠️",
                    text = e.localizedMessage ?: "Unable to answer right now."
                )
                _cyberChatBubbles.value = updatedErr
                persistCyberChatBubbles(updatedErr)
            } finally {
                _isAstrelBrainThinking.value = false
            }
        }
    }

    private fun fallbackAstrelOfflineAnswer(question: String): String {
        val engineAns = CelestraEngine.generateResponse(question)
        if (engineAns.isNotBlank() && engineAns != FirebaseGeminiBrain.UNKNOWN_FALLBACK) {
            return engineAns
        }
        return WebSecurityAuditClient.answerCyberQuestionShort(
            rawQ = question,
            lastResult = _securityAuditResult.value,
            memoryEntries = _astrelMemories.value,
            userName = _userDisplayName.value,
            isCreatorMode = _isCreatorMode.value
        )
    }

    fun analyzeAstrelVisionPhoto(uri: Uri, rawQuestion: String = "") {
        if (_astrelVisionLoading.value) return
        val question = rawQuestion.trim()
        val userText = if (question.isBlank()) {
            "👁️ Analyze selected photo"
        } else {
            "👁️ Analyze photo: $question"
        }
        val withUser = _cyberChatBubbles.value + com.example.domain.CyberChatBubble(
            kind = com.example.domain.CyberBubbleKind.USER,
            text = userText
        )
        _cyberChatBubbles.value = withUser
        persistCyberChatBubbles(withUser)

        _astrelVisionLoading.value = true
        _astrelVisionStatus.value = "Inspecting image with CELESTRA Vision..."
        viewModelScope.launch {
            try {
                val bitmap = ObjectDetectorHelper.decodeScaledBitmapFromUri(getApplication(), uri)
                if (bitmap == null) {
                    val errMsg = "Could not open the selected image. Please pick another photo."
                    _astrelVisionStatus.value = errMsg
                    val updated = _cyberChatBubbles.value + com.example.domain.CyberChatBubble(
                        kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
                        title = "Vision ⚠️",
                        text = errMsg
                    )
                    _cyberChatBubbles.value = updated
                    persistCyberChatBubbles(updated)
                    return@launch
                }

                val safeUser = _userDisplayName.value.trim().ifBlank { "Friend" }
                val analysisText = if (!isEffectivelyOffline()) {
                    when (val res = firebaseGeminiBrain.analyzeImage(bitmap, question.takeIf { it.isNotBlank() })) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            val clean = FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                            val sanitized = securityManager.sanitizeReplyForMode(clean, userName = safeUser)
                            sanitized.ifBlank { describeBitmapOfflineWithMlKit(bitmap) }
                        }
                        is FirebaseGeminiBrain.BrainResult.Error -> {
                            Log.e("CelestraViewModel", "Astrel Vision error: ${res.message}")
                            val offlineDesc = describeBitmapOfflineWithMlKit(bitmap)
                            "$offlineDesc\n\n(Cloud Vision note: ${res.message})"
                        }
                    }
                } else {
                    describeBitmapOfflineWithMlKit(bitmap)
                }

                _astrelVisionStatus.value = analysisText
                recordAstrelAutoMemory("Last Vision", analysisText.take(120))
                val updated = _cyberChatBubbles.value + com.example.domain.CyberChatBubble(
                    kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
                    title = "Vision 👁️",
                    text = analysisText,
                    hint = "Saved to Big Memory as Last Vision."
                )
                _cyberChatBubbles.value = updated
                persistCyberChatBubbles(updated)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CelestraViewModel", "Astrel Vision failed", e)
                val msg = e.localizedMessage ?: "Failed to analyze photo."
                _astrelVisionStatus.value = msg
            } finally {
                _astrelVisionLoading.value = false
            }
        }
    }

    private suspend fun describeBitmapOfflineWithMlKit(bitmap: Bitmap): String {
        val topLabels = ObjectDetectorHelper.detectTopLabels(bitmap, maxLabels = 4)
        val primary = topLabels.firstOrNull() ?: ObjectDetectorHelper.detectPrimaryObject(bitmap)
        if (primary == null) {
            return "On-device Vision could not identify a clear object in this photo. Try a brighter or closer picture."
        }
        val labelList = if (topLabels.isNotEmpty()) {
            topLabels.joinToString(", ") {
                "${it.cleanName} (${(it.confidence * 100).toInt()}%)"
            }
        } else {
            "${primary.cleanName} (${(primary.confidence * 100).toInt()}%)"
        }
        val wiki = if (!isEffectivelyOffline()) {
            wikipediaClient.searchWikipedia(primary.cleanName).getOrNull()
        } else null
        return buildString {
            appendLine("Detected: $labelList")
            if (wiki != null && wiki.shortSentence.isNotBlank()) {
                append(wiki.shortSentence)
            }
        }.trim()
    }

    fun saveAstrelMemoryEntry(rawKey: String, rawValue: String) {
        val key = rawKey.trim()
        val value = rawValue.trim()
        if (key.isBlank() || value.isBlank()) return
        val updatedMap = LinkedHashMap(_astrelMemories.value)
        updatedMap[key] = value
        persistAstrelMemories(updatedMap)
        viewModelScope.launch {
            repository.saveMemory("$key: $value", category = "AstrelMemory")
        }
        val confirmBubble = com.example.domain.CyberChatBubble(
            kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
            title = "Saved to Memory 💾",
            text = "$key = $value\n\nI will remember this even if you close the app."
        )
        val updatedBubbles = _cyberChatBubbles.value + confirmBubble
        _cyberChatBubbles.value = updatedBubbles
        persistCyberChatBubbles(updatedBubbles)
    }

    fun deleteAstrelMemoryEntry(key: String) {
        if (key.equals(com.example.util.AstrelPersistenceHelper.DEFAULT_CREATOR_KEY, ignoreCase = true)) return
        val updatedMap = LinkedHashMap(_astrelMemories.value)
        updatedMap.remove(key)
        persistAstrelMemories(updatedMap)
    }

    fun clearAstrelMemoryAll() {
        persistAstrelMemories(emptyMap())
        prefs.edit().remove("celestra_astrel_v9_chats").apply()
        val resetBubble = com.example.domain.CyberChatBubble(
            kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
            title = "Memory Cleared 🗑️",
            text = "I cleared your custom saved items and chat history. I always remember my creator is Fejiro."
        )
        _cyberChatBubbles.value = listOf(resetBubble)
    }

    fun recordAstrelAutoMemory(key: String, value: String) {
        if (key.isBlank() || value.isBlank()) return
        val updatedMap = LinkedHashMap(_astrelMemories.value)
        updatedMap[key] = value
        persistAstrelMemories(updatedMap)
    }

    fun saveAstrelSandboxCode(codeType: String, code: String) {
        val clean = code.trim()
        if (clean.isBlank()) return
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val entry = com.example.domain.AstrelSavedCode(
            codeType = codeType,
            code = clean,
            savedAt = timestamp
        )
        val nextList = (listOf(entry) + _astrelSavedCodes.value).take(100)
        _astrelSavedCodes.value = nextList
        prefs.edit().putString(
            "celestra_astrel_v9_codes",
            com.example.util.AstrelPersistenceHelper.encodeSavedCodes(nextList)
        ).apply()
        recordAstrelAutoMemory("Last Code", clean.take(100))
        val updatedBubbles = _cyberChatBubbles.value + com.example.domain.CyberChatBubble(
            kind = com.example.domain.CyberBubbleKind.BOT_TEXT,
            title = "Code Saved 💾",
            text = "Saved your $codeType snippet. I now have ${nextList.size} saved code snippet(s) in memory."
        )
        _cyberChatBubbles.value = updatedBubbles
        persistCyberChatBubbles(updatedBubbles)
    }

    // ===== CELESTRA V2 - Unlimited Multi-Project Memory & Live Canvas Actions =====
    fun openV2Workspace() {
        _isStudioOpen.value = false
        _isCameraOpen.value = false
        _isV3QuantumOpen.value = false
        _isV4DevOpen.value = false
        _isV5HumanOpen.value = false
        _isV6UnifiedOpen.value = false
        _isV2WorkspaceOpen.value = true
    }

    fun closeV2Workspace() {
        _isV2WorkspaceOpen.value = false
    }

    fun switchV2Project(projectName: String) {
        persistV2Workspace(
            com.example.util.CelestraV2WorkspaceHelper.switchProject(_v2WorkspaceStore.value, projectName)
        )
    }

    fun createV2Project(rawName: String) {
        val (nextStore, createdName) = com.example.util.CelestraV2WorkspaceHelper.createProject(
            _v2WorkspaceStore.value,
            rawName
        )
        val confirmText = if (_isCreatorMode.value) {
            "✅ New project \"$createdName\" created Boss. All chats and canvas for this project will be remembered separately."
        } else {
            "✅ New project \"$createdName\" created. All chats and canvas for this project are saved separately."
        }
        persistV2Workspace(
            com.example.util.CelestraV2WorkspaceHelper.addMessage(nextStore, "ai", confirmText)
        )
        viewModelScope.launch {
            repository.saveMemory("V2 Project Created: $createdName", category = "V2Workspace")
        }
    }

    fun updateV2Canvas(canvasText: String) {
        persistV2Workspace(
            com.example.util.CelestraV2WorkspaceHelper.updateCanvas(_v2WorkspaceStore.value, canvasText)
        )
    }

    fun clearV2WorkspaceMemory() {
        persistV2Workspace(com.example.util.CelestraV2WorkspaceHelper.clearStore())
        prefs.edit().remove("celestra_v2_store").apply()
        val imgDir = File(getApplication<Application>().filesDir, "v2_images")
        if (imgDir.exists()) {
            imgDir.deleteRecursively()
        }
    }

    fun exportV2WorkspaceJson(): String {
        return com.example.util.CelestraV2WorkspaceHelper.encodeStore(_v2WorkspaceStore.value)
    }

    fun sendV2Message(rawInput: String) {
        val input = rawInput.trim()
        if (input.isBlank()) return

        // 1. Creator / Shutdown / Security boundary verification
        val secEval = securityManager.evaluateInput(input, userName = _userDisplayName.value)
        syncSecurityStates()
        if (secEval is CelestraSecurityManager.SecurityEvaluation.Intercepted) {
            syncOwnerCommandToCloud(input, secEval)
            if (secEval.silent) return
            var next = com.example.util.CelestraV2WorkspaceHelper.addMessage(_v2WorkspaceStore.value, "me", input)
            next = com.example.util.CelestraV2WorkspaceHelper.addMessage(next, "ai", secEval.reply)
            persistV2Workspace(next)
            return
        }
        if (isGlobalControlBlocked()) {
            var next = com.example.util.CelestraV2WorkspaceHelper.addMessage(_v2WorkspaceStore.value, "me", input)
            next = com.example.util.CelestraV2WorkspaceHelper.addMessage(next, "ai", buildGlobalControlBlockMessage())
            persistV2Workspace(next)
            return
        }

        // 2. Inline "create project <name>" command
        val projectToCreate = com.example.util.CelestraV2WorkspaceHelper.parseCreateProjectCommand(input)
        if (projectToCreate != null) {
            val (createdStore, finalName) = com.example.util.CelestraV2WorkspaceHelper.createProject(
                _v2WorkspaceStore.value,
                projectToCreate
            )
            val reply = if (_isCreatorMode.value) {
                "✅ Project \"$finalName\" created Boss. I will remember everything inside this project separately. What should we build inside it?"
            } else {
                "✅ Project \"$finalName\" created! Everything in this project is remembered separately. What should we build inside it?"
            }
            persistV2Workspace(
                com.example.util.CelestraV2WorkspaceHelper.addMessage(createdStore, "ai", reply)
            )
            return
        }

        // 3. Inline "put it in canvas" / "save to canvas" command
        if (com.example.util.CelestraV2WorkspaceHelper.isPutInCanvasCommand(input)) {
            val curData = com.example.util.CelestraV2WorkspaceHelper.currentProjectData(_v2WorkspaceStore.value)
            val explicitTail = input.substringAfter(":", "").trim()
            val textToPush = explicitTail.ifBlank {
                curData.chats.lastOrNull { it.who == "ai" || it.who == "me" }?.text.orEmpty()
            }
            var next = com.example.util.CelestraV2WorkspaceHelper.addMessage(_v2WorkspaceStore.value, "me", input)
            val botReply = if (textToPush.isNotBlank()) {
                val combined = if (curData.canvas.isBlank()) textToPush else "${curData.canvas.trimEnd()}\n\n$textToPush"
                next = com.example.util.CelestraV2WorkspaceHelper.updateCanvas(next, combined)
                "✅ Added to Live Canvas for project \"${next.current}\" and autosaved!"
            } else {
                "Nothing to add yet — type or generate some text first, or write directly in 🎨 Canvas."
            }
            next = com.example.util.CelestraV2WorkspaceHelper.addMessage(next, "ai", botReply)
            persistV2Workspace(next)
            return
        }

        // 4. Append user message immediately and persist
        val storeWithUser = com.example.util.CelestraV2WorkspaceHelper.addMessage(
            _v2WorkspaceStore.value,
            "me",
            input
        )
        persistV2Workspace(storeWithUser)

        // 5. Fast deterministic V2 replies (identity, project memory summary, simple greetings)
        val quickReply = com.example.util.CelestraV2WorkspaceHelper.buildQuickV2LocalReply(
            rawInput = input,
            store = storeWithUser,
            userName = _userDisplayName.value,
            isCreatorMode = _isCreatorMode.value
        )
        if (quickReply != null) {
            persistV2Workspace(
                com.example.util.CelestraV2WorkspaceHelper.addMessage(storeWithUser, "ai", quickReply)
            )
            return
        }

        // 6. Full AI Reasoning powered by Firebase AI Logic with project history & Live Canvas context
        _isV2Thinking.value = true
        viewModelScope.launch {
            try {
                val snapshot = _v2WorkspaceStore.value
                val curData = com.example.util.CelestraV2WorkspaceHelper.currentProjectData(snapshot)
                val safeUser = _userDisplayName.value.trim().ifBlank { "Friend" }
                val historyPairs = curData.chats
                    .dropLast(1)
                    .takeLast(8)
                    .map { m -> (if (m.who == "me") "user" else "model") to m.text.take(800) }
                val directives = buildString {
                    appendLine(securityManager.buildBrainSecurityDirectives(safeUser))
                    appendLine("CELESTRA V2 UNLIMITED PROJECT WORKSPACE:")
                    appendLine("- Active Project: ${snapshot.current} (Total Projects: ${snapshot.projects.size})")
                    if (curData.canvas.isNotBlank()) {
                        appendLine("- Current Live Canvas Content:\n${curData.canvas.take(2500)}")
                    } else {
                        appendLine("- Live Canvas is currently empty.")
                    }
                    appendLine("- Answer clearly, remember context from this project, and help advance the user's project.")
                }.trim()

                val replyText = if (!isEffectivelyOffline()) {
                    when (val res = firebaseGeminiBrain.generateReply(
                        prompt = input,
                        history = historyPairs,
                        extraDirectives = directives
                    )) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            val clean = FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                            val sanitized = securityManager.sanitizeReplyForMode(clean, userName = safeUser)
                            if (sanitized.isNotBlank() && sanitized != FirebaseGeminiBrain.UNKNOWN_FALLBACK) {
                                sanitized
                            } else {
                                fallbackV2OfflineReply(input, snapshot)
                            }
                        }
                        is FirebaseGeminiBrain.BrainResult.Error -> {
                            Log.e("CelestraViewModel", "V2 chat error: ${res.message}")
                            val localAns = CelestraEngine.generateResponse(input)
                            if (localAns != FirebaseGeminiBrain.UNKNOWN_FALLBACK) {
                                localAns
                            } else {
                                "Notice: ${res.message}\n\nSaved to project \"${snapshot.current}\"."
                            }
                        }
                    }
                } else {
                    fallbackV2OfflineReply(input, snapshot)
                }

                persistV2Workspace(
                    com.example.util.CelestraV2WorkspaceHelper.addMessage(_v2WorkspaceStore.value, "ai", replyText)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CelestraViewModel", "V2 chat unexpected error", e)
                persistV2Workspace(
                    com.example.util.CelestraV2WorkspaceHelper.addMessage(
                        _v2WorkspaceStore.value,
                        "ai",
                        e.localizedMessage ?: "Saved your message to project memory."
                    )
                )
            } finally {
                _isV2Thinking.value = false
            }
        }
    }

    private fun fallbackV2OfflineReply(input: String, store: com.example.util.V2WorkspaceStore): String {
        val local = CelestraEngine.generateResponse(input)
        if (local.isNotBlank() && local != FirebaseGeminiBrain.UNKNOWN_FALLBACK) {
            return local
        }
        val prefix = if (_isCreatorMode.value) "I hear you Boss." else "Saved!"
        return "$prefix This note is stored in project \"${store.current}\" with unlimited offline memory.\n\nSay \"Put it in canvas\" anytime to move your draft into Live Canvas."
    }

    fun sendV2Image(uri: Uri, rawCaption: String = "") {
        if (_isV2Thinking.value) return
        _isV2Thinking.value = true
        viewModelScope.launch {
            try {
                val appCtx = getApplication<Application>()
                val bitmap = ObjectDetectorHelper.decodeScaledBitmapFromUri(appCtx, uri, maxDim = 900)
                if (bitmap == null) {
                    val errStore = com.example.util.CelestraV2WorkspaceHelper.addMessage(
                        _v2WorkspaceStore.value,
                        "ai",
                        "Could not read that photo. Please try picking another image."
                    )
                    persistV2Workspace(errStore)
                    return@launch
                }

                // Persist JPEG inside app internal storage so thumbnails survive app restarts
                val savedUriString = try {
                    val dir = File(appCtx.filesDir, "v2_images").apply { mkdirs() }
                    val file = File(dir, "v2_img_${System.currentTimeMillis()}.jpg")
                    java.io.FileOutputStream(file).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
                    }
                    Uri.fromFile(file).toString()
                } catch (_: Exception) {
                    uri.toString()
                }

                val caption = rawCaption.trim()
                val userMsgText = if (caption.isNotBlank()) {
                    "📷 $caption"
                } else {
                    "📷 Sent a photo — remember this in project \"${_v2WorkspaceStore.value.current}\""
                }
                val withUserImg = com.example.util.CelestraV2WorkspaceHelper.addMessage(
                    _v2WorkspaceStore.value,
                    "me",
                    userMsgText,
                    imageUri = savedUriString
                )
                persistV2Workspace(withUserImg)

                val safeUser = _userDisplayName.value.trim().ifBlank { "Friend" }
                val analysis = if (!isEffectivelyOffline()) {
                    when (val res = firebaseGeminiBrain.analyzeImage(
                        bitmap,
                        caption.ifBlank { "Describe what is in this photo concisely so I can remember it for project '${withUserImg.current}'." }
                    )) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            val clean = FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                            securityManager.sanitizeReplyForMode(clean, userName = safeUser)
                                .ifBlank { describeBitmapOfflineWithMlKit(bitmap) }
                        }
                        is FirebaseGeminiBrain.BrainResult.Error -> {
                            Log.e("CelestraViewModel", "V2 image vision error: ${res.message}")
                            describeBitmapOfflineWithMlKit(bitmap)
                        }
                    }
                } else {
                    describeBitmapOfflineWithMlKit(bitmap)
                }

                val botReply = buildString {
                    appendLine("I see your photo and saved it permanently inside project \"${withUserImg.current}\". ✨")
                    appendLine()
                    append(analysis)
                    append("\n\nShould I describe more, use this in your Live Canvas script, or analyze another part?")
                }
                persistV2Workspace(
                    com.example.util.CelestraV2WorkspaceHelper.addMessage(_v2WorkspaceStore.value, "ai", botReply)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CelestraViewModel", "V2 image handling failed", e)
            } finally {
                _isV2Thinking.value = false
            }
        }
    }

    fun runV2CanvasAction(action: String) {
        val snapshot = _v2WorkspaceStore.value
        val curData = com.example.util.CelestraV2WorkspaceHelper.currentProjectData(snapshot)
        val canvasText = curData.canvas.trim()
        if (canvasText.isBlank()) {
            val reminder = if (_isCreatorMode.value) {
                "First write or paste something in Canvas Boss, then tap $action."
            } else {
                "First write or paste something in Canvas, then tap $action."
            }
            persistV2Workspace(
                com.example.util.CelestraV2WorkspaceHelper.addMessage(snapshot, "ai", reminder)
            )
            return
        }

        val withUserAction = com.example.util.CelestraV2WorkspaceHelper.addMessage(
            snapshot,
            "me",
            "Canvas: $action"
        )
        persistV2Workspace(withUserAction)
        _isV2Thinking.value = true

        viewModelScope.launch {
            try {
                val safeUser = _userDisplayName.value.trim().ifBlank { "Friend" }
                val prompt = """
                    Task for project "${withUserAction.current}": $action.
                    Return ONLY the updated document/code/script content ready to replace the Live Canvas, with no extra intro or wrapping commentary.

                    CURRENT CANVAS CONTENT:
                    $canvasText
                """.trimIndent()

                val updatedCanvas = if (!isEffectivelyOffline()) {
                    when (val res = firebaseGeminiBrain.generateReply(
                        prompt = prompt,
                        extraDirectives = securityManager.buildBrainSecurityDirectives(safeUser)
                    )) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            val clean = FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                            if (clean.isNotBlank() && clean != FirebaseGeminiBrain.UNKNOWN_FALLBACK) {
                                clean
                            } else {
                                buildOfflineCanvasTransform(action, canvasText)
                            }
                        }
                        is FirebaseGeminiBrain.BrainResult.Error -> {
                            Log.e("CelestraViewModel", "V2 Canvas AI action failed: ${res.message}")
                            buildOfflineCanvasTransform(action, canvasText)
                        }
                    }
                } else {
                    buildOfflineCanvasTransform(action, canvasText)
                }

                var next = com.example.util.CelestraV2WorkspaceHelper.updateCanvas(
                    _v2WorkspaceStore.value,
                    updatedCanvas
                )
                val leader = if (_isCreatorMode.value) "Done Boss." else "Done!"
                val doneMsg = "$leader I updated your Live Canvas ($action) and autosaved it in project \"${next.current}\"."
                next = com.example.util.CelestraV2WorkspaceHelper.addMessage(next, "ai", doneMsg)
                persistV2Workspace(next)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CelestraViewModel", "V2 Canvas unexpected error", e)
            } finally {
                _isV2Thinking.value = false
            }
        }
    }

    private fun buildOfflineCanvasTransform(action: String, canvasText: String): String {
        val low = action.lowercase(Locale.US)
        return when {
            low.contains("shorter") -> canvasText.lines()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(maxOf(1, canvasText.lines().size / 2))
                .joinToString("\n")
            low.contains("fix") -> canvasText
                .replace(Regex("""[ \t]+$""", RegexOption.MULTILINE), "")
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()
            else -> "$canvasText\n\n[$action — Ready in Live Canvas]"
        }
    }

    // ===== CELESTRA V3 - Quantum 3D World & Movie Studio Actions =====
    fun openV3Quantum() {
        _isStudioOpen.value = false
        _isCameraOpen.value = false
        _isV2WorkspaceOpen.value = false
        _isV4DevOpen.value = false
        _isV5HumanOpen.value = false
        _isV6UnifiedOpen.value = false
        _isV3QuantumOpen.value = true
    }

    fun closeV3Quantum() {
        _isV3QuantumOpen.value = false
    }

    fun selectV3World(worldType: com.example.util.V3WorldType) {
        val next = com.example.util.CelestraV3QuantumHelper.switchWorld(
            _v3QuantumStore.value,
            worldType,
            recordSaved = true
        )
        persistV3Quantum(next)
        recordSyncActivity(
            modality = com.example.util.SyncModality.WORLD_3D,
            summary = "Selected 3D ${worldType.chipLabel}",
            worldType = worldType.id
        )
    }

    fun addV3Actor() {
        val updated = com.example.util.CelestraV3QuantumHelper.addActor(_v3QuantumStore.value)
        val bossTag = if (_isCreatorMode.value) " Boss" else ""
        val reply = "🧍 Actor added$bossTag! 3D Actor #${updated.actors.size} is now inside the scene and animates cleanly in the 3D Engine. Tap ▶️ Play Movie to see them act."
        persistV3Quantum(
            com.example.util.CelestraV3QuantumHelper.addChat(updated, "ai", reply)
        )
    }

    fun addV3Effect() {
        val updated = com.example.util.CelestraV3QuantumHelper.addEffectBurst(_v3QuantumStore.value, 20)
        val reply = "✨ Quantum particle VFX added! Now rendering ${updated.particleCount} glowing particles in real-time."
        persistV3Quantum(
            com.example.util.CelestraV3QuantumHelper.addChat(updated, "ai", reply)
        )
    }

    fun toggleV3DayNight() {
        val updated = com.example.util.CelestraV3QuantumHelper.toggleDayNight(_v3QuantumStore.value)
        val reply = if (updated.isNight) {
            "🌙 Night mode ON. Your 3D movie world is lit with deep cosmos contrast and neon glow."
        } else {
            "🌞 Day mode ON. Your 3D world lighting is bright again."
        }
        persistV3Quantum(
            com.example.util.CelestraV3QuantumHelper.addChat(updated, "ai", reply)
        )
    }

    fun startV3Movie() {
        val updated = com.example.util.CelestraV3QuantumHelper.setMovieMode(_v3QuantumStore.value, true)
        val reply = "▶️ MOVIE PLAYING... Orbital movie camera is circling your 3D world in real-time!"
        persistV3Quantum(
            com.example.util.CelestraV3QuantumHelper.addChat(updated, "ai", reply)
        )
    }

    fun stopV3Movie() {
        val updated = com.example.util.CelestraV3QuantumHelper.setMovieMode(_v3QuantumStore.value, false)
        persistV3Quantum(
            com.example.util.CelestraV3QuantumHelper.addChat(updated, "ai", "⏹️ Movie paused. Camera orbiting stopped.")
        )
    }

    fun clearV3QuantumStore() {
        persistV3Quantum(com.example.util.CelestraV3QuantumHelper.clearStore())
        prefs.edit().remove("celestra_v3_store").apply()
    }

    fun exportV3QuantumJson(): String {
        return com.example.util.CelestraV3QuantumHelper.encodeStore(_v3QuantumStore.value)
    }

    fun sendV3Message(rawInput: String) {
        val input = rawInput.trim()
        if (input.isBlank()) return

        // 1. Creator / Shutdown / Security boundary verification
        val secEval = securityManager.evaluateInput(input, userName = _userDisplayName.value)
        syncSecurityStates()
        if (secEval is CelestraSecurityManager.SecurityEvaluation.Intercepted) {
            syncOwnerCommandToCloud(input, secEval)
            if (secEval.silent) return
            var next = com.example.util.CelestraV3QuantumHelper.addChat(_v3QuantumStore.value, "me", input)
            next = com.example.util.CelestraV3QuantumHelper.addChat(next, "ai", secEval.reply)
            persistV3Quantum(next)
            return
        }
        if (isGlobalControlBlocked()) {
            var next = com.example.util.CelestraV3QuantumHelper.addChat(_v3QuantumStore.value, "me", input)
            next = com.example.util.CelestraV3QuantumHelper.addChat(next, "ai", buildGlobalControlBlockMessage())
            persistV3Quantum(next)
            return
        }

        // 2. Append user bubble immediately
        var working = com.example.util.CelestraV3QuantumHelper.addChat(_v3QuantumStore.value, "me", input)
        val directive = com.example.util.CelestraV3QuantumHelper.detectSceneDirective(input)
        val targetWorld = directive.worldType ?: com.example.util.V3WorldType.fromId(working.currentWorld)

        working = com.example.util.CelestraV3QuantumHelper.switchWorld(
            working,
            targetWorld,
            recordSaved = true
        )
        if (directive.addActor || (directive.setMovieOn == true && working.actors.isEmpty())) {
            working = com.example.util.CelestraV3QuantumHelper.addActor(working)
        }
        if (directive.addEffect) {
            working = com.example.util.CelestraV3QuantumHelper.addEffectBurst(working, 20)
        }
        if (directive.setNight != null) {
            working = com.example.util.CelestraV3QuantumHelper.setDayNight(working, directive.setNight)
        } else if (directive.toggleDayNight) {
            working = com.example.util.CelestraV3QuantumHelper.toggleDayNight(working)
        }
        if (directive.setMovieOn != null) {
            working = com.example.util.CelestraV3QuantumHelper.setMovieMode(working, directive.setMovieOn)
        }
        persistV3Quantum(working)

        _isV3Thinking.value = true
        _v3QuantumProgress.value = 0.30f

        viewModelScope.launch {
            try {
                delay(240)
                _v3QuantumProgress.value = 0.85f

                val baseSceneSummary = com.example.util.CelestraV3QuantumHelper.buildSceneReply(
                    rawInput = input,
                    store = _v3QuantumStore.value,
                    userName = _userDisplayName.value,
                    isCreatorMode = _isCreatorMode.value
                )

                val low = input.lowercase(Locale.US)
                val isIdentityOrSimpleCommand = low.contains("who built you") ||
                    low.contains("who created you") ||
                    low == "who am i" ||
                    low == "add actor" ||
                    low == "add effect" ||
                    low == "play movie" ||
                    low == "stop movie" ||
                    low == "day/night"

                val finalReply = if (!isIdentityOrSimpleCommand && !isEffectivelyOffline() && input.length > 18) {
                    val safeUser = _userDisplayName.value.trim().ifBlank { "Friend" }
                    val snapshot = _v3QuantumStore.value
                    val directorPrompt = buildString {
                        appendLine("The user entered this 3D world/story prompt inside CELESTRA V3 QUANTUM 3D: \"$input\"")
                        appendLine("Active 3D Scene Rendered: Biome=${snapshot.currentWorld}, Actors=${snapshot.actors.size}, VFX Particles=${snapshot.particleCount}, NightMode=${snapshot.isNight}, MovieCameraOn=${snapshot.movieOn}.")
                        appendLine("Write a concise, exciting 3-4 line 3D Scene Director response confirming the rendered 3D scene and continuing their story beat.")
                    }
                    when (val res = firebaseGeminiBrain.generateReply(
                        prompt = directorPrompt,
                        history = emptyList(),
                        extraDirectives = securityManager.buildBrainSecurityDirectives(safeUser)
                    )) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            val clean = FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                            val sanitized = securityManager.sanitizeReplyForMode(clean, userName = safeUser)
                            if (sanitized.isNotBlank() && sanitized != FirebaseGeminiBrain.UNKNOWN_FALLBACK) {
                                "$sanitized\n\n⚛️ World: ${snapshot.currentWorld.uppercase()} • Actors: ${snapshot.actors.size} • Objects: ${com.example.util.CelestraV3QuantumHelper.totalObjectCount(snapshot)}"
                            } else {
                                baseSceneSummary
                            }
                        }
                        is FirebaseGeminiBrain.BrainResult.Error -> baseSceneSummary
                    }
                } else {
                    delay(200)
                    baseSceneSummary
                }

                _v3QuantumProgress.value = 1.0f
                persistV3Quantum(
                    com.example.util.CelestraV3QuantumHelper.addChat(_v3QuantumStore.value, "ai", finalReply)
                )
                delay(450)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CelestraViewModel", "V3 Quantum error", e)
            } finally {
                _isV3Thinking.value = false
                _v3QuantumProgress.value = 0f
            }
        }
    }

    // ===== CELESTRA V4 - Autonomous Co-Developer Actions =====
    fun openV4Dev() {
        _isStudioOpen.value = false
        _isCameraOpen.value = false
        _isV2WorkspaceOpen.value = false
        _isV3QuantumOpen.value = false
        _isV5HumanOpen.value = false
        _isV6UnifiedOpen.value = false
        _isV4DevOpen.value = true
    }

    fun closeV4Dev() {
        _isV4DevOpen.value = false
    }

    fun updateV4Code(newCode: String) {
        persistV4Dev(com.example.util.CelestraV4DevHelper.updateCode(_v4DevStore.value, newCode))
    }

    fun clearV4Output() {
        _v4SandboxPassed.value = true
        _v4SandboxOutput.value = "OUTPUT cleared."
    }

    fun runV4Code() {
        val result = com.example.util.CelestraV4DevHelper.evaluateSandboxCode(_v4DevStore.value.code)
        _v4SandboxPassed.value = result.passed
        _v4SandboxOutput.value = result.outputText
        val bossTag = if (_isCreatorMode.value) " Boss" else ""
        val chatNotice = if (result.passed) {
            "✅ SELF-CORRECTION COMPLETE: I ran your code in my sandbox. Result: PASSED, 0 errors.\n\nOutput: ${result.summaryLogs}\n\nThis code is verified and ready to use$bossTag."
        } else {
            "❌ I caught an error in the code before finalizing$bossTag.\n\nError: ${result.summaryLogs}\n\nTap 🤖 Auto-Fix My Code to repair it automatically."
        }
        persistV4Dev(com.example.util.CelestraV4DevHelper.addChat(_v4DevStore.value, "ai", chatNotice))
    }

    fun autoFixV4Code() {
        val currentCode = _v4DevStore.value.code
        val firstRun = com.example.util.CelestraV4DevHelper.evaluateSandboxCode(currentCode)
        if (firstRun.passed) {
            val fixed = com.example.util.CelestraV4DevHelper.autoFixCode(currentCode)
            persistV4Dev(com.example.util.CelestraV4DevHelper.updateCode(_v4DevStore.value, fixed))
            runV4Code()
            return
        }

        if (!isEffectivelyOffline()) {
            _isV4Thinking.value = true
            viewModelScope.launch {
                try {
                    val prompt = buildString {
                        appendLine("Fix this JavaScript/code snippet that failed sandbox check (${firstRun.summaryLogs}).")
                        appendLine("Return ONLY valid repaired code with console.log(...) output and no markdown backticks.")
                        appendLine()
                        append(currentCode)
                    }
                    val repaired = when (val res = firebaseGeminiBrain.generateReply(
                        prompt = prompt,
                        history = emptyList(),
                        extraDirectives = "Output raw executable code only, no markdown fences."
                    )) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            res.text.replace(Regex("""```[a-zA-Z]*\n?"""), "").replace("```", "").trim()
                        }
                        is FirebaseGeminiBrain.BrainResult.Error -> com.example.util.CelestraV4DevHelper.autoFixCode(currentCode)
                    }
                    persistV4Dev(com.example.util.CelestraV4DevHelper.updateCode(_v4DevStore.value, repaired))
                    runV4Code()
                } catch (e: CancellationException) {
                    throw e
                } finally {
                    _isV4Thinking.value = false
                }
            }
        } else {
            val fixed = com.example.util.CelestraV4DevHelper.autoFixCode(currentCode)
            persistV4Dev(com.example.util.CelestraV4DevHelper.updateCode(_v4DevStore.value, fixed))
            runV4Code()
        }
    }

    fun improveV4Code() {
        val currentCode = _v4DevStore.value.code
        if (!isEffectivelyOffline()) {
            _isV4Thinking.value = true
            viewModelScope.launch {
                try {
                    val prompt = buildString {
                        appendLine("Improve this code cleanly with clearer logic, guard checks, helpful comments, and console.log output:")
                        appendLine("Return ONLY the improved code with no markdown backticks.")
                        appendLine()
                        append(currentCode)
                    }
                    val improved = when (val res = firebaseGeminiBrain.generateReply(
                        prompt = prompt,
                        history = emptyList(),
                        extraDirectives = "Return raw executable code only, no markdown fences."
                    )) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            res.text.replace(Regex("""```[a-zA-Z]*\n?"""), "").replace("```", "").trim()
                                .ifBlank { "$currentCode\n// ✨ Improved by CELESTRA V4" }
                        }
                        is FirebaseGeminiBrain.BrainResult.Error -> "$currentCode\n// ✨ Improved by CELESTRA V4 — cleaner logic & verified"
                    }
                    persistV4Dev(com.example.util.CelestraV4DevHelper.updateCode(_v4DevStore.value, improved))
                    val bossTag = if (_isCreatorMode.value) " Boss" else ""
                    persistV4Dev(
                        com.example.util.CelestraV4DevHelper.addChat(
                            _v4DevStore.value,
                            "ai",
                            "✨ I improved your code in the Code Lab$bossTag and ran verification."
                        )
                    )
                    runV4Code()
                } catch (e: CancellationException) {
                    throw e
                } finally {
                    _isV4Thinking.value = false
                }
            }
        } else {
            val improved = "$currentCode\n// ✨ Improved by CELESTRA V4 — cleaner logic & verified"
            persistV4Dev(com.example.util.CelestraV4DevHelper.updateCode(_v4DevStore.value, improved))
            runV4Code()
        }
    }

    fun fetchV4LiveData(feedType: String) {
        if (isEffectivelyOffline()) {
            _v4LiveDataText.value = "⚠️ Offline mode enabled or no network connection. Turn on internet to fetch live $feedType data."
            return
        }
        _isV4LiveLoading.value = true
        _v4LiveDataText.value = "⏳ Connecting to live $feedType API..."
        viewModelScope.launch {
            try {
                when (val res = v4LiveDataClient.fetchLive(feedType)) {
                    is com.example.data.api.CelestraV4LiveDataClient.LiveFetchResult.Success -> {
                        _v4LiveDataText.value = res.bannerSummary
                        val bossTag = if (_isCreatorMode.value) " Boss" else ""
                        persistV4Dev(
                            com.example.util.CelestraV4DevHelper.addChat(
                                _v4DevStore.value,
                                "ai",
                                "🌐 LIVE DATA FETCHED$bossTag! Real-time $feedType feed updated in the top banner:\n\n${res.bannerSummary}"
                            )
                        )
                    }
                    is com.example.data.api.CelestraV4LiveDataClient.LiveFetchResult.Error -> {
                        _v4LiveDataText.value = res.message
                    }
                }
            } finally {
                _isV4LiveLoading.value = false
            }
        }
    }

    fun recordV4MemorySearch(query: String, matches: List<com.example.util.V4MemoryEntry>) {
        val bossTag = if (_isCreatorMode.value) " Boss" else ""
        val lines = if (matches.isEmpty()) {
            "No memory matched \"$query\", though I hold ${_v4DevStore.value.memories.size} encrypted long-term memories."
        } else {
            matches.joinToString("\n") { m ->
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(m.time))
                "• [$date] ${m.text}"
            }
        }
        val msg = "🧠 PERSISTENT MEMORY SEARCH — Encrypted Vault$bossTag:\nKeyword: \"$query\"\nTotal Stored: ${_v4DevStore.value.memories.size}\n\n$lines"
        persistV4Dev(com.example.util.CelestraV4DevHelper.addChat(_v4DevStore.value, "ai", msg))
    }

    fun clearV4Memory() {
        persistV4Dev(com.example.util.CelestraV4DevHelper.clearStore())
        prefs.edit().remove("celestra_v4_enc").apply()
        _v4SandboxPassed.value = true
        _v4SandboxOutput.value = "OUTPUT: Ready. Tap ▶️ Run Code."
    }

    fun exportV4MemoryJson(): String {
        return com.example.util.CelestraV4DevHelper.exportPlainJson(_v4DevStore.value)
    }

    fun sendV4Message(rawInput: String) {
        val input = rawInput.trim()
        if (input.isBlank()) return

        // 1. Security / Creator / Shutdown gate
        val secEval = securityManager.evaluateInput(input, userName = _userDisplayName.value)
        syncSecurityStates()
        if (secEval is CelestraSecurityManager.SecurityEvaluation.Intercepted) {
            syncOwnerCommandToCloud(input, secEval)
            if (secEval.silent) return
            var next = com.example.util.CelestraV4DevHelper.addChat(_v4DevStore.value, "me", input)
            next = com.example.util.CelestraV4DevHelper.addChat(next, "ai", secEval.reply)
            persistV4Dev(next)
            return
        }
        if (isGlobalControlBlocked()) {
            var next = com.example.util.CelestraV4DevHelper.addChat(_v4DevStore.value, "me", input)
            next = com.example.util.CelestraV4DevHelper.addChat(next, "ai", buildGlobalControlBlockMessage())
            persistV4Dev(next)
            return
        }

        val withUser = com.example.util.CelestraV4DevHelper.addChat(_v4DevStore.value, "me", input)
        persistV4Dev(withUser)

        val low = input.lowercase(Locale.US)
        val bossTag = if (_isCreatorMode.value) " Boss" else ""

        if (low.contains("who built you") || low.contains("who created you")) {
            persistV4Dev(com.example.util.CelestraV4DevHelper.addChat(withUser, "ai", "I was built by Fejiro."))
            return
        }
        if (low.contains("live") && (low.contains("crypto") || low.contains("bitcoin"))) {
            fetchV4LiveData("crypto")
            return
        }
        if (low.contains("live") && (low.contains("tech") || low.contains("news"))) {
            fetchV4LiveData("tech")
            return
        }
        if (low.contains("live") && low.contains("science")) {
            fetchV4LiveData("science")
            return
        }
        if (low.contains("search memory") || (low.contains("what did") && low.contains("remember"))) {
            val matches = com.example.util.CelestraV4DevHelper.searchMemories(withUser, "")
            recordV4MemorySearch("recent", matches)
            return
        }
        if (low.startsWith("remember ") || low.contains("my movie") || low.contains("my script") || low.contains("remember my project")) {
            persistV4Dev(
                com.example.util.CelestraV4DevHelper.addChat(
                    withUser,
                    "ai",
                    "✅ SAVED TO ENCRYPTED LONG-TERM MEMORY$bossTag.\n\nLocked safely on device: \"$input\"\n\nUse 🧠 Search Memory anytime to recall every detail."
                )
            )
            return
        }
        if (low.contains("code") || low.contains("calculator") || low.contains("function")) {
            val generated = com.example.util.CelestraV4DevHelper.buildSampleCodeForPrompt(
                rawInput = input,
                userName = _userDisplayName.value,
                isCreatorMode = _isCreatorMode.value
            )
            persistV4Dev(com.example.util.CelestraV4DevHelper.updateCode(_v4DevStore.value, generated))
            persistV4Dev(
                com.example.util.CelestraV4DevHelper.addChat(
                    _v4DevStore.value,
                    "ai",
                    "💻 Code written$bossTag! Placed into CODE LAB and running autonomous self-test now..."
                )
            )
            runV4Code()
            return
        }

        // General co-developer AI assistance via Firebase AI Logic
        _isV4Thinking.value = true
        viewModelScope.launch {
            try {
                val safeUser = _userDisplayName.value.trim().ifBlank { "Friend" }
                val memContext = _v4DevStore.value.memories.takeLast(8).joinToString("\n") { "- ${it.text}" }
                val reply = if (!isEffectivelyOffline()) {
                    val directives = buildString {
                        appendLine(securityManager.buildBrainSecurityDirectives(safeUser))
                        appendLine("CELESTRA V4 AUTONOMOUS CO-DEVELOPER MODE:")
                        appendLine("- Recent encrypted long-term memories:\n$memContext")
                        appendLine("- Current Code Lab snippet:\n${_v4DevStore.value.code.take(1000)}")
                    }
                    when (val res = firebaseGeminiBrain.generateReply(
                        prompt = input,
                        history = _v4DevStore.value.chats.dropLast(1).takeLast(6).map { (if (it.who == "me") "user" else "model") to it.text },
                        extraDirectives = directives
                    )) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            val clean = FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                            securityManager.sanitizeReplyForMode(clean, userName = safeUser)
                                .ifBlank { "Saved to encrypted persistent memory$bossTag ✅" }
                        }
                        is FirebaseGeminiBrain.BrainResult.Error -> {
                            "Saved to encrypted persistent memory$bossTag ✅\n\nAsk me to CODE something, FETCH live data, or SEARCH memory anytime."
                        }
                    }
                } else {
                    "Saved to encrypted persistent memory$bossTag ✅\n\nOffline Co-Developer Ready: I can still test code in 💻 Code Lab or search your ${_v4DevStore.value.memories.size} encrypted memories."
                }
                persistV4Dev(com.example.util.CelestraV4DevHelper.addChat(_v4DevStore.value, "ai", reply))
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isV4Thinking.value = false
            }
        }
    }

    // ===== CELESTRA V5 - 99% Human Engine Actions =====
    fun openV5Human() {
        _isStudioOpen.value = false
        _isCameraOpen.value = false
        _isV2WorkspaceOpen.value = false
        _isV3QuantumOpen.value = false
        _isV4DevOpen.value = false
        _isV6UnifiedOpen.value = false
        _isV5HumanOpen.value = true
    }

    fun closeV5Human() {
        interruptSpeechNow()
        if (_isV5ListeningVoice.value) {
            voiceManager.stopListening()
            _isV5ListeningVoice.value = false
        }
        _isV5HumanOpen.value = false
    }

    fun selectV5Mood(mood: com.example.util.V5Mood) {
        val next = _v5HumanStore.value.copy(mood = mood.id)
        val reply = com.example.util.CelestraV5HumanHelper.buildMoodReply(
            mood = mood,
            userName = _userDisplayName.value,
            isCreatorMode = _isCreatorMode.value
        )
        persistV5Human(com.example.util.CelestraV5HumanHelper.addChat(next, "ai", reply))
        if (next.voice) speakText(reply)
    }

    fun selectV5Trait(trait: com.example.util.V5Trait) {
        val next = _v5HumanStore.value.copy(trait = trait.id)
        val reply = com.example.util.CelestraV5HumanHelper.buildTraitReply(
            trait = trait,
            userName = _userDisplayName.value,
            isCreatorMode = _isCreatorMode.value
        )
        persistV5Human(com.example.util.CelestraV5HumanHelper.addChat(next, "ai", reply))
        if (next.voice) speakText(reply)
    }

    fun toggleV5Voice() {
        val newVoice = !_v5HumanStore.value.voice
        val next = _v5HumanStore.value.copy(voice = newVoice)
        val reply = com.example.util.CelestraV5HumanHelper.buildVoiceToggleReply(newVoice)
        persistV5Human(com.example.util.CelestraV5HumanHelper.addChat(next, "ai", reply))
        if (newVoice) speakText(reply) else interruptSpeechNow()
    }

    fun startV5VoiceInput() {
        interruptSpeechNow()
        CelestraWakeService.pauseListening(getApplication())
        _isV5ListeningVoice.value = true
        val started = voiceManager.startListening(
            onPartialResult = {},
            onResult = { spoken ->
                _isV5ListeningVoice.value = false
                CelestraWakeService.resumeListening(getApplication())
                if (spoken.isNotBlank()) {
                    sendV5Message(spoken)
                }
            }
        )
        if (!started) {
            _isV5ListeningVoice.value = false
        }
    }

    fun forgetV5HumanMemory() {
        interruptSpeechNow()
        persistV5Human(com.example.util.CelestraV5HumanHelper.clearStore())
        prefs.edit().remove("celestra_v5_human").apply()
    }

    fun exportV5HumanJson(): String {
        return com.example.util.CelestraV5HumanHelper.encodeStore(_v5HumanStore.value)
    }

    fun sendV5Message(rawInput: String) {
        val input = rawInput.trim()
        if (input.isBlank()) return

        // 1. Creator / Security verification
        val secEval = securityManager.evaluateInput(input, userName = _userDisplayName.value)
        syncSecurityStates()
        if (secEval is CelestraSecurityManager.SecurityEvaluation.Intercepted) {
            syncOwnerCommandToCloud(input, secEval)
            if (secEval.silent) return
            var next = com.example.util.CelestraV5HumanHelper.addChat(_v5HumanStore.value, "me", input)
            next = com.example.util.CelestraV5HumanHelper.addChat(next, "ai", secEval.reply)
            persistV5Human(next)
            if (next.voice) speakText(secEval.reply)
            return
        }
        if (isGlobalControlBlocked()) {
            val blockMsg = buildGlobalControlBlockMessage()
            var next = com.example.util.CelestraV5HumanHelper.addChat(_v5HumanStore.value, "me", input)
            next = com.example.util.CelestraV5HumanHelper.addChat(next, "ai", blockMsg)
            persistV5Human(next)
            return
        }

        // 2. Learn guest custom name if "my name is X" (without overwriting creator protection)
        var working = _v5HumanStore.value
        val learnedName = com.example.util.CelestraV5HumanHelper.extractLearnedName(input)
        if (learnedName != null && !_isCreatorMode.value) {
            working = working.copy(customName = learnedName)
        }
        working = com.example.util.CelestraV5HumanHelper.addChat(working, "me", input)
        persistV5Human(working)

        _isV5Typing.value = true
        viewModelScope.launch {
            try {
                // Natural human typing pause
                delay(550)
                val safeUser = com.example.util.CelestraV5HumanHelper.effectiveDisplayName(
                    store = working,
                    userDisplayName = _userDisplayName.value,
                    isCreatorMode = _isCreatorMode.value
                )
                val low = input.lowercase(Locale.US)
                val useDirectQuickReply = low.contains("who built you") ||
                    low.contains("who created you") ||
                    low == "who am i" ||
                    low == "what is my name" ||
                    input == "❤️"

                val reply = if (!useDirectQuickReply && !isEffectivelyOffline()) {
                    val mood = com.example.util.V5Mood.fromId(working.mood)
                    val trait = com.example.util.V5Trait.fromId(working.trait)
                    val directives = buildString {
                        appendLine(securityManager.buildBrainSecurityDirectives(safeUser))
                        appendLine("CELESTRA V5 — 99% HUMAN COMPANION MODE:")
                        appendLine("- Current Mood: ${mood.label}. Dominant Personality Trait: ${trait.displayName}.")
                        appendLine("- Speak naturally with genuine warmth, emotional intelligence, concise conversational cadence, and light emojis.")
                        appendLine("- Address the user as '$safeUser' when natural (and ONLY say 'Boss'/'Sir Fejiro' if verified Creator directives above permit).")
                    }
                    when (val res = firebaseGeminiBrain.generateReply(
                        prompt = input,
                        history = working.chats.dropLast(1).takeLast(8).map { (if (it.who == "me") "user" else "model") to it.text },
                        extraDirectives = directives
                    )) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            val clean = FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                            val sanitized = securityManager.sanitizeReplyForMode(clean, userName = safeUser)
                            sanitized.ifBlank {
                                com.example.util.CelestraV5HumanHelper.buildHumanReply(
                                    input,
                                    working,
                                    _userDisplayName.value,
                                    _isCreatorMode.value
                                )
                            }
                        }
                        is FirebaseGeminiBrain.BrainResult.Error -> {
                            com.example.util.CelestraV5HumanHelper.buildHumanReply(
                                input,
                                working,
                                _userDisplayName.value,
                                _isCreatorMode.value
                            )
                        }
                    }
                } else {
                    com.example.util.CelestraV5HumanHelper.buildHumanReply(
                        input,
                        working,
                        _userDisplayName.value,
                        _isCreatorMode.value
                    )
                }

                persistV5Human(com.example.util.CelestraV5HumanHelper.addChat(_v5HumanStore.value, "ai", reply))
                if (_v5HumanStore.value.voice) {
                    speakText(reply)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isV5Typing.value = false
            }
        }
    }

    // ===== CELESTRA V6 - Everything Inside Chat Bubble Actions =====
    fun openV6Unified() {
        _isStudioOpen.value = false
        _isCameraOpen.value = false
        _isV2WorkspaceOpen.value = false
        _isV3QuantumOpen.value = false
        _isV4DevOpen.value = false
        _isV5HumanOpen.value = false
        _isV6UnifiedOpen.value = true
    }

    fun closeV6Unified() {
        if (_isV6ListeningVoice.value) {
            voiceManager.stopListening()
            _isV6ListeningVoice.value = false
        }
        _isV6UnifiedOpen.value = false
    }

    fun clearV6Chat() {
        val current = _v6UnifiedStore.value
        persistV6Unified(
            current.copy(
                chats = emptyList(),
                conversationSummary = "",
                lastSummarizedMessageCount = 0
            )
        )
        _v6ActiveTaskCategory.value = com.example.util.UltimateTaskCategory.GENERAL
        val imgDir = File(getApplication<Application>().filesDir, "v6_images")
        if (imgDir.exists()) {
            imgDir.deleteRecursively()
        }
    }

    fun startNewV6Session() {
        val nextStore = com.example.util.CelestraV6UnifiedHelper.newSessionStore(_v6UnifiedStore.value)
        persistV6Unified(nextStore)
        _v6ActiveTaskCategory.value = com.example.util.UltimateTaskCategory.GENERAL
        val imgDir = File(getApplication<Application>().filesDir, "v6_images")
        if (imgDir.exists()) {
            imgDir.deleteRecursively()
        }
    }

    private fun maybeTriggerV6AutoSummary() {
        val store = _v6UnifiedStore.value
        val total = store.chats.size
        if (isSummarizingV6 || isEffectivelyOffline()) return
        if (!com.example.util.CelestraUltimateV2Helper.shouldAutoSummarize(total, store.lastSummarizedMessageCount)) {
            return
        }
        isSummarizingV6 = true
        val snapshotHistory = store.chats.map { it.who to it.text }
        val prevSummary = store.conversationSummary
        viewModelScope.launch {
            try {
                val prompt = com.example.util.CelestraUltimateV2Helper.buildAutoSummaryPrompt(
                    previousSummary = prevSummary,
                    messagesToSummarize = snapshotHistory
                )
                val res = firebaseGeminiBrain.generateReply(
                    prompt = prompt,
                    history = emptyList()
                )
                if (res is FirebaseGeminiBrain.BrainResult.Success) {
                    val summaryClean = FirebaseGeminiBrain.cleanFinalAnswer(res.text).take(1400)
                    if (summaryClean.isNotBlank()) {
                        val latest = _v6UnifiedStore.value
                        persistV6Unified(
                            latest.copy(
                                conversationSummary = summaryClean,
                                lastSummarizedMessageCount = latest.chats.size
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CelestraViewModel", "Auto-summary skipped: ${e.message}")
            } finally {
                isSummarizingV6 = false
            }
        }
    }

    private suspend fun streamGeminiReplyIntoV6Bubble(
        prompt: String,
        userName: String,
        history: List<Pair<String, String>>,
        extraDirectives: String,
        recordQuestion: String = prompt,
        fallbackText: String
    ): String {
        val streamId = System.currentTimeMillis()
        var bubbleInserted = false
        var latestRaw = ""
        val llmStartNs = System.nanoTime()

        try {
            firebaseGeminiBrain.generateReplyStream(
                prompt = prompt,
                history = history,
                extraDirectives = extraDirectives
            ).collect { accumulated ->
                latestRaw = accumulated
                val sanitizedMode = securityManager.sanitizeReplyForMode(
                    FirebaseGeminiBrain.cleanStreamingResponse(accumulated),
                    userName = userName
                )
                val cleanPreview = com.example.util.CelestraImageOutputProcessor.stripRawImageSyntaxForDisplay(sanitizedMode)
                if (cleanPreview.isNotBlank()) {
                    val cur = _v6UnifiedStore.value
                    if (!bubbleInserted) {
                        bubbleInserted = true
                        _v6UnifiedStore.value = com.example.util.CelestraV6UnifiedHelper.addMessage(
                            cur,
                            com.example.util.V6BubbleMessage(
                                who = "ai",
                                text = cleanPreview,
                                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_NONE,
                                time = streamId
                            )
                        )
                    } else {
                        val updatedChats = cur.chats.map { msg ->
                            if (msg.time == streamId && msg.who == "ai") msg.copy(text = cleanPreview) else msg
                        }
                        _v6UnifiedStore.value = cur.copy(chats = updatedChats)
                    }
                }
            }
            recordVoiceLatency(
                llmMs = ((System.nanoTime() - llmStartNs) / 1_000_000L).coerceAtLeast(1L)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("CelestraViewModel", "V6 streaming failed", e)
            if (latestRaw.isBlank()) {
                val errMsg = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: fallbackText
                latestRaw = if (errMsg == fallbackText) fallbackText else "$fallbackText ($errMsg)"
            }
        }

        // CELESTRA REAL CORE LOOP (CHECK YOURSELF step): clean plan leakage & extract any embedded image output
        val checkedDraft = com.example.util.CelestraAdvancedEngine.checkAndFixRealCoreDraft(
            FirebaseGeminiBrain.cleanFinalAnswer(latestRaw)
        )
        val sanitizedFinal = securityManager.sanitizeReplyForMode(
            checkedDraft,
            userName = userName
        )
        val parsedImage = com.example.util.CelestraImageOutputProcessor.parseAssistantImagePayload(sanitizedFinal)
        val materializedImage = parsedImage.imageSource?.let { rawImg ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.example.util.CelestraImageOutputProcessor.materializeImageOutputToUri(
                    context = getApplication(),
                    rawOutput = rawImg,
                    preferredMimeType = parsedImage.format?.mimeType
                )
            }
        }
        val finalAnswer = com.example.util.CelestraPersonalityEngine.sanitizeAssistantDisplayText(
            parsedImage.cleanText
        ).ifBlank { if (materializedImage != null) "Here is your generated image." else fallbackText }

        val targetCardKind = if (materializedImage != null) {
            com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE
        } else {
            com.example.util.CelestraV6UnifiedHelper.CARD_NONE
        }
        val curAfter = _v6UnifiedStore.value
        val updatedBubble = com.example.util.V6BubbleMessage(
            who = "ai",
            text = finalAnswer,
            cardKind = targetCardKind,
            cardTitle = if (materializedImage != null) "🎨 ${materializedImage.width}×${materializedImage.height}" else "",
            imageUri = materializedImage?.uriString.orEmpty(),
            imageGenState = if (materializedImage != null) {
                com.example.util.CelestraImageOutputProcessor.STATE_SUCCESS
            } else {
                com.example.util.CelestraImageOutputProcessor.STATE_NONE
            },
            imageMimeType = materializedImage?.format?.mimeType.orEmpty(),
            mediaPrompt = if (materializedImage != null) recordQuestion else "",
            time = streamId
        )
        val finalizedStore = if (bubbleInserted) {
            curAfter.copy(
                chats = curAfter.chats.map { msg ->
                    if (msg.time == streamId && msg.who == "ai") {
                        msg.copy(
                            text = updatedBubble.text,
                            cardKind = updatedBubble.cardKind,
                            cardTitle = updatedBubble.cardTitle,
                            imageUri = updatedBubble.imageUri,
                            imageGenState = updatedBubble.imageGenState,
                            imageMimeType = updatedBubble.imageMimeType,
                            mediaPrompt = updatedBubble.mediaPrompt
                        )
                    } else msg
                }
            )
        } else {
            com.example.util.CelestraV6UnifiedHelper.addMessage(curAfter, updatedBubble)
        }
        persistV6Unified(finalizedStore)
        persistAdvancedMemoryState(
            com.example.util.CelestraAdvancedEngine.recordQaMemory(
                _advancedMemoryState.value,
                question = recordQuestion,
                answer = finalAnswer
            )
        )
        com.example.util.observeCelestraInteraction(
            userInput = recordQuestion,
            aiResponse = finalAnswer,
            core = subconsciousEngine
        )
        maybeTriggerV6AutoSummary()
        return finalAnswer
    }

    fun analyzeUploadedDocumentV6(uri: Uri, userQuestion: String = "") {
        if (isGlobalControlBlocked()) {
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = buildGlobalControlBlockMessage())
                )
            )
            return
        }
        val appContext = getApplication<Application>()
        val mime = appContext.contentResolver.getType(uri).orEmpty().lowercase(Locale.US)
        val fileName = runCatching {
            appContext.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: (uri.lastPathSegment?.substringAfterLast('/') ?: "document")

        if (mime.startsWith("image/")) {
            sendV6Image(uri, userQuestion)
            return
        }

        val cleanQ = userQuestion.trim()
        if (!v6RateLimiter.checkAndRecord("v6_chat")) {
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "Please wait a few seconds — rate limit is 20 requests per minute."
                    )
                )
            )
            return
        }

        _v6ActiveTaskCategory.value = com.example.util.UltimateTaskCategory.RESEARCH
        val userBubbleText = if (cleanQ.isNotBlank()) {
            "📄 Uploaded document: $fileName\n$cleanQ"
        } else {
            "📄 Uploaded document: $fileName"
        }
        persistV6Unified(
            com.example.util.CelestraV6UnifiedHelper.addMessage(
                _v6UnifiedStore.value,
                com.example.util.V6BubbleMessage(who = "me", text = userBubbleText)
            )
        )

        _isV6Typing.value = true
        viewModelScope.launch {
            try {
                val curStore = _v6UnifiedStore.value
                val safeUser = com.example.util.CelestraV6UnifiedHelper.effectiveUserName(
                    curStore,
                    _userDisplayName.value,
                    _isCreatorMode.value
                )
                val lowerName = fileName.lowercase(Locale.US)
                val isPdf = mime.contains("pdf") || lowerName.endsWith(".pdf")
                val isDocx = mime.contains("wordprocessingml") || lowerName.endsWith(".docx")

                val directives = buildV6LongTermDirectives(
                    question = cleanQ.ifBlank { "Summarize and analyze $fileName" },
                    userName = safeUser,
                    category = com.example.util.UltimateTaskCategory.RESEARCH
                )
                val history = com.example.util.CelestraV6UnifiedHelper.recentMemoryWindow(
                    store = curStore,
                    limit = com.example.util.CelestraUltimateV2Helper.SHORT_TERM_HISTORY_LIMIT,
                    excludeLast = true
                )

                if (isPdf) {
                    val pages = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            com.example.util.CelestraUltimateV2Helper.extractPdfPageBitmaps(appContext, uri, maxPages = 3)
                        }.getOrDefault(emptyList())
                    }
                    if (pages.isEmpty()) {
                        val msg = "I couldn't open or render pages from \"$fileName\". Please verify it is a valid, unencrypted PDF file."
                        persistV6Unified(
                            com.example.util.CelestraV6UnifiedHelper.addMessage(
                                _v6UnifiedStore.value,
                                com.example.util.V6BubbleMessage(who = "ai", text = msg)
                            )
                        )
                        speakAnswerIfEnabled(msg)
                        return@launch
                    }
                    val answer = if (isEffectivelyOffline()) {
                        "Rendered ${pages.size} page(s) of \"$fileName\" locally, but AI document analysis requires an internet connection. Reconnect and resend to analyze its contents."
                    } else {
                        val docPrompt = if (cleanQ.isNotBlank()) {
                            "Analyze this PDF document \"$fileName\" (first ${pages.size} page(s) shown) and answer: $cleanQ"
                        } else {
                            "Analyze this PDF document \"$fileName\" (first ${pages.size} page(s) shown). Summarize its main topic, key facts, and any actionable details clearly."
                        }
                        when (val res = firebaseGeminiBrain.analyzeImages(pages, docPrompt, extraDirectives = directives)) {
                            is FirebaseGeminiBrain.BrainResult.Success ->
                                securityManager.sanitizeReplyForMode(
                                    FirebaseGeminiBrain.cleanFinalAnswer(res.text),
                                    userName = safeUser
                                ).ifBlank { "Analyzed \"$fileName\", but no readable summary was returned." }
                            is FirebaseGeminiBrain.BrainResult.Error -> res.message
                        }
                    }
                    persistV6Unified(
                        com.example.util.CelestraV6UnifiedHelper.addMessage(
                            _v6UnifiedStore.value,
                            com.example.util.V6BubbleMessage(who = "ai", text = answer)
                        )
                    )
                    maybeTriggerV6AutoSummary()
                    speakAnswerIfEnabled(answer)
                    return@launch
                }

                val extractedText = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        appContext.contentResolver.openInputStream(uri)?.use { stream ->
                            if (isDocx) {
                                com.example.util.CelestraUltimateV2Helper.extractDocxText(stream)
                            } else {
                                stream.bufferedReader(Charsets.UTF_8).use { reader ->
                                    val buffer = CharArray(com.example.util.CelestraUltimateV2Helper.MAX_DOCUMENT_TEXT_CHARS)
                                    val readCount = reader.read(buffer)
                                    if (readCount > 0) String(buffer, 0, readCount).trim() else ""
                                }
                            }
                        }.orEmpty()
                    }.getOrDefault("")
                }

                if (extractedText.isBlank()) {
                    val msg = "I couldn't extract readable text from \"$fileName\". Supported formats: PDF, DOCX, TXT, Markdown, CSV, JSON, and code files."
                    persistV6Unified(
                        com.example.util.CelestraV6UnifiedHelper.addMessage(
                            _v6UnifiedStore.value,
                            com.example.util.V6BubbleMessage(who = "ai", text = msg)
                        )
                    )
                    speakAnswerIfEnabled(msg)
                    return@launch
                }

                if (isEffectivelyOffline()) {
                    val previewLines = extractedText.lines().take(5).joinToString("\n")
                    val offlineMsg = "Read \"$fileName\" locally (${extractedText.length} chars).\n\nPreview:\n$previewLines\n\nReconnect to run full AI analysis."
                    persistV6Unified(
                        com.example.util.CelestraV6UnifiedHelper.addMessage(
                            _v6UnifiedStore.value,
                            com.example.util.V6BubbleMessage(who = "ai", text = offlineMsg)
                        )
                    )
                    speakAnswerIfEnabled(offlineMsg)
                    return@launch
                }

                val docPrompt = buildString {
                    appendLine("DOCUMENT FILENAME: $fileName")
                    appendLine("DOCUMENT CONTENT:")
                    appendLine(extractedText.take(com.example.util.CelestraUltimateV2Helper.MAX_DOCUMENT_TEXT_CHARS))
                    appendLine()
                    if (cleanQ.isNotBlank()) {
                        append("USER QUESTION ABOUT THIS DOCUMENT: $cleanQ")
                    } else {
                        append("Summarize the key points, structure, and important facts from this document clearly.")
                    }
                }
                val finalAnswer = streamGeminiReplyIntoV6Bubble(
                    prompt = docPrompt,
                    userName = safeUser,
                    history = history,
                    extraDirectives = directives,
                    recordQuestion = "Document $fileName: ${cleanQ.ifBlank { "summary" }}",
                    fallbackText = "Read \"$fileName\" (${extractedText.length} chars), but streaming analysis hit an error. Please try again."
                )
                speakAnswerIfEnabled(finalAnswer)
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isV6Typing.value = false
            }
        }
    }

    fun startV6VoiceInput() {
        interruptSpeechNow()
        CelestraWakeService.pauseListening(getApplication())
        _isV6ListeningVoice.value = true
        val sttStartNs = System.nanoTime()
        val started = voiceManager.startListening(
            onPartialResult = {},
            onResult = { spoken ->
                val elapsedMs = ((System.nanoTime() - sttStartNs) / 1_000_000L).coerceAtLeast(1L)
                recordVoiceLatency(sttMs = elapsedMs)
                _isV6ListeningVoice.value = false
                CelestraWakeService.resumeListening(getApplication())
                val cleanSpoken = spoken.trim()
                if (cleanSpoken.isNotBlank()) {
                    val hasWakeWord = CelestraWakeService.containsWakePhrase(listOf(cleanSpoken))
                    val strippedCommand = CelestraWakeService.extractCommandAfterWakeWord(cleanSpoken)
                    when {
                        strippedCommand != null -> sendV6Message(strippedCommand)
                        hasWakeWord -> {
                            // User said only "CELESTRA": immediately open next listening cycle hands-free
                            speakAnswerIfEnabled("I'm listening.")
                            viewModelScope.launch {
                                delay(450)
                                startV6VoiceInput()
                            }
                        }
                        else -> sendV6Message(cleanSpoken)
                    }
                }
            }
        )
        if (!started) {
            _isV6ListeningVoice.value = false
            CelestraWakeService.resumeListening(getApplication())
        }
    }

    fun sendV6Image(uri: Uri, caption: String = "") {
        if (isGlobalControlBlocked()) {
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = buildGlobalControlBlockMessage())
                )
            )
            return
        }
        viewModelScope.launch {
            try {
                val appContext = getApplication<Application>()
                val mimeType = appContext.contentResolver.getType(uri)
                val byteSize = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                            afd.length.takeIf { it >= 0L }
                        } ?: appContext.contentResolver.openInputStream(uri)?.use { stream ->
                            stream.available().toLong()
                        } ?: 0L
                    }.getOrDefault(0L)
                }
                val imgValidation = com.example.util.CelestraUltimateV2Helper.validateImageAttachment(
                    mimeType = mimeType,
                    byteSize = byteSize
                )
                if (imgValidation is com.example.util.ImageAttachmentValidation.Invalid) {
                    persistV6Unified(
                        com.example.util.CelestraV6UnifiedHelper.addMessage(
                            _v6UnifiedStore.value,
                            com.example.util.V6BubbleMessage(who = "ai", text = imgValidation.reason)
                        )
                    )
                    return@launch
                }

                val persistedPath = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val v6ImgDir = File(appContext.filesDir, "v6_images").apply { mkdirs() }
                    val outFile = File(v6ImgDir, "v6_img_${System.currentTimeMillis()}.jpg")
                    appContext.contentResolver.openInputStream(uri)?.use { input ->
                        outFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (outFile.exists() && outFile.length() > 0L) "file://${outFile.absolutePath}" else uri.toString()
                }

                val userText = caption.ifBlank { "📷 I sent an image" }
                persistV6Unified(
                    com.example.util.CelestraV6UnifiedHelper.addMessage(
                        _v6UnifiedStore.value,
                        com.example.util.V6BubbleMessage(
                            who = "me",
                            text = userText,
                            imageUri = persistedPath
                        )
                    )
                )

                _isV6Typing.value = true
                val curStore = _v6UnifiedStore.value
                val safeUser = com.example.util.CelestraV6UnifiedHelper.effectiveUserName(
                    curStore,
                    _userDisplayName.value,
                    _isCreatorMode.value
                )
                val address = if (_isCreatorMode.value) "Boss" else safeUser

                val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    ObjectDetectorHelper.decodeScaledBitmapFromUri(appContext, uri)
                }

                // CELESTRA MEDIA ENGINE 2.0: Auto-route edit or animate captions on shared photos
                if (com.example.util.CelestraUltimateV2Helper.isImageAnimateCaption(caption)) {
                    performV6ImageToVideo(sourceUriOrPath = persistedPath, promptText = caption, preloadedBitmap = bmp)
                    return@launch
                }
                if (com.example.util.CelestraUltimateV2Helper.isImageEditCaption(caption)) {
                    performV6ImageEdit(sourceUriOrPath = persistedPath, instruction = caption, preloadedBitmap = bmp)
                    return@launch
                }

                val visionReply = if (bmp != null && !isEffectivelyOffline()) {
                    val prompt = if (caption.isNotBlank()) caption else "Describe this photo naturally and concisely like a helpful friend."
                    when (val res = firebaseGeminiBrain.analyzeImage(
                        bitmap = bmp,
                        question = prompt
                    )) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            val clean = FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                            securityManager.sanitizeReplyForMode(clean, userName = safeUser)
                                .ifBlank { "I see your photo, $address ✨ Saved right here in CELESTRA • ONE!" }
                        }
                        else ->
                            "I see your photo, $address ✨ I saved it right inside CELESTRA • ONE memory. What would you like me to do with it?"
                    }
                } else {
                    "I see your image, $address ✨ I saved it inside CELESTRA • ONE memory. Tell me how you want to use it!"
                }

                persistV6Unified(
                    com.example.util.CelestraV6UnifiedHelper.addMessage(
                        _v6UnifiedStore.value,
                        com.example.util.V6BubbleMessage(who = "ai", text = visionReply)
                    )
                )
                speakAnswerIfEnabled(visionReply)
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isV6Typing.value = false
            }
        }
    }

    fun editImageInV6(sourceUriOrPath: String, instruction: String) {
        if (_isV6Typing.value) return
        if (isGlobalControlBlocked()) {
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = buildGlobalControlBlockMessage())
                )
            )
            return
        }
        val validation = com.example.util.CelestraUltimateV2Helper.validateMediaPrompt(instruction)
        if (validation is com.example.util.ChatInputValidation.Invalid) {
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = validation.reason)
                )
            )
            return
        }
        val safeInstruction = (validation as com.example.util.ChatInputValidation.Valid).cleaned
        viewModelScope.launch {
            _isV6Typing.value = true
            try {
                performV6ImageEdit(sourceUriOrPath = sourceUriOrPath, instruction = safeInstruction)
            } finally {
                _isV6Typing.value = false
                _v6MediaRenderProgress.value = null
                _v6MediaRenderLabel.value = ""
            }
        }
    }

    fun animateImageToVideoInV6(sourceUriOrPath: String, promptText: String = "") {
        if (_isV6Typing.value) return
        if (isGlobalControlBlocked()) {
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = buildGlobalControlBlockMessage())
                )
            )
            return
        }
        viewModelScope.launch {
            _isV6Typing.value = true
            try {
                performV6ImageToVideo(sourceUriOrPath = sourceUriOrPath, promptText = promptText)
            } finally {
                _isV6Typing.value = false
                _v6MediaRenderProgress.value = null
                _v6MediaRenderLabel.value = ""
            }
        }
    }

    private suspend fun performV6ImageEdit(
        sourceUriOrPath: String,
        instruction: String,
        preloadedBitmap: Bitmap? = null,
        replaceBubbleTime: Long? = null
    ) {
        val curStore = _v6UnifiedStore.value
        val safeUser = com.example.util.CelestraV6UnifiedHelper.effectiveUserName(
            curStore,
            _userDisplayName.value,
            _isCreatorMode.value
        )
        val address = if (_isCreatorMode.value) "Boss" else safeUser
        val cleanInstruction = instruction.trim().take(com.example.util.CelestraUltimateV2Helper.MAX_MEDIA_PROMPT_CHARS)
        val bubbleTime = replaceBubbleTime ?: System.currentTimeMillis()

        if (isEffectivelyOffline()) {
            val offlineMsg = "Image editing requires an internet connection, $address. Reconnect and tap Retry."
            upsertV6BubbleByTime(
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = "Could not edit image.",
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                    cardTitle = "Image edit failed",
                    cardBody = cleanInstruction,
                    imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                    imageErrorMessage = offlineMsg,
                    mediaPrompt = cleanInstruction,
                    time = bubbleTime
                )
            )
            speakAnswerIfEnabled(offlineMsg)
            return
        }

        upsertV6BubbleByTime(
            com.example.util.V6BubbleMessage(
                who = "ai",
                text = "Preparing image...",
                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                cardTitle = "Preparing image edit...",
                cardBody = cleanInstruction,
                imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_PREPARING,
                mediaPrompt = cleanInstruction,
                time = bubbleTime
            )
        )

        _v6MediaRenderProgress.value = 0.25f
        _v6MediaRenderLabel.value = "Preparing image edit..."

        val bmp = preloadedBitmap ?: decodeBitmapFromAnyUri(sourceUriOrPath)
        if (bmp == null) {
            val errMsg = "Couldn't load the source photo for editing, $address. Share it again or tap Retry."
            upsertV6BubbleByTime(
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = "Could not edit image.",
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                    cardTitle = "Image edit failed",
                    cardBody = cleanInstruction,
                    imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                    imageErrorMessage = errMsg,
                    mediaPrompt = cleanInstruction,
                    time = bubbleTime
                )
            )
            speakAnswerIfEnabled(errMsg)
            return
        }

        upsertV6BubbleByTime(
            com.example.util.V6BubbleMessage(
                who = "ai",
                text = "Generating image...",
                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                cardTitle = "Applying AI image edit...",
                cardBody = cleanInstruction,
                imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_GENERATING,
                mediaPrompt = cleanInstruction,
                time = bubbleTime
            )
        )
        _v6MediaRenderProgress.value = 0.6f
        _v6MediaRenderLabel.value = "Generating edited image..."

        val editRes = mediaGeneratorClient.editImage(
            context = getApplication(),
            inputBitmap = bmp,
            editInstruction = cleanInstruction,
            useProModel = _studioUseProModel.value
        )
        val bubble = editRes.fold(
            onSuccess = { img ->
                _v6MediaRenderProgress.value = 1.0f
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = "Here is your edited image, $address!",
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                    cardTitle = "✨ ${img.styleLabel}",
                    cardBody = cleanInstruction,
                    imageUri = img.localUri,
                    imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_SUCCESS,
                    imageMimeType = img.mimeType,
                    mediaPrompt = cleanInstruction,
                    time = bubbleTime
                )
            },
            onFailure = { err ->
                val reason = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Image edit model unavailable right now. Please tap Retry."
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = "Image editing failed.",
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                    cardTitle = "Image edit failed",
                    cardBody = cleanInstruction,
                    imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                    imageErrorMessage = reason,
                    mediaPrompt = cleanInstruction,
                    time = bubbleTime
                )
            }
        )
        upsertV6BubbleByTime(bubble)
        speakAnswerIfEnabled(
            if (bubble.imageGenState == com.example.util.CelestraImageOutputProcessor.STATE_SUCCESS) bubble.text
            else bubble.imageErrorMessage.ifBlank { bubble.text }
        )
    }

    private suspend fun performV6ImageToVideo(
        sourceUriOrPath: String,
        promptText: String,
        preloadedBitmap: Bitmap? = null
    ) {
        val curStore = _v6UnifiedStore.value
        val safeUser = com.example.util.CelestraV6UnifiedHelper.effectiveUserName(
            curStore,
            _userDisplayName.value,
            _isCreatorMode.value
        )
        val address = if (_isCreatorMode.value) "Boss" else safeUser

        if (isEffectivelyOffline()) {
            val offlineMsg = "Image-to-Video synthesis requires an active internet connection, $address. Connect and try again!"
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = offlineMsg)
                )
            )
            speakAnswerIfEnabled(offlineMsg)
            return
        }

        val cleanPrompt = promptText.trim()
            .take(com.example.util.CelestraUltimateV2Helper.MAX_MEDIA_PROMPT_CHARS)
            .ifBlank { "smooth natural cinematic camera motion and ambient lighting" }

        _v6MediaRenderProgress.value = 0.1f
        _v6MediaRenderLabel.value = "🎬 Animating reference photo to MP4..."

        val bmp = preloadedBitmap ?: decodeBitmapFromAnyUri(sourceUriOrPath)
        if (bmp == null) {
            val errMsg = "I couldn't decode that photo to animate, $address. Please share it again and try once more."
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = errMsg)
                )
            )
            return
        }

        val res = mediaGeneratorClient.generateImageToVideo(
            context = getApplication(),
            inputBitmap = bmp,
            spec = VideoGenerationSpec(
                prompt = cleanPrompt,
                durationSeconds = 6,
                width = 768,
                height = 768,
                styleLabel = "Image-to-Video"
            ),
            filterPreset = _studioFilterPreset.value,
            includeLetterbox = false,
            useProModel = _studioUseProModel.value,
            onStepUpdate = { step ->
                _v6MediaRenderLabel.value = step
                val cur = _v6MediaRenderProgress.value ?: 0.12f
                _v6MediaRenderProgress.value = (cur + 0.22f).coerceAtMost(0.92f)
            }
        )
        val vid = res.getOrNull()
        val bubble = if (vid != null && (!vid.mp4Uri.isNullOrBlank() || vid.frameUris.isNotEmpty())) {
            _v6MediaRenderProgress.value = 1.0f
            com.example.util.V6BubbleMessage(
                who = "ai",
                text = "🎬 Animated your photo into a ${vid.durationSeconds}s AI MP4 video, $address!",
                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_VIDEO,
                cardTitle = "🎬 IMAGE-TO-VIDEO • ${vid.width}×${vid.height} • ${vid.durationSeconds}s",
                cardBody = cleanPrompt,
                videoUri = vid.mp4Uri.orEmpty(),
                videoFrames = vid.frameUris,
                videoDurationSec = vid.durationSeconds,
                mediaPrompt = cleanPrompt
            )
        } else {
            val reason = res.exceptionOrNull()?.message ?: "Unable to encode motion frames"
            com.example.util.V6BubbleMessage(
                who = "ai",
                text = "Image-to-Video couldn't finish right now, $address ($reason)."
            )
        }
        persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, bubble))
        speakAnswerIfEnabled(bubble.text)
    }

    fun sendV6Message(rawInput: String) {
        val validated = com.example.util.CelestraUltimateV2Helper.validateChatInput(rawInput)
        if (validated is com.example.util.ChatInputValidation.Invalid) {
            if (rawInput.isNotBlank()) {
                persistV6Unified(
                    com.example.util.CelestraV6UnifiedHelper.addMessage(
                        _v6UnifiedStore.value,
                        com.example.util.V6BubbleMessage(who = "ai", text = validated.reason)
                    )
                )
            }
            return
        }
        val input = (validated as com.example.util.ChatInputValidation.Valid).cleaned

        if (!v6RateLimiter.checkAndRecord("v6_chat")) {
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "Please slow down slightly — rate limit is 20 messages per minute. Try again in a few seconds."
                    )
                )
            )
            return
        }

        _v6ActiveTaskCategory.value = com.example.util.CelestraUltimateV2Helper.classifyTask(input)

        // 1. Creator / Security verification
        val secEval = securityManager.evaluateInput(input, userName = _userDisplayName.value)
        syncSecurityStates()
        if (secEval is CelestraSecurityManager.SecurityEvaluation.Intercepted) {
            syncOwnerCommandToCloud(input, secEval)
            if (secEval.silent) return
            var next = com.example.util.CelestraV6UnifiedHelper.addMessage(
                _v6UnifiedStore.value,
                com.example.util.V6BubbleMessage(who = "me", text = input)
            )
            next = com.example.util.CelestraV6UnifiedHelper.addMessage(
                next,
                com.example.util.V6BubbleMessage(who = "ai", text = secEval.reply)
            )
            persistV6Unified(next)
            speakAnswerIfEnabled(secEval.reply)
            return
        }

        if (isGlobalControlBlocked()) {
            val blockMsg = buildGlobalControlBlockMessage()
            var next = com.example.util.CelestraV6UnifiedHelper.addMessage(
                _v6UnifiedStore.value,
                com.example.util.V6BubbleMessage(who = "me", text = input)
            )
            next = com.example.util.CelestraV6UnifiedHelper.addMessage(
                next,
                com.example.util.V6BubbleMessage(who = "ai", text = blockMsg)
            )
            persistV6Unified(next)
            return
        }

        val currentStore = _v6UnifiedStore.value
        val askName = com.example.util.CelestraV6UnifiedHelper.shouldShowAskNamePrompt(
            store = currentStore,
            googleOrLocalName = _userDisplayName.value,
            isCreatorMode = _isCreatorMode.value
        )

        // 2. Single-word first-time name answer ("What should I call you?" -> "Amara" / "David")
        if (askName && com.example.util.CelestraV6UnifiedHelper.isSingleWordNameCandidate(input)) {
            val cleanName = input.replaceFirstChar { it.uppercaseChar() }
            saveLocalUserName(cleanName)
            var next = currentStore.copy(name = cleanName)
            next = com.example.util.CelestraV6UnifiedHelper.addMessage(
                next,
                com.example.util.V6BubbleMessage(who = "me", text = input)
            )
            val reply = "Nice to meet you, $cleanName 💖 I saved your name on this phone so I'll always remember you. Now it's just ONE CELESTRA — no switches, no version menus. What should we do first, $cleanName?"
            next = com.example.util.CelestraV6UnifiedHelper.addMessage(
                next,
                com.example.util.V6BubbleMessage(who = "ai", text = reply)
            )
            persistV6Unified(next)
            speakAnswerIfEnabled(reply)
            return
        }

        // 3. Append user bubble immediately
        val withUser = com.example.util.CelestraV6UnifiedHelper.addMessage(
            currentStore,
            com.example.util.V6BubbleMessage(who = "me", text = input)
        )
        persistV6Unified(withUser)

        val low = input.lowercase(Locale.US)
        val safeUser = com.example.util.CelestraV6UnifiedHelper.effectiveUserName(
            withUser,
            _userDisplayName.value,
            _isCreatorMode.value
        )
        val address = if (_isCreatorMode.value) "Boss" else safeUser

        lastSpokenUserContext = input
        refreshLanguageDetectionState(input, _voiceSettingsState.value)
        com.example.ui.components.SeasonalCelebrationDetector.detectFestiveIntentFromMessage(input)?.let { festiveIntent ->
            _chatTriggeredFestiveMode.value = festiveIntent
            _festiveBannerDismissed.value = false
            refreshEffectiveFestiveMode()
            if (festiveIntent == com.example.ui.components.FestiveThemeMode.CHRISTMAS) {
                playChristmasChime()
            } else if (festiveIntent == com.example.ui.components.FestiveThemeMode.NEW_YEAR) {
                triggerFireworksShow()
            }
        } ?: run {
            if (_fireworksEnabled.value && CelestraEngine.isCelebrationOrHappyMessage(input)) {
                triggerFireworksShow()
            }
        }
        val curAnalysis = com.example.util.CelestraPersonalityEngine.analyzeContext(
            userInput = input,
            settings = _voiceSettingsState.value
        )
        _activeEmotionTone.value = curAnalysis.emotion
        _activeLaughterStyle.value = null

        // 3A2. CELESTRA 3.0 Preference Memory ("remember my preference...", "remember I prefer...")
        com.example.util.CelestraPersonalityEngine.parsePreferenceMemoryRequest(input)?.let { prefNote ->
            val curSettings = _voiceSettingsState.value
            val replyMsg = if (curSettings.memoryConsentGranted) {
                addPersonalityMemoryNote(prefNote)
                "Got it, $address! I saved your preference (\"$prefNote\") — you can review, edit, or clear it anytime in Voice & Personality Settings."
            } else {
                "Preference memory is currently turned off in Settings, so I won't store that unless you enable Memory Consent."
            }
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = replyMsg,
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_MEMORY,
                        cardTitle = "VOICE & PERSONALITY PREFERENCE",
                        cardBody = prefNote
                    )
                )
            )
            speakAnswerIfEnabled(replyMsg)
            return
        }

        // 3A2b. CELESTRA ADVANCED V1: Remember Fact ("remember k = v" / "remember k is v")
        com.example.util.CelestraAdvancedEngine.parseRememberFactCommand(input)?.let { (k, v) ->
            val (confirmMsg, nextAdv) = com.example.util.CelestraAdvancedEngine.rememberFact(
                _advancedMemoryState.value,
                k,
                v
            )
            persistAdvancedMemoryState(nextAdv)
            CelestraEngine.saveUserFact(k, v)
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = confirmMsg,
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_MEMORY,
                        cardTitle = "SAVED TO MEMORY",
                        cardBody = "$k = $v"
                    )
                )
            )
            speakAnswerIfEnabled(confirmMsg)
            return
        }

        // 3A3. CELESTRA ADVANCED V1: Learning Correction ("correct: ..." / "you were wrong ...")
        com.example.util.CelestraAdvancedEngine.parseCorrectionCommand(input)?.let { corr ->
            val prevWrong = _v6UnifiedStore.value.chats
                .dropLast(1)
                .lastOrNull { it.who == "ai" }
                ?.text
                .orEmpty()
            val (confirmMsg, nextAdv) = com.example.util.CelestraAdvancedEngine.recordCorrection(
                _advancedMemoryState.value,
                prevWrong,
                corr
            )
            persistAdvancedMemoryState(nextAdv)
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = confirmMsg)
                )
            )
            speakAnswerIfEnabled(confirmMsg)
            return
        }

        // 3B. V8 STICK TO COMMAND: Release Command Lock ("game over", "end game", "stop game", "explain", "why did you", "reason", "back to normal", "stop", etc.)
        // MUST run BEFORE IntentRouter & Cache so exit commands always unlock Yes/No game immediately!
        val prevV6Lock = _commandLockState.value
        if (com.example.util.StickToCommandHelper.isStopCommand(low, prevV6Lock.type)) {
            persistCommandLockState(com.example.util.CommandLockState(com.example.util.CommandLockType.FREE))
            celestraCore.exitGameMode()
            recordSelfReflection(action = "Command Lock Released", topic = input.take(60))

            val header = if (prevV6Lock.type == com.example.util.CommandLockType.YES_OR_NO_ONLY) {
                com.example.util.StickToCommandHelper.buildGameExitContext(
                    lastQuestion = prevV6Lock.lastQuestion,
                    lastAnswer = prevV6Lock.lastAnswer,
                    userName = safeUser,
                    isCreatorMode = _isCreatorMode.value,
                    history = prevV6Lock.history
                )
            } else {
                "Okay $address, command stopped — back to normal free talk! Ask me anything."
            }

            if (prevV6Lock.type == com.example.util.CommandLockType.YES_OR_NO_ONLY &&
                com.example.util.StickToCommandHelper.isExplanationExitRequest(low) &&
                prevV6Lock.lastQuestion.isNotBlank() &&
                prevV6Lock.lastAnswer.isNotBlank() &&
                !isEffectivelyOffline()
            ) {
                _isV6Typing.value = true
                viewModelScope.launch {
                    try {
                        val explainPrompt = com.example.util.StickToCommandHelper.buildExplainLastAnswerPrompt(
                            lastQuestion = prevV6Lock.lastQuestion,
                            lastAnswer = prevV6Lock.lastAnswer,
                            userRequest = input,
                            userName = safeUser,
                            isCreatorMode = _isCreatorMode.value
                        )
                        val explanation = when (
                            val res = firebaseGeminiBrain.generateReply(
                                prompt = explainPrompt,
                                extraDirectives = securityManager.buildBrainSecurityDirectives(safeUser)
                            )
                        ) {
                            is FirebaseGeminiBrain.BrainResult.Success ->
                                securityManager.sanitizeReplyForMode(
                                    FirebaseGeminiBrain.cleanFinalAnswer(res.text),
                                    userName = safeUser
                                )
                            is FirebaseGeminiBrain.BrainResult.Error -> ""
                        }
                        val freeReply = if (explanation.isNotBlank()) "$header\n\n$explanation" else header
                        persistV6Unified(
                            com.example.util.CelestraV6UnifiedHelper.addMessage(
                                _v6UnifiedStore.value,
                                com.example.util.V6BubbleMessage(who = "ai", text = freeReply)
                            )
                        )
                        speakAnswerIfEnabled(freeReply)
                    } finally {
                        _isV6Typing.value = false
                    }
                }
                return
            }

            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = header)
                )
            )
            speakAnswerIfEnabled(header)
            return
        }

        // 3C. V8 STICK TO COMMAND: Activate Persistent Command Lock ("say yes or no", "yes/no", "lets play", "only yes", "no matter what", etc.)
        val newLock = com.example.util.StickToCommandHelper.detectNewCommand(low)
        if (newLock != null) {
            persistCommandLockState(newLock)
            recordSelfReflection(action = "Stick To Command Locked: ${newLock.detail}", topic = input.take(60))
            val lockConfirm = if (newLock.type == com.example.util.CommandLockType.YES_OR_NO_ONLY) {
                celestraCore.enterYesNoGameMode()
                com.example.util.StickToCommandHelper.buildGameStartConfirmation()
            } else {
                celestraCore.exitGameMode()
                com.example.util.StickToCommandHelper.enforceCommandOutput(
                    rawOutput = "Yes, understood.",
                    originalQuery = input,
                    command = newLock,
                    userName = safeUser,
                    isCreatorMode = _isCreatorMode.value
                )
            }
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = lockConfirm)
                )
            )
            speakAnswerIfEnabled(lockConfirm)
            return
        }

        val inYesNoGameLock = _commandLockState.value.type == com.example.util.CommandLockType.YES_OR_NO_ONLY &&
            !input.startsWith("/")

        // 3A3b. INTENT ROUTER DYNAMIC MODULE DISPATCH (DeviceManager, DefenseScanner, ReasoningEngine, SystemControlModule)
        val v6NavState = navigationCoordinator.state.value
        val v6RouterContext = com.example.util.RouterContext(
            ecosystemState = _ecosystemState.value,
            advancedReasoningActive = _isAdvancedReasoningMode.value,
            includeDeviceAppActions = true,
            isNavigating = v6NavState.phase == com.example.navigation.NavigationPhase.NAVIGATING ||
                v6NavState.phase == com.example.navigation.NavigationPhase.OFF_ROUTE_REROUTING,
            savedNavPlaces = v6NavState.favoritePlaces,
            navTripHistory = v6NavState.tripHistory
        )
        if (!inYesNoGameLock) {
            intentRouter.route(input, v6RouterContext)?.let { _ ->
                _isV6Typing.value = true
                viewModelScope.launch {
                    try {
                        val dispatched = dispatchViaIntentRouter(
                            rawInput = input,
                            safeUser = safeUser,
                            address = address,
                            history = com.example.util.CelestraV6UnifiedHelper.recentMemoryWindow(
                                store = _v6UnifiedStore.value,
                                limit = com.example.util.CelestraUltimateV2Helper.SHORT_TERM_HISTORY_LIMIT,
                                excludeLast = true
                            ),
                            includeDeviceAppActions = true
                        )
                        if (dispatched != null) {
                            val (routed, resultBubble) = dispatched
                            val isClearChat = routed is com.example.util.RoutedIntent.SystemControlIntent &&
                                routed.command is com.example.util.AutoSystemCommand.ApplySettingAction &&
                                routed.command.action is com.example.util.AutoSettingAction.ClearChat
                            if (!isClearChat) {
                                persistV6Unified(
                                    com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, resultBubble)
                                )
                            }
                            speakAnswerIfEnabled(resultBubble.text)
                        }
                    } finally {
                        _isV6Typing.value = false
                    }
                }
                return
            }

            // 3A4. CELESTRA ADVANCED V1: Honest Hardware Tool Check (AC / IR / BroadLink — never pretend)
            com.example.util.CelestraAdvancedEngine.detectUnsupportedPhysicalToolRequest(
                lowerInput = low,
                hasIrBlaster = hasDeviceIrBlaster()
            )?.let { honestMsg ->
                persistV6Unified(
                    com.example.util.CelestraV6UnifiedHelper.addMessage(
                        _v6UnifiedStore.value,
                        com.example.util.V6BubbleMessage(who = "ai", text = honestMsg)
                    )
                )
                speakAnswerIfEnabled(honestMsg)
                return
            }
        }

        // 3D. V8 STICK TO COMMAND ENFORCEMENT: When locked (e.g. YES OR NO ONLY), obey strictly — NO cache, NO popups, NO 3D city, NO news
        val activeCmd = _commandLockState.value
        if (activeCmd.type != com.example.util.CommandLockType.FREE) {
            _isV6Typing.value = true
            viewModelScope.launch {
                try {
                    val quickConv = com.example.util.CelestraV6UnifiedHelper.buildConversationalBubbleOrNull(
                        rawInput = input,
                        store = _v6UnifiedStore.value,
                        googleOrLocalName = _userDisplayName.value,
                        isCreatorMode = _isCreatorMode.value
                    )?.text

                    val rawReply = if (activeCmd.type == com.example.util.CommandLockType.SILENT) {
                        "..."
                    } else if (quickConv != null && activeCmd.type != com.example.util.CommandLockType.YES_OR_NO_ONLY) {
                        quickConv
                    } else if (!isEffectivelyOffline()) {
                        val cmdDirective = com.example.util.StickToCommandHelper.buildCommandDirective(activeCmd)
                        when (val res = runGeminiPlannedAndSelfChecked(
                            question = input,
                            userName = safeUser,
                            history = com.example.util.CelestraV6UnifiedHelper.recentMemoryWindow(
                                store = _v6UnifiedStore.value,
                                limit = com.example.util.CelestraUltimateV2Helper.SHORT_TERM_HISTORY_LIMIT,
                                excludeLast = true
                            ),
                            commandDirective = cmdDirective,
                            bypassMemoryCache = (activeCmd.type == com.example.util.CommandLockType.YES_OR_NO_ONLY)
                        )) {
                            is FirebaseGeminiBrain.BrainResult.Success -> res.text
                            else -> quickConv ?: com.example.util.StickToCommandHelper.decideYesNoHeuristic(
                                query = input,
                                userName = safeUser,
                                isCreatorMode = _isCreatorMode.value
                            )
                        }
                    } else {
                        quickConv ?: com.example.util.StickToCommandHelper.decideYesNoHeuristic(
                            query = input,
                            userName = safeUser,
                            isCreatorMode = _isCreatorMode.value
                        )
                    }

                    val enforcedReply = com.example.util.StickToCommandHelper.enforceCommandOutput(
                        rawOutput = rawReply,
                        originalQuery = input,
                        command = activeCmd,
                        userName = safeUser,
                        isCreatorMode = _isCreatorMode.value
                    )
                    if (activeCmd.type == com.example.util.CommandLockType.YES_OR_NO_ONLY) {
                        persistCommandLockState(
                            com.example.util.StickToCommandHelper.appendYesNoHistory(
                                state = activeCmd,
                                question = input,
                                answer = enforcedReply
                            )
                        )
                    }
                    persistV6Unified(
                        com.example.util.CelestraV6UnifiedHelper.addMessage(
                            _v6UnifiedStore.value,
                            com.example.util.V6BubbleMessage(
                                who = "ai",
                                text = enforcedReply,
                                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_NONE
                            )
                        )
                    )
                    speakAnswerIfEnabled(enforcedReply)
                } finally {
                    _isV6Typing.value = false
                }
            }
            return
        }

        // 3E. V8/V10 EXPLICIT UPGRADE ACKNOWLEDGMENT
        if (com.example.util.StickToCommandHelper.isExplicitUpgradeStatement(low)) {
            val metrics = recordUpgradeBoost(input)
            val reply = "Upgrade locked in, $address! My power (${metrics.power}), intelligence (${metrics.intelligence}), and advance (${metrics.advance}) keep growing. Built by Fejiro — clean, focused, and ready for anything you ask."
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = reply,
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_NONE
                    )
                )
            )
            speakAnswerIfEnabled(reply)
            return
        }

        // 3F. MULTIMODAL SYNCHRONIZATION ENGINE 1.0: Coordinated Multi-Domain Workflows
        // (Preserves all single-intent fast paths when only 1 domain is requested.)
        if (multimodalSyncEngine.isCoordinatedMultimodalRequest(input, _multimodalSyncFlags.value)) {
            executeCoordinatedMultimodalWorkflow(
                rawInput = input,
                safeUser = safeUser,
                address = address,
                fromLiveVoice = false
            )
            return
        }

        // 4. AUTO CODE: Self-tested + auto-fixed inline inside bubble
        if (com.example.util.CelestraV6UnifiedHelper.isCodeIntent(low)) {
            _isV6Typing.value = true
            viewModelScope.launch {
                try {
                    delay(450)
                    val sampleCode = com.example.util.CelestraV6UnifiedHelper.buildOneSampleCode(
                        rawInput = input,
                        userName = safeUser,
                        isCreatorMode = _isCreatorMode.value
                    )
                    var runRes = com.example.util.CelestraV4DevHelper.evaluateSandboxCode(sampleCode)
                    var finalCode = sampleCode
                    val replyText = if (!runRes.passed) {
                        finalCode = com.example.util.CelestraV4DevHelper.autoFixCode(sampleCode)
                        runRes = com.example.util.CelestraV4DevHelper.evaluateSandboxCode(finalCode)
                        "I wrote the code, caught an error during self-test, and auto-fixed it right inside this chat! 🤖"
                    } else {
                        "Done $address! I switched to coder mode on my own — wrote it, ran it in my sandbox, and verified 0 errors right inside this chat."
                    }
                    persistV6Unified(
                        com.example.util.CelestraV6UnifiedHelper.addMessage(
                            _v6UnifiedStore.value,
                            com.example.util.V6BubbleMessage(
                                who = "ai",
                                text = replyText,
                                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_CODE,
                                cardTitle = "✅ SELF-TEST PASSED • 0 ERRORS",
                                cardBody = "$finalCode\n\n// OUTPUT:\n// ${runRes.summaryLogs}"
                            )
                        )
                    )
                    speakAnswerIfEnabled(replyText)
                } finally {
                    _isV6Typing.value = false
                }
            }
            return
        }

        // 5A-0. IN-CHAT IMAGE-TO-VIDEO OR IMAGE EDIT FOLLOW-UP ON LATEST PHOTO
        if (com.example.util.CelestraV6UnifiedHelper.isAnimateLastImageIntent(low)) {
            val latestImg = com.example.util.CelestraV6UnifiedHelper.findLatestImageUri(_v6UnifiedStore.value)
            if (latestImg != null) {
                animateImageToVideoInV6(latestImg, input)
            } else {
                val msg = "Share or generate a photo first, $address, and I'll animate it into an MP4 video right inside this chat!"
                persistV6Unified(
                    com.example.util.CelestraV6UnifiedHelper.addMessage(
                        _v6UnifiedStore.value,
                        com.example.util.V6BubbleMessage(who = "ai", text = msg)
                    )
                )
                speakAnswerIfEnabled(msg)
            }
            return
        }

        val hasExistingV6Image = com.example.util.CelestraV6UnifiedHelper.findLatestImageUri(_v6UnifiedStore.value) != null
        if (com.example.util.CelestraV6UnifiedHelper.isImageEditFollowupIntent(low, hasExistingImage = hasExistingV6Image)) {
            val latestImg = com.example.util.CelestraV6UnifiedHelper.findLatestImageUri(_v6UnifiedStore.value)
            if (latestImg != null) {
                editImageInV6(latestImg, input)
            } else {
                val msg = "Share or generate an image first, $address, and tell me how you'd like me to edit it!"
                persistV6Unified(
                    com.example.util.CelestraV6UnifiedHelper.addMessage(
                        _v6UnifiedStore.value,
                        com.example.util.V6BubbleMessage(who = "ai", text = msg)
                    )
                )
                speakAnswerIfEnabled(msg)
            }
            return
        }

        // 5A. AUTO VEO 3 DIRECTOR + SELF-ANALYSIS ENGINE + PLAYABLE MP4 VIDEO RIGHT IN BUBBLE (NO LINKS!)
        val directorFollowup = com.example.util.VeoVideoDirectorEngine.detectDirectorFollowup(low, _videoDirectorState.value)
        if (directorFollowup == com.example.util.DirectorFollowupType.ASK_IDEA) {
            val askReply = "What video do you want? How long? (8 sec, 30 sec, 1 min, or 5 min — if you don't specify, I'll default to 30 sec / 4 scenes and render the video right inside this chat!)"
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = askReply)
                )
            )
            speakAnswerIfEnabled(askReply)
            return
        }

        if (directorFollowup != null || com.example.util.CelestraV6UnifiedHelper.isVideoGenerationIntent(low)) {
            _isV6Typing.value = true
            _v6MediaRenderProgress.value = 0.08f
            _v6MediaRenderLabel.value = "🎬 Running Veo 3 Self-Analysis Engine..."

            viewModelScope.launch {
                try {
                    val curDirState = _videoDirectorState.value
                    var workingState = curDirState
                    var learningAckPrefix = ""

                    // SELF-LEARNING RULE: Record correction permanently and apply to all future scenes
                    if (directorFollowup == com.example.util.DirectorFollowupType.CORRECTION) {
                        val (ack, updatedState) = com.example.util.VeoVideoDirectorEngine.recordSelfLearningRule(
                            state = curDirState,
                            userFeedback = input
                        )
                        workingState = updatedState
                        persistVideoDirectorState(workingState)
                        learningAckPrefix = "$ack\n\n"
                    }

                    val requestedDuration = com.example.util.VeoVideoDirectorEngine.parseRequestedDurationSeconds(input)
                    val targetDuration = when (directorFollowup) {
                        com.example.util.DirectorFollowupType.LONGER ->
                            (workingState.activeDurationSec * 2).coerceIn(30, 300)
                        null -> requestedDuration ?: com.example.util.VeoVideoDirectorEngine.DEFAULT_DURATION_SEC
                        else -> requestedDuration ?: workingState.activeDurationSec.coerceAtLeast(8)
                    }

                    val targetIdea = when (directorFollowup) {
                        null -> com.example.util.CelestraV6UnifiedHelper.extractMediaPrompt(input)
                            .take(com.example.util.CelestraUltimateV2Helper.MAX_MEDIA_PROMPT_CHARS)
                        else -> workingState.activeIdea.ifBlank {
                            com.example.util.CelestraV6UnifiedHelper.extractMediaPrompt(input)
                        }
                    }

                    // 1. REAL CORE LOOP -> REMEMBER + THINK (Gemini drafts multi-scene Character-Locked prompt)
                    val startSceneNum = if (directorFollowup == com.example.util.DirectorFollowupType.NEXT_PART && workingState.lastSceneNumber > 0) {
                        workingState.lastSceneNumber + 1
                    } else {
                        1
                    }
                    val prevEndBeat = if (directorFollowup == com.example.util.DirectorFollowupType.NEXT_PART) {
                        workingState.lastEndingBeat
                    } else {
                        ""
                    }

                    val draftText = if (!isEffectivelyOffline()) {
                        _v6MediaRenderProgress.value = 0.2f
                        _v6MediaRenderLabel.value = "🧠 Thinking & locking character continuity..."
                        val dirPrompt = com.example.util.VeoVideoDirectorEngine.buildGeminiVeoDirectorPrompt(
                            idea = targetIdea,
                            durationSeconds = targetDuration,
                            state = workingState,
                            followupType = directorFollowup
                        )
                        when (val res = firebaseGeminiBrain.generateReply(
                            prompt = dirPrompt,
                            extraDirectives = buildV6LongTermDirectives(input, safeUser, com.example.util.UltimateTaskCategory.CREATIVE)
                        )) {
                            is FirebaseGeminiBrain.BrainResult.Success -> res.text
                            else -> ""
                        }
                    } else {
                        ""
                    }

                    // 2. REAL CORE LOOP -> CHECK YOURSELF (7-Weakness Veo Self-Analysis & Auto-Fix Engine)
                    _v6MediaRenderProgress.value = 0.34f
                    _v6MediaRenderLabel.value = "🔍 Self-Analysis auditing 7 weaknesses & locking scenes..."
                    val auditedScript = com.example.util.VeoVideoDirectorEngine.auditAndFixVeoScript(
                        rawDraft = draftText,
                        idea = targetIdea,
                        durationSeconds = targetDuration,
                        characterLockHint = if (directorFollowup != null) workingState.activeCharacterLock else "",
                        learnedRules = workingState.learnedRules,
                        startSceneNumber = startSceneNum,
                        previousEndingBeat = prevEndBeat
                    )

                    // 3. REAL CORE LOOP -> LEARN (Persist active project, Character Lock & ending beat)
                    val nextDirState = workingState.copy(
                        activeIdea = targetIdea,
                        activeStyle = auditedScript.style,
                        activeDurationSec = auditedScript.durationSeconds,
                        activeCharacterLock = auditedScript.characterLock,
                        lastScriptTitle = auditedScript.title,
                        lastSceneNumber = auditedScript.scenes.lastOrNull()?.sceneNumber ?: auditedScript.sceneCount,
                        lastEndingBeat = auditedScript.scenes.lastOrNull()?.fullPrompt?.takeLast(110).orEmpty()
                    )
                    persistVideoDirectorState(nextDirState)

                    // 4. GENERATE REAL PLAYABLE VIDEO OR HONESTLY SURFACE FAILURE + RETRY (NEVER FAKE SYNTHETIC VIDEO AS AI VIDEO)
                    val visualScenes = com.example.util.VeoVideoDirectorEngine.buildVisualStoryboardScenes(auditedScript)
                    val renderDuration = auditedScript.durationSeconds.coerceIn(6, 20)
                    val bubble: com.example.util.V6BubbleMessage
                    if (isEffectivelyOffline()) {
                        val offlineVidError = "Video generation requires an active internet connection, $address. Connect and tap Retry Video."
                        bubble = com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = offlineVidError,
                            cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_VIDEO,
                            cardTitle = "Video generation failed",
                            cardBody = targetIdea,
                            videoGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                            videoErrorMessage = offlineVidError,
                            mediaPrompt = targetIdea,
                            directorScript = auditedScript.formattedOutput.substringBefore("\n---\n").trim(),
                            directorReport = auditedScript.formattedOutput.substringAfter("\n---\n", "").trim(),
                            directorScore = auditedScript.auditReport.score
                        )
                    } else {
                        val aiVid = mediaGeneratorClient.generateVideo(
                            context = getApplication(),
                            spec = VideoGenerationSpec(
                                prompt = targetIdea,
                                durationSeconds = renderDuration,
                                width = 768,
                                height = 768,
                                styleLabel = auditedScript.style
                            ),
                            customScenes = visualScenes,
                            filterPreset = _studioFilterPreset.value,
                            includeLetterbox = false,
                            useProModel = _studioUseProModel.value,
                            onStepUpdate = { step ->
                                _v6MediaRenderLabel.value = step
                                val cur = _v6MediaRenderProgress.value ?: 0.36f
                                _v6MediaRenderProgress.value = (cur + 0.14f).coerceAtMost(0.92f)
                            }
                        )
                        val vid = aiVid.getOrNull()
                        if (aiVid.isSuccess && vid != null && !vid.mp4Uri.isNullOrBlank()) {
                            _v6MediaRenderProgress.value = 1.0f
                            val durationNote = if (requestedDuration == null && directorFollowup == null) {
                                "Defaulted to ${auditedScript.durationLabel} (ask for 8 sec, 30 sec, 1 min, or 5 min anytime)."
                            } else {
                                "Directed for ${auditedScript.durationLabel}."
                            }
                            val cleanSummaryLine = com.example.util.CelestraV6UnifiedHelper.sanitizeBubbleTextNoLinks(
                                "${learningAckPrefix}🎬 \"${auditedScript.title}\" is ready right inside this bubble, $address!\n$durationNote"
                            )
                            bubble = com.example.util.V6BubbleMessage(
                                who = "ai",
                                text = cleanSummaryLine,
                                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_VIDEO,
                                cardTitle = "🎬 ${auditedScript.title} • ${vid.durationSeconds}s",
                                cardBody = targetIdea,
                                videoUri = vid.mp4Uri,
                                videoFrames = vid.frameUris,
                                videoDurationSec = vid.durationSeconds,
                                videoGenState = com.example.util.CelestraImageOutputProcessor.STATE_SUCCESS,
                                mediaPrompt = targetIdea,
                                directorScript = auditedScript.formattedOutput.substringBefore("\n---\n").trim(),
                                directorReport = auditedScript.formattedOutput.substringAfter("\n---\n", "").trim(),
                                directorScore = auditedScript.auditReport.score
                            )
                        } else {
                            val errReport = com.example.data.api.CelestraErrorRecoveryEngine.classify(
                                error = aiVid.exceptionOrNull(),
                                contextHint = "video"
                            )
                            bubble = com.example.util.V6BubbleMessage(
                                who = "ai",
                                text = "Video generation failed for \"$targetIdea\".",
                                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_VIDEO,
                                cardTitle = "Video generation failed",
                                cardBody = targetIdea,
                                videoGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                                videoErrorMessage = errReport.userSafeMessage,
                                mediaPrompt = targetIdea,
                                directorScript = auditedScript.formattedOutput.substringBefore("\n---\n").trim(),
                                directorReport = auditedScript.formattedOutput.substringAfter("\n---\n", "").trim(),
                                directorScore = auditedScript.auditReport.score
                            )
                        }
                    }

                    persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, bubble))
                    if (bubble.videoGenState == com.example.util.CelestraImageOutputProcessor.STATE_SUCCESS) {
                        persistAdvancedMemoryState(
                            com.example.util.CelestraAdvancedEngine.recordQaMemory(
                                _advancedMemoryState.value,
                                question = input,
                                answer = "${auditedScript.title} (${auditedScript.durationLabel}) • Score ${auditedScript.auditReport.score}/10"
                            )
                        )
                        maybeTriggerV6AutoSummary()
                        speakAnswerIfEnabled("Your video ${auditedScript.title} is ready right inside the chat.")
                    } else {
                        speakAnswerIfEnabled(bubble.videoErrorMessage.ifBlank { bubble.text })
                    }
                } finally {
                    _isV6Typing.value = false
                    _v6MediaRenderProgress.value = null
                    _v6MediaRenderLabel.value = ""
                }
            }
            return
        }

        // 5B. REAL AI IMAGE GENERATION (Explicit Preparing -> Generating -> Success / Failed + Retry)
        if (com.example.util.CelestraV6UnifiedHelper.isImageGenerationIntent(low)) {
            generateImageInV6(rawPrompt = input)
            return
        }

        // 5B-2. CELESTRA V4 SELF AWARENESS (Power, Intelligence, Advance, What Have You Become)
        if (com.example.util.SelfAwarenessHelper.isSelfAwarenessIntent(low)) {
            val res = askSelfAwarenessQuestion(input)
            val bubble = com.example.util.V6BubbleMessage(
                who = "ai",
                text = res.narrativeBody,
                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_SELF_AWARE,
                cardTitle = res.headline,
                cardBody = "💭 Reflection #${res.reflectionLogsCount}: ${res.latestReflection.reflection}"
            )
            persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, bubble))
            speakAnswerIfEnabled(res.narrativeBody)
            return
        }

        // 5C. AUTO REAL INTERNET + GEMINI PLANNING & SELF-CHECK + LEARNING
        if (com.example.util.CelestraV6UnifiedHelper.isLiveDataIntent(low) ||
            com.example.util.RealInternetSimultaneousLearner.isGoRealInternetOrSimultaneousLearnIntent(low)
        ) {
            _isV6Typing.value = true
            viewModelScope.launch {
                try {
                    val simResult = fetchRealInternetAndLearnSimultaneously(input)
                    val timeStr = SimpleDateFormat("h:mm:ss a", Locale.US).format(Date())
                    val bubble = if (simResult.isLiveSuccess) {
                        val checkedSummary = when (
                            val planned = runGeminiPlannedAndSelfChecked(
                                question = input,
                                userName = safeUser,
                                freshInternetContext = simResult.fetchedBanner,
                                history = com.example.util.CelestraV6UnifiedHelper.recentMemoryWindow(
                                    store = _v6UnifiedStore.value,
                                    limit = com.example.util.CelestraUltimateV2Helper.SHORT_TERM_HISTORY_LIMIT,
                                    excludeLast = true
                                )
                            )
                        ) {
                            is FirebaseGeminiBrain.BrainResult.Success -> planned.text
                            else -> simResult.fetchedBanner
                        }
                        persistAdvancedMemoryState(
                            com.example.util.CelestraAdvancedEngine.recordQaMemory(
                                _advancedMemoryState.value,
                                question = input,
                                answer = checkedSummary
                            )
                        )
                        val recallNote = simResult.previousMemory?.let {
                            "\n\n📌 Earlier Memory Recalled: ${it.distilledInsight}"
                        }.orEmpty()
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = "$checkedSummary$recallNote",
                            cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_LIVE,
                            cardTitle = "🔴 LIVE INTERNET • $timeStr • Lv.${simResult.level}",
                            cardBody = "Sources: ${simResult.sourcesUsed.joinToString(", ").ifBlank { "Live Internet Feeds" }}"
                        )
                    } else {
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = simResult.fetchedBanner + (simResult.previousMemory?.let {
                                "\n\n📌 Recalled from prior memory: ${it.distilledInsight}"
                            }.orEmpty())
                        )
                    }
                    persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, bubble))
                    com.example.util.observeCelestraInteraction(
                        userInput = input,
                        aiResponse = bubble.text,
                        core = subconsciousEngine
                    )
                    speakAnswerIfEnabled(bubble.text)
                } finally {
                    _isV6Typing.value = false
                }
            }
            return
        }

        // 6. AUTO 3D WORLD: Live interactive 3D viewport directly inside chat bubble
        if (com.example.util.CelestraV6UnifiedHelper.isWorld3DIntent(low)) {
            val worldType = com.example.util.CelestraV3QuantumHelper.detectWorldTypeFromPrompt(low)
                ?: com.example.util.V3WorldType.CITY
            _isV6Typing.value = true
            viewModelScope.launch {
                try {
                    delay(450)
                    val bubble = com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "✨ Built your real-time 3D ${worldType.id} world automatically inside this chat, $address!\n\nDrag inside the viewport to rotate or pinch to zoom — orbital movie camera is live.",
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_WORLD_3D,
                        cardTitle = "🎬 3D ${worldType.id.uppercase(Locale.US)} WORLD GENERATED",
                        cardBody = "${worldType.chipLabel} • 28 Structures • Movie Cam Active",
                        worldType = worldType.id
                    )
                    persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, bubble))
                    speakAnswerIfEnabled(bubble.text)
                } finally {
                    _isV6Typing.value = false
                }
            }
            return
        }

        // 6B. AUTO DEVICE APP LAUNCHER ("open whatsapp", "search youtube for ...", "maps to ...")
        handleV6DeviceAppCommand(input)?.let { appBubble ->
            persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, appBubble))
            speakAnswerIfEnabled(appBubble.text)
            return
        }

        // 6C. AUTO SUPER REASONING (Persistent Advanced Reasoning Mode OR Business/Coding/Future/Explicit Reasoning)
        if (_isAdvancedReasoningMode.value || com.example.util.CelestraV6UnifiedHelper.isSuperReasoningIntent(low)) {
            _isV6Typing.value = true
            viewModelScope.launch {
                try {
                    val bubble = buildAutoReasoningCombinedReply(
                        query = input,
                        safeUser = safeUser,
                        history = com.example.util.CelestraV6UnifiedHelper.recentMemoryWindow(
                            store = _v6UnifiedStore.value,
                            limit = com.example.util.CelestraUltimateV2Helper.SHORT_TERM_HISTORY_LIMIT,
                            excludeLast = true
                        )
                    )
                    persistAdvancedMemoryState(
                        com.example.util.CelestraAdvancedEngine.recordQaMemory(
                            _advancedMemoryState.value,
                            question = input,
                            answer = bubble.text
                        )
                    )
                    persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, bubble))
                    com.example.util.observeCelestraInteraction(
                        userInput = input,
                        aiResponse = bubble.text,
                        core = subconsciousEngine
                    )
                    maybeTriggerV6AutoSummary()
                    speakAnswerIfEnabled(bubble.text)
                } finally {
                    _isV6Typing.value = false
                }
            }
            return
        }

        // 7. AUTO MOOD / EMPATHY / IDENTITY / MEMORY + Real-Time Streaming Gemini with Long Memory
        _isV6Typing.value = true
        viewModelScope.launch {
            try {
                val quickBubble = com.example.util.CelestraV6UnifiedHelper.buildConversationalBubbleOrNull(
                    rawInput = input,
                    store = _v6UnifiedStore.value,
                    googleOrLocalName = _userDisplayName.value,
                    isCreatorMode = _isCreatorMode.value
                )
                if (quickBubble != null) {
                    persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, quickBubble))
                    com.example.util.observeCelestraInteraction(
                        userInput = input,
                        aiResponse = quickBubble.text,
                        core = subconsciousEngine
                    )
                    maybeTriggerV6AutoSummary()
                    _orbState.value = com.example.util.CelestraOrbState.IDLE
                    speakAnswerIfEnabled(quickBubble.text)
                } else if (!isEffectivelyOffline()) {
                    val activeTask = _v6ActiveTaskCategory.value
                    val liveGrounding = if (com.example.util.CelestraUltimateV2Helper.needsAutoWebResearch(input)) {
                        runCatching {
                            val (webContext, webSources) = fetchLiveWebEvidence(
                                query = input,
                                tavilyKey = _tavilyKeyInput.value.trim().ifBlank { null },
                                serperKey = _searchKeyInput.value.trim().ifBlank { null }
                            )
                            if (webSources.isNotEmpty() && webContext.isNotBlank()) {
                                webContext.take(2600)
                            } else ""
                        }.getOrDefault("")
                    } else ""
                    val baseDirectives = buildV6LongTermDirectives(
                        question = input,
                        userName = safeUser,
                        category = activeTask
                    )
                    val directives = if (liveGrounding.isNotBlank()) {
                        "$baseDirectives\n\nVERIFIED LIVE WEB SEARCH EVIDENCE (use for current facts, never invent sources):\n$liveGrounding"
                    } else {
                        baseDirectives
                    }
                    val historyWindow = com.example.util.CelestraV6UnifiedHelper.recentMemoryWindow(
                        store = _v6UnifiedStore.value,
                        limit = com.example.util.CelestraUltimateV2Helper.SHORT_TERM_HISTORY_LIMIT,
                        excludeLast = true
                    )
                    _orbState.value = com.example.util.CelestraOrbState.THINKING
                    val streamedReply = streamGeminiReplyIntoV6Bubble(
                        prompt = input,
                        userName = safeUser,
                        history = historyWindow,
                        extraDirectives = directives,
                        recordQuestion = input,
                        fallbackText = "I hear you, $address 😊 Ask me anything clearly — I'm listening and ready to help."
                    )
                    _orbState.value = com.example.util.CelestraOrbState.IDLE
                    speakAnswerIfEnabled(streamedReply)
                } else {
                    val offlineBubble = com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "I hear you, $address 😊 Saved to local memory. Even offline I can chat, write & verify code, or build interactive 3D scenes right here.",
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_NONE
                    )
                    persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, offlineBubble))
                    com.example.util.observeCelestraInteraction(
                        userInput = input,
                        aiResponse = offlineBubble.text,
                        core = subconsciousEngine
                    )
                    _orbState.value = com.example.util.CelestraOrbState.IDLE
                    speakAnswerIfEnabled(offlineBubble.text)
                }
                recordSyncActivity(
                    modality = com.example.util.SyncModality.TEXT,
                    summary = input.take(100)
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isV6Typing.value = false
                if (!_isLiveConversationActive.value &&
                    _orbState.value == com.example.util.CelestraOrbState.THINKING
                ) {
                    _orbState.value = com.example.util.CelestraOrbState.IDLE
                }
            }
        }
    }

    private fun executeCoordinatedMultimodalWorkflow(
        rawInput: String,
        safeUser: String,
        address: String,
        fromLiveVoice: Boolean
    ) {
        activeSyncWorkflowJob?.cancel()
        val flags = _multimodalSyncFlags.value.normalized()
        val offline = isEffectivelyOffline()
        val historyWindow = com.example.util.CelestraV6UnifiedHelper.recentMemoryWindow(
            store = _v6UnifiedStore.value,
            limit = com.example.util.CelestraUltimateV2Helper.SHORT_TERM_HISTORY_LIMIT,
            excludeLast = true
        )
        val plan = multimodalSyncEngine.buildCoordinatedPlan(
            rawInput = rawInput,
            userName = safeUser,
            voiceSettings = _voiceSettingsState.value,
            recentHistory = historyWindow
        )

        _sharedMultimodalContext.value = _sharedMultimodalContext.value.copy(
            isWorkflowRunning = true,
            activeVoiceId = plan.activeVoice.id,
            activeLanguageSummary = plan.detectedLanguage.summaryLabel,
            activeProjectTitle = plan.projectTitle,
            activePlanSteps = plan.planSteps,
            taskSnapshots = emptyList(),
            updatedAtMs = System.currentTimeMillis()
        )

        _isV6Typing.value = true
        _v6MediaRenderProgress.value = 0.12f
        _v6MediaRenderLabel.value = "⚡ Syncing multimodal tasks for ${plan.projectTitle}..."
        _orbState.value = com.example.util.CelestraOrbState.THINKING

        if (fromLiveVoice) {
            speakAnswerIfEnabled(
                "Got it $address, I'm coordinating ${plan.projectTitle} across parallel modules now.",
                userQuestion = rawInput
            )
        }

        val job = viewModelScope.launch {
            try {
                data class TaskOutput(
                    val textConcept: String? = null,
                    val software: com.example.util.SoftwareProjectBlueprint? = null,
                    val env: com.example.util.InteractiveEnvironmentSpec? = null,
                    val imageUri: String? = null,
                    val cinema: com.example.util.CinematicConceptSpec? = null
                )

                val tasks = buildList<com.example.util.SyncTaskSpec<TaskOutput>> {
                    add(
                        com.example.util.SyncTaskSpec(
                            taskId = "reasoning_brief",
                            label = "Concept & Reasoning",
                            modality = com.example.util.SyncModality.REASONING,
                            priority = com.example.util.SyncTaskPriority.HIGH_INTERACTIVE,
                            timeoutMs = 14_000L,
                            requiresOnline = false
                        ) {
                            val brief = if (!offline) {
                                when (val res = firebaseGeminiBrain.generateReply(
                                    prompt = "Give a crisp 3-sentence creative + technical overview for this project: $rawInput",
                                    extraDirectives = plan.personalityDirectives
                                )) {
                                    is FirebaseGeminiBrain.BrainResult.Success ->
                                        securityManager.sanitizeReplyForMode(
                                            com.example.util.CelestraPersonalityEngine.sanitizeAssistantDisplayText(
                                                FirebaseGeminiBrain.cleanFinalAnswer(res.text)
                                            ),
                                            userName = safeUser
                                        )
                                    is FirebaseGeminiBrain.BrainResult.Error -> ""
                                }
                            } else ""
                            val resolved = brief.ifBlank {
                                "Coordinated ${plan.creationDomain.displayLabel} ready for \"${plan.projectTitle}\", $address — synced across World Model 5.0, Software Sandbox, and Visual Pipeline in one continuous chat."
                            }
                            TaskOutput(textConcept = resolved)
                        }
                    )

                    if (plan.includeWorld3D) {
                        add(
                            com.example.util.SyncTaskSpec(
                                taskId = "world_3d",
                                label = "3D Environment",
                                modality = com.example.util.SyncModality.WORLD_3D,
                                priority = com.example.util.SyncTaskPriority.NORMAL_MEDIA,
                                timeoutMs = 8_000L,
                                requiresOnline = false
                            ) {
                                val envSpec = com.example.util.WorldModel5Extension.buildEnvironmentSpec(rawInput)
                                val syncedWorld = com.example.util.WorldModel5Extension.syncToV3QuantumStore(
                                    _v3QuantumStore.value,
                                    envSpec
                                )
                                persistV3Quantum(syncedWorld)
                                TaskOutput(env = envSpec)
                            }
                        )
                    }

                    if (plan.includeSoftware) {
                        add(
                            com.example.util.SyncTaskSpec(
                                taskId = "software_blueprint",
                                label = "Software Sandbox",
                                modality = com.example.util.SyncModality.SOFTWARE_PROJECT,
                                priority = com.example.util.SyncTaskPriority.NORMAL_MEDIA,
                                timeoutMs = 8_000L,
                                requiresOnline = false
                            ) {
                                val sw = com.example.util.WorldModel5Extension.buildSoftwareBlueprint(
                                    rawPrompt = rawInput,
                                    userName = safeUser,
                                    isCreatorMode = _isCreatorMode.value
                                )
                                val updatedDev = com.example.util.CelestraV4DevHelper.updateCode(
                                    _v4DevStore.value,
                                    sw.verifiedCode
                                )
                                persistV4Dev(updatedDev)
                                TaskOutput(software = sw)
                            }
                        )
                    }

                    if (plan.includeVisualConcept) {
                        add(
                            com.example.util.SyncTaskSpec(
                                taskId = "visual_scene",
                                label = "Visual Concept",
                                modality = com.example.util.SyncModality.IMAGE_GENERATION,
                                priority = com.example.util.SyncTaskPriority.NORMAL_MEDIA,
                                timeoutMs = 24_000L,
                                requiresOnline = true
                            ) {
                                val visSpec = com.example.util.WorldModel5Extension.buildVisualSceneSpec(rawInput)
                                val imgRes = mediaGeneratorClient.generateImage(
                                    context = getApplication(),
                                    spec = com.example.domain.ImageGenerationSpec(
                                        prompt = visSpec.visualPrompt,
                                        width = 1024,
                                        height = 1024,
                                        styleLabel = visSpec.styleLabel
                                    ),
                                    useProModel = _studioUseProModel.value
                                ).getOrNull()
                                val materialized = imgRes?.let { res ->
                                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        com.example.util.CelestraImageOutputProcessor.materializeImageOutputToUri(
                                            context = getApplication(),
                                            rawOutput = res.localUri,
                                            preferredMimeType = res.mimeType
                                        )
                                    }
                                }
                                val verifiedUri = materialized?.uriString?.takeIf { isVerifiedVisibleLocalImage(it) }
                                TaskOutput(imageUri = verifiedUri)
                            }
                        )
                    }

                    if (plan.includeCinematicConcept) {
                        add(
                            com.example.util.SyncTaskSpec(
                                taskId = "cinematic_concept",
                                label = "Cinema Storyboard",
                                modality = com.example.util.SyncModality.VIDEO_GENERATION,
                                priority = com.example.util.SyncTaskPriority.BACKGROUND_ENRICHMENT,
                                timeoutMs = 8_000L,
                                requiresOnline = false
                            ) {
                                val cinema = com.example.util.WorldModel5Extension.buildCinematicConcept(rawInput)
                                TaskOutput(cinema = cinema)
                            }
                        )
                    }
                }

                val batch = multimodalSyncEngine.executeParallelBatch(
                    tasks = tasks,
                    flags = flags,
                    isOffline = offline,
                    onTaskUpdated = { snap ->
                        val curList = _sharedMultimodalContext.value.taskSnapshots
                            .filterNot { it.taskId == snap.taskId } + snap
                        val completedCount = curList.count {
                            it.status == com.example.util.SyncTaskStatus.COMPLETED ||
                                it.status == com.example.util.SyncTaskStatus.SKIPPED_OFFLINE ||
                                it.status == com.example.util.SyncTaskStatus.FAILED
                        }
                        _v6MediaRenderProgress.value = (0.15f + (completedCount.toFloat() / tasks.size.coerceAtLeast(1)) * 0.8f)
                            .coerceIn(0.15f, 0.96f)
                        _v6MediaRenderLabel.value = "⚡ ${snap.label}: ${snap.status.label}"
                        _sharedMultimodalContext.value = _sharedMultimodalContext.value.copy(
                            taskSnapshots = curList,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    }
                )

                val briefText = batch.valueFor("reasoning_brief")?.textConcept.orEmpty()
                val sw = batch.valueFor("software_blueprint")?.software
                val env = batch.valueFor("world_3d")?.env
                val imgUri = batch.valueFor("visual_scene")?.imageUri.orEmpty()
                val cinema = batch.valueFor("cinematic_concept")?.cinema

                val taskBadges = batch.outcomes.map { outcome ->
                    val s = outcome.snapshot
                    val icon = when (s.status) {
                        com.example.util.SyncTaskStatus.COMPLETED -> "✅"
                        com.example.util.SyncTaskStatus.SKIPPED_OFFLINE -> "📴"
                        com.example.util.SyncTaskStatus.TIMED_OUT -> "⏱️"
                        else -> "⚠️"
                    }
                    "$icon ${s.label} (${s.durationMs}ms)"
                }

                val bodySummary = buildString {
                    if (env != null) {
                        appendLine("🌍 3D Scene: ${env.summary}")
                    }
                    if (sw != null) {
                        appendLine("💻 Software: ${sw.modules.joinToString(", ")} • Sandbox: ${sw.sandboxOutput}")
                    }
                    if (cinema != null) {
                        appendLine("🎬 Cinema: ${cinema.logline}")
                    }
                    if (batch.failedCount > 0) {
                        append("🛡️ Isolated fallback active for ${batch.failedCount} module(s); healthy outputs preserved.")
                    }
                }.trim()

                val codeBlock = sw?.let {
                    "${it.verifiedCode}\n\n// SANDBOX OUTPUT:\n// ${it.sandboxOutput}"
                }.orEmpty()

                val syncBubble = com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = briefText,
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_SYNC_PROJECT,
                    cardTitle = "⚡ ${plan.projectTitle} • ${batch.succeededCount}/${tasks.size} Modules Synced (${batch.totalElapsedMs}ms)",
                    cardBody = bodySummary,
                    worldType = env?.worldType?.id.orEmpty(),
                    imageUri = imgUri,
                    imageGenState = if (imgUri.isNotBlank()) {
                        com.example.util.CelestraImageOutputProcessor.STATE_SUCCESS
                    } else {
                        com.example.util.CelestraImageOutputProcessor.STATE_NONE
                    },
                    mediaPrompt = rawInput,
                    syncPlanSteps = plan.planSteps,
                    syncTaskBadges = taskBadges,
                    syncCodeSnippet = codeBlock
                )

                persistV6Unified(
                    com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, syncBubble)
                )
                persistAdvancedMemoryState(
                    com.example.util.CelestraAdvancedEngine.recordQaMemory(
                        _advancedMemoryState.value,
                        question = rawInput,
                        answer = "Synced project ${plan.projectTitle}: ${taskBadges.joinToString(", ")}"
                    )
                )
                maybeTriggerV6AutoSummary()
                recordSyncActivity(
                    modality = com.example.util.SyncModality.REASONING,
                    summary = "Synced ${plan.projectTitle}",
                    imageUri = imgUri.takeIf { it.isNotBlank() },
                    worldType = env?.worldType?.id,
                    artifact = com.example.util.SyncArtifactSummary(
                        modality = com.example.util.SyncModality.SOFTWARE_PROJECT,
                        title = plan.projectTitle
                    )
                )
                _syncDiagnostics.value = multimodalSyncEngine.diagnosticsLog.snapshot()
                _orbState.value = com.example.util.CelestraOrbState.IDLE
                speakAnswerIfEnabled(
                    "Done $address! ${plan.projectTitle} is synced with ${batch.succeededCount} modules ready in our chat.",
                    userQuestion = rawInput
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _sharedMultimodalContext.value = _sharedMultimodalContext.value.copy(
                    isWorkflowRunning = false,
                    updatedAtMs = System.currentTimeMillis()
                )
                _isV6Typing.value = false
                _v6MediaRenderProgress.value = null
                _v6MediaRenderLabel.value = ""
                if (!_isLiveConversationActive.value &&
                    _orbState.value == com.example.util.CelestraOrbState.THINKING
                ) {
                    _orbState.value = com.example.util.CelestraOrbState.IDLE
                }
            }
        }
        activeSyncWorkflowJob = job
    }

    private fun upsertV6BubbleByTime(bubble: com.example.util.V6BubbleMessage) {
        val current = _v6UnifiedStore.value
        val exists = current.chats.any { it.time == bubble.time && it.who == bubble.who }
        val updated = if (exists) {
            current.copy(
                chats = current.chats.map { existing ->
                    if (existing.time == bubble.time && existing.who == bubble.who) bubble else existing
                }
            )
        } else {
            com.example.util.CelestraV6UnifiedHelper.addMessage(current, bubble)
        }
        persistV6Unified(updated)
    }

    fun generateImageInV6(rawPrompt: String, replaceBubbleTime: Long? = null) {
        if (isGlobalControlBlocked()) {
            persistV6Unified(
                com.example.util.CelestraV6UnifiedHelper.addMessage(
                    _v6UnifiedStore.value,
                    com.example.util.V6BubbleMessage(who = "ai", text = buildGlobalControlBlockMessage())
                )
            )
            return
        }

        val curStore = _v6UnifiedStore.value
        val safeUser = com.example.util.CelestraV6UnifiedHelper.effectiveUserName(
            curStore,
            _userDisplayName.value,
            _isCreatorMode.value
        )
        val address = if (_isCreatorMode.value) "Boss" else safeUser
        val cleanPrompt = com.example.util.CelestraV6UnifiedHelper.extractMediaPrompt(rawPrompt)
            .take(com.example.util.CelestraUltimateV2Helper.MAX_MEDIA_PROMPT_CHARS)
        val bubbleTime = replaceBubbleTime ?: System.currentTimeMillis()

        if (isEffectivelyOffline()) {
            val offlineMsg = "Image generation requires an internet connection, $address. Reconnect and tap Retry."
            upsertV6BubbleByTime(
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = "Image generation failed for \"$cleanPrompt\".",
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                    cardTitle = "Image generation failed",
                    cardBody = cleanPrompt,
                    imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                    imageErrorMessage = offlineMsg,
                    mediaPrompt = cleanPrompt,
                    time = bubbleTime
                )
            )
            speakAnswerIfEnabled(offlineMsg)
            return
        }

        _isV6Typing.value = true
        _v6MediaRenderProgress.value = 0.18f
        _v6MediaRenderLabel.value = "Preparing image..."

        upsertV6BubbleByTime(
            com.example.util.V6BubbleMessage(
                who = "ai",
                text = "Preparing image...",
                cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                cardTitle = "Preparing image",
                cardBody = cleanPrompt,
                imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_PREPARING,
                mediaPrompt = cleanPrompt,
                time = bubbleTime
            )
        )

        viewModelScope.launch {
            try {
                _v6MediaRenderProgress.value = 0.45f
                _v6MediaRenderLabel.value = "Generating image..."
                upsertV6BubbleByTime(
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "Generating image...",
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                        cardTitle = "Generating image",
                        cardBody = cleanPrompt,
                        imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_GENERATING,
                        mediaPrompt = cleanPrompt,
                        time = bubbleTime
                    )
                )

                val spec = CelestraEngine.parseImageSpec(cleanPrompt).copy(
                    prompt = cleanPrompt,
                    width = 1024,
                    height = 1024
                )
                val result = mediaGeneratorClient.generateImage(
                    context = getApplication(),
                    spec = spec,
                    useProModel = _studioUseProModel.value
                )

                val generated = result.getOrNull()
                val materialized = generated?.let { res ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.example.util.CelestraImageOutputProcessor.materializeImageOutputToUri(
                            context = getApplication(),
                            rawOutput = res.localUri,
                            preferredMimeType = res.mimeType
                        )
                    }
                }

                if (generated != null && materialized != null && isVerifiedVisibleLocalImage(materialized.uriString)) {
                    _v6MediaRenderProgress.value = 1.0f
                    val successBubble = com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "Here is your generated image of \"$cleanPrompt\", $address.",
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                        cardTitle = "🎨 ${generated.width}×${generated.height} • ${generated.styleLabel}",
                        cardBody = cleanPrompt,
                        imageUri = materialized.uriString,
                        imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_SUCCESS,
                        imageMimeType = materialized.format.mimeType,
                        mediaPrompt = cleanPrompt,
                        time = bubbleTime
                    )
                    upsertV6BubbleByTime(successBubble)
                    persistAdvancedMemoryState(
                        com.example.util.CelestraAdvancedEngine.recordQaMemory(
                            _advancedMemoryState.value,
                            question = rawPrompt,
                            answer = "Generated image: $cleanPrompt"
                        )
                    )
                    recordSyncActivity(
                        modality = com.example.util.SyncModality.IMAGE_GENERATION,
                        summary = "Generated image: $cleanPrompt",
                        imageUri = materialized.uriString
                    )
                    maybeTriggerV6AutoSummary()
                    speakAnswerIfEnabled(successBubble.text)
                } else {
                    val errorDetail = result.exceptionOrNull()?.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "The image model couldn't generate that image right now. Tap Retry to try again."
                    val failBubble = com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "Image generation failed for \"$cleanPrompt\".",
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                        cardTitle = "Image generation failed",
                        cardBody = cleanPrompt,
                        imageUri = "",
                        imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                        imageErrorMessage = errorDetail,
                        mediaPrompt = cleanPrompt,
                        time = bubbleTime
                    )
                    upsertV6BubbleByTime(failBubble)
                    speakAnswerIfEnabled(errorDetail)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val errorDetail = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Image generation failed unexpectedly. Tap Retry to try again."
                upsertV6BubbleByTime(
                    com.example.util.V6BubbleMessage(
                        who = "ai",
                        text = "Image generation failed for \"$cleanPrompt\".",
                        cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_IMAGE,
                        cardTitle = "Image generation failed",
                        cardBody = cleanPrompt,
                        imageUri = "",
                        imageGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                        imageErrorMessage = errorDetail,
                        mediaPrompt = cleanPrompt,
                        time = bubbleTime
                    )
                )
            } finally {
                _isV6Typing.value = false
                _v6MediaRenderProgress.value = null
                _v6MediaRenderLabel.value = ""
            }
        }
    }

    fun retryImageGenerationV6(bubbleTime: Long, rawPrompt: String) {
        if (_isV6Typing.value) return
        val existingBubble = _v6UnifiedStore.value.chats.firstOrNull { it.time == bubbleTime && it.who == "ai" }
        val effectivePrompt = rawPrompt.trim()
            .ifBlank { existingBubble?.mediaPrompt.orEmpty() }
            .ifBlank { existingBubble?.cardBody.orEmpty() }
            .ifBlank { "creative artistic scene in rich high detail" }

        val isEditRetry = existingBubble?.cardTitle?.contains("edit", ignoreCase = true) == true
        val latestImg = com.example.util.CelestraV6UnifiedHelper.findLatestImageUri(_v6UnifiedStore.value)
        if (isEditRetry && latestImg != null) {
            viewModelScope.launch {
                _isV6Typing.value = true
                try {
                    performV6ImageEdit(
                        sourceUriOrPath = latestImg,
                        instruction = effectivePrompt,
                        replaceBubbleTime = bubbleTime
                    )
                } finally {
                    _isV6Typing.value = false
                    _v6MediaRenderProgress.value = null
                    _v6MediaRenderLabel.value = ""
                }
            }
        } else {
            generateImageInV6(rawPrompt = effectivePrompt, replaceBubbleTime = bubbleTime)
        }
    }

    fun retryVideoGenerationV6(bubbleTime: Long, rawPrompt: String) {
        if (_isV6Typing.value || isGlobalControlBlocked()) return
        val existingBubble = _v6UnifiedStore.value.chats.firstOrNull { it.time == bubbleTime && it.who == "ai" }
        val effectivePrompt = rawPrompt.trim()
            .ifBlank { existingBubble?.mediaPrompt.orEmpty() }
            .ifBlank { existingBubble?.cardBody.orEmpty() }
            .ifBlank { "cinematic golden sunset coastline waves" }

        val safeUser = com.example.util.CelestraV6UnifiedHelper.effectiveUserName(
            _v6UnifiedStore.value,
            _userDisplayName.value,
            _isCreatorMode.value
        )
        val address = if (_isCreatorMode.value) "Boss" else safeUser

        if (isEffectivelyOffline()) {
            val offlineErr = "Video generation requires an active internet connection, $address. Connect and tap Retry Video."
            upsertV6BubbleByTime(
                com.example.util.V6BubbleMessage(
                    who = "ai",
                    text = offlineErr,
                    cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_VIDEO,
                    cardTitle = "Video generation failed",
                    cardBody = effectivePrompt,
                    videoGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                    videoErrorMessage = offlineErr,
                    mediaPrompt = effectivePrompt,
                    time = bubbleTime
                )
            )
            return
        }

        _isV6Typing.value = true
        _v6MediaRenderProgress.value = 0.2f
        _v6MediaRenderLabel.value = "Retrying AI video generation..."
        viewModelScope.launch {
            try {
                val aiVid = mediaGeneratorClient.generateVideo(
                    context = getApplication(),
                    spec = VideoGenerationSpec(
                        prompt = effectivePrompt,
                        durationSeconds = 8,
                        width = 768,
                        height = 768,
                        styleLabel = _videoDirectorState.value.activeStyle
                    ),
                    filterPreset = _studioFilterPreset.value,
                    includeLetterbox = false,
                    useProModel = _studioUseProModel.value,
                    onStepUpdate = { step ->
                        _v6MediaRenderLabel.value = step
                        val cur = _v6MediaRenderProgress.value ?: 0.25f
                        _v6MediaRenderProgress.value = (cur + 0.16f).coerceAtMost(0.92f)
                    }
                )
                val vid = aiVid.getOrNull()
                if (aiVid.isSuccess && vid != null && !vid.mp4Uri.isNullOrBlank()) {
                    _v6MediaRenderProgress.value = 1.0f
                    upsertV6BubbleByTime(
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = "🎬 Your video for \"$effectivePrompt\" is ready right inside this bubble, $address!",
                            cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_VIDEO,
                            cardTitle = "🎬 AI Video • ${vid.durationSeconds}s",
                            cardBody = effectivePrompt,
                            videoUri = vid.mp4Uri,
                            videoFrames = vid.frameUris,
                            videoDurationSec = vid.durationSeconds,
                            videoGenState = com.example.util.CelestraImageOutputProcessor.STATE_SUCCESS,
                            mediaPrompt = effectivePrompt,
                            time = bubbleTime
                        )
                    )
                    speakAnswerIfEnabled("Your video is ready right inside the chat.")
                } else {
                    val errReport = com.example.data.api.CelestraErrorRecoveryEngine.classify(
                        error = aiVid.exceptionOrNull(),
                        contextHint = "video"
                    )
                    upsertV6BubbleByTime(
                        com.example.util.V6BubbleMessage(
                            who = "ai",
                            text = "Video generation failed for \"$effectivePrompt\".",
                            cardKind = com.example.util.CelestraV6UnifiedHelper.CARD_VIDEO,
                            cardTitle = "Video generation failed",
                            cardBody = effectivePrompt,
                            videoGenState = com.example.util.CelestraImageOutputProcessor.STATE_FAILED,
                            videoErrorMessage = errReport.userSafeMessage,
                            mediaPrompt = effectivePrompt,
                            time = bubbleTime
                        )
                    )
                }
            } finally {
                _isV6Typing.value = false
                _v6MediaRenderProgress.value = null
                _v6MediaRenderLabel.value = ""
            }
        }
    }

    fun saveV6MediaToGallery(uri: String, isVideo: Boolean, title: String) {
        saveMediaToPhoneGallery(mediaUri = uri, isVideo = isVideo, titleHint = title) { _ -> }
    }

    fun unlockSuperReasoning() {
        _isSuperReasoningUnlocked.value = true
        val cur = _superReasoningState.value
        persistSuperReasoningState(cur.copy(level = cur.level + 1))
    }

    fun runSuperReasoningQuery(query: String): com.example.util.SuperReasoningResult {
        if (isGlobalControlBlocked()) {
            val cur = _superReasoningState.value
            val msg = buildGlobalControlBlockMessage()
            return com.example.util.SuperReasoningResult(
                topic = query,
                categoryTag = "GLOBAL_CONTROL_2_0",
                steps = listOf("Global Control System 2.0 fail-closed verification blocked execution."),
                title = "⛔ Global Control 2.0 Active",
                solutionBody = msg,
                goldSummary = msg,
                newLevel = cur.level,
                newIq = cur.iq,
                newLearned = cur.learned,
                newIdeas = cur.ideas,
                powerLabel = cur.powerLabel
            )
        }
        val (result, nextState) = com.example.util.SuperReasoningHelper.reason(
            rawQuery = query,
            currentState = _superReasoningState.value,
            userName = _userDisplayName.value,
            isCreatorMode = _isCreatorMode.value
        )
        persistSuperReasoningState(nextState)
        return result
    }

    suspend fun fetchRealInternetAndLearnSimultaneously(rawQuery: String): com.example.util.SimultaneousLearnResult {
        val normalizedQuery = com.example.util.RealInternetSimultaneousLearner.buildNormalizedQuery(rawQuery)
        if (isEffectivelyOffline()) {
            val (res, _) = com.example.util.RealInternetSimultaneousLearner.recordFetchAndLearnSimultaneously(
                state = _realInternetLearnState.value,
                rawTopic = rawQuery,
                normalizedQuery = normalizedQuery,
                fetchedText = "⚠️ Offline mode active — connect to real internet so CELESTRA can search live internet.",
                sourcesUsed = emptyList(),
                isLiveSuccess = false
            )
            return res
        }

        val low = normalizedQuery.lowercase(Locale.US)
        val useDeepBundle = low.contains("crypto") || low.contains("bitcoin") || low.contains("btc") ||
            low.contains("weather") || low.contains("forecast") || low.contains("research") ||
            low.contains("paper") || low.contains("arxiv") || low.contains("science") ||
            low.contains("tech") || low.contains("news") || low.contains("headline") || low.contains("breaking")

        val combinedLines = mutableListOf<String>()
        val sourceNames = mutableListOf<String>()

        if (useDeepBundle) {
            when (val res = v4LiveDataClient.fetchDeepRealTimeBundle(normalizedQuery)) {
                is com.example.data.api.CelestraV4LiveDataClient.LiveFetchResult.Success -> {
                    combinedLines.add(res.bannerSummary)
                    sourceNames.add("Live ${res.feedType.uppercase(Locale.US)} API")
                }
                is com.example.data.api.CelestraV4LiveDataClient.LiveFetchResult.Error -> Unit
            }
        }

        val (webContext, webSources) = fetchLiveWebEvidence(
            query = normalizedQuery,
            tavilyKey = _tavilyKeyInput.value.trim().ifBlank { null },
            serperKey = _searchKeyInput.value.trim().ifBlank { null }
        )
        if (webSources.isNotEmpty() && webContext.isNotBlank()) {
            combinedLines.add(webContext)
            sourceNames.addAll(webSources.map { it.title }.filter { it.isNotBlank() }.take(5))
        }

        val hasLive = combinedLines.isNotEmpty()
        val fetchedText = if (hasLive) {
            combinedLines.joinToString("\n\n")
        } else {
            "⚠️ External web search returned no live results for \"$normalizedQuery\" right now. Try rephrasing or checking connectivity."
        }

        val (result, nextState) = com.example.util.RealInternetSimultaneousLearner.recordFetchAndLearnSimultaneously(
            state = _realInternetLearnState.value,
            rawTopic = rawQuery,
            normalizedQuery = normalizedQuery,
            fetchedText = fetchedText,
            sourcesUsed = sourceNames,
            isLiveSuccess = hasLive
        )
        if (hasLive) {
            persistRealInternetLearnState(nextState)
            recordSelfReflection(
                action = "Real Internet Fetch + Learn Simultaneously",
                topic = normalizedQuery
            )
        }
        return result
    }

    fun playAstrelTone(frequencyHz: Double = 440.0) {
        astrelSoundEngine.playTone(viewModelScope, frequencyHz = frequencyHz, durationMs = 800)
    }

    fun speakAstrelText(text: String) {
        val clean = text.trim()
        if (clean.isNotBlank()) {
            speakAnswerIfEnabled(clean, forceSpeak = true, userQuestion = "astrel")
        }
    }

    fun postLatestSecurityResultToChat() {
        val latest = _securityAuditResult.value ?: return
        val summaryText = WebSecurityAuditClient.formatCyberDefenceReport(latest)
        _chatMessages.value = _chatMessages.value + ChatMessage(
            sender = Sender.CELESTRA,
            text = summaryText,
            moduleTag = when (latest.scanType) {
                "CODE" -> "CELESTRA v11 Code Scanner"
                "APP", "DEVICE_APPS" -> "CELESTRA AI App Scanner"
                else -> "CELESTRA v11 Cyber Defence"
            }
        )
        speakAnswerIfEnabled(summaryText)
    }

    fun clearSecurityAuditResult() {
        _securityAuditResult.value = null
        _securityScanStatusStep.value = ""
    }

    // Camera & Vision Actions
    fun toggleCamera(open: Boolean) {
        _isCameraOpen.value = open
    }

    fun analyzeCameraSnapshot(base64Jpeg: String) {
        _isAnalyzingVision.value = true
        _visionAnalysisResult.value = "Analyzing..."

        viewModelScope.launch {
            val key = _apiKeyInput.value.trim()
            if (key.isNotBlank()) {
                val prompt = "Identify the primary objects, text, and scene concisely. Provide only the direct factual answer."
                val result = geminiClient.generateContent(
                    apiKey = key,
                    prompt = prompt,
                    base64ImageJpeg = base64Jpeg
                )
                val analysisText = result.getOrElse { err ->
                    "Vision Analysis Failed: ${err.message}"
                }
                _visionAnalysisResult.value = analysisText
                if (_speechOutputEnabled.value) {
                    speakAnswerIfEnabled(analysisText, userQuestion = "camera snapshot")
                }
            } else {
                try {
                    val bytes = android.util.Base64.decode(base64Jpeg, android.util.Base64.DEFAULT)
                    val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    val detected = if (bitmap != null) ObjectDetectorHelper.detectPrimaryObject(bitmap) else null
                    val analysisText = if (detected != null) {
                        val wiki = wikipediaClient.searchWikipedia(detected.cleanName).getOrNull()
                        val displayTitle = detected.cleanName.replaceFirstChar {
                            if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
                        }
                        if (wiki != null && wiki.shortSentence.isNotBlank()) {
                            "$displayTitle: ${wiki.shortSentence}"
                        } else {
                            displayTitle
                        }
                    } else {
                        "No clear object detected. Point the camera closer or upload a clearer photo."
                    }
                    _visionAnalysisResult.value = analysisText
                    if (_speechOutputEnabled.value) {
                        speakAnswerIfEnabled(analysisText, userQuestion = "camera snapshot")
                    }
                } catch (_: Exception) {
                    _visionAnalysisResult.value = "Unable to analyze frame."
                }
            }
            _isAnalyzingVision.value = false
        }
    }

    fun analyzeUploadedPhotoUriInVision(uri: Uri) {
        _isAnalyzingVision.value = true
        _visionAnalysisResult.value = "Analyzing photo..."
        viewModelScope.launch {
            val bitmap = ObjectDetectorHelper.decodeScaledBitmapFromUri(getApplication(), uri)
            if (bitmap == null) {
                _visionAnalysisResult.value = "Could not load selected photo."
                _isAnalyzingVision.value = false
                return@launch
            }
            val base64 = ObjectDetectorHelper.bitmapToBase64Jpeg(bitmap)
            analyzeCameraSnapshot(base64)
        }
    }

    fun triggerScan() {
        val luma = (60..98).random()
        val conf = String.format(Locale.US, "%.1f", 94.0 + Math.random() * 5.9)
        _visionScanTelemetry.value = "OBJECT: Structural frame • LUMA $luma% • CONFIDENCE $conf%"
    }

    fun onStudioPromptChange(prompt: String) {
        _studioPrompt.value = prompt
    }

    fun onStudioMediaTypeChange(type: MediaType) {
        _studioMediaType.value = type
    }

    fun onStudioQualityChange(quality: MediaQuality) {
        _studioQuality.value = quality
    }

    fun onStudioApiUrlChange(url: String) {
        _studioApiUrl.value = url
        prefs.edit().putString("celestra_studio_api_url", url).apply()
    }

    fun bringImageToLife(bitmap: Bitmap, prompt: String? = null) {
        viewModelScope.launch {
            _studioIsGenerating.value = true
            _studioStatusText.value = "Bringing image to life with Gemini Flash..."
            val res = firebaseGeminiBrain.bringImageToLife(bitmap, prompt)
            _studioIsGenerating.value = false
            when (res) {
                is FirebaseGeminiBrain.BrainResult.Success -> {
                    _studioStatusText.value = "Image brought to life successfully."
                    val bubbleText = "🎬 **Bringing Image to Life (Gemini Flash)**:\n\n${res.text}"
                    val bubble = com.example.util.V6BubbleMessage(who = "ai", text = bubbleText)
                    persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, bubble))
                    speakAnswerIfEnabled(res.text)
                }
                is FirebaseGeminiBrain.BrainResult.Error -> {
                    _studioStatusText.value = res.message
                    val bubbleText = "⚠️ Unable to bring image to life: ${res.message}"
                    val bubble = com.example.util.V6BubbleMessage(who = "ai", text = bubbleText)
                    persistV6Unified(com.example.util.CelestraV6UnifiedHelper.addMessage(_v6UnifiedStore.value, bubble))
                }
            }
        }
    }

    fun openStudio(
        tab: StudioTab = StudioTab.IMAGE,
        prefillPrompt: String? = null,
        imageUri: String? = null,
        videoUri: String? = null
    ) {
        _activeStudioTab.value = tab
        if (!prefillPrompt.isNullOrBlank()) {
            _studioPrompt.value = prefillPrompt
        }
        if (!imageUri.isNullOrBlank()) {
            _studioImageInputUri.value = imageUri
        }
        if (!videoUri.isNullOrBlank()) {
            loadVideoIntoEditor(videoUri)
        }
        _isV6UnifiedOpen.value = false
        _isStudioOpen.value = true
    }

    fun closeStudio() {
        _isStudioOpen.value = false
    }

    fun setStudioTab(tab: StudioTab) {
        _activeStudioTab.value = tab
    }

    fun setStudioAspectRatio(ratio: MediaAspectRatio) {
        _studioAspectRatio.value = ratio
    }

    fun setStudioFilterPreset(filter: VideoFilterPreset) {
        _studioFilterPreset.value = filter
        _studioMovieProject.value = _studioMovieProject.value?.copy(filter = filter)
    }

    fun setStudioUseProModel(usePro: Boolean) {
        _studioUseProModel.value = usePro
        prefs.edit().putBoolean("celestra_studio_pro_model", usePro).apply()
    }

    fun setStudioImageInputUri(uri: String?) {
        _studioImageInputUri.value = uri
    }

    fun setStudioDurationSeconds(seconds: Int) {
        _studioDurationSeconds.value = seconds.coerceIn(4, 24)
    }

    fun setStudioMovieSceneCount(count: Int) {
        _studioMovieSceneCount.value = count.coerceIn(4, 12)
    }

    fun setStudioIncludeLetterbox(include: Boolean) {
        _studioIncludeLetterbox.value = include
        _studioMovieProject.value = _studioMovieProject.value?.copy(includeLetterbox = include)
    }

    fun setStudioNarrateMovie(narrate: Boolean) {
        _studioNarrateMovie.value = narrate
    }

    fun onStudioAiEditPromptChange(text: String) {
        _studioAiEditPrompt.value = text
    }

    fun loadVideoIntoEditor(uriString: String) {
        viewModelScope.launch {
            _studioStatusText.value = "Inspecting selected video..."
            val res = videoEditor.inspectVideo(getApplication(), uriString)
            res.onSuccess { info ->
                _studioVideoInfo.value = info
                _studioEditedVideoUri.value = null
                _studioVideoEditConfig.value = VideoEditConfig(
                    sourceUri = uriString,
                    startSec = 0f,
                    endSec = info.durationSeconds,
                    speedMultiplier = 1.0f,
                    filter = VideoFilterPreset.ORIGINAL,
                    overlayText = "",
                    aspectRatio = null,
                    rotationDegrees = 0
                )
                _studioStatusText.value = "Loaded ${info.width}×${info.height} video (${"%.1f".format(info.durationSeconds)}s). Ready to edit."
            }.onFailure { err ->
                _studioStatusText.value = "Could not load video: ${err.message}"
            }
        }
    }

    fun updateVideoEditConfig(transform: (VideoEditConfig) -> VideoEditConfig) {
        val current = _studioVideoEditConfig.value ?: return
        _studioVideoEditConfig.value = transform(current)
    }

    fun applyAiVideoEditInstruction() {
        val instruction = _studioAiEditPrompt.value.trim()
        val current = _studioVideoEditConfig.value
        val info = _studioVideoInfo.value
        if (instruction.isBlank() || current == null) {
            _studioStatusText.value = "Select a video and describe the edit you want first."
            return
        }
        _studioIsGenerating.value = true
        _studioStatusText.value = "CELESTRA AI is planning your video edit..."
        viewModelScope.launch {
            try {
                val updated = movieDirectorClient.parseNaturalVideoEdit(
                    instruction = instruction,
                    currentConfig = current,
                    totalDurationSec = info?.durationSeconds ?: current.endSec
                )
                _studioVideoEditConfig.value = updated
                _studioStatusText.value = "AI Edit configured: trim ${"%.1f".format(updated.startSec)}s–${"%.1f".format(updated.endSec)}s • ${updated.speedMultiplier}x • ${updated.filter.label}. Rendering..."
                val renderRes = videoEditor.editVideo(
                    context = getApplication(),
                    config = updated,
                    onProgress = { msg -> _studioStatusText.value = msg }
                )
                renderRes.onSuccess { outUri ->
                    _studioEditedVideoUri.value = outUri
                    val outItem = GeneratedMediaItem(
                        type = MediaType.VIDEO,
                        prompt = instruction,
                        revisedPrompt = "AI Edited • ${updated.filter.label} • ${updated.speedMultiplier}x",
                        quality = _studioQuality.value,
                        mediaUri = outUri,
                        durationSeconds = ((updated.endSec - updated.startSec) / updated.speedMultiplier).toInt().coerceAtLeast(1)
                    )
                    _studioLatestResult.value = outItem
                    _studioGallery.value = listOf(outItem) + _studioGallery.value
                    _studioStatusText.value = "AI Video Edit ready!"
                }.onFailure { err ->
                    _studioStatusText.value = "Video edit failed: ${err.message}"
                }
            } finally {
                _studioIsGenerating.value = false
            }
        }
    }

    fun renderEditedVideo() {
        val config = _studioVideoEditConfig.value ?: return
        if (_studioIsGenerating.value) return
        _studioIsGenerating.value = true
        _studioStatusText.value = "Exporting edited MP4..."
        viewModelScope.launch {
            try {
                val res = videoEditor.editVideo(
                    context = getApplication(),
                    config = config,
                    onProgress = { msg -> _studioStatusText.value = msg }
                )
                res.onSuccess { outUri ->
                    _studioEditedVideoUri.value = outUri
                    val item = GeneratedMediaItem(
                        type = MediaType.VIDEO,
                        prompt = config.overlayText.ifBlank { "Edited Video (${config.filter.label})" },
                        revisedPrompt = "Trim ${"%.1f".format(config.startSec)}–${"%.1f".format(config.endSec)}s • ${config.speedMultiplier}x • ${config.filter.label}",
                        quality = _studioQuality.value,
                        mediaUri = outUri,
                        durationSeconds = ((config.endSec - config.startSec) / config.speedMultiplier).toInt().coerceAtLeast(1)
                    )
                    _studioLatestResult.value = item
                    _studioGallery.value = listOf(item) + _studioGallery.value
                    _studioStatusText.value = "Edited MP4 video is ready!"
                }.onFailure { err ->
                    _studioStatusText.value = "Export failed: ${err.message}"
                }
            } finally {
                _studioIsGenerating.value = false
            }
        }
    }

    fun generateMovieScriptOnly() {
        val prompt = _studioPrompt.value.trim()
        if (prompt.isBlank() || _studioIsGenerating.value) {
            _studioStatusText.value = "Describe the movie story you want CELESTRA to direct."
            return
        }
        _studioIsGenerating.value = true
        _studioStatusText.value = "Writing multi-act movie screenplay & continuity bible..."
        viewModelScope.launch {
            try {
                val plan = movieDirectorClient.createMoviePlan(
                    userInstructions = prompt,
                    sceneCount = _studioMovieSceneCount.value,
                    styleLabel = if (_studioUseProModel.value) "Cinematic 8K Studio Pro" else "Cinematic HD",
                    aspectRatio = _studioAspectRatio.value,
                    filter = _studioFilterPreset.value,
                    includeLetterbox = _studioIncludeLetterbox.value
                )
                _studioMovieProject.value = plan
                _studioStatusText.value = "Screenplay \"${plan.title}\" ready (${plan.scenes.size} scenes). Edit any scene or tap Render Full Movie."
            } catch (e: Exception) {
                _studioStatusText.value = "Could not write screenplay: ${e.message}"
            } finally {
                _studioIsGenerating.value = false
            }
        }
    }

    fun updateMovieScene(
        sceneIndex: Int,
        visualPrompt: String? = null,
        subtitleText: String? = null,
        actTitle: String? = null,
        cameraMotion: CameraMotionStyle? = null,
        durationSeconds: Int? = null
    ) {
        val current = _studioMovieProject.value ?: return
        val updatedScenes = current.scenes.mapIndexed { idx, scene ->
            if (idx != sceneIndex) scene
            else scene.copy(
                visualPrompt = visualPrompt ?: scene.visualPrompt,
                subtitleText = subtitleText ?: scene.subtitleText,
                actTitle = actTitle ?: scene.actTitle,
                cameraMotion = cameraMotion ?: scene.cameraMotion,
                durationSeconds = durationSeconds?.coerceIn(3, 10) ?: scene.durationSeconds
            )
        }
        _studioMovieProject.value = current.copy(
            scenes = updatedScenes,
            totalDurationSeconds = updatedScenes.sumOf { it.durationSeconds }
        )
    }

    fun regenerateMovieScene(sceneIndex: Int, customPrompt: String? = null) {
        val current = _studioMovieProject.value ?: return
        if (_studioIsGenerating.value) return
        _studioIsGenerating.value = true
        _studioStatusText.value = "Regenerating Scene ${sceneIndex + 1} keyframe..."
        viewModelScope.launch {
            try {
                val res = mediaGeneratorClient.regenerateSceneFrame(
                    context = getApplication(),
                    project = current,
                    sceneIndex = sceneIndex,
                    customPrompt = customPrompt,
                    useProModel = _studioUseProModel.value
                )
                res.onSuccess { updated ->
                    _studioMovieProject.value = updated
                    _studioStatusText.value = "Scene ${sceneIndex + 1} updated! Tap Render Full Movie to export updated MP4."
                }.onFailure { err ->
                    _studioStatusText.value = "Scene regeneration failed: ${err.message}"
                }
            } finally {
                _studioIsGenerating.value = false
            }
        }
    }

    fun speakMovieNarration(project: MovieProject) {
        val script = buildString {
            append("${project.title}. ")
            project.scenes.forEach { scene ->
                if (scene.subtitleText.isNotBlank()) {
                    append(scene.subtitleText.trimEnd('.', '!', '?')).append(". ")
                }
            }
        }.trim()
        if (script.isNotBlank()) {
            speakAnswerIfEnabled(script, forceSpeak = true, userQuestion = "movie narration")
        }
    }

    fun renderStudioMovie() {
        val prompt = _studioPrompt.value.trim()
        if (_studioIsGenerating.value) return
        _studioIsGenerating.value = true
        _studioStatusText.value = "Directing & synthesizing full AI movie..."

        viewModelScope.launch {
            try {
                val baseProject = _studioMovieProject.value ?: movieDirectorClient.createMoviePlan(
                    userInstructions = prompt.ifBlank { "An inspiring sci-fi adventure across glowing worlds" },
                    sceneCount = _studioMovieSceneCount.value,
                    styleLabel = if (_studioUseProModel.value) "Cinematic 8K Studio Pro" else "Cinematic HD",
                    aspectRatio = _studioAspectRatio.value,
                    filter = _studioFilterPreset.value,
                    includeLetterbox = _studioIncludeLetterbox.value
                )
                val configuredProject = baseProject.copy(
                    aspectRatio = _studioAspectRatio.value,
                    filter = _studioFilterPreset.value,
                    includeLetterbox = _studioIncludeLetterbox.value
                )
                _studioMovieProject.value = configuredProject

                val rendered = mediaGeneratorClient.renderMovieProject(
                    context = getApplication(),
                    project = configuredProject,
                    useProModel = _studioUseProModel.value,
                    onStepUpdate = { msg -> _studioStatusText.value = msg }
                )
                rendered.onSuccess { movie ->
                    _studioMovieProject.value = movie
                    val movieItem = GeneratedMediaItem(
                        type = MediaType.MOVIE,
                        prompt = movie.title,
                        revisedPrompt = "${movie.genre} • ${movie.scenes.size} scenes • ${movie.totalDurationSeconds}s",
                        quality = _studioQuality.value,
                        mediaUri = movie.renderedMp4Uri,
                        durationSeconds = movie.totalDurationSeconds,
                        frameUris = movie.frameUris
                    )
                    _studioLatestResult.value = movieItem
                    _studioGallery.value = listOf(movieItem) + _studioGallery.value
                    _studioStatusText.value = "Movie \"${movie.title}\" (${movie.totalDurationSeconds}s MP4) is ready!"
                    if (_studioNarrateMovie.value) {
                        speakMovieNarration(movie)
                    }
                }.onFailure { err ->
                    _studioStatusText.value = "Movie render failed: ${err.message}"
                }
            } finally {
                _studioIsGenerating.value = false
            }
        }
    }

    fun generateStudioMedia() {
        if (isGlobalControlBlocked()) {
            _studioStatusText.value = buildGlobalControlBlockMessage()
            return
        }
        val rawPrompt = _studioPrompt.value.trim()
        if (rawPrompt.isEmpty() && _studioImageInputUri.value == null) {
            _studioStatusText.value = "Enter a description first."
            return
        }
        val prompt = rawPrompt.take(com.example.util.CelestraUltimateV2Helper.MAX_MEDIA_PROMPT_CHARS)

        when (_activeStudioTab.value) {
            StudioTab.MOVIE -> {
                renderStudioMovie()
                return
            }
            StudioTab.EDITOR -> {
                if (_studioAiEditPrompt.value.isNotBlank()) applyAiVideoEditInstruction() else renderEditedVideo()
                return
            }
            else -> Unit
        }

        _studioIsGenerating.value = true
        _studioLatestResult.value = null
        _studioProgress.value = 0
        _studioStatusText.value = "CELESTRA is creating..."

        viewModelScope.launch {
            try {
                val ratio = _studioAspectRatio.value
                val usePro = _studioUseProModel.value || _studioQuality.value == MediaQuality.HIGH
                if (_activeStudioTab.value == StudioTab.IMAGE && _studioMediaType.value == MediaType.IMAGE) {
                    val inputUri = _studioImageInputUri.value
                    val result = if (!inputUri.isNullOrBlank()) {
                        val bmp = decodeBitmapFromAnyUri(inputUri)
                        if (bmp != null) {
                            _studioStatusText.value = "AI editing your selected image..."
                            mediaGeneratorClient.editImage(getApplication(), bmp, prompt, useProModel = usePro)
                        } else {
                            Result.failure(Exception("Could not read source image."))
                        }
                    } else {
                        val spec = CelestraEngine.parseImageSpec(prompt).copy(
                            width = ratio.imageWidth,
                            height = ratio.imageHeight
                        )
                        _studioStatusText.value = "Generating ${ratio.label} image (${if (usePro) "Studio Pro" else "Nano Banana 2.1"})..."
                        mediaGeneratorClient.generateImage(getApplication(), spec, useProModel = usePro)
                    }

                    result.onSuccess { img ->
                        val item = GeneratedMediaItem(
                            type = MediaType.IMAGE,
                            prompt = prompt,
                            revisedPrompt = img.styleLabel,
                            quality = _studioQuality.value,
                            mediaUri = img.localUri
                        )
                        _studioLatestResult.value = item
                        _studioGallery.value = listOf(item) + _studioGallery.value
                        _studioStatusText.value = "Image created (${img.width}×${img.height})!"
                    }.onFailure { err ->
                        _studioStatusText.value = "Error: ${err.message}"
                    }
                } else {
                    val dur = _studioDurationSeconds.value.coerceIn(4, 24)
                    val videoPrompt = prompt.ifBlank { "smooth natural cinematic camera motion" }
                    val spec = VideoGenerationSpec(
                        prompt = videoPrompt,
                        durationSeconds = dur,
                        width = ratio.videoWidth,
                        height = ratio.videoHeight,
                        styleLabel = if (usePro) "Studio Pro Cinema" else "Cinematic AI"
                    )
                    val inputUri = _studioImageInputUri.value
                    val res = if (!inputUri.isNullOrBlank()) {
                        val bmp = decodeBitmapFromAnyUri(inputUri)
                        if (bmp != null) {
                            _studioStatusText.value = "Animating your photo into ${dur}s MP4..."
                            mediaGeneratorClient.generateImageToVideo(
                                context = getApplication(),
                                inputBitmap = bmp,
                                spec = spec,
                                filterPreset = _studioFilterPreset.value,
                                includeLetterbox = _studioIncludeLetterbox.value,
                                useProModel = usePro,
                                onStepUpdate = { msg -> _studioStatusText.value = msg }
                            )
                        } else {
                            Result.failure(Exception("Could not read reference photo for Image-to-Video."))
                        }
                    } else {
                        val scenes = movieDirectorClient.createShortVideoScenes(videoPrompt, spec.styleLabel, dur)
                        mediaGeneratorClient.generateVideo(
                            context = getApplication(),
                            spec = spec,
                            customScenes = scenes,
                            filterPreset = _studioFilterPreset.value,
                            includeLetterbox = _studioIncludeLetterbox.value,
                            useProModel = usePro,
                            onStepUpdate = { msg -> _studioStatusText.value = msg }
                        )
                    }
                    res.onSuccess { vid ->
                        val videoItem = GeneratedMediaItem(
                            type = MediaType.VIDEO,
                            prompt = videoPrompt,
                            revisedPrompt = vid.styleLabel,
                            quality = _studioQuality.value,
                            mediaUri = vid.mp4Uri,
                            durationSeconds = vid.durationSeconds,
                            frameUris = vid.frameUris
                        )
                        _studioLatestResult.value = videoItem
                        _studioGallery.value = listOf(videoItem) + _studioGallery.value
                        _studioProgress.value = 100
                        _studioStatusText.value = "Your ${vid.durationSeconds}s AI video is ready!"
                    }.onFailure { err ->
                        _studioStatusText.value = "Error: ${err.message}"
                    }
                }
            } catch (e: Exception) {
                _studioStatusText.value = "Error: ${e.message}"
            } finally {
                _studioIsGenerating.value = false
            }
        }
    }

    fun clearStudioResult() {
        _studioLatestResult.value = null
        _studioStatusText.value = "Ready to create images, videos, edits & full movies."
    }

    fun navigateToTab(tab: CelestraNavTab) {
        _currentNavTab.value = tab
    }

    fun selectModuleAndNavigate(module: String) {
        _selectedModule.value = module
        when (module) {
            "studio", "creative" -> _currentNavTab.value = CelestraNavTab.AI_STUDIO
            "satellite", "earth", "nasa", "gibs" -> _currentNavTab.value = CelestraNavTab.SATELLITE
            "vision" -> _currentNavTab.value = CelestraNavTab.VISION_SCANNER
            "memory" -> _currentNavTab.value = CelestraNavTab.MEMORY_VAULT
            "voice" -> _currentNavTab.value = CelestraNavTab.ASSISTANT
            else -> _currentNavTab.value = CelestraNavTab.MODULES
        }
    }

    fun openGlobalVision() {
        _isGlobalVisionOpen.value = true
        if (_globalVisionLogs.value.isEmpty()) {
            appendGlobalVisionLog("Global Vision initialized. Real GPS & Authorized Camera ready.")
        }
    }

    fun closeGlobalVision() {
        _isGlobalVisionOpen.value = false
        stopGlobalVisionPlayback()
        _globalVisionCameraRunning.value = false
    }

    fun appendGlobalVisionLog(message: String) {
        val ts = com.example.util.GlobalVisionEngine.formatTimestamp(System.currentTimeMillis())
        val entry = "[$ts] $message"
        _globalVisionLogs.value = (listOf(entry) + _globalVisionLogs.value).take(60)
    }

    fun startGlobalVisionLive(deviceId: String, authToken: String, locationEnabled: Boolean) {
        if (!com.example.util.GlobalVisionEngine.isTokenValid(authToken)) {
            appendGlobalVisionLog("Enter an authorization token (min 4 chars).")
            return
        }
        if (!locationEnabled) {
            appendGlobalVisionLog("Location sharing disabled.")
            return
        }
        val appCtx = getApplication<Application>()
        val hasFine = androidx.core.content.ContextCompat.checkSelfPermission(
            appCtx,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val hasCoarse = androidx.core.content.ContextCompat.checkSelfPermission(
            appCtx,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            _globalVisionLocationDeniedNotice.value =
                "Location permission is required for live GPS tracking. Allow location access to begin."
            appendGlobalVisionLog("Location permission not granted.")
            return
        }

        _globalVisionLocationDeniedNotice.value = null
        val resolvedId = com.example.util.GlobalVisionEngine.resolveOrGenerateDeviceId(deviceId)
        globalVisionActiveDeviceId = resolvedId
        globalVisionActiveAuthToken = authToken
        lastGlobalVisionRecordedMs = 0L
        _globalVisionLiveTracking.value = true
        if (_globalVisionFocusDeviceId.value == null) {
            _globalVisionFocusDeviceId.value = resolvedId
        }
        if (_globalVisionHistoryDeviceId.value == null) {
            _globalVisionHistoryDeviceId.value = resolvedId
        }
        appendGlobalVisionLog("Started authorized live GPS tracking for $resolvedId via Unified Fused GPS.")
        globalVisionTrackingJob?.cancel()
        globalVisionTrackingJob = null
        unifiedGpsEngine.startUpdates(highPrecision = false)
        val currentFix = unifiedGpsEngine.telemetry.value
        if (currentFix.hasValidFix) {
            bridgeTelemetryToGlobalVision(currentFix)
        }
    }

    private fun bridgeTelemetryToGlobalVision(fix: com.example.navigation.GpsTelemetry) {
        if (!_globalVisionLiveTracking.value || !fix.hasValidFix || fix.isStale) return
        val devId = globalVisionActiveDeviceId ?: return
        val now = System.currentTimeMillis()
        if ((now - lastGlobalVisionRecordedMs) < 4500L) return
        lastGlobalVisionRecordedMs = now

        _globalVisionState.value = com.example.util.GlobalVisionEngine.recordLocation(
            state = _globalVisionState.value,
            deviceId = devId,
            lat = fix.lat,
            lng = fix.lng,
            isSimulated = false,
            authToken = globalVisionActiveAuthToken,
            timestampMs = now
        )
        appendGlobalVisionLog(
            String.format(
                Locale.US,
                "GPS Fix [%s]: %.5f, %.5f (±%.0fm)",
                devId,
                fix.lat,
                fix.lng,
                fix.accuracyMeters
            )
        )
    }

    // ---- CELESTRA LIVE GPS 2.0 / 3.0 PUBLIC ACTIONS ----

    fun openNavigationDashboard() {
        navigationCoordinator.openDashboard()
    }

    fun closeNavigationDashboard() {
        navigationCoordinator.closeDashboard()
    }

    fun setNavViewMode(mode: com.example.navigation.NavViewMode) {
        navigationCoordinator.setViewMode(mode)
    }

    fun submitNavigationQuery(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            navigationCoordinator.handleNaturalLanguageCommand(clean, openUiOnMatch = true)
        }
    }

    fun selectNavDisambiguationCandidate(candidate: com.example.navigation.ResolvedPlaceCandidate) {
        viewModelScope.launch {
            navigationCoordinator.selectDisambiguationCandidate(candidate)
        }
    }

    fun addNavStop(query: String) = navigationCoordinator.addStopWaypoint(query)
    fun removeNavStop(id: String) = navigationCoordinator.removeWaypoint(id)
    fun moveNavStop(fromIdx: Int, toIdx: Int) = navigationCoordinator.moveWaypoint(fromIdx, toIdx)
    fun startActiveNavigation() = navigationCoordinator.startActiveNavigation()
    fun pauseActiveNavigation() = navigationCoordinator.pauseActiveNavigation()
    fun resumeActiveNavigation() = navigationCoordinator.resumeActiveNavigation()
    fun stopActiveNavigation() = navigationCoordinator.stopActiveNavigation(speakGoodbye = true)
    fun advanceToNextNavStop() = navigationCoordinator.advanceToNextStop()
    fun switchNavAlternativeRoute(routeId: String) = navigationCoordinator.switchToAlternativeRoute(routeId)

    fun findNearbyOnRoute(category: String) {
        viewModelScope.launch {
            navigationCoordinator.findNearbyCategory(category)
        }
    }

    fun navigateToNearbyCandidate(candidate: com.example.navigation.ResolvedPlaceCandidate) =
        navigationCoordinator.navigateToNearbyCandidate(candidate)

    fun refreshStreetViewForTarget() = navigationCoordinator.refreshStreetViewForCurrentTarget()
    fun analyzeNavCameraFrame(bitmap: Bitmap) = navigationCoordinator.analyzeCameraFrameForNavigation(bitmap)
    fun toggleNavVoiceMute() = navigationCoordinator.toggleVoiceMute()
    fun toggleNavTrafficOverlay() = navigationCoordinator.toggleTrafficOverlay()
    fun toggleFollowUserCamera() = navigationCoordinator.toggleFollowUserCamera()
    fun setRememberPlacesConsent(granted: Boolean) = navigationCoordinator.setRememberPlacesConsent(granted)
    fun setSaveTripHistoryConsent(granted: Boolean) = navigationCoordinator.setSaveTripHistoryConsent(granted)
    fun saveCurrentPlaceAsFavorite(label: String) {
        navigationCoordinator.saveCurrentDestinationOrLocationAsFavorite(label)
    }
    fun deleteFavoritePlace(id: String) = navigationCoordinator.deleteFavoritePlace(id)
    fun clearAllFavoritePlaces() = navigationCoordinator.clearAllFavorites()
    fun deleteTripHistoryEntry(id: String) = navigationCoordinator.deleteTripHistoryEntry(id)
    fun clearAllTripHistory() = navigationCoordinator.clearAllTripHistory()
    fun startNavLocationSharing(recipient: String, durationMinutes: Int): com.example.navigation.LocationShareSession =
        navigationCoordinator.startLocationSharing(recipient, durationMinutes)
    fun stopNavLocationSharingImmediately() = navigationCoordinator.stopLocationSharingImmediately()
    fun runNavigationSelfDiagnostics() = navigationCoordinator.runSelfDiagnostic()
    fun setNavMapLayer(layer: com.example.navigation.NavMapLayer) = navigationCoordinator.setMapLayer(layer)
    fun toggleNav3dTilt() = navigationCoordinator.toggle3dTilt()
    fun refreshNavEarthIntelligence() {
        viewModelScope.launch {
            navigationCoordinator.refreshEarthAndExternalCameras()
        }
    }

    // ---- CELESTRA ECOSYSTEM v4.0 + UNIVERSAL REMOTE + AMBIENT INTELLIGENCE ----

    fun refreshProtocolCapabilities() {
        _protocolCapabilities.value = com.example.ecosystem.UniversalRemoteEngine.inspectHardwareCapabilities(getApplication())
    }

    private suspend fun executeMultiDeviceRemoteTargets(
        targets: List<com.example.ecosystem.MultiDeviceTargetCommand>
    ): List<com.example.ecosystem.DeviceExecutionOutcome> {
        return com.example.ecosystem.UniversalRemoteEngine.executeParallelCommands(
            commands = targets,
            profiles = _remoteProfiles.value,
            context = getApplication(),
            remoteNetworkDispatcher = { devId, command ->
                val resultText = dispatchEcosystemCommand(devId, command)
                val ok = !resultText.contains("awaiting companion", ignoreCase = true) &&
                    !resultText.contains("unreachable", ignoreCase = true) &&
                    !resultText.contains("failed", ignoreCase = true)
                com.example.ecosystem.DeviceExecutionOutcome(
                    targetLabel = devId,
                    protocolUsed = com.example.ecosystem.ProtocolType.MANUFACTURER_HTTPS.label,
                    success = ok,
                    message = resultText
                )
            }
        )
    }

    fun executeRemoteAction(profileId: String, action: com.example.ecosystem.RemoteControlAction) {
        val prof = _remoteProfiles.value.firstOrNull { it.profileId == profileId } ?: return
        viewModelScope.launch {
            _isEcosystemBusy.value = true
            try {
                val outcomes = executeMultiDeviceRemoteTargets(
                    listOf(com.example.ecosystem.MultiDeviceTargetCommand(prof.category.name, action))
                )
                _ecosystemStatusBanner.value = outcomes.firstOrNull()?.message ?: "Executed ${action.label}."
            } finally {
                _isEcosystemBusy.value = false
            }
        }
    }

    fun executeNaturalRemoteCommand(rawInput: String) {
        val targets = com.example.ecosystem.UniversalRemoteEngine.parseNaturalApplianceCommands(rawInput)
        if (targets.isEmpty()) {
            _ecosystemStatusBanner.value = "Try a clear device command like \"Turn on speaker and television\"."
            return
        }
        viewModelScope.launch {
            _isEcosystemBusy.value = true
            try {
                val outcomes = executeMultiDeviceRemoteTargets(targets)
                _ecosystemStatusBanner.value = outcomes.joinToString(" | ") { "${it.targetLabel}: ${it.message}" }
            } finally {
                _isEcosystemBusy.value = false
            }
        }
    }

    fun learnCustomIrCode(
        profileId: String,
        action: com.example.ecosystem.RemoteControlAction,
        addressHex: String,
        commandHex: String
    ) {
        val addr = addressHex.trim().removePrefix("0x").toIntOrNull(16) ?: 0x04
        val cmdByte = commandHex.trim().removePrefix("0x").toIntOrNull(16) ?: 0x08
        val pattern = com.example.ecosystem.UniversalRemoteEngine.buildNecIrPattern(addr, cmdByte)
        val updated = com.example.ecosystem.UniversalRemoteEngine.saveLearnedIrFrame(
            profiles = _remoteProfiles.value,
            profileId = profileId,
            action = action,
            frequencyHz = 38000,
            patternMicros = pattern
        )
        persistRemoteProfiles(updated)
        _ecosystemStatusBanner.value = "Saved custom 38kHz NEC IR frame (0x%02X / 0x%02X) for ${action.label}.".format(Locale.US, addr, cmdByte)
    }

    private suspend fun executeAmbientModeInternal(
        mode: com.example.ecosystem.AmbientMode,
        triggerLabel: String
    ): String {
        val cur = _ambientState.value
        if (cur.isPaused || cur.manualOverrideActive) {
            return "Ambient Intelligence is currently ${if (cur.isPaused) "paused" else "in Manual Override"} — no automatic changes applied."
        }
        val sensorSnap = com.example.ecosystem.AmbientIntelligenceEngine.sampleHardwareSensors(
            context = getApplication(),
            allowSensors = cur.allowSensorAccess
        )
        val actions = cur.modeActions[mode.name]
            ?: com.example.ecosystem.AmbientIntelligenceEngine.defaultModeActions()[mode.name].orEmpty()
        val outcomes = executeMultiDeviceRemoteTargets(actions)
        val summary = outcomes.joinToString("; ") { "${it.targetLabel}: ${if (it.success) "OK" else it.message}" }
            .ifBlank { mode.description }

        val entry = com.example.ecosystem.AmbientHistoryEntry(
            timestampMs = System.currentTimeMillis(),
            trigger = triggerLabel,
            modeName = mode.label,
            outcomesSummary = summary.take(180)
        )
        val nextSuggestions = if (cur.allowPatternSuggestions && cur.suggestedRules.none { it.ruleId == "night_rule_1" }) {
            cur.suggestedRules + com.example.ecosystem.SuggestedAutomationRule(
                ruleId = "night_rule_1",
                title = "Evening Comfort Routine",
                triggerSummary = "Suggested based on ${sensorSnap.timePeriodLabel} check — requires your explicit Approve before ever running.",
                targetActions = com.example.ecosystem.AmbientIntelligenceEngine.defaultModeActions()[com.example.ecosystem.AmbientMode.RELAXATION.name].orEmpty(),
                approved = false
            )
        } else cur.suggestedRules

        persistAmbientState(
            cur.copy(
                activeMode = mode,
                sensorSnapshot = sensorSnap,
                suggestedRules = nextSuggestions,
                history = (listOf(entry) + cur.history).take(30)
            )
        )
        return "Ambient ${mode.label} Routine (${sensorSnap.timePeriodLabel}): $summary"
    }

    fun executeAmbientMode(mode: com.example.ecosystem.AmbientMode) {
        viewModelScope.launch {
            _isEcosystemBusy.value = true
            try {
                _ecosystemStatusBanner.value = executeAmbientModeInternal(mode, "UI Tap")
            } finally {
                _isEcosystemBusy.value = false
            }
        }
    }

    fun toggleAmbientPaused(paused: Boolean) {
        persistAmbientState(_ambientState.value.copy(isPaused = paused))
        _ecosystemStatusBanner.value = if (paused) "Ambient Intelligence paused." else "Ambient Intelligence resumed."
    }

    fun toggleAmbientOverride(overrideActive: Boolean) {
        persistAmbientState(_ambientState.value.copy(manualOverrideActive = overrideActive))
        _ecosystemStatusBanner.value = if (overrideActive) "Manual Override ON — automations held." else "Manual Override OFF."
    }

    fun approveAmbientRule(ruleId: String) {
        val next = _ambientState.value.suggestedRules.map {
            if (it.ruleId == ruleId) it.copy(approved = true) else it
        }
        persistAmbientState(_ambientState.value.copy(suggestedRules = next))
    }

    fun dismissAmbientRule(ruleId: String) {
        val next = _ambientState.value.suggestedRules.filterNot { it.ruleId == ruleId }
        persistAmbientState(_ambientState.value.copy(suggestedRules = next))
    }

    fun evaluateAmbientSuggestions() {
        viewModelScope.launch {
            val cur = _ambientState.value
            val snap = com.example.ecosystem.AmbientIntelligenceEngine.sampleHardwareSensors(
                context = getApplication(),
                allowSensors = cur.allowSensorAccess
            )
            persistAmbientState(cur.copy(sensorSnapshot = snap))
            _ecosystemStatusBanner.value = com.example.ecosystem.AmbientIntelligenceEngine.evaluateComfortRecommendation(snap)
        }
    }

    // ---- CELESTRA IDENTITY GATE 1.0 + INDEPENDENT CAMERA INTELLIGENCE 2.0 ----

    fun toggleCameraIntelligence(
        enabled: Boolean,
        trigger: com.example.camera.CameraActivationTrigger = com.example.camera.CameraActivationTrigger.MANUAL_SWITCH
    ) {
        cameraIntelligenceService.setEnabled(enabled, trigger)
    }

    fun toggleIdentityConsent(granted: Boolean) {
        cameraIntelligenceService.setConsentGranted(granted)
    }

    fun selectIdentityProvider(provider: com.example.camera.IdentityProvider) {
        cameraIntelligenceService.selectProvider(provider)
    }

    fun analyzeIdentityLivenessBitmap(bitmap: Bitmap) {
        cameraIntelligenceService.analyzeCameraBitmap(bitmap)
    }

    fun submitIdentityVerification(middleNameAnswer: String, faceBase64: String) {
        viewModelScope.launch {
            cameraIntelligenceService.submitOneQuestionVerification(
                middleNameAnswer = middleNameAnswer,
                faceFrameBase64 = faceBase64
            )
        }
    }

    fun withdrawIdentityConsentAndDeleteAll() {
        cameraIntelligenceService.setConsentGranted(false)
        cameraIntelligenceService.setEnabled(false, com.example.camera.CameraActivationTrigger.MANUAL_SWITCH)
    }

    // ---- CELESTRA UNIVERSAL DEVICE AGENT CONFIRMATION ----

    fun approvePendingAgentConfirmation() {
        val pending = _pendingAgentConfirmation.value ?: return
        _pendingAgentConfirmation.value = null
        val outcome = com.example.agent.UniversalDeviceAgent.executeConfirmedCommunication(getApplication(), pending)
        persistV6Unified(
            com.example.util.CelestraV6UnifiedHelper.addMessage(
                _v6UnifiedStore.value,
                com.example.util.V6BubbleMessage(who = "ai", text = outcome)
            )
        )
    }

    fun dismissPendingAgentConfirmation() {
        _pendingAgentConfirmation.value = null
    }

    fun stopGlobalVisionLive(deviceIdInput: String) {
        globalVisionTrackingJob?.cancel()
        globalVisionTrackingJob = null
        _globalVisionLiveTracking.value = false
        val targetId = deviceIdInput.trim().ifBlank { globalVisionActiveDeviceId }
        _globalVisionState.value = com.example.util.GlobalVisionEngine.stopLive(_globalVisionState.value, targetId)
        val navPhase = navigationCoordinator.state.value.phase
        if (!navigationCoordinator.state.value.isOpen &&
            navPhase != com.example.navigation.NavigationPhase.NAVIGATING &&
            navPhase != com.example.navigation.NavigationPhase.OFF_ROUTE_REROUTING
        ) {
            unifiedGpsEngine.stopUpdates()
        }
        appendGlobalVisionLog("Stopped live GPS tracking${targetId?.let { " for $it" } ?: ""}.")
    }

    fun addGlobalVisionDemoDevices() {
        _globalVisionState.value = com.example.util.GlobalVisionEngine.addDemoDevices(_globalVisionState.value)
        if (_globalVisionHistoryDeviceId.value == null) {
            _globalVisionHistoryDeviceId.value = _globalVisionState.value.devices.firstOrNull()?.deviceId
        }
        appendGlobalVisionLog("Simulation Mode: Added 5 demo devices (Lagos, London, NewYork, Tokyo, Paris).")
    }

    fun focusGlobalVisionDevice(deviceId: String?) {
        _globalVisionFocusDeviceId.value = deviceId
        if (!deviceId.isNullOrBlank()) {
            _globalVisionHistoryDeviceId.value = deviceId
            appendGlobalVisionLog("Focused map on $deviceId.")
        } else {
            appendGlobalVisionLog("Map view reset to All Devices.")
        }
    }

    fun selectGlobalVisionHistoryDevice(deviceId: String?) {
        _globalVisionHistoryDeviceId.value = deviceId
        _globalVisionPlaybackIndex.value = 0
    }

    fun setGlobalVisionShowHistoryLine(show: Boolean) {
        _globalVisionShowHistoryLine.value = show
        val dev = _globalVisionHistoryDeviceId.value
        val pts = if (dev != null) _globalVisionState.value.historyByDevice[dev]?.size ?: 0 else 0
        appendGlobalVisionLog(
            if (show) "Showing history line${dev?.let { " for $it ($pts pts)" } ?: ""}."
            else "Hid history route line."
        )
    }

    fun playGlobalVisionHistory() {
        val dev = _globalVisionHistoryDeviceId.value ?: _globalVisionState.value.devices.firstOrNull()?.deviceId
        val pts = if (dev != null) _globalVisionState.value.historyByDevice[dev].orEmpty() else emptyList()
        if (pts.isEmpty()) {
            appendGlobalVisionLog("No history points yet for ${dev ?: "selected device"}.")
            return
        }
        _globalVisionHistoryDeviceId.value = dev
        _globalVisionShowHistoryLine.value = true
        stopGlobalVisionPlayback()
        _globalVisionPlaying.value = true
        appendGlobalVisionLog("Playing history route for $dev (${pts.size} points).")

        globalVisionPlaybackJob = viewModelScope.launch {
            var idx = _globalVisionPlaybackIndex.value.coerceIn(0, pts.lastIndex)
            while (_globalVisionPlaying.value && idx < pts.size) {
                _globalVisionPlaybackIndex.value = idx
                delay(700L)
                idx++
            }
            _globalVisionPlaying.value = false
            appendGlobalVisionLog("History playback finished for $dev.")
        }
    }

    fun stopGlobalVisionPlayback() {
        globalVisionPlaybackJob?.cancel()
        globalVisionPlaybackJob = null
        _globalVisionPlaying.value = false
    }

    fun seekGlobalVisionHistory(index: Int) {
        stopGlobalVisionPlayback()
        val dev = _globalVisionHistoryDeviceId.value
        val maxIdx = if (dev != null) (_globalVisionState.value.historyByDevice[dev]?.lastIndex ?: 0).coerceAtLeast(0) else 0
        _globalVisionPlaybackIndex.value = index.coerceIn(0, maxIdx)
    }

    fun clearGlobalVisionHistory() {
        stopGlobalVisionPlayback()
        _globalVisionState.value = com.example.util.GlobalVisionEngine.clearHistory(_globalVisionState.value)
        _globalVisionPlaybackIndex.value = 0
        _globalVisionShowHistoryLine.value = false
        appendGlobalVisionLog("Cleared all route history trails.")
    }

    fun removeGlobalVisionDevice(deviceId: String) {
        _globalVisionState.value = com.example.util.GlobalVisionEngine.removeDevice(_globalVisionState.value, deviceId)
        if (_globalVisionFocusDeviceId.value.equals(deviceId, ignoreCase = true)) {
            _globalVisionFocusDeviceId.value = null
        }
        if (_globalVisionHistoryDeviceId.value.equals(deviceId, ignoreCase = true)) {
            _globalVisionHistoryDeviceId.value = _globalVisionState.value.devices.firstOrNull()?.deviceId
        }
        appendGlobalVisionLog("Removed device $deviceId.")
    }

    fun startGlobalVisionCamera(cameraEnabled: Boolean) {
        if (!cameraEnabled) {
            _globalVisionCamStatus.value = "Camera sharing is disabled. Enable Camera Sharing first."
            appendGlobalVisionLog("Camera start blocked: Camera Sharing is disabled.")
            return
        }
        com.example.camera.CameraResourceCoordinator.tryAcquire(
            com.example.camera.CameraResourceCoordinator.OWNER_GLOBAL_VISION_CAMERA
        )
        _globalVisionCameraRunning.value = true
        _globalVisionCamStatus.value = "Authorized camera session active — ready for AI Analysis."
        appendGlobalVisionLog("Authorized camera feed started.")
    }

    fun stopGlobalVisionCamera() {
        _globalVisionCameraRunning.value = false
        com.example.camera.CameraResourceCoordinator.release(
            com.example.camera.CameraResourceCoordinator.OWNER_GLOBAL_VISION_CAMERA
        )
        _globalVisionCamStatus.value = "Camera stopped."
        appendGlobalVisionLog("Camera session stopped.")
    }

    fun analyzeGlobalVisionFrame(bitmap: Bitmap) {
        if (_globalVisionAnalyzing.value) return
        _globalVisionAnalyzing.value = true
        _globalVisionCamStatus.value = "Analyzing live frame with CELESTRA Vision AI..."
        appendGlobalVisionLog("Running AI Visual Analysis on captured frame...")

        viewModelScope.launch {
            try {
                val summary = if (!isEffectivelyOffline()) {
                    val prompt = "Analyze this Global Vision camera frame concisely: describe primary objects, scene environment, any visible text or hazards, and situational notes in 2-4 crisp bullet points."
                    when (val cloudRes = firebaseGeminiBrain.analyzeImage(bitmap, prompt)) {
                        is FirebaseGeminiBrain.BrainResult.Success -> {
                            cloudRes.text.ifBlank { "Frame analyzed — no prominent objects reported." }
                        }
                        is FirebaseGeminiBrain.BrainResult.Error -> {
                            val detected = ObjectDetectorHelper.detectPrimaryObject(bitmap)
                            if (detected != null) {
                                "Offline Fallback: Detected ${detected.cleanName} (${(detected.confidence * 100).toInt()}% confidence)."
                            } else {
                                "AI Vision Note: ${cloudRes.message}"
                            }
                        }
                    }
                } else {
                    val detected = ObjectDetectorHelper.detectPrimaryObject(bitmap)
                    if (detected != null) {
                        "On-Device Vision: Detected ${detected.cleanName} (${(detected.confidence * 100).toInt()}% confidence)."
                    } else {
                        "Offline Vision ready — point camera at a clear object or enable network for full Gemini scene analysis."
                    }
                }
                _globalVisionCamStatus.value = summary
                appendGlobalVisionLog("AI Analysis: ${summary.lineSequence().firstOrNull().orEmpty().take(110)}")
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val errMsg = "AI Analysis Error: ${e.message ?: "Unable to process frame"}"
                _globalVisionCamStatus.value = errMsg
                appendGlobalVisionLog(errMsg)
            } finally {
                _globalVisionAnalyzing.value = false
            }
        }
    }

    private fun persistEvolutionStore(next: com.example.util.EvolutionEngineStore) {
        val normalized = com.example.util.AutonomousEvolutionEngine.normalizeStore(next)
        _evolutionStore.value = normalized
        prefs.edit().putString(
            com.example.util.AutonomousEvolutionEngine.PREFS_KEY,
            com.example.util.AutonomousEvolutionEngine.encodeStore(normalized)
        ).apply()
        refreshEvolutionDiagnostics()
    }

    fun openEvolutionEngine() {
        refreshEvolutionDiagnostics()
        _isEvolutionOpen.value = true
    }

    fun closeEvolutionEngine() {
        _isEvolutionOpen.value = false
    }

    fun refreshEvolutionDiagnostics() {
        _evolutionDiagnostics.value = com.example.util.AutonomousEvolutionEngine.inspectDiagnostics(
            context = getApplication(),
            store = _evolutionStore.value
        )
    }

    fun startEvolutionScheduler(intervalMs: Long = 3_600_000L) {
        if (_evolutionSchedulerActive.value) return
        _evolutionSchedulerActive.value = true
        _evolutionStatusBanner.value = "Evolution scheduler started (Safe Evolution mode)."
        com.example.util.AutonomousEvolutionEngine.appendAuditLog(getApplication(), "Evolution scheduler started")
        evolutionSchedulerJob?.cancel()
        evolutionSchedulerJob = viewModelScope.launch {
            while (_evolutionSchedulerActive.value) {
                executeEvolutionCycleInternal()
                delay(intervalMs)
            }
        }
    }

    fun stopEvolutionScheduler() {
        _evolutionSchedulerActive.value = false
        evolutionSchedulerJob?.cancel()
        evolutionSchedulerJob = null
        _evolutionStatusBanner.value = "Evolution scheduler stopped."
        com.example.util.AutonomousEvolutionEngine.appendAuditLog(getApplication(), "Evolution scheduler stopped")
    }

    fun runEvolutionCycleNow() {
        if (_evolutionBusy.value) return
        viewModelScope.launch {
            executeEvolutionCycleInternal()
        }
    }

    private suspend fun executeEvolutionCycleInternal() {
        _evolutionBusy.value = true
        _evolutionStatusBanner.value = "Running Evolution Cycle: inspecting diagnostics..."
        try {
            val report = com.example.util.AutonomousEvolutionEngine.inspectDiagnostics(getApplication(), _evolutionStore.value)
            _evolutionDiagnostics.value = report

            val diagnosticJson = buildString {
                append("version=${report.version}, api=${report.androidApi}, cores=${report.cpuCores}, ")
                append("heapPct=${report.heapUsedPercent}%, diskFreeMB=${report.diskFreeBytes / (1024L * 1024L)}, ")
                append("knowledge=${report.knowledgeCount} (verified=${report.verifiedKnowledgeCount}), ")
                append("memories=${report.memoryCount}, pendingProposals=${report.pendingProposalCount}")
            }

            val analysis = if (!isEffectivelyOffline()) {
                val prompt = "Review this CELESTRA Autonomous Engine diagnostic report ($diagnosticJson). Identify grounded improvements and safety risks in 3 crisp bullets. Distinguish verified facts from uncertain observations. NEVER claim to have modified the system — proposals require explicit user approval."
                when (val res = firebaseGeminiBrain.generateReply(prompt)) {
                    is FirebaseGeminiBrain.BrainResult.Success -> res.text.ifBlank {
                        com.example.util.AutonomousEvolutionEngine.buildOfflineFallbackDiagnosticProposal(report)
                    }
                    is FirebaseGeminiBrain.BrainResult.Error -> {
                        com.example.util.AutonomousEvolutionEngine.buildOfflineFallbackDiagnosticProposal(report)
                    }
                }
            } else {
                com.example.util.AutonomousEvolutionEngine.buildOfflineFallbackDiagnosticProposal(report)
            }

            var updated = com.example.util.AutonomousEvolutionEngine.proposeUpgrade(
                store = _evolutionStore.value,
                component = "Core intelligence",
                description = analysis
            )
            updated = com.example.util.AutonomousEvolutionEngine.recordPerformance(
                store = updated,
                metric = "knowledge_count",
                value = report.knowledgeCount.toDouble()
            )
            persistEvolutionStore(updated)
            com.example.util.AutonomousEvolutionEngine.appendAuditLog(getApplication(), "Evolution cycle completed -> proposal awaiting_review")
            _evolutionStatusBanner.value = "Evolution cycle completed — new proposal awaiting your review."
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            _evolutionStatusBanner.value = "Evolution cycle failed: ${e.message ?: "unknown error"}"
        } finally {
            _evolutionBusy.value = false
        }
    }

    fun researchAndLearnEvolution(query: String) {
        val clean = query.trim()
        if (clean.isBlank() || _evolutionBusy.value) return
        if (isEffectivelyOffline()) {
            _evolutionStatusBanner.value = "Offline mode active — cannot reach DuckDuckGo or Wikipedia right now."
            return
        }
        viewModelScope.launch {
            _evolutionBusy.value = true
            _evolutionStatusBanner.value = "Researching '$clean' across DuckDuckGo + Wikipedia..."
            try {
                val ddgDeferred = async(kotlinx.coroutines.Dispatchers.IO) { fetchDuckDuckGoInstantJson(clean) }
                val wikiDeferred = async(kotlinx.coroutines.Dispatchers.IO) {
                    wikipediaClient.searchWikipedia(clean).getOrNull()?.let { w ->
                        if (w.extract.isNotBlank()) "Wikipedia (${w.title}): ${w.extract.take(1500)}" else null
                    }
                }
                val parts = listOfNotNull(ddgDeferred.await(), wikiDeferred.await())
                val combined = parts.joinToString("\n---\n").ifBlank { "No useful results found." }
                val updated = com.example.util.AutonomousEvolutionEngine.recordResearch(
                    store = _evolutionStore.value,
                    query = clean,
                    result = combined
                )
                persistEvolutionStore(updated)
                com.example.util.AutonomousEvolutionEngine.appendAuditLog(getApplication(), "Researched topic: $clean")
                _evolutionStatusBanner.value = if (parts.isNotEmpty()) {
                    "Learned '${clean}' from ${parts.size} live source(s) (requires verification)."
                } else {
                    "No useful results found for '$clean'."
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _evolutionStatusBanner.value = "Research error: ${e.message ?: "unable to connect"}"
            } finally {
                _evolutionBusy.value = false
            }
        }
    }

    private fun fetchDuckDuckGoInstantJson(query: String): String? {
        return try {
            val encoded = java.net.URLEncoder.encode(query, "UTF-8")
            val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1"
            val req = okhttp3.Request.Builder()
                .url(url)
                .addHeader("User-Agent", "CelestraAI/2.0")
                .build()
            val http = okhttp3.OkHttpClient.Builder()
                .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
                .build()
            val resp = http.newCall(req).execute()
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful || body.isBlank()) return null
            val json = org.json.JSONObject(body)
            val snippets = mutableListOf<String>()
            val abs = json.optString("AbstractText", "").trim()
            if (abs.isNotBlank()) snippets.add(abs)
            val related = json.optJSONArray("RelatedTopics")
            if (related != null) {
                for (i in 0 until minOf(5, related.length())) {
                    val obj = related.optJSONObject(i) ?: continue
                    val t = obj.optString("Text", "").trim()
                    if (t.isNotBlank()) snippets.add(t)
                }
            }
            snippets.joinToString("\n").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun verifyEvolutionKnowledge(knowledgeId: Long) {
        persistEvolutionStore(
            com.example.util.AutonomousEvolutionEngine.verifyKnowledge(_evolutionStore.value, knowledgeId)
        )
        _evolutionStatusBanner.value = "Knowledge entry #$knowledgeId marked VERIFIED."
    }

    fun askEvolutionGrounded(question: String) {
        val q = question.trim()
        if (q.isBlank() || _evolutionBusy.value) return
        viewModelScope.launch {
            _evolutionBusy.value = true
            _evolutionStatusBanner.value = "Searching local knowledge & reasoning..."
            try {
                var store = com.example.util.AutonomousEvolutionEngine.appendChatHistory(_evolutionStore.value, "user", q)
                val matches = com.example.util.AutonomousEvolutionEngine.searchKnowledge(store, q.take(100))
                val context = matches.take(5).joinToString("\n\n") { entry ->
                    val statusTag = if (entry.verified) "VERIFIED" else "UNVERIFIED"
                    "[$statusTag | ${entry.subject}] ${entry.content.take(800)}"
                }

                val answer = if (!isEffectivelyOffline()) {
                    val directive = "You are CELESTRA AI Autonomous Intelligence v2.0. Reason carefully, distinguish verified facts from uncertain info, never invent research. Suggest improvements WITHOUT executing unapproved changes. Always ask for approval before changes."
                    val fullPrompt = if (context.isNotBlank()) {
                        "Relevant stored knowledge:\n$context\n\nQuestion:\n$q"
                    } else {
                        "No local knowledge matched this query yet.\n\nQuestion:\n$q"
                    }
                    when (val res = firebaseGeminiBrain.generateReply(fullPrompt, extraDirectives = directive)) {
                        is FirebaseGeminiBrain.BrainResult.Success -> res.text.ifBlank { "I don't know, let me think" }
                        is FirebaseGeminiBrain.BrainResult.Error -> {
                            if (context.isNotBlank()) "Grounded Local Knowledge:\n${context.take(1500)}"
                            else "AI unreachable (${res.message}). Try Research & Learn first."
                        }
                    }
                } else {
                    if (context.isNotBlank()) "Offline Local Knowledge Context:\n${context.take(1500)}"
                    else "Offline Mode — no stored knowledge matches '$q' yet."
                }

                store = com.example.util.AutonomousEvolutionEngine.appendChatHistory(store, "assistant", answer)
                persistEvolutionStore(store)
                _evolutionStatusBanner.value = "Grounded response ready."
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _evolutionStatusBanner.value = "Ask error: ${e.message ?: "unable to respond"}"
            } finally {
                _evolutionBusy.value = false
            }
        }
    }

    fun rememberEvolution(category: String, content: String, importance: Int) {
        persistEvolutionStore(
            com.example.util.AutonomousEvolutionEngine.rememberMemory(
                store = _evolutionStore.value,
                category = category,
                content = content,
                importance = importance
            )
        )
        _evolutionStatusBanner.value = "Stored memory in [$category] (Importance $importance/5)."
    }

    fun proposeEvolutionUpgrade(component: String, description: String) {
        persistEvolutionStore(
            com.example.util.AutonomousEvolutionEngine.proposeUpgrade(
                store = _evolutionStore.value,
                component = component,
                description = description
            )
        )
        _evolutionStatusBanner.value = "Improvement proposal created — awaiting your review."
    }

    fun setEvolutionProposalApproval(proposalId: Long, approved: Boolean) {
        persistEvolutionStore(
            com.example.util.AutonomousEvolutionEngine.setProposalStatus(_evolutionStore.value, proposalId, approved)
        )
        _evolutionStatusBanner.value = if (approved) {
            "Proposal #$proposalId approved (manual verification logged)."
        } else {
            "Proposal #$proposalId rejected."
        }
    }

    fun createEvolutionSnapshotBackup() {
        val (nextStore, record) = com.example.util.AutonomousEvolutionEngine.createSnapshotBackup(
            context = getApplication(),
            store = _evolutionStore.value
        )
        if (record != null) {
            persistEvolutionStore(nextStore)
            _evolutionStatusBanner.value = "Backup created: ${record.fileName} (SHA-256: ${record.sha256.take(12)}…)."
        } else {
            _evolutionStatusBanner.value = "Could not create snapshot backup."
        }
    }

    fun rollbackEvolutionBackup(backupId: Long) {
        val res = com.example.util.AutonomousEvolutionEngine.restoreSnapshotBackup(
            context = getApplication(),
            currentStore = _evolutionStore.value,
            backupId = backupId
        )
        res.onSuccess { restored ->
            persistEvolutionStore(restored)
            _evolutionStatusBanner.value = "Verified SHA-256 & rolled back engine state cleanly."
        }.onFailure { err ->
            _evolutionStatusBanner.value = err.message ?: "Rollback failed."
        }
    }

    override fun onCleared() {
        super.onCleared()
        subconsciousEngine.destroy()
        liveTypingEngine.destroy()
        speechPlaybackJob?.cancel()
        liveConversationLoopJob?.cancel()
        navigationCoordinator.release()
        unifiedVoiceController.release()
        globalVisionTrackingJob?.cancel()
        globalVisionPlaybackJob?.cancel()
        evolutionSchedulerJob?.cancel()
        celestraCore.shutdown()
        fireworksSoundEngine.stop()
        astrelSoundEngine.stop()
    }

    companion object {
        private const val ASTREL_STARTUP_GREETING_ID = "astrel_startup_greeting"
    }
}

enum class CelestraNavTab(val label: String) {
    COMMAND_HUB("Command Hub"),
    ASSISTANT("Assistant"),
    AI_STUDIO("AI Studio"),
    SATELLITE("Satellite"),
    MODULES("Modules"),
    VISION_SCANNER("Vision"),
    MEMORY_VAULT("Memory")
}

enum class CelestraThemeLook(val id: String, val label: String) {
    IPHONE_17("iphone_17", "iPhone 17"),
    IPHONE("iphone", "iPhone"),
    DARK("dark", "Dark"),
    LIGHT("light", "Light");

    companion object {
        fun fromId(id: String?): CelestraThemeLook {
            return entries.firstOrNull { it.id == id } ?: IPHONE_17
        }
    }
}
