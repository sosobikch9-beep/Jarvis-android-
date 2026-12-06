package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.JarvisThemeVariant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.jarvisSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

enum class JarvisLanguage(
    val code: String,
    val displayName: String,
    val speechLocaleTag: String
) {
    AUTO("auto", "Auto-Detect", "en-GB"),
    ENGLISH("en", "English", "en-GB"),
    ARABIC("ar", "العربية (Arabic)", "ar-SA"),
    FRENCH("fr", "Français (French)", "fr-FR"),
    SPANISH("es", "Español (Spanish)", "es-ES");

    companion object {
        fun fromCode(code: String): JarvisLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class JarvisGeminiModel(
    val modelId: String,
    val displayName: String,
    val description: String
) {
    HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        description = "Deep intelligence & complex tasks"
    ),
    FLASH_3_8(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        description = "Balanced reasoning & tools"
    ),
    FLASH_LITE_3_5(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        description = "Ultra-low latency voice & HUD (Default)"
    );

    companion object {
        fun fromId(id: String): JarvisGeminiModel =
            entries.firstOrNull { it.modelId == id } ?: FLASH_LITE_3_5
    }
}

enum class JarvisMode(
    val id: String,
    val label: String,
    val directive: String
) {
    STANDARD("standard", "Standard", "Balanced butler composure and helpfulness."),
    FOCUS("focus", "Focus", "Concise, distraction-free replies; suppress non-urgent chatter."),
    WORK("work", "Work", "Executive, crisp, productivity and schedule oriented."),
    GAMING("gaming", "Gaming", "Ultra-short, rapid-fire tactical answers (1 sentence max)."),
    SLEEP("sleep", "Sleep", "Quiet hours: minimal spoken audio, calming night-briefing tone."),
    TRAVEL("travel", "Travel", "Navigation, weather, local logistics, and itinerary focus."),
    STUDY("study", "Study", "Patient tutor: clear explanations, quizzes, and problem solving."),
    PARTY("party", "Party", "Upbeat, witty host: music playlists, trivia, and fun banter."),
    STEALTH("stealth", "Stealth", "Silent text-only mode: zero spoken audio output.");

    companion object {
        fun fromId(id: String): JarvisMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: STANDARD
    }
}

enum class JarvisTtsEngine(val id: String, val label: String) {
    GEMINI_TTS("gemini_tts", "Gemini TTS (British Butler)"),
    ELEVEN_LABS("eleven_labs", "ElevenLabs Custom Voice"),
    SYSTEM_TTS("system_tts", "Device System TTS");

    companion object {
        fun fromId(id: String): JarvisTtsEngine =
            entries.firstOrNull { it.id == id } ?: GEMINI_TTS
    }
}

enum class GeminiPrebuiltVoice(val voiceName: String, val label: String) {
    CHARON("Charon", "Charon (Deep British Butler)"),
    FENRIR("Fenrir", "Fenrir (Resonant Baritone)"),
    ORUS("Orus", "Orus (Crisp Executive)"),
    PUCK("Puck", "Puck (Witty & Agile)"),
    KORE("Kore", "Kore (Warm Studio)"),
    AOEDE("Aoede", "Aoede (Refined Alto)");

    companion object {
        fun fromName(name: String): GeminiPrebuiltVoice =
            entries.firstOrNull { it.voiceName.equals(name, ignoreCase = true) } ?: CHARON
    }
}

data class JarvisSettings(
    val language: JarvisLanguage = JarvisLanguage.ENGLISH,
    val voiceName: String = "",
    val ttsEngine: JarvisTtsEngine = JarvisTtsEngine.GEMINI_TTS,
    val geminiVoice: GeminiPrebuiltVoice = GeminiPrebuiltVoice.CHARON,
    val speechRate: Float = 1.05f,
    val speechPitch: Float = 0.94f,
    val elevenLabsApiKey: String = "",
    val elevenLabsVoiceId: String = "",
    val model: JarvisGeminiModel = JarvisGeminiModel.FLASH_LITE_3_5,
    val themeVariant: JarvisThemeVariant = JarvisThemeVariant.STARK_BLUE,
    val mode: JarvisMode = JarvisMode.STANDARD,
    val continuousConversation: Boolean = false,
    val wakePhraseEnabled: Boolean = false,
    val soundEffectsEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val batteryWarningsEnabled: Boolean = true,
    val smartHomeEnabled: Boolean = true,
    val workspaceEnabled: Boolean = true,
    val haBaseUrl: String = "",
    val haToken: String = "",
    val hueBridgeIp: String = "",
    val hueUsername: String = "",
    val googleOAuthClientId: String = "",
    val googleAccessToken: String = "",
    val googleRefreshToken: String = "",
    val googleTokenExpiryMillis: Long = 0L,
    val pinHash: String = "",
    val biometricEnabled: Boolean = false,
    val voiceConfirmSensitive: Boolean = true
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val VOICE_NAME = stringPreferencesKey("voice_name")
        val TTS_ENGINE = stringPreferencesKey("tts_engine")
        val GEMINI_VOICE = stringPreferencesKey("gemini_voice")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val ELEVEN_KEY = stringPreferencesKey("eleven_labs_key")
        val ELEVEN_VOICE = stringPreferencesKey("eleven_labs_voice")
        val MODEL_ID = stringPreferencesKey("gemini_model_id")
        val THEME = stringPreferencesKey("theme_variant")
        val MODE = stringPreferencesKey("jarvis_mode")
        val CONTINUOUS = booleanPreferencesKey("continuous_conversation")
        val WAKE_PHRASE = booleanPreferencesKey("wake_phrase_enabled")
        val SOUND_FX = booleanPreferencesKey("sound_effects_enabled")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val BATTERY_WARN = booleanPreferencesKey("battery_warnings_enabled")
        val SMART_HOME_ON = booleanPreferencesKey("smart_home_enabled")
        val WORKSPACE_ON = booleanPreferencesKey("workspace_enabled")
        val HA_URL = stringPreferencesKey("ha_base_url")
        val HA_TOKEN = stringPreferencesKey("ha_token")
        val HUE_IP = stringPreferencesKey("hue_bridge_ip")
        val HUE_USER = stringPreferencesKey("hue_username")
        val OAUTH_CLIENT_ID = stringPreferencesKey("google_oauth_client_id")
        val OAUTH_ACCESS = stringPreferencesKey("google_access_token")
        val OAUTH_REFRESH = stringPreferencesKey("google_refresh_token")
        val OAUTH_EXPIRY = longPreferencesKey("google_token_expiry")
        val OAUTH_CODE_VERIFIER = stringPreferencesKey("google_oauth_code_verifier")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val VOICE_CONFIRM = booleanPreferencesKey("voice_confirm_sensitive")
    }

    val settingsFlow: Flow<JarvisSettings> = context.jarvisSettingsStore.data.map { p ->
        JarvisSettings(
            language = JarvisLanguage.fromCode(p[Keys.LANGUAGE] ?: JarvisLanguage.ENGLISH.code),
            voiceName = p[Keys.VOICE_NAME] ?: "",
            ttsEngine = JarvisTtsEngine.fromId(p[Keys.TTS_ENGINE] ?: JarvisTtsEngine.GEMINI_TTS.id),
            geminiVoice = GeminiPrebuiltVoice.fromName(p[Keys.GEMINI_VOICE] ?: GeminiPrebuiltVoice.CHARON.voiceName),
            speechRate = (p[Keys.SPEECH_RATE] ?: 1.05f).coerceIn(0.6f, 1.8f),
            speechPitch = (p[Keys.SPEECH_PITCH] ?: 0.94f).coerceIn(0.7f, 1.4f),
            elevenLabsApiKey = p[Keys.ELEVEN_KEY] ?: "",
            elevenLabsVoiceId = p[Keys.ELEVEN_VOICE] ?: "",
            model = JarvisGeminiModel.fromId(p[Keys.MODEL_ID] ?: JarvisGeminiModel.FLASH_LITE_3_5.modelId),
            themeVariant = JarvisThemeVariant.fromId(p[Keys.THEME] ?: JarvisThemeVariant.STARK_BLUE.id),
            mode = JarvisMode.fromId(p[Keys.MODE] ?: JarvisMode.STANDARD.id),
            continuousConversation = p[Keys.CONTINUOUS] ?: false,
            wakePhraseEnabled = p[Keys.WAKE_PHRASE] ?: false,
            soundEffectsEnabled = p[Keys.SOUND_FX] ?: true,
            hapticsEnabled = p[Keys.HAPTICS] ?: true,
            batteryWarningsEnabled = p[Keys.BATTERY_WARN] ?: true,
            smartHomeEnabled = p[Keys.SMART_HOME_ON] ?: true,
            workspaceEnabled = p[Keys.WORKSPACE_ON] ?: true,
            haBaseUrl = p[Keys.HA_URL] ?: "",
            haToken = p[Keys.HA_TOKEN] ?: "",
            hueBridgeIp = p[Keys.HUE_IP] ?: "",
            hueUsername = p[Keys.HUE_USER] ?: "",
            googleOAuthClientId = p[Keys.OAUTH_CLIENT_ID] ?: "",
            googleAccessToken = p[Keys.OAUTH_ACCESS] ?: "",
            googleRefreshToken = p[Keys.OAUTH_REFRESH] ?: "",
            googleTokenExpiryMillis = p[Keys.OAUTH_EXPIRY] ?: 0L,
            pinHash = p[Keys.PIN_HASH] ?: "",
            biometricEnabled = p[Keys.BIOMETRIC] ?: false,
            voiceConfirmSensitive = p[Keys.VOICE_CONFIRM] ?: true
        )
    }

    suspend fun setLanguage(language: JarvisLanguage) = edit {
        it[Keys.LANGUAGE] = language.code
        it[Keys.VOICE_NAME] = ""
    }

    suspend fun setVoiceName(name: String) = edit { it[Keys.VOICE_NAME] = name }
    suspend fun setTtsEngine(engine: JarvisTtsEngine) = edit { it[Keys.TTS_ENGINE] = engine.id }
    suspend fun setGeminiVoice(voice: GeminiPrebuiltVoice) = edit { it[Keys.GEMINI_VOICE] = voice.voiceName }
    suspend fun setSpeechRate(rate: Float) = edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.8f) }
    suspend fun setSpeechPitch(pitch: Float) = edit { it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.7f, 1.4f) }
    suspend fun setElevenLabsConfig(apiKey: String, voiceId: String) = edit {
        it[Keys.ELEVEN_KEY] = apiKey.trim()
        it[Keys.ELEVEN_VOICE] = voiceId.trim()
    }

    suspend fun setModel(model: JarvisGeminiModel) = edit { it[Keys.MODEL_ID] = model.modelId }
    suspend fun setTheme(variant: JarvisThemeVariant) = edit { it[Keys.THEME] = variant.id }
    suspend fun setMode(mode: JarvisMode) = edit { it[Keys.MODE] = mode.id }
    suspend fun setContinuousConversation(enabled: Boolean) = edit { it[Keys.CONTINUOUS] = enabled }
    suspend fun setWakePhraseEnabled(enabled: Boolean) = edit { it[Keys.WAKE_PHRASE] = enabled }
    suspend fun setSoundEffectsEnabled(enabled: Boolean) = edit { it[Keys.SOUND_FX] = enabled }
    suspend fun setHapticsEnabled(enabled: Boolean) = edit { it[Keys.HAPTICS] = enabled }
    suspend fun setBatteryWarningsEnabled(enabled: Boolean) = edit { it[Keys.BATTERY_WARN] = enabled }
    suspend fun setSmartHomeEnabled(enabled: Boolean) = edit { it[Keys.SMART_HOME_ON] = enabled }
    suspend fun setWorkspaceEnabled(enabled: Boolean) = edit { it[Keys.WORKSPACE_ON] = enabled }

    suspend fun setHomeAssistantConfig(baseUrl: String, token: String) = edit {
        it[Keys.HA_URL] = baseUrl.trim().trimEnd('/')
        it[Keys.HA_TOKEN] = token.trim()
    }

    suspend fun setHueConfig(ip: String, username: String) = edit {
        it[Keys.HUE_IP] = ip.trim()
        it[Keys.HUE_USER] = username.trim()
    }

    suspend fun setOAuthClientId(clientId: String) = edit { it[Keys.OAUTH_CLIENT_ID] = clientId.trim() }

    suspend fun setOAuthTokens(accessToken: String, refreshToken: String, expiryMillis: Long) = edit {
        it[Keys.OAUTH_ACCESS] = accessToken
        if (refreshToken.isNotBlank()) it[Keys.OAUTH_REFRESH] = refreshToken
        it[Keys.OAUTH_EXPIRY] = expiryMillis
    }

    suspend fun clearOAuthTokens() = edit {
        it.remove(Keys.OAUTH_ACCESS)
        it.remove(Keys.OAUTH_REFRESH)
        it.remove(Keys.OAUTH_EXPIRY)
        it.remove(Keys.OAUTH_CODE_VERIFIER)
    }

    suspend fun setOAuthCodeVerifier(verifier: String?) = edit {
        if (verifier.isNullOrBlank()) it.remove(Keys.OAUTH_CODE_VERIFIER)
        else it[Keys.OAUTH_CODE_VERIFIER] = verifier
    }

    suspend fun getOAuthCodeVerifier(): String? =
        context.jarvisSettingsStore.data.first()[Keys.OAUTH_CODE_VERIFIER]?.takeIf { it.isNotBlank() }

    suspend fun setPinHash(hash: String) = edit { it[Keys.PIN_HASH] = hash }
    suspend fun setBiometricEnabled(enabled: Boolean) = edit { it[Keys.BIOMETRIC] = enabled }
    suspend fun setVoiceConfirmSensitive(enabled: Boolean) = edit { it[Keys.VOICE_CONFIRM] = enabled }

    suspend fun resetSettings() {
        context.jarvisSettingsStore.edit { it.clear() }
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.jarvisSettingsStore.edit(block)
    }
}
