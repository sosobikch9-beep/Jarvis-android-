package com.example.core

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.GeneralSecurityException

private const val TAG = "GeminiApiKeyStore"
private const val SECURE_PREFS_NAME = "jarvis_encrypted_api_keys"
private const val KEY_GEMINI_API_KEY = "gemini_api_key"
private const val KEY_ONBOARDING_PROMPTED = "api_key_onboarding_prompted"

class GeminiApiKeyStore(
    context: Context,
    private val prefsOverride: SharedPreferences? = null
) {
    private val appContext = context.applicationContext ?: context

    private val encryptedPrefs: SharedPreferences by lazy {
        prefsOverride ?: createEncryptedPrefs()
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        return try {
            buildEncryptedPrefs()
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "Encrypted preferences keystore mismatch; resetting encrypted store")
            appContext.deleteSharedPreferences(SECURE_PREFS_NAME)
            buildEncryptedPrefs()
        } catch (e: Exception) {
            Log.e(TAG, "Unable to initialize EncryptedSharedPreferences", e)
            throw IllegalStateException("Secure key storage could not be initialized on this device.", e)
        }
    }

    private fun buildEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            appContext,
            SECURE_PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun getApiKey(): String {
        return encryptedPrefs.getString(KEY_GEMINI_API_KEY, "")?.trim().orEmpty()
    }

    fun hasApiKey(): Boolean = getApiKey().isNotEmpty()

    fun saveApiKey(rawKey: String) {
        val clean = sanitizeKeyInput(rawKey)
        encryptedPrefs.edit().apply {
            if (clean.isEmpty()) remove(KEY_GEMINI_API_KEY) else putString(KEY_GEMINI_API_KEY, clean)
        }.commit()
    }

    fun clearApiKey() {
        encryptedPrefs.edit().remove(KEY_GEMINI_API_KEY).commit()
    }

    fun hasCompletedInitialPrompt(): Boolean {
        return encryptedPrefs.getBoolean(KEY_ONBOARDING_PROMPTED, false)
    }

    fun markInitialPromptShown() {
        encryptedPrefs.edit().putBoolean(KEY_ONBOARDING_PROMPTED, true).commit()
    }

    fun getMaskedKeyPreview(): String {
        val key = getApiKey()
        if (key.isEmpty()) return ""
        return if (key.length <= 6) "••••••" else "${key.take(3)}••••${key.takeLast(4)}"
    }

    companion object {
        fun sanitizeKeyInput(raw: String): String =
            raw.trim().replace("\r", "").replace("\n", "")
    }
}
