package com.example.tools

import com.example.data.local.SmartDeviceEntity
import com.example.data.prefs.JarvisSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SmartHomeService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun controlDevice(
        device: SmartDeviceEntity,
        action: String, // "on", "off", "toggle", or value
        settings: JarvisSettings
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            when (device.provider) {
                "WEBHOOK" -> runWebhookUrl(device.entityIdOrUrl, device.payloadJson, action)
                "PHILIPS_HUE" -> controlPhilipsHue(device, action, settings)
                else -> controlHomeAssistant(device, action, settings)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun controlHomeAssistant(
        device: SmartDeviceEntity,
        action: String,
        settings: JarvisSettings
    ): Result<String> {
        val baseUrl = settings.haBaseUrl.trim().trimEnd('/')
        val token = settings.haToken.trim()
        if (baseUrl.isBlank() || token.isBlank()) {
            return Result.failure(IllegalStateException("Home Assistant Base URL and Access Token are not configured in Settings."))
        }
        if (!baseUrl.startsWith("http://", ignoreCase = true) && !baseUrl.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalStateException("Home Assistant Base URL must start with http:// or https://."))
        }

        val entityId = device.entityIdOrUrl.trim()
        val domain = entityId.substringBefore('.', "homeassistant")
        val service = when (action.lowercase()) {
            "on", "turn_on" -> "turn_on"
            "off", "turn_off" -> "turn_off"
            "toggle" -> "toggle"
            "scene" -> "turn_on"
            else -> if (device.commandType == "SCENE") "turn_on" else "toggle"
        }

        val url = "$baseUrl/api/services/$domain/$service"
        val bodyJson = JSONObject().apply {
            put("entity_id", entityId)
        }
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $token")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(request).execute().use { resp ->
            return if (resp.isSuccessful) {
                Result.success("${device.name} executed $domain.$service")
            } else {
                Result.failure(IllegalStateException("Home Assistant returned HTTP ${resp.code}"))
            }
        }
    }

    suspend fun readHomeAssistantSensor(entityId: String, settings: JarvisSettings): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val baseUrl = settings.haBaseUrl.trim().trimEnd('/')
                val token = settings.haToken.trim()
                if (baseUrl.isBlank() || token.isBlank()) {
                    return@withContext Result.failure(IllegalStateException("Home Assistant is not configured in Settings."))
                }
                if (!baseUrl.startsWith("http://", ignoreCase = true) && !baseUrl.startsWith("https://", ignoreCase = true)) {
                    return@withContext Result.failure(IllegalStateException("Home Assistant Base URL must start with http:// or https://."))
                }
                val request = Request.Builder()
                    .url("$baseUrl/api/states/$entityId")
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()
                client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}"))
                    }
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val state = json.optString("state", "unknown")
                    val unit = json.optJSONObject("attributes")?.optString("unit_of_measurement", "").orEmpty()
                    Result.success("$state $unit".trim())
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun controlPhilipsHue(
        device: SmartDeviceEntity,
        action: String,
        settings: JarvisSettings
    ): Result<String> {
        val rawHost = settings.hueBridgeIp.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .trimEnd('/')
        val user = settings.hueUsername.trim()
        if (rawHost.isBlank() || user.isBlank()) {
            return Result.failure(IllegalStateException("Philips Hue Bridge IP and Username are not configured in Settings."))
        }
        val lightId = device.entityIdOrUrl.trim().ifBlank { "1" }
        val turnOn = when (action.lowercase()) {
            "on", "turn_on" -> true
            "off", "turn_off" -> false
            else -> !device.isOn
        }
        val url = "http://$rawHost/api/$user/lights/$lightId/state"
        val body = JSONObject().apply { put("on", turnOn) }
        val req = Request.Builder()
            .url(url)
            .put(body.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            return if (resp.isSuccessful) {
                Result.success("Hue light ${device.name} turned ${if (turnOn) "on" else "off"}")
            } else {
                Result.failure(IllegalStateException("Hue Bridge returned HTTP ${resp.code}"))
            }
        }
    }

    suspend fun runWebhookUrl(url: String, payloadJson: String = "{}", action: String = "trigger"): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val cleanUrl = url.trim()
                if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
                    return@withContext Result.failure(IllegalStateException("Invalid webhook URL."))
                }
                val finalPayload = if (payloadJson.isBlank() || payloadJson == "{}") {
                    JSONObject().apply {
                        put("source", "JARVIS")
                        put("action", action)
                        put("timestamp", System.currentTimeMillis())
                    }.toString()
                } else {
                    payloadJson
                }
                val req = Request.Builder()
                    .url(cleanUrl)
                    .post(finalPayload.toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        Result.success("Webhook triggered (HTTP ${resp.code})")
                    } else {
                        Result.failure(IllegalStateException("Webhook returned HTTP ${resp.code}"))
                    }
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
