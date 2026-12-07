package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiRestClient
import com.example.ai.InvalidApiKeyException
import com.example.ai.JarvisAiService
import com.example.ai.MissingApiKeyException
import com.example.ai.ModelNotFoundException
import com.example.ai.OfflineException
import com.example.ai.QuotaExceededException
import com.example.ai.ServerException
import com.example.ai.TimeoutException
import com.example.core.GeminiApiKeyStore
import com.example.core.SecurityHelper
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.GoalEntity
import com.example.data.local.HabitEntity
import com.example.data.local.JarvisDatabase
import com.example.data.local.JournalEntryEntity
import com.example.data.local.MeetingRecordingEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.NoteEntity
import com.example.data.local.RoutineEntity
import com.example.data.local.ScheduledCallEntity
import com.example.data.local.ShoppingItemEntity
import com.example.data.local.SmartDeviceEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TimerAlarmEntity
import com.example.data.prefs.GeminiPrebuiltVoice
import com.example.data.prefs.JarvisGeminiModel
import com.example.data.prefs.JarvisLanguage
import com.example.data.prefs.JarvisMode
import com.example.data.prefs.JarvisSettings
import com.example.data.prefs.JarvisTtsEngine
import com.example.data.prefs.SettingsRepository
import com.example.data.repository.JarvisRepository
import com.example.tools.AppLinkHelper
import com.example.tools.CalendarEventItem
import com.example.tools.DeviceTelemetry
import com.example.tools.DeviceTelemetryHelper
import com.example.tools.EmailSummaryItem
import com.example.tools.GoogleWorkspaceService
import com.example.tools.JarvisNotificationHelper
import com.example.tools.JarvisSoundEffects
import com.example.tools.ResearchAndUtilityService
import com.example.tools.SmartHomeService
import com.example.tools.WeatherResult
import com.example.tools.WeatherService
import com.example.ui.theme.JarvisThemeVariant
import com.example.voice.JarvisVoiceEngine
import com.example.voice.VoiceOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.UUID

private const val TAG = "JarvisViewModel"

enum class OrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

data class TriggeredAlert(
    val id: Long,
    val title: String,
    val message: String
)

class JarvisViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val database = JarvisDatabase.getInstance(appContext)
    private val settingsRepo = SettingsRepository(appContext)
    private val apiKeyStore = GeminiApiKeyStore(appContext)
    private val restClient = GeminiRestClient()
    private val repository = JarvisRepository(database.jarvisDao(), settingsRepo, appContext)
    private val weatherService = WeatherService(appContext)
    private val smartHomeService = SmartHomeService()
    private val workspaceService = GoogleWorkspaceService(appContext, repository)
    private val researchService = ResearchAndUtilityService()
    private val aiService = JarvisAiService(
        context = appContext,
        apiKeyStore = apiKeyStore,
        restClient = restClient,
        repository = repository,
        weatherService = weatherService,
        smartHomeService = smartHomeService,
        workspaceService = workspaceService,
        researchService = researchService
    )

    private var continueAfterSpeech = false
    private var pendingCallStart = false
    private var activeRequestJob: Job? = null
    private var lowBatteryWarnedThisSession = false
    private var lastLiveFrameMillis = 0L
    private var activeCallRecordingTitle = "Meeting"

    val settings: StateFlow<JarvisSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, JarvisSettings())

    val voiceEngine: JarvisVoiceEngine = JarvisVoiceEngine(
        context = appContext,
        apiKeyStore = apiKeyStore,
        restClient = restClient,
        onTranscriptReady = { transcript ->
            submitMessage(transcript, fromVoice = true)
        },
        onWakePhraseDetected = {
            JarvisSoundEffects.playListenTone(appContext, settings.value.soundEffectsEnabled)
            JarvisSoundEffects.hapticTap(appContext, settings.value.hapticsEnabled)
            _statusHint.value = "Listening, Sir..."
            voiceEngine.startActiveListening()
        },
        onSpeechCompleted = {
            if ((continueAfterSpeech && settings.value.continuousConversation) || _isInActiveCall.value) {
                continueAfterSpeech = false
                if (!voiceEngine.isMuted.value) {
                    voiceEngine.startActiveListening()
                }
            } else {
                continueAfterSpeech = false
                voiceEngine.resumeWakeIfDesired()
            }
        },
        onVoiceError = { message ->
            _errorBanner.value = message
        }
    )

    val chatMessages: StateFlow<List<ChatMessageEntity>> = repository.chatMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val memories: StateFlow<List<MemoryEntryEntity>> = repository.memories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notes: StateFlow<List<NoteEntity>> = repository.notes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val tasks: StateFlow<List<TaskEntity>> = repository.tasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val activeTimers: StateFlow<List<TimerAlarmEntity>> = repository.activeTimers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val scheduledCalls: StateFlow<List<ScheduledCallEntity>> = repository.scheduledCalls
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val smartDevices: StateFlow<List<SmartDeviceEntity>> = repository.smartDevices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val routines: StateFlow<List<RoutineEntity>> = repository.routines
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val habits: StateFlow<List<HabitEntity>> = repository.habits
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val expenses: StateFlow<List<ExpenseEntity>> = repository.expenses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val shoppingItems: StateFlow<List<ShoppingItemEntity>> = repository.shoppingItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val goals: StateFlow<List<GoalEntity>> = repository.goals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val journalEntries: StateFlow<List<JournalEntryEntity>> = repository.journalEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val meetingRecordings: StateFlow<List<MeetingRecordingEntity>> = repository.meetingRecordings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val availableVoices: StateFlow<List<VoiceOption>> = voiceEngine.availableVoices
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val rmsLevel: StateFlow<Float> = voiceEngine.rmsLevel
    val isWakeActive: StateFlow<Boolean> = voiceEngine.isWakeActive
    val isCallMuted: StateFlow<Boolean> = voiceEngine.isMuted
    val isCallSpeakerOn: StateFlow<Boolean> = voiceEngine.isSpeakerOn
    val isRecordingMeeting: StateFlow<Boolean> = voiceEngine.isRecordingMeeting

    private val _isThinking = MutableStateFlow(false)
    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _toolStatus = MutableStateFlow<String?>(null)
    val toolStatus: StateFlow<String?> = _toolStatus.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _statusHint = MutableStateFlow<String?>(null)
    val statusHint: StateFlow<String?> = _statusHint.asStateFlow()

    private val _nowMillis = MutableStateFlow(System.currentTimeMillis())
    val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

    private val _telemetry = MutableStateFlow(DeviceTelemetryHelper.readTelemetry(appContext))
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _hudWeather = MutableStateFlow<WeatherResult?>(null)
    val hudWeather: StateFlow<WeatherResult?> = _hudWeather.asStateFlow()

    private val _triggeredAlert = MutableStateFlow<TriggeredAlert?>(null)
    val triggeredAlert: StateFlow<TriggeredAlert?> = _triggeredAlert.asStateFlow()

    // Security & Boot Overlays
    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private val _showBootOverlay = MutableStateFlow(false)
    val showBootOverlay: StateFlow<Boolean> = _showBootOverlay.asStateFlow()

    private val _bootGreeting = MutableStateFlow("")
    val bootGreeting: StateFlow<String> = _bootGreeting.asStateFlow()

    // Call & Phone Overlay
    private val _incomingCall = MutableStateFlow<ScheduledCallEntity?>(null)
    val incomingCall: StateFlow<ScheduledCallEntity?> = _incomingCall.asStateFlow()

    private val _isInActiveCall = MutableStateFlow(false)
    val isInActiveCall: StateFlow<Boolean> = _isInActiveCall.asStateFlow()

    private val _callDurationSeconds = MutableStateFlow(0)
    val callDurationSeconds: StateFlow<Int> = _callDurationSeconds.asStateFlow()

    // Live Camera Overlay
    private val _isLiveCameraOpen = MutableStateFlow(false)
    val isLiveCameraOpen: StateFlow<Boolean> = _isLiveCameraOpen.asStateFlow()

    private val _liveCommentary = MutableStateFlow("Aim optics to begin live tactical analysis, Sir.")
    val liveCommentary: StateFlow<String> = _liveCommentary.asStateFlow()

    private val _isAnalyzingFrame = MutableStateFlow(false)
    val isAnalyzingFrame: StateFlow<Boolean> = _isAnalyzingFrame.asStateFlow()

    // Workspace & Research State
    private val _inboxItems = MutableStateFlow<List<EmailSummaryItem>>(emptyList())
    val inboxItems: StateFlow<List<EmailSummaryItem>> = _inboxItems.asStateFlow()

    private val _agendaItems = MutableStateFlow<List<CalendarEventItem>>(emptyList())
    val agendaItems: StateFlow<List<CalendarEventItem>> = _agendaItems.asStateFlow()

    private val _workspaceResultText = MutableStateFlow("")
    val workspaceResultText: StateFlow<String> = _workspaceResultText.asStateFlow()

    private val _researchResultText = MutableStateFlow("")
    val researchResultText: StateFlow<String> = _researchResultText.asStateFlow()

    private val _isUtilityBusy = MutableStateFlow(false)
    val isUtilityBusy: StateFlow<Boolean> = _isUtilityBusy.asStateFlow()

    private val _hasApiKey = MutableStateFlow(apiKeyStore.hasApiKey())
    val hasApiKey: StateFlow<Boolean> = _hasApiKey.asStateFlow()

    private val _maskedApiKey = MutableStateFlow(apiKeyStore.getMaskedKeyPreview())
    val maskedApiKey: StateFlow<String> = _maskedApiKey.asStateFlow()

    private val _showApiKeyOnboardingPrompt = MutableStateFlow(false)
    val showApiKeyOnboardingPrompt: StateFlow<Boolean> = _showApiKeyOnboardingPrompt.asStateFlow()

    private val _isVerifyingApiKey = MutableStateFlow(false)
    val isVerifyingApiKey: StateFlow<Boolean> = _isVerifyingApiKey.asStateFlow()

    private val _apiKeyDialogError = MutableStateFlow<String?>(null)
    val apiKeyDialogError: StateFlow<String?> = _apiKeyDialogError.asStateFlow()

    val orbState: StateFlow<OrbState> = combine(
        voiceEngine.isListening,
        _isThinking,
        voiceEngine.isSpeaking
    ) { listening, thinking, speaking ->
        when {
            thinking -> OrbState.THINKING
            listening -> OrbState.LISTENING
            speaking -> OrbState.SPEAKING
            else -> OrbState.IDLE
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, OrbState.IDLE)

    init {
        JarvisNotificationHelper.ensureChannel(appContext)
        observeSettingsForVoice()
        startStartupFlow()
        startSystemTicker()
        refreshHudWeather()
    }

    private fun observeSettingsForVoice() {
        viewModelScope.launch {
            settings.collect { s ->
                voiceEngine.updateSettings(
                    language = s.language,
                    voiceName = s.voiceName,
                    ttsEngine = s.ttsEngine,
                    geminiVoice = s.geminiVoice,
                    speechRate = s.speechRate,
                    speechPitch = s.speechPitch,
                    elevenLabsKey = s.elevenLabsApiKey,
                    elevenLabsVoiceId = s.elevenLabsVoiceId,
                    mode = s.mode
                )
                voiceEngine.setWakePhraseMode(s.wakePhraseEnabled)
            }
        }
    }

    private fun startStartupFlow() {
        viewModelScope.launch {
            val s = settingsRepo.settingsFlow.first()
            if (s.pinHash.isNotBlank() || s.biometricEnabled) {
                _isLocked.value = true
            } else {
                triggerBootSequence(s)
            }
        }
    }

    private suspend fun triggerBootSequence(s: JarvisSettings) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greeting = when (hour) {
            in 5..11 -> "Good morning, Sir. All systems initialized and standing by."
            in 12..16 -> "Good afternoon, Sir. Diagnostics nominal and ready for directives."
            in 17..22 -> "Good evening, Sir. Tactical interface online."
            else -> "Working late again, Sir? All JARVIS subsystems are online."
        }
        _bootGreeting.value = greeting
        _showBootOverlay.value = true
        JarvisSoundEffects.playBootTone(appContext, s.soundEffectsEnabled)
        delay(2200L)
        _showBootOverlay.value = false
        if (!apiKeyStore.hasApiKey() && !apiKeyStore.hasCompletedInitialPrompt()) {
            _showApiKeyOnboardingPrompt.value = true
        }
    }

    fun dismissBootOverlay() {
        _showBootOverlay.value = false
        if (!apiKeyStore.hasApiKey() && !apiKeyStore.hasCompletedInitialPrompt()) {
            _showApiKeyOnboardingPrompt.value = true
        }
    }

    fun unlockWithPin(pin: String) {
        val stored = settings.value.pinHash
        if (SecurityHelper.verifyPin(pin, stored)) {
            _pinError.value = null
            _isLocked.value = false
            JarvisSoundEffects.playConfirmTone(appContext, settings.value.soundEffectsEnabled)
            viewModelScope.launch { triggerBootSequence(settings.value) }
        } else {
            _pinError.value = "Access denied, Sir. Incorrect security PIN."
        }
    }

    fun onBiometricAuthenticated() {
        _pinError.value = null
        _isLocked.value = false
        JarvisSoundEffects.playConfirmTone(appContext, settings.value.soundEffectsEnabled)
        viewModelScope.launch { triggerBootSequence(settings.value) }
    }

    fun refreshHudWeather() {
        viewModelScope.launch {
            weatherService.getWeather(null).onSuccess { _hudWeather.value = it }
        }
    }

    private fun startSystemTicker() {
        viewModelScope.launch {
            var tickCount = 0
            while (isActive) {
                val now = System.currentTimeMillis()
                _nowMillis.value = now

                if (_isInActiveCall.value) {
                    _callDurationSeconds.value = _callDurationSeconds.value + 1
                }

                if (tickCount % 5 == 0) {
                    val t = DeviceTelemetryHelper.readTelemetry(appContext)
                    _telemetry.value = t
                    val s = settings.value
                    if (s.batteryWarningsEnabled && t.batteryPercent <= 15 && !t.isCharging && !lowBatteryWarnedThisSession) {
                        lowBatteryWarnedThisSession = true
                        val batteryCall = ScheduledCallEntity(
                            id = -99L,
                            title = "Critical Battery Warning",
                            message = "Sir, device power reserves have dropped to ${t.batteryPercent} percent. Recommend connecting a charger immediately.",
                            triggerAtMillis = now,
                            category = "BATTERY",
                            isEmergency = false
                        )
                        triggerIncomingCall(batteryCall)
                    }
                }

                // Timers & Alarms
                val dueTimers = activeTimers.value.filter { !it.isCompleted && it.triggerAtMillis <= now }
                for (item in dueTimers) {
                    repository.markTimerCompleted(item.id)
                    val title = when (item.type) {
                        "ALARM" -> "Alarm: ${item.label}"
                        "POMODORO" -> "Focus Sprint Complete: ${item.label}"
                        else -> "Timer Complete: ${item.label}"
                    }
                    val message = "Pardon the interruption, Sir. Your ${item.type.lowercase()} '${item.label}' has concluded."
                    JarvisNotificationHelper.notifyTimerOrAlarmTriggered(appContext, item.id, title, message)
                    _triggeredAlert.value = TriggeredAlert(item.id, title, message)
                    if (orbState.value == OrbState.IDLE && _incomingCall.value == null) {
                        voiceEngine.speak(message)
                    }
                }

                // Scheduled JARVIS Calls
                if (_incomingCall.value == null && !_isInActiveCall.value) {
                    val dueCall = repository.getEnabledCallsOnce()
                        .firstOrNull { it.triggerAtMillis <= now }
                    if (dueCall != null) {
                        advanceOrDisableCall(dueCall, answeredOrHandled = true)
                        triggerIncomingCall(dueCall)
                    }
                }

                tickCount++
                delay(1000L)
            }
        }
    }

    fun openCallFromNotification(callId: Long) {
        if (callId <= 0L) return
        viewModelScope.launch {
            val currentIncoming = _incomingCall.value
            if (_isInActiveCall.value || (currentIncoming != null && currentIncoming.id == callId)) {
                return@launch
            }
            val call = withContext(Dispatchers.IO) {
                repository.getAllCallsOnce().firstOrNull { it.id == callId }
            } ?: return@launch
            if (call.isEnabled && call.triggerAtMillis <= System.currentTimeMillis()) {
                advanceOrDisableCall(call, answeredOrHandled = true)
            }
            triggerIncomingCall(call)
        }
    }

    private fun triggerIncomingCall(call: ScheduledCallEntity) {
        if (_incomingCall.value?.id == call.id && _incomingCall.value != null) return
        _incomingCall.value = call
        JarvisSoundEffects.startIncomingCallRing(appContext, settings.value.hapticsEnabled)
        JarvisNotificationHelper.notifyIncomingCall(appContext, call.id, call.title, call.message)
    }

    fun answerIncomingCall() {
        val call = _incomingCall.value ?: return
        JarvisSoundEffects.stopIncomingCallRing(appContext)
        JarvisNotificationHelper.cancelIncomingCallNotification(appContext, call.id)
        _incomingCall.value = null
        _callDurationSeconds.value = 0
        _isInActiveCall.value = true
        continueAfterSpeech = true
        val spoken = if (call.category == "BRIEFING") {
            "Good day, Sir. Standing by to deliver your briefing. ${call.message}"
        } else {
            call.message
        }
        voiceEngine.speak(spoken, forceSpeak = true)
        viewModelScope.launch {
            repository.addChatMessage(role = "jarvis", text = spoken, toolBadges = listOf("Incoming Call"))
        }
    }

    fun declineIncomingCall() {
        val call = _incomingCall.value ?: return
        JarvisSoundEffects.stopIncomingCallRing(appContext)
        JarvisNotificationHelper.cancelIncomingCallNotification(appContext, call.id)
        _incomingCall.value = null
        if (call.isEmergency && call.id > 0 && call.retryCount < 3) {
            viewModelScope.launch {
                repository.updateScheduledCall(
                    call.copy(
                        triggerAtMillis = System.currentTimeMillis() + 60_000L,
                        isEnabled = true,
                        retryCount = call.retryCount + 1
                    )
                )
            }
        }
    }

    fun snoozeIncomingCall(minutes: Int = 5) {
        val call = _incomingCall.value ?: return
        JarvisSoundEffects.stopIncomingCallRing(appContext)
        JarvisNotificationHelper.cancelIncomingCallNotification(appContext, call.id)
        _incomingCall.value = null
        viewModelScope.launch {
            if (call.id > 0) {
                repository.updateScheduledCall(
                    call.copy(triggerAtMillis = System.currentTimeMillis() + minutes * 60_000L, isEnabled = true)
                )
            } else {
                repository.scheduleCall(
                    call.copy(id = 0, triggerAtMillis = System.currentTimeMillis() + minutes * 60_000L, isEnabled = true)
                )
            }
        }
    }

    private suspend fun advanceOrDisableCall(call: ScheduledCallEntity, answeredOrHandled: Boolean) {
        if (call.id <= 0) return
        when (call.recurrence) {
            "DAILY" -> repository.updateScheduledCall(
                call.copy(triggerAtMillis = call.triggerAtMillis + 86_400_000L, retryCount = 0)
            )
            "WEEKDAYS" -> {
                val cal = Calendar.getInstance().apply { timeInMillis = call.triggerAtMillis }
                do {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                } while (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY || cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY)
                repository.updateScheduledCall(call.copy(triggerAtMillis = cal.timeInMillis, retryCount = 0))
            }
            else -> if (answeredOrHandled) {
                repository.updateScheduledCall(call.copy(isEnabled = false))
            }
        }
    }

    fun startCallJarvisMode(hasAudioPermission: Boolean, requestAudioPermission: () -> Unit) {
        if (!hasAudioPermission) {
            pendingCallStart = true
            requestAudioPermission()
            return
        }
        pendingCallStart = false
        _callDurationSeconds.value = 0
        _isInActiveCall.value = true
        JarvisSoundEffects.playListenTone(appContext, settings.value.soundEffectsEnabled)
        continueAfterSpeech = true
        voiceEngine.speak("On the line, Sir. How may I assist?", forceSpeak = true)
    }

    fun endActiveCall() {
        pendingCallStart = false
        _isInActiveCall.value = false
        _callDurationSeconds.value = 0
        continueAfterSpeech = false
        voiceEngine.stopSpeaking()
        voiceEngine.stopActiveListening()
        voiceEngine.resetAudioMode()
        JarvisSoundEffects.playConfirmTone(appContext, settings.value.soundEffectsEnabled)
    }

    fun onOrbTapped(hasAudioPermission: Boolean, requestAudioPermission: () -> Unit) {
        _errorBanner.value = null
        JarvisSoundEffects.hapticTap(appContext, settings.value.hapticsEnabled)
        when (orbState.value) {
            OrbState.LISTENING -> {
                continueAfterSpeech = false
                voiceEngine.stopActiveListening()
            }
            OrbState.SPEAKING -> {
                continueAfterSpeech = false
                voiceEngine.stopSpeaking()
                voiceEngine.resumeWakeIfDesired()
            }
            OrbState.THINKING -> {
                activeRequestJob?.cancel()
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
            }
            OrbState.IDLE -> {
                if (!hasAudioPermission) {
                    requestAudioPermission()
                } else {
                    JarvisSoundEffects.playListenTone(appContext, settings.value.soundEffectsEnabled)
                    voiceEngine.startActiveListening()
                }
            }
        }
    }

    fun onAudioPermissionResult(granted: Boolean) {
        if (granted) {
            _errorBanner.value = null
            if (pendingCallStart) {
                startCallJarvisMode(hasAudioPermission = true, requestAudioPermission = {})
            } else {
                voiceEngine.startActiveListening()
            }
        } else {
            pendingCallStart = false
            _errorBanner.value = "Apologies, Sir. Microphone access is required for voice commands, though you may type below."
        }
    }

    fun onCameraPermissionDenied() {
        _errorBanner.value = "Apologies, Sir. Camera access is needed to inspect optics, though you may pick an image or file."
    }

    fun onWakePhraseToggled(enabled: Boolean, hasAudioPermission: Boolean, requestAudioPermission: () -> Unit) {
        if (enabled && !hasAudioPermission) {
            requestAudioPermission()
            return
        }
        viewModelScope.launch { repository.setWakePhraseEnabled(enabled) }
    }

    fun submitMessage(rawText: String, fromVoice: Boolean = false) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        _errorBanner.value = null
        _statusHint.value = null

        if (!apiKeyStore.hasApiKey()) {
            _errorBanner.value = "Sir, I need your Gemini API key before I can respond. Please paste it in Settings > API Key."
            _apiKeyDialogError.value = null
            _showApiKeyOnboardingPrompt.value = true
            return
        }

        if (!isNetworkAvailable()) {
            _errorBanner.value = "Apologies, Sir. We appear to be offline. Local notes, tasks, and memories remain accessible."
            return
        }

        activeRequestJob?.cancel()
        activeRequestJob = viewModelScope.launch {
            _isThinking.value = true
            _streamingReply.value = ""
            _toolStatus.value = null

            try {
                val (priorHistory, storedMemories) = coroutineScope {
                    val h = async(Dispatchers.IO) { repository.getChatMessagesOnce() }
                    val m = async(Dispatchers.IO) { repository.getMemoriesOnce() }
                    h.await() to m.await()
                }
                withContext(Dispatchers.IO) {
                    repository.addChatMessage(role = "user", text = text)
                }

                val currentSettings = settings.value
                val result = aiService.sendTurn(
                    userText = text,
                    imageBitmap = null,
                    settings = currentSettings,
                    historyMessages = priorHistory,
                    memories = storedMemories,
                    onStreamChunk = { partial -> _streamingReply.value = partial },
                    onToolActivity = { status -> _toolStatus.value = status }
                )

                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                JarvisSoundEffects.playConfirmTone(appContext, currentSettings.soundEffectsEnabled)

                continueAfterSpeech = (fromVoice && currentSettings.continuousConversation) || _isInActiveCall.value
                voiceEngine.speak(result.text, forceSpeak = _isInActiveCall.value)
                withContext(Dispatchers.IO) {
                    repository.addChatMessage(role = "jarvis", text = result.text, toolBadges = result.toolBadges)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini request timed out", e)
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                _errorBanner.value = "My apologies, Sir. The relay timed out before a response arrived."
            } catch (e: CancellationException) {
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process message", e)
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                _errorBanner.value = friendlyErrorMessage(e)
            }
        }
    }

    fun submitVisionImage(uri: Uri, promptText: String = "What am I looking at, Jarvis?") {
        _errorBanner.value = null
        if (!apiKeyStore.hasApiKey()) {
            _errorBanner.value = "Sir, visual analysis requires your Gemini API key. Please add it in Settings > API Key."
            _apiKeyDialogError.value = null
            _showApiKeyOnboardingPrompt.value = true
            return
        }
        if (!isNetworkAvailable()) {
            _errorBanner.value = "Apologies, Sir. Visual analysis requires an active network connection."
            return
        }

        activeRequestJob?.cancel()
        activeRequestJob = viewModelScope.launch {
            _isThinking.value = true
            _streamingReply.value = ""
            _toolStatus.value = "Analyzing visual feed"

            try {
                val (imagePair, priorHistory, storedMemories) = coroutineScope {
                    val imgDef = async(Dispatchers.IO) { loadAndPersistScaledBitmap(uri) }
                    val histDef = async(Dispatchers.IO) { repository.getChatMessagesOnce() }
                    val memDef = async(Dispatchers.IO) { repository.getMemoriesOnce() }
                    Triple(imgDef.await(), histDef.await(), memDef.await())
                }
                val (bitmap, persistedPath) = imagePair
                if (bitmap == null) {
                    _isThinking.value = false
                    _toolStatus.value = null
                    _errorBanner.value = "Apologies, Sir. I could not decode that image."
                    return@launch
                }

                withContext(Dispatchers.IO) {
                    repository.addChatMessage(role = "user", text = promptText, imageUri = persistedPath)
                }

                val currentSettings = settings.value
                val result = aiService.sendTurn(
                    userText = promptText,
                    imageBitmap = bitmap,
                    settings = currentSettings,
                    historyMessages = priorHistory,
                    memories = storedMemories,
                    onStreamChunk = { partial -> _streamingReply.value = partial },
                    onToolActivity = { status -> _toolStatus.value = status }
                )

                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null

                continueAfterSpeech = currentSettings.continuousConversation
                voiceEngine.speak(result.text)
                withContext(Dispatchers.IO) {
                    repository.addChatMessage(role = "jarvis", text = result.text, toolBadges = listOf("Vision") + result.toolBadges)
                }
            } catch (e: TimeoutCancellationException) {
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                _errorBanner.value = "Visual analysis timed out, Sir."
            } catch (e: CancellationException) {
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                throw e
            } catch (e: Exception) {
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                _errorBanner.value = friendlyErrorMessage(e)
            }
        }
    }

    fun submitDocument(uri: Uri, promptText: String = "Summarize and extract the key takeaways from this file, Sir.") {
        _errorBanner.value = null
        if (!apiKeyStore.hasApiKey()) {
            _errorBanner.value = "Sir, document analysis requires your Gemini API key. Please add it in Settings > API Key."
            _apiKeyDialogError.value = null
            _showApiKeyOnboardingPrompt.value = true
            return
        }
        if (!isNetworkAvailable()) {
            _errorBanner.value = "Apologies, Sir. Document analysis requires network connectivity."
            return
        }
        activeRequestJob?.cancel()
        activeRequestJob = viewModelScope.launch {
            _isThinking.value = true
            _streamingReply.value = ""
            _toolStatus.value = "Inspecting document"
            try {
                val (bytes, mime, name) = withContext(Dispatchers.IO) { readUriDocument(uri) }
                if (bytes == null || bytes.size > 18 * 1024 * 1024) {
                    _isThinking.value = false
                    _toolStatus.value = null
                    _errorBanner.value = "File unreadable or exceeds 18MB payload limit, Sir."
                    return@launch
                }
                val memoriesList = repository.getMemoriesOnce()
                repository.addChatMessage(role = "user", text = "Uploaded file '$name': $promptText")
                val result = aiService.sendDocumentTurn(
                    fileBytes = bytes,
                    mimeType = mime,
                    fileName = name,
                    promptText = promptText,
                    settings = settings.value,
                    memories = memoriesList,
                    onStreamChunk = { _streamingReply.value = it }
                )
                repository.addChatMessage(role = "jarvis", text = result.text, toolBadges = result.toolBadges)
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                voiceEngine.speak(result.text)
            } catch (e: CancellationException) {
                _isThinking.value = false
                throw e
            } catch (e: Exception) {
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                _errorBanner.value = friendlyErrorMessage(e)
            }
        }
    }

    // --- Live Camera Commentary ---
    fun openLiveCamera() {
        _liveCommentary.value = "Live optics initialized, Sir."
        _isLiveCameraOpen.value = true
    }

    fun closeLiveCamera() {
        _isLiveCameraOpen.value = false
        _isAnalyzingFrame.value = false
    }

    fun analyzeCameraFrame(bitmap: Bitmap, forceNow: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!forceNow && (_isAnalyzingFrame.value || now - lastLiveFrameMillis < 2600L)) return
        if (!isNetworkAvailable()) return
        lastLiveFrameMillis = now
        _isAnalyzingFrame.value = true
        viewModelScope.launch {
            try {
                val scaled = scaleBitmapForVision(bitmap, 640)
                val obs = aiService.analyzeLiveCameraFrame(scaled)
                if (obs.isNotBlank()) {
                    _liveCommentary.value = obs
                    if (orbState.value != OrbState.SPEAKING) {
                        voiceEngine.speak(obs)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Live camera frame analysis skipped: ${e.message}")
            } finally {
                _isAnalyzingFrame.value = false
            }
        }
    }

    // --- Shared Text & OAuth ---
    fun handleSharedText(text: String) {
        if (text.isBlank()) return
        submitMessage("Summarize this shared text and draft a polished response if appropriate, Sir:\n\n$text")
    }

    fun handleOAuthCallback(uri: Uri) {
        viewModelScope.launch {
            val res = workspaceService.handleOAuthRedirect(uri, settings.value.googleOAuthClientId)
            res.fold(
                onSuccess = {
                    _workspaceResultText.value = it
                    _statusHint.value = it
                },
                onFailure = { _errorBanner.value = it.message ?: "OAuth failed." }
            )
        }
    }

    fun launchGoogleOAuth() {
        val cid = settings.value.googleOAuthClientId
        viewModelScope.launch {
            if (!workspaceService.launchOAuthConsent(cid)) {
                _errorBanner.value = "Please enter your Google OAuth Client ID in Settings first, Sir."
            }
        }
    }

    fun disconnectGoogleOAuth() {
        viewModelScope.launch {
            repository.clearOAuthTokens()
            _inboxItems.value = emptyList()
            _agendaItems.value = emptyList()
            _workspaceResultText.value = "Google Workspace disconnected."
        }
    }

    fun refreshInbox() {
        viewModelScope.launch {
            _isUtilityBusy.value = true
            workspaceService.summarizeUnreadInbox(settings.value).fold(
                onSuccess = { items ->
                    _inboxItems.value = items
                    _workspaceResultText.value = if (items.isEmpty()) "Inbox zero, Sir." else "${items.size} unread messages retrieved."
                },
                onFailure = { _workspaceResultText.value = it.message ?: "Inbox fetch failed." }
            )
            _isUtilityBusy.value = false
        }
    }

    fun refreshAgenda() {
        viewModelScope.launch {
            _isUtilityBusy.value = true
            workspaceService.listAgenda(settings.value).fold(
                onSuccess = { events ->
                    _agendaItems.value = events
                    _workspaceResultText.value = if (events.isEmpty()) "Calendar is clear, Sir." else "${events.size} upcoming events."
                },
                onFailure = { _workspaceResultText.value = it.message ?: "Calendar fetch failed." }
            )
            _isUtilityBusy.value = false
        }
    }

    fun summarizeAndDraftReply(pastedText: String, targetLanguage: String = "English") {
        if (pastedText.isBlank()) return
        viewModelScope.launch {
            _isUtilityBusy.value = true
            try {
                val reply = aiService.generateSummary(
                    "Summarize this message in 2 bullets and provide a polished reply in $targetLanguage addressed appropriately:\n\n$pastedText"
                )
                _workspaceResultText.value = reply
            } catch (e: Exception) {
                _workspaceResultText.value = e.localizedMessage ?: "Failed to summarize text."
            } finally {
                _isUtilityBusy.value = false
            }
        }
    }

    fun launchComposerDeepLink(channel: String, recipient: String, body: String) {
        val target = when (channel.lowercase()) {
            "whatsapp" -> "whatsapp"
            "telegram" -> "telegram"
            "sms" -> "sms:$recipient"
            else -> "mailto:$recipient?subject=${Uri.encode("Message from Sir")}&body=${Uri.encode(body)}"
        }
        val query = if (channel.lowercase() in listOf("whatsapp", "telegram")) body else recipient
        AppLinkHelper.openAppOrLink(appContext, target, query)
    }

    // --- Research Utilities ---
    fun runWikipediaLookup(topic: String) {
        if (topic.isBlank()) return
        viewModelScope.launch {
            _isUtilityBusy.value = true
            researchService.lookupWikipedia(topic).fold(
                onSuccess = { _researchResultText.value = it },
                onFailure = { _researchResultText.value = it.message ?: "Wikipedia lookup failed." }
            )
            _isUtilityBusy.value = false
        }
    }

    fun runCryptoQuote(coin: String) {
        viewModelScope.launch {
            _isUtilityBusy.value = true
            researchService.getCryptoPrice(coin).fold(
                onSuccess = { _researchResultText.value = it },
                onFailure = { _researchResultText.value = it.message ?: "Market lookup failed." }
            )
            _isUtilityBusy.value = false
        }
    }

    fun runFxConvert(amount: Double, from: String, to: String) {
        viewModelScope.launch {
            _isUtilityBusy.value = true
            researchService.convertCurrency(amount, from, to).fold(
                onSuccess = { _researchResultText.value = it },
                onFailure = { _researchResultText.value = it.message ?: "Conversion failed." }
            )
            _isUtilityBusy.value = false
        }
    }

    fun runBriefingNow() {
        submitMessage("Good morning Jarvis, give me my full daily briefing now.")
    }

    // --- Calls CRUD ---
    fun addScheduledCall(title: String, message: String, delayMinutes: Int, recurrence: String, isEmergency: Boolean) {
        viewModelScope.launch {
            repository.scheduleCall(
                ScheduledCallEntity(
                    title = title.trim().ifEmpty { "JARVIS Check-In" },
                    message = message.trim().ifEmpty { "Sir, this is your scheduled JARVIS call." },
                    triggerAtMillis = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L,
                    recurrence = recurrence,
                    isEmergency = isEmergency
                )
            )
        }
    }

    fun toggleScheduledCall(call: ScheduledCallEntity) {
        viewModelScope.launch { repository.updateScheduledCall(call.copy(isEnabled = !call.isEnabled)) }
    }

    fun deleteScheduledCall(id: Long) {
        viewModelScope.launch { repository.deleteScheduledCall(id) }
    }

    fun testIncomingCallNow(call: ScheduledCallEntity) {
        triggerIncomingCall(call)
    }

    // --- Smart Home & Routines ---
    fun addSmartDevice(name: String, provider: String, entityIdOrUrl: String, commandType: String) {
        viewModelScope.launch {
            repository.addSmartDevice(
                SmartDeviceEntity(
                    name = name.trim(),
                    provider = provider,
                    entityIdOrUrl = entityIdOrUrl.trim(),
                    commandType = commandType
                )
            )
        }
    }

    fun triggerSmartDevice(device: SmartDeviceEntity, action: String = "toggle") {
        viewModelScope.launch {
            val res = smartHomeService.controlDevice(device, action, settings.value)
            res.fold(
                onSuccess = { msg ->
                    val nextOn = when (action) {
                        "on" -> true
                        "off" -> false
                        else -> !device.isOn
                    }
                    repository.updateSmartDevice(device.copy(isOn = nextOn, lastState = msg))
                    JarvisSoundEffects.playConfirmTone(appContext, settings.value.soundEffectsEnabled)
                },
                onFailure = { _errorBanner.value = it.message ?: "Device command failed." }
            )
        }
    }

    fun deleteSmartDevice(id: Long) {
        viewModelScope.launch { repository.deleteSmartDevice(id) }
    }

    fun addRoutine(name: String, phrase: String, actions: String, modeId: String) {
        viewModelScope.launch {
            repository.addRoutine(RoutineEntity(name = name, triggerPhrase = phrase, actionsSummary = actions, targetMode = modeId))
        }
    }

    fun runRoutine(routine: RoutineEntity) {
        viewModelScope.launch {
            if (routine.targetMode.isNotBlank()) {
                repository.setMode(JarvisMode.fromId(routine.targetMode))
            }
            submitMessage("Run routine '${routine.name}': ${routine.actionsSummary}")
        }
    }

    fun deleteRoutine(id: Long) {
        viewModelScope.launch { repository.deleteRoutine(id) }
    }

    // --- Productivity CRUD ---
    fun startPomodoro(minutes: Int = 25, label: String = "Deep Work") {
        viewModelScope.launch {
            repository.addTimerAlarm("POMODORO", label, System.currentTimeMillis() + minutes * 60_000L, minutes * 60L)
            JarvisSoundEffects.playConfirmTone(appContext, settings.value.soundEffectsEnabled)
        }
    }

    fun addHabit(name: String) { viewModelScope.launch { repository.addHabit(name) } }
    fun checkInHabit(habit: HabitEntity) { viewModelScope.launch { repository.checkInHabit(habit) } }
    fun deleteHabit(id: Long) { viewModelScope.launch { repository.deleteHabit(id) } }

    fun addExpense(amount: Double, currency: String, category: String, description: String) {
        viewModelScope.launch { repository.addExpense(amount, currency, category, description) }
    }
    fun deleteExpense(id: Long) { viewModelScope.launch { repository.deleteExpense(id) } }

    fun addShoppingItem(name: String, qty: String) { viewModelScope.launch { repository.addShoppingItem(name, qty) } }
    fun toggleShoppingItem(item: ShoppingItemEntity) { viewModelScope.launch { repository.toggleShoppingItem(item) } }
    fun deleteShoppingItem(id: Long) { viewModelScope.launch { repository.deleteShoppingItem(id) } }

    fun addGoal(title: String, targetDays: Int) { viewModelScope.launch { repository.addGoal(title, targetDays) } }
    fun incrementGoal(goal: GoalEntity) { viewModelScope.launch { repository.incrementGoalStreak(goal) } }
    fun deleteGoal(id: Long) { viewModelScope.launch { repository.deleteGoal(id) } }

    fun addJournalEntry(content: String) { viewModelScope.launch { repository.addJournalEntry(content) } }
    fun summarizeTodayJournal() {
        viewModelScope.launch {
            val entries = repository.getJournalEntriesOnce()
            if (entries.isEmpty()) return@launch
            val combined = entries.take(5).joinToString("\n") { "${it.dateKey}: ${it.content}" }
            _isUtilityBusy.value = true
            try {
                val summary = aiService.generateSummary("Summarize Sir's recent journal reflections in 3 empathetic, sharp sentences:\n$combined")
                val latest = entries.first()
                repository.updateJournalEntry(latest.copy(aiSummary = summary))
            } catch (e: Exception) {
                _errorBanner.value = e.localizedMessage ?: "Summary failed."
            } finally {
                _isUtilityBusy.value = false
            }
        }
    }
    fun deleteJournalEntry(id: Long) { viewModelScope.launch { repository.deleteJournalEntry(id) } }

    fun startMeetingRecording(title: String) {
        activeCallRecordingTitle = title.ifBlank { "Meeting" }
        voiceEngine.startMeetingRecording(activeCallRecordingTitle)
    }

    fun stopAndSummarizeMeeting() {
        val result = voiceEngine.stopMeetingRecording() ?: return
        val (path, durationSec) = result
        viewModelScope.launch {
            val id = repository.addMeetingRecording(
                MeetingRecordingEntity(title = activeCallRecordingTitle, audioPath = path, durationSeconds = durationSec)
            )
            try {
                val file = File(path)
                val bytes = withContext(Dispatchers.IO) { file.readBytes() }
                if (bytes.size < 16 * 1024 * 1024) {
                    val reply = aiService.sendDocumentTurn(
                        fileBytes = bytes,
                        mimeType = "audio/mp4",
                        fileName = file.name,
                        promptText = "Provide a clean transcript and 3-bullet action summary of this recorded meeting.",
                        settings = settings.value,
                        memories = emptyList(),
                        onStreamChunk = {}
                    )
                    repository.updateMeetingRecording(
                        MeetingRecordingEntity(
                            id = id,
                            title = activeCallRecordingTitle,
                            audioPath = path,
                            durationSeconds = durationSec,
                            transcript = reply.text,
                            summary = reply.text
                        )
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Meeting transcription failed: ${e.message}")
            }
        }
    }

    fun deleteMeetingRecording(id: Long) {
        viewModelScope.launch {
            val match = repository.getMeetingRecordingsOnce().firstOrNull { it.id == id }
            if (match != null && match.audioPath.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    runCatching { File(match.audioPath).delete() }
                }
            }
            repository.deleteMeetingRecording(id)
        }
    }

    fun triggerWeeklyReview() {
        submitMessage("Run my weekly review right now, Jarvis, covering tasks, habits, expenses, and journal highlights.")
    }

    // --- Export / Import JSON ---
    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) { repository.exportMemoriesJson() }
    fun importBackupJson(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                }
                val count = repository.importMemoriesJson(text)
                _statusHint.value = "Imported $count entries into core memory, Sir."
            } catch (e: Exception) {
                _errorBanner.value = "Import failed: ${e.localizedMessage}"
            }
        }
    }

    // --- Media Helpers ---
    fun createCameraCaptureUri(): Uri {
        val dir = File(appContext.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "jarvis_capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
    }

    private fun readUriDocument(uri: Uri): Triple<ByteArray?, String, String> {
        val mime = appContext.contentResolver.getType(uri) ?: "application/octet-stream"
        var name = "document"
        appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                name = cursor.getString(idx) ?: name
            }
        }
        val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        return Triple(bytes, mime, name)
    }

    private fun loadAndPersistScaledBitmap(uri: Uri): Pair<Bitmap?, String?> {
        val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null to null
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val maxDim = 1024
        var sampleSize = 1
        while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sampleSize })
            ?: return null to null
        val scaled = scaleBitmapForVision(decoded, maxDim)
        val imagesDir = File(appContext.filesDir, "images").apply { mkdirs() }
        val outFile = File(imagesDir, "${UUID.randomUUID()}.jpg")
        FileOutputStream(outFile).use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return scaled to Uri.fromFile(outFile).toString()
    }

    private fun scaleBitmapForVision(bmp: Bitmap, maxDim: Int): Bitmap {
        if (bmp.width <= maxDim && bmp.height <= maxDim) return bmp
        val scale = minOf(maxDim.toFloat() / bmp.width, maxDim.toFloat() / bmp.height)
        val matrix = Matrix().apply { postScale(scale, scale) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun friendlyErrorMessage(e: Exception): String {
        return when (e) {
            is MissingApiKeyException ->
                "Sir, no Gemini API key is configured yet. Please paste your API key in Settings > API Key."
            is InvalidApiKeyException ->
                "Apologies, Sir. That Gemini API key was rejected as invalid or unauthorized. Please check or replace it in Settings > API Key."
            is QuotaExceededException ->
                "Apologies, Sir. Your Gemini API quota or rate limit has been exceeded. Please wait briefly or check your Google AI Studio quota."
            is OfflineException ->
                "Apologies, Sir. Unable to reach Gemini servers—you appear to be offline. Local notes, tasks, and memories remain available."
            is TimeoutException ->
                "My apologies, Sir. The Gemini relay timed out before a response arrived. Please try again."
            is ModelNotFoundException ->
                "Apologies, Sir. Model '${e.modelId}' is unavailable for your API key. Try selecting a different model in Settings."
            is ServerException ->
                "Apologies, Sir. Gemini returned a server error (HTTP ${e.statusCode}). Please retry shortly."
            else -> {
                val raw = e.localizedMessage.orEmpty()
                "My apologies, Sir. Something went awry: ${raw.ifBlank { "Unknown communication error." }}"
            }
        }
    }

    fun dismissError() { _errorBanner.value = null }
    fun dismissStatusHint() { _statusHint.value = null }
    fun dismissAlert() { _triggeredAlert.value = null }
    fun cancelTimer(id: Long) { viewModelScope.launch { repository.deleteTimerAlarm(id) } }

    // --- Notes / Tasks / Memory ---
    fun addNote(title: String, content: String) { viewModelScope.launch { repository.addNote(title, content) } }
    fun updateNote(note: NoteEntity) { viewModelScope.launch { repository.updateNote(note) } }
    fun deleteNote(id: Long) { viewModelScope.launch { repository.deleteNote(id) } }
    fun addTask(title: String, priority: String) { viewModelScope.launch { repository.addTask(title, priority) } }
    fun toggleTask(task: TaskEntity) { viewModelScope.launch { repository.toggleTask(task) } }
    fun deleteTask(id: Long) { viewModelScope.launch { repository.deleteTask(id) } }
    fun addMemory(fact: String, category: String) { viewModelScope.launch { repository.addMemory(fact, category) } }
    fun updateMemory(entry: MemoryEntryEntity) { viewModelScope.launch { repository.updateMemory(entry) } }
    fun deleteMemory(id: Long) { viewModelScope.launch { repository.deleteMemory(id) } }

    // --- Settings Delegates ---
    fun setLanguage(language: JarvisLanguage) { viewModelScope.launch { repository.setLanguage(language) } }
    fun setVoiceName(voiceName: String) { viewModelScope.launch { repository.setVoiceName(voiceName) } }
    fun setTtsEngine(engine: JarvisTtsEngine) { viewModelScope.launch { repository.setTtsEngine(engine) } }
    fun setGeminiVoice(voice: GeminiPrebuiltVoice) { viewModelScope.launch { repository.setGeminiVoice(voice) } }
    fun setSpeechRate(rate: Float) { viewModelScope.launch { repository.setSpeechRate(rate) } }
    fun setSpeechPitch(pitch: Float) { viewModelScope.launch { repository.setSpeechPitch(pitch) } }
    fun setElevenLabsConfig(key: String, voiceId: String) {
        viewModelScope.launch {
            repository.setElevenLabsConfig(key, voiceId)
            _statusHint.value = "ElevenLabs voice configuration saved, Sir."
        }
    }
    fun setModel(model: JarvisGeminiModel) { viewModelScope.launch { repository.setModel(model) } }
    fun setTheme(variant: JarvisThemeVariant) { viewModelScope.launch { repository.setTheme(variant) } }
    fun setMode(mode: JarvisMode) { viewModelScope.launch { repository.setMode(mode) } }
    fun setContinuousConversation(enabled: Boolean) { viewModelScope.launch { repository.setContinuousConversation(enabled) } }
    fun setSoundEffectsEnabled(enabled: Boolean) { viewModelScope.launch { repository.setSoundEffectsEnabled(enabled) } }
    fun setHapticsEnabled(enabled: Boolean) { viewModelScope.launch { repository.setHapticsEnabled(enabled) } }
    fun setBatteryWarningsEnabled(enabled: Boolean) { viewModelScope.launch { repository.setBatteryWarningsEnabled(enabled) } }
    fun setSmartHomeEnabled(enabled: Boolean) { viewModelScope.launch { repository.setSmartHomeEnabled(enabled) } }
    fun setWorkspaceEnabled(enabled: Boolean) { viewModelScope.launch { repository.setWorkspaceEnabled(enabled) } }
    fun setHomeAssistantConfig(url: String, token: String) {
        viewModelScope.launch {
            repository.setHomeAssistantConfig(url, token)
            _statusHint.value = "Home Assistant credentials saved, Sir."
        }
    }
    fun setHueConfig(ip: String, user: String) {
        viewModelScope.launch {
            repository.setHueConfig(ip, user)
            _statusHint.value = "Philips Hue bridge settings saved, Sir."
        }
    }
    fun setOAuthClientId(clientId: String) {
        viewModelScope.launch {
            repository.setOAuthClientId(clientId)
            _statusHint.value = "Google OAuth Client ID saved, Sir."
        }
    }
    fun savePin(pin: String) {
        viewModelScope.launch {
            repository.setPinHash(if (pin.isBlank()) "" else SecurityHelper.hashPin(pin))
            _statusHint.value = if (pin.isBlank()) "Security PIN removed." else "Security PIN updated, Sir."
        }
    }
    fun openApiKeyPrompt() {
        _apiKeyDialogError.value = null
        _showApiKeyOnboardingPrompt.value = true
    }

    fun dismissApiKeyPrompt() {
        apiKeyStore.markInitialPromptShown()
        _apiKeyDialogError.value = null
        _showApiKeyOnboardingPrompt.value = false
    }

    fun openGoogleAiStudioKeyPage() {
        AppLinkHelper.openAppOrLink(appContext, "https://aistudio.google.com/apikey", null)
    }

    fun saveAndVerifyApiKey(rawKey: String, fromOnboarding: Boolean = false) {
        val clean = GeminiApiKeyStore.sanitizeKeyInput(rawKey)
        if (clean.isEmpty()) {
            val msg = "Please paste a valid Gemini API key first, Sir."
            if (fromOnboarding) _apiKeyDialogError.value = msg else _errorBanner.value = msg
            return
        }
        if (!isNetworkAvailable()) {
            apiKeyStore.saveApiKey(clean)
            apiKeyStore.markInitialPromptShown()
            _hasApiKey.value = true
            _maskedApiKey.value = apiKeyStore.getMaskedKeyPreview()
            _apiKeyDialogError.value = null
            if (fromOnboarding) _showApiKeyOnboardingPrompt.value = false
            _errorBanner.value = null
            _statusHint.value = "API key encrypted and stored locally, Sir, though we appear offline so I could not verify it yet."
            return
        }
        viewModelScope.launch {
            _isVerifyingApiKey.value = true
            _apiKeyDialogError.value = null
            _errorBanner.value = null
            val res = restClient.verifyApiKey(clean)
            _isVerifyingApiKey.value = false
            res.fold(
                onSuccess = {
                    apiKeyStore.saveApiKey(clean)
                    apiKeyStore.markInitialPromptShown()
                    _hasApiKey.value = true
                    _maskedApiKey.value = apiKeyStore.getMaskedKeyPreview()
                    _apiKeyDialogError.value = null
                    _errorBanner.value = null
                    _showApiKeyOnboardingPrompt.value = false
                    _statusHint.value = "Gemini API key encrypted and verified, Sir. Neural uplink active."
                    JarvisSoundEffects.playConfirmTone(appContext, settings.value.soundEffectsEnabled)
                },
                onFailure = { err ->
                    val ex = err as? Exception ?: Exception(err.localizedMessage)
                    val friendly = friendlyErrorMessage(ex)
                    if (ex is QuotaExceededException || ex is OfflineException || ex is TimeoutException) {
                        apiKeyStore.saveApiKey(clean)
                        apiKeyStore.markInitialPromptShown()
                        _hasApiKey.value = true
                        _maskedApiKey.value = apiKeyStore.getMaskedKeyPreview()
                        if (fromOnboarding) _showApiKeyOnboardingPrompt.value = false
                    }
                    if (fromOnboarding && ex is InvalidApiKeyException) {
                        _apiKeyDialogError.value = friendly
                    } else {
                        _errorBanner.value = friendly
                    }
                }
            )
        }
    }

    fun testApiKey(candidateInput: String? = null) {
        val clean = GeminiApiKeyStore.sanitizeKeyInput(candidateInput.orEmpty())
            .ifBlank { apiKeyStore.getApiKey() }
        if (clean.isEmpty()) {
            _errorBanner.value = "Sir, no Gemini API key is entered or saved yet."
            return
        }
        if (!isNetworkAvailable()) {
            _errorBanner.value = "Apologies, Sir. We appear to be offline and cannot test the API key right now."
            return
        }
        viewModelScope.launch {
            _isVerifyingApiKey.value = true
            _errorBanner.value = null
            val res = restClient.verifyApiKey(clean)
            _isVerifyingApiKey.value = false
            res.fold(
                onSuccess = { msg -> _statusHint.value = msg },
                onFailure = { err ->
                    _errorBanner.value = friendlyErrorMessage(err as? Exception ?: Exception(err.localizedMessage))
                }
            )
        }
    }

    fun removeApiKey() {
        apiKeyStore.clearApiKey()
        _hasApiKey.value = false
        _maskedApiKey.value = ""
        _errorBanner.value = null
        _statusHint.value = "Gemini API key removed from encrypted storage, Sir."
    }
    fun setBiometricEnabled(enabled: Boolean) { viewModelScope.launch { repository.setBiometricEnabled(enabled) } }
    fun setVoiceConfirmSensitive(enabled: Boolean) { viewModelScope.launch { repository.setVoiceConfirmSensitive(enabled) } }
    fun clearChatHistory() { viewModelScope.launch { repository.clearChatHistory() } }
    fun clearAllData() {
        viewModelScope.launch {
            voiceEngine.stopSpeaking()
            voiceEngine.stopActiveListening()
            withContext(Dispatchers.IO) {
                runCatching { File(appContext.filesDir, "meetings").deleteRecursively() }
                runCatching { File(appContext.filesDir, "images").deleteRecursively() }
                runCatching { File(appContext.cacheDir, "camera").deleteRecursively() }
            }
            repository.clearAllData()
            _isLocked.value = false
            _statusHint.value = "All local data cleared, Sir."
        }
    }

    override fun onCleared() {
        super.onCleared()
        JarvisSoundEffects.stopIncomingCallRing(appContext)
        voiceEngine.release()
    }
}
