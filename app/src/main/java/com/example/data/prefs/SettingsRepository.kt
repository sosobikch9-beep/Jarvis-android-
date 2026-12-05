package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisSettingsStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

enum class JarvisLanguage(
    val code: String,
    val displayName: String,
    val speechLocaleTag: String
) {
    ENGLISH("en", "English", "en-GB"),
    ARABIC("ar", "العربية (Arabic)", "ar-SA"),
    FRENCH("fr", "Français (French)", "fr-FR");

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
        description = "Balanced intelligence & speed (Recommended)"
    ),
    FLASH_3_8(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        description = "Fast general-purpose reasoning"
    ),
    FLASH_LITE_3_5(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        description = "Ultra-low latency voice responses"
    );

    companion object {
        fun fromId(id: String): JarvisGeminiModel =
            entries.firstOrNull { it.modelId == id } ?: HYDROGEN
    }
}

data class JarvisSettings(
    val language: JarvisLanguage = JarvisLanguage.ENGLISH,
    val voiceName: String = "",
    val speechRate: Float = 1.05f,
    val model: JarvisGeminiModel = JarvisGeminiModel.HYDROGEN,
    val continuousConversation: Boolean = false,
    val wakePhraseEnabled: Boolean = false
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val VOICE_NAME = stringPreferencesKey("voice_name")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val MODEL_ID = stringPreferencesKey("gemini_model_id")
        val CONTINUOUS = booleanPreferencesKey("continuous_conversation")
        val WAKE_PHRASE = booleanPreferencesKey("wake_phrase_enabled")
    }

    val settingsFlow: Flow<JarvisSettings> = context.jarvisSettingsStore.data.map { prefs ->
        JarvisSettings(
            language = JarvisLanguage.fromCode(prefs[Keys.LANGUAGE] ?: JarvisLanguage.ENGLISH.code),
            voiceName = prefs[Keys.VOICE_NAME] ?: "",
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.05f).coerceIn(0.6f, 1.8f),
            model = JarvisGeminiModel.fromId(prefs[Keys.MODEL_ID] ?: JarvisGeminiModel.HYDROGEN.modelId),
            continuousConversation = prefs[Keys.CONTINUOUS] ?: false,
            wakePhraseEnabled = prefs[Keys.WAKE_PHRASE] ?: false
        )
    }

    suspend fun setLanguage(language: JarvisLanguage) {
        context.jarvisSettingsStore.edit {
            it[Keys.LANGUAGE] = language.code
            it[Keys.VOICE_NAME] = ""
        }
    }

    suspend fun setVoiceName(voiceName: String) {
        context.jarvisSettingsStore.edit { it[Keys.VOICE_NAME] = voiceName }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.jarvisSettingsStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.8f) }
    }

    suspend fun setModel(model: JarvisGeminiModel) {
        context.jarvisSettingsStore.edit { it[Keys.MODEL_ID] = model.modelId }
    }

    suspend fun setContinuousConversation(enabled: Boolean) {
        context.jarvisSettingsStore.edit { it[Keys.CONTINUOUS] = enabled }
    }

    suspend fun setWakePhraseEnabled(enabled: Boolean) {
        context.jarvisSettingsStore.edit { it[Keys.WAKE_PHRASE] = enabled }
    }

    suspend fun resetSettings() {
        context.jarvisSettingsStore.edit { it.clear() }
    }
}
