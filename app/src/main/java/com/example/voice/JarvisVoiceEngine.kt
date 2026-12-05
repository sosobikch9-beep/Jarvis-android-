package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.os.HandlerCompat
import com.example.data.prefs.JarvisLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "JarvisVoiceEngine"

data class VoiceOption(
    val name: String,
    val displayLabel: String,
    val localeTag: String
)

class JarvisVoiceEngine(
    private val context: Context,
    private val onTranscriptReady: (String) -> Unit,
    private val onWakePhraseDetected: () -> Unit,
    private val onSpeechCompleted: () -> Unit,
    private val onVoiceError: (String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null

    private var currentLanguage: JarvisLanguage = JarvisLanguage.ENGLISH
    private var currentVoiceName: String = ""
    private var currentSpeechRate: Float = 1.05f

    private var isActiveListening = false
    private var isWakeListening = false
    private var wakeModeWanted = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isWakeActive = MutableStateFlow(false)
    val isWakeActive: StateFlow<Boolean> = _isWakeActive.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    val isSpeechRecognitionAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                applyTtsSettings()
                refreshAvailableVoices()
            } else {
                Log.w(TAG, "TextToSpeech initialization failed with status $status")
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post { _isSpeaking.value = true }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post {
                    _isSpeaking.value = false
                    onSpeechCompleted()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    _isSpeaking.value = false
                    onSpeechCompleted()
                }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post {
                    _isSpeaking.value = false
                    onSpeechCompleted()
                }
            }
        })
    }

    fun updateSettings(language: JarvisLanguage, voiceName: String, speechRate: Float) {
        val langChanged = currentLanguage != language
        currentLanguage = language
        currentVoiceName = voiceName
        currentSpeechRate = speechRate.coerceIn(0.6f, 1.8f)
        if (ttsReady) {
            applyTtsSettings()
            if (langChanged) {
                refreshAvailableVoices()
            }
        }
    }

    private fun applyTtsSettings() {
        val engine = tts ?: return
        val locale = Locale.forLanguageTag(currentLanguage.speechLocaleTag)
        engine.language = locale
        engine.setSpeechRate(currentSpeechRate)
        if (currentVoiceName.isNotBlank()) {
            val matchedVoice: Voice? = engine.voices?.firstOrNull { it.name == currentVoiceName }
            if (matchedVoice != null) {
                engine.voice = matchedVoice
            }
        }
    }

    private fun refreshAvailableVoices() {
        val engine = tts ?: return
        val langPrefix = currentLanguage.code
        val voices = engine.voices
            ?.filter { it.locale.language.equals(langPrefix, ignoreCase = true) && !it.isNetworkConnectionRequired }
            .orEmpty()
            .ifEmpty {
                engine.voices?.filter { it.locale.language.equals(langPrefix, ignoreCase = true) }.orEmpty()
            }
            .sortedBy { it.name }
            .take(15)
            .mapIndexed { idx, voice ->
                val region = voice.locale.country.ifBlank { voice.locale.language.uppercase() }
                val quality = if (voice.quality >= Voice.QUALITY_HIGH) "HD" else "Std"
                VoiceOption(
                    name = voice.name,
                    displayLabel = "Voice ${idx + 1} ($region • $quality)",
                    localeTag = voice.locale.toLanguageTag()
                )
            }
        _availableVoices.value = voices
    }

    fun speak(text: String) {
        val clean = sanitizeForSpeech(text)
        if (clean.isBlank()) {
            onSpeechCompleted()
            return
        }
        stopListeningInternal()
        if (!ttsReady) {
            onSpeechCompleted()
            return
        }
        applyTtsSettings()
        val id = UUID.randomUUID().toString()
        _isSpeaking.value = true
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun stopSpeaking() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun startActiveListening() {
        mainHandler.post {
            if (!hasRecordPermission()) {
                onVoiceError("Apologies, Sir. Microphone permission has not been granted.")
                return@post
            }
            if (!isSpeechRecognitionAvailable) {
                onVoiceError("Apologies, Sir. On-device speech recognition is unavailable on this device. Please use text input below.")
                return@post
            }
            stopSpeaking()
            stopListeningInternal()
            isActiveListening = true
            isWakeListening = false
            _isWakeActive.value = false
            _isListening.value = true
            _partialTranscript.value = ""
            launchRecognizer(isWake = false)
        }
    }

    fun stopActiveListening() {
        mainHandler.post {
            stopListeningInternal()
            if (wakeModeWanted) {
                scheduleWakeRestart(400L)
            }
        }
    }

    fun setWakePhraseMode(enabled: Boolean) {
        wakeModeWanted = enabled
        mainHandler.post {
            if (enabled) {
                if (!isActiveListening && !_isSpeaking.value) {
                    startWakeListeningInternal()
                }
            } else {
                if (isWakeListening) {
                    stopListeningInternal()
                }
                _isWakeActive.value = false
            }
        }
    }

    fun resumeWakeIfDesired() {
        mainHandler.post {
            if (wakeModeWanted && !isActiveListening && !_isSpeaking.value && !isWakeListening) {
                startWakeListeningInternal()
            }
        }
    }

    private fun startWakeListeningInternal() {
        if (!wakeModeWanted || isActiveListening || _isSpeaking.value) return
        if (!hasRecordPermission() || !isSpeechRecognitionAvailable) {
            _isWakeActive.value = false
            return
        }
        stopListeningInternal()
        isWakeListening = true
        isActiveListening = false
        _isWakeActive.value = true
        launchRecognizer(isWake = true)
    }

    private fun scheduleWakeRestart(delayMs: Long) {
        mainHandler.removeCallbacksAndMessages(WAKE_TOKEN)
        HandlerCompat.postDelayed(mainHandler, {
            if (wakeModeWanted && !isActiveListening && !_isSpeaking.value) {
                startWakeListeningInternal()
            }
        }, WAKE_TOKEN, delayMs)
    }

    private fun launchRecognizer(isWake: Boolean) {
        try {
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _rmsLevel.value = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    _rmsLevel.value = 0f
                }

                override fun onError(error: Int) {
                    _rmsLevel.value = 0f
                    if (isWake) {
                        isWakeListening = false
                        _isWakeActive.value = false
                        if (wakeModeWanted && !isActiveListening && !_isSpeaking.value) {
                            val delay = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1200L else 600L
                            scheduleWakeRestart(delay)
                        }
                    } else {
                        isActiveListening = false
                        _isListening.value = false
                        _partialTranscript.value = ""
                        val message = when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                "Apologies, Sir. Microphone permission is required."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Speech service could not reach the network, Sir."
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                null // Silent timeout on no speech
                            else -> "Voice capture encountered an interruption (code $error), Sir."
                        }
                        if (message != null) {
                            onVoiceError(message)
                        }
                        if (wakeModeWanted) {
                            scheduleWakeRestart(500L)
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    _rmsLevel.value = 0f
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val best = matches.firstOrNull().orEmpty().trim()
                    if (isWake) {
                        isWakeListening = false
                        _isWakeActive.value = false
                        if (containsWakePhrase(best)) {
                            onWakePhraseDetected()
                        } else if (wakeModeWanted && !isActiveListening && !_isSpeaking.value) {
                            scheduleWakeRestart(350L)
                        }
                    } else {
                        isActiveListening = false
                        _isListening.value = false
                        _partialTranscript.value = ""
                        if (best.isNotEmpty()) {
                            onTranscriptReady(best)
                        } else if (wakeModeWanted) {
                            scheduleWakeRestart(500L)
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    val partial = matches.firstOrNull().orEmpty().trim()
                    if (isWake) {
                        if (containsWakePhrase(partial)) {
                            stopListeningInternal()
                            onWakePhraseDetected()
                        }
                    } else {
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLanguage.speechLocaleTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                if (isWake) {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3000L)
                }
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch SpeechRecognizer", e)
            isActiveListening = false
            isWakeListening = false
            _isListening.value = false
            _isWakeActive.value = false
            if (!isWake) {
                onVoiceError("Unable to access microphone recognizer, Sir.")
            }
        }
    }

    private fun stopListeningInternal() {
        mainHandler.removeCallbacksAndMessages(WAKE_TOKEN)
        isActiveListening = false
        isWakeListening = false
        _isListening.value = false
        _isWakeActive.value = false
        _rmsLevel.value = 0f
        _partialTranscript.value = ""
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun containsWakePhrase(text: String): Boolean {
        val lower = text.lowercase()
        return lower.contains("hey jarvis") ||
            lower.contains("hi jarvis") ||
            lower.contains("ok jarvis") ||
            lower.contains("jarvis") ||
            lower.contains("dis jarvis") ||
            lower.contains("جارفيس")
    }

    private fun hasRecordPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun sanitizeForSpeech(text: String): String {
        return text
            .replace(Regex("[*_`#>]"), "")
            .replace(Regex("\\[([^\\]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        stopListeningInternal()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    companion object {
        private val WAKE_TOKEN = Any()
    }
}
