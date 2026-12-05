package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.JarvisAiService
import com.example.data.local.ChatMessageEntity
import com.example.data.local.JarvisDatabase
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.NoteEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TimerAlarmEntity
import com.example.data.prefs.JarvisGeminiModel
import com.example.data.prefs.JarvisLanguage
import com.example.data.prefs.JarvisSettings
import com.example.data.prefs.SettingsRepository
import com.example.data.repository.JarvisRepository
import com.example.tools.JarvisNotificationHelper
import com.example.tools.WeatherService
import com.example.voice.JarvisVoiceEngine
import com.example.voice.VoiceOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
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
    private val repository = JarvisRepository(database.jarvisDao(), settingsRepo)
    private val weatherService = WeatherService(appContext)
    private val aiService = JarvisAiService(appContext, repository, weatherService)

    private var continueAfterSpeech = false
    private var activeRequestJob: Job? = null

    lateinit var voiceEngine: JarvisVoiceEngine
        private set

    init {
        voiceEngine = JarvisVoiceEngine(
            context = appContext,
            onTranscriptReady = { transcript ->
                submitMessage(transcript, fromVoice = true)
            },
            onWakePhraseDetected = {
                _statusHint.value = "Listening, Sir..."
                voiceEngine.startActiveListening()
            },
            onSpeechCompleted = {
                if (continueAfterSpeech && settings.value.continuousConversation) {
                    continueAfterSpeech = false
                    voiceEngine.startActiveListening()
                } else {
                    continueAfterSpeech = false
                    voiceEngine.resumeWakeIfDesired()
                }
            },
            onVoiceError = { message ->
                _errorBanner.value = message
            }
        )
    }

    val settings: StateFlow<JarvisSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, JarvisSettings())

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

    val availableVoices: StateFlow<List<VoiceOption>> = voiceEngine.availableVoices
    val partialTranscript: StateFlow<String> = voiceEngine.partialTranscript
    val rmsLevel: StateFlow<Float> = voiceEngine.rmsLevel
    val isWakeActive: StateFlow<Boolean> = voiceEngine.isWakeActive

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

    private val _triggeredAlert = MutableStateFlow<TriggeredAlert?>(null)
    val triggeredAlert: StateFlow<TriggeredAlert?> = _triggeredAlert.asStateFlow()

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
        startTimerTicker()
    }

    private fun observeSettingsForVoice() {
        viewModelScope.launch {
            settings.collect { s ->
                voiceEngine.updateSettings(s.language, s.voiceName, s.speechRate)
                voiceEngine.setWakePhraseMode(s.wakePhraseEnabled)
            }
        }
    }

    private fun startTimerTicker() {
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _nowMillis.value = now
                val due = activeTimers.value.filter { !it.isCompleted && it.triggerAtMillis <= now }
                for (item in due) {
                    repository.markTimerCompleted(item.id)
                    val title = if (item.type == "ALARM") "Alarm: ${item.label}" else "Timer Complete: ${item.label}"
                    val message = "Pardon the interruption, Sir. Your ${item.type.lowercase()} '${item.label}' has concluded."
                    JarvisNotificationHelper.notifyTimerOrAlarmTriggered(appContext, item.id, title, message)
                    _triggeredAlert.value = TriggeredAlert(item.id, title, message)
                    if (orbState.value == OrbState.IDLE) {
                        voiceEngine.speak(message)
                    }
                }
                delay(1000L)
            }
        }
    }

    fun onOrbTapped(hasAudioPermission: Boolean, requestAudioPermission: () -> Unit) {
        _errorBanner.value = null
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
                    voiceEngine.startActiveListening()
                }
            }
        }
    }

    fun onAudioPermissionResult(granted: Boolean) {
        if (granted) {
            _errorBanner.value = null
            voiceEngine.startActiveListening()
        } else {
            _errorBanner.value = "Apologies, Sir. Microphone access is required for voice commands, though you may type below."
        }
    }

    fun onCameraPermissionDenied() {
        _errorBanner.value = "Apologies, Sir. Camera access is needed to snap a photo, though you may pick an image from your gallery."
    }

    fun onWakePhraseToggled(enabled: Boolean, hasAudioPermission: Boolean, requestAudioPermission: () -> Unit) {
        if (enabled && !hasAudioPermission) {
            requestAudioPermission()
            return
        }
        viewModelScope.launch {
            repository.setWakePhraseEnabled(enabled)
        }
    }

    fun submitMessage(rawText: String, fromVoice: Boolean = false) {
        val text = rawText.trim()
        if (text.isEmpty()) return

        _errorBanner.value = null
        _statusHint.value = null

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
                val priorHistory = repository.getChatMessagesOnce()
                val storedMemories = repository.getMemoriesOnce()
                repository.addChatMessage(role = "user", text = text)

                val currentSettings = settings.value
                val result = aiService.sendTurn(
                    userText = text,
                    imageBitmap = null,
                    selectedModel = currentSettings.model,
                    language = currentSettings.language,
                    historyMessages = priorHistory,
                    memories = storedMemories,
                    onStreamChunk = { partial ->
                        _streamingReply.value = partial
                    },
                    onToolActivity = { status ->
                        _toolStatus.value = status
                    }
                )

                repository.addChatMessage(
                    role = "jarvis",
                    text = result.text,
                    toolBadges = result.toolBadges
                )
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null

                continueAfterSpeech = fromVoice && currentSettings.continuousConversation
                voiceEngine.speak(result.text)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini request timed out", e)
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                _errorBanner.value = "My apologies, Sir. The relay timed out before a response arrived. Please try again."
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
                val (bitmap, persistedPath) = withContext(Dispatchers.IO) {
                    loadAndPersistScaledBitmap(uri)
                }
                if (bitmap == null) {
                    _isThinking.value = false
                    _toolStatus.value = null
                    _errorBanner.value = "Apologies, Sir. I could not decode that image."
                    return@launch
                }

                val priorHistory = repository.getChatMessagesOnce()
                val storedMemories = repository.getMemoriesOnce()
                repository.addChatMessage(
                    role = "user",
                    text = promptText,
                    imageUri = persistedPath
                )

                val currentSettings = settings.value
                val result = aiService.sendTurn(
                    userText = promptText,
                    imageBitmap = bitmap,
                    selectedModel = currentSettings.model,
                    language = currentSettings.language,
                    historyMessages = priorHistory,
                    memories = storedMemories,
                    onStreamChunk = { partial ->
                        _streamingReply.value = partial
                    },
                    onToolActivity = { status ->
                        _toolStatus.value = status
                    }
                )

                repository.addChatMessage(
                    role = "jarvis",
                    text = result.text,
                    toolBadges = listOf("Vision") + result.toolBadges
                )
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null

                continueAfterSpeech = currentSettings.continuousConversation
                voiceEngine.speak(result.text)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Vision request timed out", e)
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                _errorBanner.value = "My apologies, Sir. Visual analysis timed out. Please try once more."
            } catch (e: CancellationException) {
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Vision request failed", e)
                _isThinking.value = false
                _streamingReply.value = ""
                _toolStatus.value = null
                _errorBanner.value = friendlyErrorMessage(e)
            }
        }
    }

    fun createCameraCaptureUri(): Uri {
        val dir = File(appContext.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "jarvis_capture_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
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
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null to null

        val scaled = if (decoded.width > maxDim || decoded.height > maxDim) {
            val scale = minOf(maxDim.toFloat() / decoded.width, maxDim.toFloat() / decoded.height)
            val matrix = Matrix().apply { postScale(scale, scale) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        } else {
            decoded
        }

        val imagesDir = File(appContext.filesDir, "images").apply { mkdirs() }
        val outFile = File(imagesDir, "${UUID.randomUUID()}.jpg")
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, fos)
        }
        return scaled to Uri.fromFile(outFile).toString()
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun friendlyErrorMessage(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        return when {
            raw.contains("403", ignoreCase = true) || raw.contains("App Check", ignoreCase = true) ->
                "Apologies, Sir. Security attestation (App Check) was declined: $raw"
            raw.contains("429", ignoreCase = true) || raw.contains("quota", ignoreCase = true) ->
                "Apologies, Sir. We have reached our current Gemini rate limit. Please try again shortly."
            else -> "My apologies, Sir. Something went awry: ${raw.ifBlank { "Unknown communication error." }}"
        }
    }

    fun dismissError() {
        _errorBanner.value = null
    }

    fun dismissAlert() {
        _triggeredAlert.value = null
    }

    fun cancelTimer(id: Long) {
        viewModelScope.launch { repository.deleteTimerAlarm(id) }
    }

    // --- Notes CRUD ---
    fun addNote(title: String, content: String) {
        viewModelScope.launch { repository.addNote(title, content) }
    }

    fun updateNote(note: NoteEntity) {
        viewModelScope.launch { repository.updateNote(note) }
    }

    fun deleteNote(id: Long) {
        viewModelScope.launch { repository.deleteNote(id) }
    }

    // --- Tasks CRUD ---
    fun addTask(title: String, priority: String) {
        viewModelScope.launch { repository.addTask(title, priority) }
    }

    fun toggleTask(task: TaskEntity) {
        viewModelScope.launch { repository.toggleTask(task) }
    }

    fun deleteTask(id: Long) {
        viewModelScope.launch { repository.deleteTask(id) }
    }

    // --- Memory CRUD ---
    fun addMemory(fact: String, category: String) {
        viewModelScope.launch { repository.addMemory(fact, category) }
    }

    fun updateMemory(entry: MemoryEntryEntity) {
        viewModelScope.launch { repository.updateMemory(entry) }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { repository.deleteMemory(id) }
    }

    // --- Settings ---
    fun setLanguage(language: JarvisLanguage) {
        viewModelScope.launch { repository.setLanguage(language) }
    }

    fun setVoiceName(voiceName: String) {
        viewModelScope.launch { repository.setVoiceName(voiceName) }
    }

    fun setSpeechRate(rate: Float) {
        viewModelScope.launch { repository.setSpeechRate(rate) }
    }

    fun setModel(model: JarvisGeminiModel) {
        viewModelScope.launch { repository.setModel(model) }
    }

    fun setContinuousConversation(enabled: Boolean) {
        viewModelScope.launch { repository.setContinuousConversation(enabled) }
    }

    fun clearChatHistory() {
        viewModelScope.launch { repository.clearChatHistory() }
    }

    fun clearAllData() {
        viewModelScope.launch {
            voiceEngine.stopSpeaking()
            voiceEngine.stopActiveListening()
            repository.clearAllData()
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
    }
}
