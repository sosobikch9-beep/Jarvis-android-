package com.example.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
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
import com.example.core.ensureAppCheckTokenReady
import com.example.core.isAppCheckRecentlyFailed
import com.example.data.prefs.GeminiPrebuiltVoice
import com.example.data.prefs.JarvisLanguage
import com.example.data.prefs.JarvisMode
import com.example.data.prefs.JarvisTtsEngine
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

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
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activeAudioTrack: AudioTrack? = null
    private var activeTtsJob: Job? = null
    private val geminiTtsCache = ConcurrentHashMap<String, com.google.firebase.ai.GenerativeModel>()

    private var mediaRecorder: MediaRecorder? = null
    private var currentRecordingPath: String? = null
    private var recordingStartMillis: Long = 0L

    private var currentLanguage: JarvisLanguage = JarvisLanguage.ENGLISH
    private var currentVoiceName: String = ""
    private var currentTtsEngine: JarvisTtsEngine = JarvisTtsEngine.GEMINI_TTS
    private var currentGeminiVoice: GeminiPrebuiltVoice = GeminiPrebuiltVoice.CHARON
    private var currentSpeechRate: Float = 1.05f
    private var currentSpeechPitch: Float = 0.94f
    private var currentElevenKey: String = ""
    private var currentElevenVoiceId: String = ""
    private var currentMode: JarvisMode = JarvisMode.STANDARD

    private var isActiveListening = false
    private var isWakeListening = false
    private var wakeModeWanted = false
    @Volatile
    private var isReleased = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isWakeActive = MutableStateFlow(false)
    val isWakeActive: StateFlow<Boolean> = _isWakeActive.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(true)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _isRecordingMeeting = MutableStateFlow(false)
    val isRecordingMeeting: StateFlow<Boolean> = _isRecordingMeeting.asStateFlow()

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
                Log.w(TAG, "TextToSpeech init failed with status $status")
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

    fun updateSettings(
        language: JarvisLanguage,
        voiceName: String,
        ttsEngine: JarvisTtsEngine,
        geminiVoice: GeminiPrebuiltVoice,
        speechRate: Float,
        speechPitch: Float,
        elevenLabsKey: String,
        elevenLabsVoiceId: String,
        mode: JarvisMode
    ) {
        val langChanged = currentLanguage != language
        currentLanguage = language
        currentVoiceName = voiceName
        currentTtsEngine = ttsEngine
        currentGeminiVoice = geminiVoice
        currentSpeechRate = speechRate.coerceIn(0.6f, 1.8f)
        currentSpeechPitch = speechPitch.coerceIn(0.7f, 1.4f)
        currentElevenKey = elevenLabsKey
        currentElevenVoiceId = elevenLabsVoiceId
        currentMode = mode
        if (ttsReady) {
            applyTtsSettings()
            if (langChanged) {
                refreshAvailableVoices()
            }
        }
    }

    private fun applyTtsSettings(overrideLocale: Locale? = null) {
        val engine = tts ?: return
        val locale = overrideLocale ?: Locale.forLanguageTag(currentLanguage.speechLocaleTag)
        engine.language = locale
        engine.setSpeechRate(currentSpeechRate)
        engine.setPitch(currentSpeechPitch)
        if (overrideLocale == null && currentVoiceName.isNotBlank()) {
            val matchedVoice: Voice? = engine.voices?.firstOrNull { it.name == currentVoiceName }
            if (matchedVoice != null) {
                engine.voice = matchedVoice
            }
        }
    }

    private fun refreshAvailableVoices() {
        val engine = tts ?: return
        val langPrefix = if (currentLanguage == JarvisLanguage.AUTO) "en" else currentLanguage.code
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

    fun speak(text: String, forceSpeak: Boolean = false) {
        if (!forceSpeak && (currentMode == JarvisMode.STEALTH || currentMode == JarvisMode.SLEEP)) {
            onSpeechCompleted()
            return
        }
        val clean = sanitizeForSpeech(text)
        if (clean.isBlank()) {
            onSpeechCompleted()
            return
        }
        stopListeningInternal()
        stopAudioPlaybackOnly()
        _isSpeaking.value = true

        when (currentTtsEngine) {
            JarvisTtsEngine.ELEVEN_LABS if (currentElevenKey.isNotBlank() && currentElevenVoiceId.isNotBlank()) -> {
                activeTtsJob = engineScope.launch {
                    val played = tryElevenLabsTts(clean)
                    if (!played) {
                        withContext(Dispatchers.Main) { speakWithSystemTts(clean) }
                    } else {
                        withContext(Dispatchers.Main) {
                            _isSpeaking.value = false
                            onSpeechCompleted()
                        }
                    }
                }
            }
            JarvisTtsEngine.GEMINI_TTS -> {
                activeTtsJob = engineScope.launch {
                    val played = tryGeminiTts(clean)
                    if (!played) {
                        withContext(Dispatchers.Main) { speakWithSystemTts(clean) }
                    } else {
                        withContext(Dispatchers.Main) {
                            _isSpeaking.value = false
                            onSpeechCompleted()
                        }
                    }
                }
            }
            else -> speakWithSystemTts(clean)
        }
    }

    @OptIn(PublicPreviewAPI::class)
    private fun getCachedGeminiTtsModel(voiceName: String): com.google.firebase.ai.GenerativeModel {
        return geminiTtsCache.getOrPut(voiceName) {
            Firebase.ai.generativeModel(
                modelName = "gemini-3.1-flash-tts-preview",
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(
                        voice = com.google.firebase.ai.type.Voice(voiceName)
                    )
                }
            )
        }
    }

    private suspend fun tryGeminiTts(text: String): Boolean {
        if (isAppCheckRecentlyFailed()) return false
        return try {
            ensureAppCheckTokenReady(context)
            withTimeout(5_000L) {
                val ttsModel = getCachedGeminiTtsModel(currentGeminiVoice.voiceName)
                val response = ttsModel.generateContent("Speak: $text")
                val audioPart = response.candidates.firstOrNull()
                    ?.content?.parts
                    ?.filterIsInstance<InlineDataPart>()
                    ?.firstOrNull()
                    ?: return@withTimeout false

                playPcm24kAudio(audioPart.inlineData)
                true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Gemini TTS unavailable, falling back to system TTS: ${e.message}")
            false
        }
    }

    private suspend fun tryElevenLabsTts(text: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("text", text)
                put("model_id", "eleven_multilingual_v2")
                put("voice_settings", JSONObject().apply {
                    put("stability", 0.55)
                    put("similarity_boost", 0.78)
                })
            }
            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/text-to-speech/${currentElevenVoiceId.trim()}")
                .addHeader("xi-api-key", currentElevenKey.trim())
                .addHeader("Accept", "audio/mpeg")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext false
                val bytes = resp.body?.bytes() ?: return@withContext false
                val tempFile = File(context.cacheDir, "jarvis_el_tts.mp3")
                FileOutputStream(tempFile).use { it.write(bytes) }
                playMp3Suspending(tempFile.absolutePath)
                true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "ElevenLabs TTS failed, falling back: ${e.message}")
            false
        }
    }

    private suspend fun playPcm24kAudio(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty()) return
        val sampleRate = 24_000
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(pcmBytes.size)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            return
        }

        activeAudioTrack = track
        try {
            track.write(pcmBytes, 0, pcmBytes.size)
            track.play()
            val durationMs = (pcmBytes.size.toLong() * 1000L) / (sampleRate * 2L)
            delay(durationMs + 20L)
        } finally {
            if (activeAudioTrack == track) activeAudioTrack = null
            try {
                track.stop()
            } catch (_: Exception) {
            }
            try {
                track.release()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun playMp3Suspending(path: String) {
        withTimeout(45_000L) {
            suspendCancellableCoroutine { cont ->
                val mp = MediaPlayer()
                mediaPlayer = mp
                cont.invokeOnCancellation {
                    if (mediaPlayer == mp) mediaPlayer = null
                    try {
                        mp.stop()
                    } catch (_: Exception) {
                    }
                    try {
                        mp.release()
                    } catch (_: Exception) {
                    }
                }
                try {
                    mp.setDataSource(path)
                    mp.setOnCompletionListener {
                        if (mediaPlayer == mp) mediaPlayer = null
                        try {
                            mp.release()
                        } catch (_: Exception) {
                        }
                        if (cont.isActive) cont.resume(Unit)
                    }
                    mp.setOnErrorListener { _, _, _ ->
                        if (mediaPlayer == mp) mediaPlayer = null
                        try {
                            mp.release()
                        } catch (_: Exception) {
                        }
                        if (cont.isActive) cont.resume(Unit)
                        true
                    }
                    mp.prepare()
                    mp.start()
                } catch (_: Exception) {
                    if (mediaPlayer == mp) mediaPlayer = null
                    try {
                        mp.release()
                    } catch (_: Exception) {
                    }
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
    }

    private fun speakWithSystemTts(clean: String) {
        if (!ttsReady || isReleased) {
            _isSpeaking.value = false
            onSpeechCompleted()
            return
        }
        val detectedLocale = if (currentLanguage == JarvisLanguage.AUTO) detectTextLocale(clean) else null
        applyTtsSettings(overrideLocale = detectedLocale)
        val id = UUID.randomUUID().toString()
        _isSpeaking.value = true
        val status = tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, id) ?: TextToSpeech.ERROR
        if (status == TextToSpeech.ERROR) {
            _isSpeaking.value = false
            onSpeechCompleted()
        }
    }

    private fun detectTextLocale(text: String): Locale {
        return when {
            text.any { it in '\u0600'..'\u06FF' } -> Locale.forLanguageTag("ar-SA")
            text.contains("ñ", ignoreCase = true) || text.contains("¿") || text.contains("¡") ->
                Locale.forLanguageTag("es-ES")
            text.contains("ç", ignoreCase = true) || text.contains("œ", ignoreCase = true) ||
                text.contains("Monsieur", ignoreCase = true) ->
                Locale.forLanguageTag("fr-FR")
            else -> Locale.forLanguageTag("en-GB")
        }
    }

    fun stopSpeaking() {
        stopAudioPlaybackOnly()
        _isSpeaking.value = false
    }

    private fun stopAudioPlaybackOnly() {
        activeTtsJob?.cancel()
        activeTtsJob = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        try {
            activeAudioTrack?.stop()
            activeAudioTrack?.release()
            activeAudioTrack = null
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (_: Exception) {
        }
    }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        if (next && _isListening.value) {
            stopActiveListening()
        } else if (!next && !_isListening.value && !_isSpeaking.value) {
            startActiveListening()
        }
    }

    fun toggleSpeaker() {
        val next = !_isSpeakerOn.value
        _isSpeakerOn.value = next
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.mode = if (next) AudioManager.MODE_NORMAL else AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am?.isSpeakerphoneOn = next
        } catch (_: Exception) {
        }
    }

    fun resetAudioMode() {
        _isSpeakerOn.value = true
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.mode = AudioManager.MODE_NORMAL
        } catch (_: Exception) {
        }
    }

    fun startMeetingRecording(title: String): String? {
        if (!hasRecordPermission()) {
            onVoiceError("Apologies, Sir. Microphone permission is required to record a meeting.")
            return null
        }
        stopMeetingRecording()
        var recorder: MediaRecorder? = null
        return try {
            val dir = File(context.filesDir, "meetings").apply { mkdirs() }
            val file = File(dir, "meeting_${System.currentTimeMillis()}.m4a")
            recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            mediaRecorder = recorder
            currentRecordingPath = file.absolutePath
            recordingStartMillis = System.currentTimeMillis()
            _isRecordingMeeting.value = true
            file.absolutePath
        } catch (e: Exception) {
            try {
                recorder?.release()
            } catch (_: Exception) {
            }
            mediaRecorder = null
            currentRecordingPath = null
            _isRecordingMeeting.value = false
            Log.e(TAG, "Failed to start meeting recording", e)
            onVoiceError("Could not start audio recorder, Sir: ${e.localizedMessage}")
            null
        }
    }

    fun stopMeetingRecording(): Pair<String, Int>? {
        if (!_isRecordingMeeting.value) return null
        val path = currentRecordingPath
        val durationSec = ((System.currentTimeMillis() - recordingStartMillis) / 1000L).toInt().coerceAtLeast(1)
        val recorder = mediaRecorder
        mediaRecorder = null
        currentRecordingPath = null
        _isRecordingMeeting.value = false
        var stoppedCleanly = false
        try {
            recorder?.stop()
            stoppedCleanly = true
        } catch (_: Exception) {
        } finally {
            try {
                recorder?.release()
            } catch (_: Exception) {
            }
        }
        return if (stoppedCleanly && !path.isNullOrBlank()) path to durationSec else null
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
            _isMuted.value = false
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
        if (isReleased) return
        try {
            speechRecognizer?.destroy()
            val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    if (isReleased || speechRecognizer != recognizer) return
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _rmsLevel.value = normalized
                }

                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    if (isReleased || speechRecognizer != recognizer) return
                    _rmsLevel.value = 0f
                }

                override fun onError(error: Int) {
                    if (isReleased || speechRecognizer != recognizer) return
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
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> null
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
                    if (isReleased || speechRecognizer != recognizer) return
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
                    if (isReleased || speechRecognizer != recognizer) return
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
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 2200L)
                } else {
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 850L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 650L)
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
            lower.contains("oye jarvis") ||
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
        isReleased = true
        mainHandler.removeCallbacksAndMessages(null)
        stopListeningInternal()
        stopAudioPlaybackOnly()
        stopMeetingRecording()
        resetAudioMode()
        engineScope.cancel()
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    companion object {
        private val WAKE_TOKEN = Any()
    }
}
