package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val TOKEN_STORE_PREFIX = "com.google.firebase.appcheck.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val APP_CHECK_META_PREFS = "com.example.appcheck.meta"
private const val KEY_INJECTED_DEBUG_TOKEN = "has_injected_debug_token"
private const val KEY_CUSTOM_DEBUG_TOKEN = "custom_debug_token"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val EXPECTED_PROJECT_ID = "gen-lang-client-0047075754"
private const val FAILURE_COOLDOWN_MS = 20_000L

@Volatile
private var activeProviderLabel: String = "uninitialized"

@Volatile
private var firstAppCheckError: String? = null

@Volatile
private var firstAppCheckErrorAtMillis: Long = 0L

fun ensureFirebaseInitialized(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context
    return try {
        FirebaseApp.getApps(appContext).firstOrNull()?.let { return it }
        val initialized = FirebaseApp.initializeApp(appContext)
        if (initialized == null) {
            val googleAppIdRes = appContext.resources.getIdentifier(
                "google_app_id",
                "string",
                appContext.packageName
            )
            Log.e(
                TAG,
                "FirebaseApp.initializeApp returned null (google_app_id resId=$googleAppIdRes). " +
                    "Ensure app/google-services.json is included in the build."
            )
        }
        initialized
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize FirebaseApp", e)
        null
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val firebaseApp = ensureFirebaseInitialized(context) ?: return
        val persistenceKey = firebaseApp.persistenceKey
        val debugPrefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        val metaPrefs = context.getSharedPreferences(APP_CHECK_META_PREFS, Context.MODE_PRIVATE)

        if (BuildConfig.DEBUG) {
            val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!intentDebugToken.isNullOrEmpty()) {
                // Synchronous commit() ensures the debug secret is persisted before DebugAppCheckProviderFactory reads it.
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, intentDebugToken)
                    .commit()
                metaPrefs.edit()
                    .putBoolean(KEY_INJECTED_DEBUG_TOKEN, true)
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                activeProviderLabel = "Debug (intent)"
                Log.d(TAG, "App Check debug secret configured from launch Intent.")
                return
            }

            val hasVerifiedIntentToken = metaPrefs.getBoolean(KEY_INJECTED_DEBUG_TOKEN, false) &&
                !debugPrefs.getString(DEBUG_SECRET_KEY, null).isNullOrEmpty()
            if (hasVerifiedIntentToken) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                activeProviderLabel = "Debug (persisted)"
                Log.d(TAG, "DebugAppCheckProviderFactory installed with persisted debug secret.")
                return
            }

            val customDebugToken = metaPrefs.getString(KEY_CUSTOM_DEBUG_TOKEN, null)?.trim().orEmpty()
            if (customDebugToken.isNotEmpty()) {
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, customDebugToken)
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                activeProviderLabel = "Debug (custom)"
                Log.d(TAG, "DebugAppCheckProviderFactory installed with user-configured token.")
                return
            }

            clearDebugSecretStore(context, persistenceKey)
            if (installRecaptchaProvider(context)) {
                return
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            activeProviderLabel = "Debug (fallback)"
            Log.w(TAG, "Fell back to DebugAppCheckProviderFactory without recaptcha_site_key.")
        } else {
            val customDebugToken = metaPrefs.getString(KEY_CUSTOM_DEBUG_TOKEN, null)?.trim().orEmpty()
            if (customDebugToken.isNotEmpty()) {
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, customDebugToken)
                    .commit()
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                activeProviderLabel = "Debug (custom)"
                Log.d(TAG, "Release build using user-configured App Check debug token.")
            } else {
                clearDebugSecretStore(context, persistenceKey)
                installRecaptchaProvider(context)
            }
        }
    } catch (e: Exception) {
        activeProviderLabel = "init-error: ${e.message}"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

private fun clearDebugSecretStore(context: Context, persistenceKey: String) {
    val debugPrefs = context.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
    if (debugPrefs.contains(DEBUG_SECRET_KEY)) {
        debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
        context.getSharedPreferences("$TOKEN_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }
}

fun getCustomAppCheckDebugToken(context: Context): String {
    val metaPrefs = context.getSharedPreferences(APP_CHECK_META_PREFS, Context.MODE_PRIVATE)
    return metaPrefs.getString(KEY_CUSTOM_DEBUG_TOKEN, "").orEmpty()
}

fun saveCustomAppCheckDebugToken(context: Context, token: String): Pair<Boolean, String> {
    val clean = token.trim()
    val metaPrefs = context.getSharedPreferences(APP_CHECK_META_PREFS, Context.MODE_PRIVATE)
    metaPrefs.edit().apply {
        if (clean.isEmpty()) remove(KEY_CUSTOM_DEBUG_TOKEN) else putString(KEY_CUSTOM_DEBUG_TOKEN, clean)
    }.commit()

    firstAppCheckError = null
    firstAppCheckErrorAtMillis = 0L

    val app = ensureFirebaseInitialized(context)
        ?: return false to "Saved token, though Firebase is not initialized in this build."
    val persistenceKey = app.persistenceKey
    val debugPrefs = context.getSharedPreferences("$DEBUG_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
    context.getSharedPreferences("$TOKEN_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
        .edit()
        .clear()
        .commit()

    return try {
        if (clean.isNotEmpty()) {
            debugPrefs.edit().putString(DEBUG_SECRET_KEY, clean).commit()
            FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            activeProviderLabel = "Debug (custom)"
            true to "Custom App Check debug token applied. Restart the app if a previous 403 error was cached."
        } else {
            debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
            installRecaptchaProvider(context)
            true to "Switched back to default reCAPTCHA App Check attestation."
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed applying custom App Check provider", e)
        false to (e.localizedMessage ?: "Failed to apply App Check configuration.")
    }
}

fun getAppCheckStatusLabel(context: Context): String {
    val variant = if (BuildConfig.DEBUG) "Debug APK" else "Release APK"
    val customActive = getCustomAppCheckDebugToken(context).isNotBlank()
    val mode = if (customActive) "Custom Debug Token" else activeProviderLabel
    return "$variant • Provider: $mode • Project: $EXPECTED_PROJECT_ID"
}

fun isAppCheckRecentlyFailed(): Boolean {
    val err = firstAppCheckError ?: return false
    if (err.isBlank()) return false
    return (System.currentTimeMillis() - firstAppCheckErrorAtMillis) < FAILURE_COOLDOWN_MS
}

private fun installRecaptchaProvider(context: Context): Boolean {
    val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
    if (resId == 0) {
        Log.e(TAG, "recaptcha_site_key string resource not found in package.")
        return false
    }
    val siteKey = context.getString(resId)
    if (siteKey.isBlank()) {
        Log.e(TAG, "recaptcha_site_key resource string is blank.")
        return false
    }
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
    )
    activeProviderLabel = "reCAPTCHA"
    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
    return true
}

suspend fun ensureAppCheckTokenReady(context: Context) {
    val app = ensureFirebaseInitialized(context)
        ?: throw IllegalStateException(
            "Firebase is not initialized in this APK build (missing google-services.json configuration)."
        )
    val outcome = withTimeoutOrNull(8_000L) {
        suspendCancellableCoroutine<Result<String>> { cont ->
            FirebaseAppCheck.getInstance(app).getAppCheckToken(false)
                .addOnCompleteListener { task ->
                    if (!cont.isActive) return@addOnCompleteListener
                    if (task.isSuccessful) {
                        cont.resume(Result.success(task.result?.token.orEmpty()))
                    } else {
                        val ex = task.exception ?: IllegalStateException("Unknown App Check failure")
                        cont.resume(Result.failure(ex))
                    }
                }
        }
    } ?: Result.failure(IllegalStateException("App Check attestation timed out after 8s."))

    outcome.onSuccess {
        firstAppCheckError = null
        firstAppCheckErrorAtMillis = 0L
    }.onFailure { ex ->
        val desc = "${ex.javaClass.simpleName}: ${ex.localizedMessage ?: "unknown"}"
        if (firstAppCheckError == null || !desc.contains("Too many attempts", ignoreCase = true)) {
            if (!desc.contains("Too many attempts", ignoreCase = true)) {
                firstAppCheckError = desc
                firstAppCheckErrorAtMillis = System.currentTimeMillis()
            }
        }
        val effective = firstAppCheckError ?: desc
        throw IllegalStateException("App Check attestation failed ($effective)", ex)
    }
}

suspend fun diagnoseAppCheckFailure(context: Context): String {
    val app = ensureFirebaseInitialized(context)
        ?: return "FirebaseApp is not initialized (missing google-services.json)."
    val projectId = app.options.projectId.orEmpty().ifBlank { "unknown" }
    val buildLabel = if (BuildConfig.DEBUG) "debug" else "release"
    val projectMismatchNote = if (projectId != EXPECTED_PROJECT_ID) {
        " — project mismatch (APK uses '$projectId', expected '$EXPECTED_PROJECT_ID' from AI Studio app/google-services.json)"
    } else {
        ""
    }
    val recentFirstErr = firstAppCheckError
    if (!recentFirstErr.isNullOrBlank() && (System.currentTimeMillis() - firstAppCheckErrorAtMillis) < 10_000L) {
        return "project=$projectId$projectMismatchNote, build=$buildLabel, provider=$activeProviderLabel, error=$recentFirstErr"
    }

    val firstErrNote = recentFirstErr?.let { ", firstError=$it" }.orEmpty()
    val tokenOutcome = withTimeoutOrNull(6_000L) {
        suspendCancellableCoroutine { cont ->
            FirebaseAppCheck.getInstance(app).getAppCheckToken(false)
                .addOnCompleteListener { task ->
                    if (!cont.isActive) return@addOnCompleteListener
                    if (task.isSuccessful) {
                        val len = task.result?.token?.length ?: 0
                        cont.resume("token fetched (len=$len)")
                    } else {
                        val ex = task.exception
                        cont.resume("${ex?.javaClass?.simpleName ?: "Error"}: ${ex?.localizedMessage ?: "unknown"}")
                    }
                }
        }
    } ?: "timed out after 6s"

    return "project=$projectId$projectMismatchNote, build=$buildLabel, provider=$activeProviderLabel$firstErrNote, check=$tokenOutcome"
}
