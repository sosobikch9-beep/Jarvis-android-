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
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"
private const val EXPECTED_PROJECT_ID = "gen-lang-client-0047075754"

@Volatile
private var activeProviderLabel: String = "uninitialized"

@Volatile
private var firstAppCheckError: String? = null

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

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            val debugPrefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val metaPrefs = context.getSharedPreferences(APP_CHECK_META_PREFS, Context.MODE_PRIVATE)

            if (!debugToken.isNullOrEmpty()) {
                // Synchronous commit() ensures the debug secret is persisted before DebugAppCheckProviderFactory reads it.
                debugPrefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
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

            val hasVerifiedDebugToken = metaPrefs.getBoolean(KEY_INJECTED_DEBUG_TOKEN, false) &&
                !debugPrefs.getString(DEBUG_SECRET_KEY, null).isNullOrEmpty()

            if (hasVerifiedDebugToken) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                activeProviderLabel = "Debug (persisted)"
                Log.d(TAG, "DebugAppCheckProviderFactory installed with persisted debug secret.")
                return
            }

            // Standalone debug APK without an injected debug token: clear any unregistered debug secret
            // from prior launches and use reCAPTCHA Enterprise attestation so physical devices succeed.
            if (debugPrefs.contains(DEBUG_SECRET_KEY)) {
                debugPrefs.edit().remove(DEBUG_SECRET_KEY).commit()
                context.getSharedPreferences("$TOKEN_STORE_PREFIX$persistenceKey", Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
            }

            if (installRecaptchaProvider(context)) {
                return
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            activeProviderLabel = "Debug (fallback)"
            Log.w(TAG, "Fell back to DebugAppCheckProviderFactory without recaptcha_site_key.")
        } else {
            installRecaptchaProvider(context)
        }
    } catch (e: Exception) {
        activeProviderLabel = "init-error: ${e.message}"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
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

    outcome.onFailure { ex ->
        val desc = "${ex.javaClass.simpleName}: ${ex.localizedMessage ?: "unknown"}"
        if (firstAppCheckError == null && !desc.contains("Too many attempts", ignoreCase = true)) {
            firstAppCheckError = desc
        }
        val effective = firstAppCheckError ?: desc
        throw IllegalStateException("App Check attestation failed ($effective)", ex)
    }
}

suspend fun diagnoseAppCheckFailure(context: Context): String {
    val app = ensureFirebaseInitialized(context)
        ?: return "FirebaseApp is not initialized (missing google-services.json)."
    val projectId = app.options.projectId.orEmpty().ifBlank { "unknown" }
    val projectMismatchNote = if (projectId != EXPECTED_PROJECT_ID) {
        " — project mismatch (APK uses '$projectId', expected '$EXPECTED_PROJECT_ID' from AI Studio app/google-services.json)"
    } else {
        ""
    }
    val firstErrNote = firstAppCheckError?.let { ", firstError=$it" }.orEmpty()
    val tokenOutcome = withTimeoutOrNull(6_000L) {
        suspendCancellableCoroutine { cont ->
            FirebaseAppCheck.getInstance(app).getAppCheckToken(true)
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

    return "project=$projectId$projectMismatchNote, provider=$activeProviderLabel$firstErrNote, check=$tokenOutcome"
}
