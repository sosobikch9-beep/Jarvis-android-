package com.example.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.core.net.toUri
import com.example.data.prefs.JarvisSettings
import com.example.data.repository.JarvisRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class EmailSummaryItem(
    val id: String,
    val from: String,
    val subject: String,
    val snippet: String
)

data class CalendarEventItem(
    val id: String,
    val summary: String,
    val startTime: String
)

class GoogleWorkspaceService(
    private val context: Context,
    private val repository: JarvisRepository
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    @Volatile
    private var pendingCodeVerifier: String? = null

    suspend fun launchOAuthConsent(clientId: String): Boolean {
        val cleanId = clientId.trim()
        if (cleanId.isBlank()) return false

        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val verifier = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        pendingCodeVerifier = verifier
        repository.settingsRepo.setOAuthCodeVerifier(verifier)

        val challengeBytes = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(challengeBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        val scope = listOf(
            "https://www.googleapis.com/auth/gmail.readonly",
            "https://www.googleapis.com/auth/gmail.compose",
            "https://www.googleapis.com/auth/calendar.readonly",
            "https://www.googleapis.com/auth/calendar.events"
        ).joinToString(" ")

        val authUri = "https://accounts.google.com/o/oauth2/v2/auth".toUri().buildUpon()
            .appendQueryParameter("client_id", cleanId)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", scope)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .build()

        withContext(Dispatchers.Main) {
            val intent = Intent(Intent.ACTION_VIEW, authUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
        return true
    }

    suspend fun handleOAuthRedirect(uri: Uri, clientId: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val err = uri.getQueryParameter("error")
            if (!err.isNullOrBlank()) {
                repository.settingsRepo.setOAuthCodeVerifier(null)
                pendingCodeVerifier = null
                return@withContext Result.failure(IllegalStateException("OAuth declined: $err"))
            }
            val code = uri.getQueryParameter("code")
                ?: return@withContext Result.failure(IllegalStateException("Missing OAuth authorization code."))
            val verifier = pendingCodeVerifier ?: repository.settingsRepo.getOAuthCodeVerifier()
                ?: return@withContext Result.failure(IllegalStateException("PKCE verifier expired. Please restart OAuth."))

            val body = FormBody.Builder()
                .add("client_id", clientId.trim())
                .add("code", code)
                .add("code_verifier", verifier)
                .add("redirect_uri", REDIRECT_URI)
                .add("grant_type", "authorization_code")
                .build()

            val req = Request.Builder().url("https://oauth2.googleapis.com/token").post(body).build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Token exchange failed: HTTP ${resp.code}"))
                }
                val json = JSONObject(raw)
                val access = json.getString("access_token")
                val refresh = json.optString("refresh_token", "")
                val expiresIn = json.optLong("expires_in", 3600L)
                repository.setOAuthTokens(access, refresh, System.currentTimeMillis() + expiresIn * 1000L)
                pendingCodeVerifier = null
                repository.settingsRepo.setOAuthCodeVerifier(null)
                Result.success("Google Workspace OAuth connected, Sir.")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun getValidToken(settings: JarvisSettings): String? {
        if (settings.googleAccessToken.isBlank()) return null
        if (System.currentTimeMillis() < settings.googleTokenExpiryMillis - 60_000L) {
            return settings.googleAccessToken
        }
        if (settings.googleRefreshToken.isBlank() || settings.googleOAuthClientId.isBlank()) {
            return if (System.currentTimeMillis() < settings.googleTokenExpiryMillis) settings.googleAccessToken else null
        }
        return withContext(Dispatchers.IO) {
            try {
                val body = FormBody.Builder()
                    .add("client_id", settings.googleOAuthClientId)
                    .add("refresh_token", settings.googleRefreshToken)
                    .add("grant_type", "refresh_token")
                    .build()
                val req = Request.Builder().url("https://oauth2.googleapis.com/token").post(body).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        if (resp.code == 400 || resp.code == 401) {
                            repository.clearOAuthTokens()
                            return@withContext null
                        }
                        return@withContext if (System.currentTimeMillis() < settings.googleTokenExpiryMillis) {
                            settings.googleAccessToken
                        } else null
                    }
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val newAccess = json.getString("access_token")
                    val expiresIn = json.optLong("expires_in", 3600L)
                    repository.setOAuthTokens(newAccess, "", System.currentTimeMillis() + expiresIn * 1000L)
                    newAccess
                }
            } catch (_: Exception) {
                if (System.currentTimeMillis() < settings.googleTokenExpiryMillis) settings.googleAccessToken else null
            }
        }
    }

    suspend fun summarizeUnreadInbox(settings: JarvisSettings, maxResults: Int = 5): Result<List<EmailSummaryItem>> =
        withContext(Dispatchers.IO) {
            try {
                val token = getValidToken(settings)
                    ?: return@withContext Result.failure(IllegalStateException("Google OAuth is not connected. Add Client ID in Settings or paste text in Workspace."))
                val listReq = Request.Builder()
                    .url("https://gmail.googleapis.com/gmail/v1/users/me/messages?q=is:unread&maxResults=$maxResults")
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()
                val ids = mutableListOf<String>()
                client.newCall(listReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("Gmail API HTTP ${resp.code}"))
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val msgs = json.optJSONArray("messages") ?: JSONArray()
                    for (i in 0 until msgs.length()) {
                        ids.add(msgs.getJSONObject(i).getString("id"))
                    }
                }
                val summaries = mutableListOf<EmailSummaryItem>()
                for (id in ids) {
                    val msgReq = Request.Builder()
                        .url("https://gmail.googleapis.com/gmail/v1/users/me/messages/$id?format=metadata&metadataHeaders=Subject&metadataHeaders=From")
                        .addHeader("Authorization", "Bearer $token")
                        .get()
                        .build()
                    client.newCall(msgReq).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val json = JSONObject(resp.body?.string().orEmpty())
                            val snippet = json.optString("snippet", "")
                            val headers = json.optJSONObject("payload")?.optJSONArray("headers") ?: JSONArray()
                            var from = "Unknown"
                            var subject = "(No subject)"
                            for (h in 0 until headers.length()) {
                                val obj = headers.getJSONObject(h)
                                when (obj.optString("name")) {
                                    "From" -> from = obj.optString("value")
                                    "Subject" -> subject = obj.optString("value")
                                }
                            }
                            summaries.add(EmailSummaryItem(id, from, subject, snippet))
                        }
                    }
                }
                Result.success(summaries)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun createGmailDraft(settings: JarvisSettings, to: String, subject: String, bodyText: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val token = getValidToken(settings)
                    ?: return@withContext Result.failure(IllegalStateException("Google OAuth is not connected."))
                val mime = "To: $to\r\nSubject: $subject\r\nContent-Type: text/plain; charset=\"UTF-8\"\r\n\r\n$bodyText"
                val rawEncoded = Base64.encodeToString(
                    mime.toByteArray(Charsets.UTF_8),
                    Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                )
                val payload = JSONObject().apply {
                    put("message", JSONObject().apply { put("raw", rawEncoded) })
                }
                val req = Request.Builder()
                    .url("https://gmail.googleapis.com/gmail/v1/users/me/drafts")
                    .addHeader("Authorization", "Bearer $token")
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) Result.success("Draft saved in Gmail for $to")
                    else Result.failure(IllegalStateException("Gmail Draft HTTP ${resp.code}"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun listAgenda(settings: JarvisSettings, daysAhead: Int = 2): Result<List<CalendarEventItem>> =
        withContext(Dispatchers.IO) {
            try {
                val token = getValidToken(settings)
                    ?: return@withContext Result.failure(IllegalStateException("Google OAuth is not connected."))
                val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val now = System.currentTimeMillis()
                val timeMin = fmt.format(Date(now))
                val timeMax = fmt.format(Date(now + daysAhead * 86_400_000L))
                val url = "https://www.googleapis.com/calendar/v3/calendars/primary/events" +
                    "?timeMin=$timeMin&timeMax=$timeMax&singleEvents=true&orderBy=startTime&maxResults=10"
                val req = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext Result.failure(IllegalStateException("Calendar API HTTP ${resp.code}"))
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val items = json.optJSONArray("items") ?: JSONArray()
                    val list = mutableListOf<CalendarEventItem>()
                    for (i in 0 until items.length()) {
                        val ev = items.getJSONObject(i)
                        val startObj = ev.optJSONObject("start")
                        val start = startObj?.optString("dateTime")
                            ?.ifBlank { startObj.optString("date") }
                            ?: ""
                        list.add(
                            CalendarEventItem(
                                id = ev.optString("id"),
                                summary = ev.optString("summary", "Untitled Event"),
                                startTime = start
                            )
                        )
                    }
                    Result.success(list)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun createCalendarEvent(
        settings: JarvisSettings,
        summary: String,
        startIso: String,
        endIso: String,
        description: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val token = getValidToken(settings)
                ?: return@withContext Result.failure(IllegalStateException("Google OAuth is not connected."))
            val tz = TimeZone.getDefault().id
            val normalizedStart = normalizeIsoDateTime(startIso)
            val normalizedEnd = normalizeIsoDateTime(endIso)
            val payload = JSONObject().apply {
                put("summary", summary)
                if (description.isNotBlank()) put("description", description)
                put("start", JSONObject().apply {
                    put("dateTime", normalizedStart)
                    put("timeZone", tz)
                })
                put("end", JSONObject().apply {
                    put("dateTime", normalizedEnd)
                    put("timeZone", tz)
                })
            }
            val req = Request.Builder()
                .url("https://www.googleapis.com/calendar/v3/calendars/primary/events")
                .addHeader("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) Result.success("Calendar event '$summary' created")
                else Result.failure(IllegalStateException("Calendar Create HTTP ${resp.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun normalizeIsoDateTime(raw: String): String {
        val trimmed = raw.trim()
        val base = if (Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}$").matches(trimmed)) {
            "$trimmed:00"
        } else trimmed
        val hasOffset = base.endsWith("Z", ignoreCase = true) || Regex(".*[+-]\\d{2}:\\d{2}$").matches(base)
        if (hasOffset || !base.contains("T")) return base
        val offsetMs = TimeZone.getDefault().getOffset(System.currentTimeMillis())
        val sign = if (offsetMs >= 0) "+" else "-"
        val absMinutes = kotlin.math.abs(offsetMs) / 60_000
        val offsetStr = String.format(Locale.US, "%s%02d:%02d", sign, absMinutes / 60, absMinutes % 60)
        return "$base$offsetStr"
    }

    companion object {
        const val REDIRECT_URI = "jarvis://oauth/callback"
    }
}
