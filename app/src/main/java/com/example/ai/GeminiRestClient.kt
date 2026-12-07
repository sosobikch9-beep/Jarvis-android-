package com.example.ai

import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.UnknownServiceException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta"
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

sealed class GeminiApiException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

class MissingApiKeyException : GeminiApiException(
    "No Gemini API key configured. Please enter your API key in Settings > API Key."
)

class InvalidApiKeyException(
    val statusCode: Int,
    detail: String
) : GeminiApiException(detail)

class QuotaExceededException(
    detail: String
) : GeminiApiException(detail)

class OfflineException(
    detail: String,
    cause: Throwable? = null
) : GeminiApiException(detail, cause)

class TimeoutException(
    detail: String,
    cause: Throwable? = null
) : GeminiApiException(detail, cause)

class ModelNotFoundException(
    val modelId: String,
    detail: String
) : GeminiApiException(detail)

class ServerException(
    val statusCode: Int,
    detail: String,
    val isTransient: Boolean
) : GeminiApiException(detail)

data class GeminiFunctionCall(
    val name: String,
    val args: JSONObject,
    val id: String? = null
)

data class GeminiTurnOutput(
    val text: String,
    val functionCalls: List<GeminiFunctionCall>,
    val modelPartsJson: JSONArray
)

class GeminiRestClient {
    // Dedicated client with NO HTTP header/body logging so the API key is never logged.
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun verifyApiKey(rawApiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val apiKey = rawApiKey.trim()
        if (apiKey.isEmpty()) {
            return@withContext Result.failure(MissingApiKeyException())
        }
        val req = Request.Builder()
            .url("$GEMINI_API_BASE/models?pageSize=1")
            .addHeader("x-goog-api-key", apiKey)
            .get()
            .build()
        try {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    Result.success("Gemini API key verified and uplink active, Sir.")
                } else {
                    Result.failure(parseHttpError(resp.code, body, "models"))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(mapNetworkThrowable(e))
        }
    }

    suspend fun streamGenerateContent(
        apiKey: String,
        modelId: String,
        requestBody: JSONObject,
        onTextDelta: (String) -> Unit
    ): GeminiTurnOutput = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) throw MissingApiKeyException()

        val req = Request.Builder()
            .url("$GEMINI_API_BASE/models/$modelId:streamGenerateContent?alt=sse")
            .addHeader("x-goog-api-key", cleanKey)
            .addHeader("Accept", "text/event-stream")
            .post(requestBody.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    throw parseHttpError(resp.code, errBody, modelId)
                }

                val source = resp.body?.source()
                    ?: throw ServerException(resp.code, "Empty response stream from Gemini.", isTransient = true)

                val textBuilder = StringBuilder()
                val functionCalls = mutableListOf<GeminiFunctionCall>()
                val preservedParts = mutableListOf<JSONObject>()
                val dataBuffer = StringBuilder()

                fun processSseEvent(rawPayload: String) {
                    val trimmed = rawPayload.trim()
                    if (trimmed.isEmpty() || trimmed == "[DONE]") return
                    val chunkJson = runCatching { JSONObject(trimmed) }.getOrNull() ?: return
                    if (chunkJson.has("error")) {
                        val errObj = chunkJson.optJSONObject("error")
                        val code = errObj?.optInt("code", 500) ?: 500
                        throw parseHttpError(code, trimmed, modelId)
                    }
                    val candidates = chunkJson.optJSONArray("candidates") ?: return
                    if (candidates.length() == 0) return
                    val cand = candidates.optJSONObject(0) ?: return
                    val content = cand.optJSONObject("content") ?: return
                    val parts = content.optJSONArray("parts") ?: return

                    for (i in 0 until parts.length()) {
                        val part = parts.optJSONObject(i) ?: continue
                        val isThought = part.optBoolean("thought", false)
                        val text = if (part.has("text")) part.optString("text", "") else ""
                        if (text.isNotEmpty() && !isThought) {
                            textBuilder.append(text)
                            onTextDelta(text)
                        }
                        if (part.has("functionCall")) {
                            val fcObj = part.optJSONObject("functionCall")
                            if (fcObj != null) {
                                val fnName = fcObj.optString("name", "")
                                val fnArgs = fcObj.optJSONObject("args") ?: JSONObject()
                                val fnId = fcObj.optString("id", "").ifBlank { null }
                                if (fnName.isNotBlank()) {
                                    functionCalls.add(GeminiFunctionCall(fnName, fnArgs, fnId))
                                }
                            }
                            // Preserve exact part JSON including any thoughtSignature for multi-turn tool calls.
                            preservedParts.add(JSONObject(part.toString()))
                        } else if (part.has("thoughtSignature") && text.isEmpty()) {
                            preservedParts.add(JSONObject(part.toString()))
                        }
                    }
                }

                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    when {
                        line.isEmpty() -> {
                            if (dataBuffer.isNotEmpty()) {
                                processSseEvent(dataBuffer.toString())
                                dataBuffer.setLength(0)
                            }
                        }
                        line.startsWith("data:") -> {
                            val contentLine = line.removePrefix("data:").trimStart()
                            if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                            dataBuffer.append(contentLine)
                        }
                    }
                }
                if (dataBuffer.isNotEmpty()) {
                    processSseEvent(dataBuffer.toString())
                }

                val modelParts = JSONArray().apply {
                    if (textBuilder.isNotEmpty()) {
                        put(JSONObject().apply { put("text", textBuilder.toString()) })
                    }
                    preservedParts.forEach { put(it) }
                }

                GeminiTurnOutput(
                    text = textBuilder.toString(),
                    functionCalls = functionCalls,
                    modelPartsJson = modelParts
                )
            }
        } catch (e: GeminiApiException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw mapNetworkThrowable(e)
        }
    }

    suspend fun generateContent(
        apiKey: String,
        modelId: String,
        requestBody: JSONObject
    ): JSONObject = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) throw MissingApiKeyException()

        val req = Request.Builder()
            .url("$GEMINI_API_BASE/models/$modelId:generateContent")
            .addHeader("x-goog-api-key", cleanKey)
            .post(requestBody.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw parseHttpError(resp.code, body, modelId)
                }
                JSONObject(body)
            }
        } catch (e: GeminiApiException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw mapNetworkThrowable(e)
        }
    }

    suspend fun generateTtsPcm24k(
        apiKey: String,
        modelId: String,
        voiceName: String,
        text: String
    ): ByteArray? {
        val payload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply { put("text", "Speak: $text") })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().apply { put("AUDIO") })
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", voiceName)
                        })
                    })
                })
            })
        }
        val responseJson = generateContent(apiKey, modelId, payload)
        val candidates = responseJson.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val parts = candidates.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return null

        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val inline = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data") ?: continue
            val b64 = inline.optString("data", "")
            if (b64.isNotBlank()) {
                return Base64.decode(b64, Base64.DEFAULT)
            }
        }
        return null
    }

    companion object {
        fun extractCandidateText(responseJson: JSONObject): String {
            val candidates = responseJson.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                val t = part.optString("text", "")
                if (t.isNotEmpty()) sb.append(t)
            }
            return sb.toString().trim()
        }

        fun parseHttpError(statusCode: Int, responseBody: String, modelId: String): GeminiApiException {
            val errObj = runCatching { JSONObject(responseBody).optJSONObject("error") }.getOrNull()
            val apiStatus = errObj?.optString("status", "").orEmpty()
            val apiMessage = errObj?.optString("message", "").orEmpty()
                .ifBlank { responseBody.take(280) }
            val lower = "$apiStatus $apiMessage".lowercase()

            return when {
                statusCode == 401 || statusCode == 403 ||
                    apiStatus.equals("UNAUTHENTICATED", ignoreCase = true) ||
                    apiStatus.equals("PERMISSION_DENIED", ignoreCase = true) ||
                    (statusCode == 400 && (
                        lower.contains("api key") ||
                            lower.contains("api_key") ||
                            lower.contains("key not valid") ||
                            lower.contains("invalid argument: key")
                        )) ->
                    InvalidApiKeyException(statusCode, apiMessage.ifBlank { "Invalid or unauthorized API key (HTTP $statusCode)." })

                statusCode == 429 ||
                    apiStatus.equals("RESOURCE_EXHAUSTED", ignoreCase = true) ||
                    lower.contains("quota") ||
                    lower.contains("rate limit") ||
                    lower.contains("too many requests") ||
                    lower.contains("resource exhausted") ->
                    QuotaExceededException(apiMessage.ifBlank { "Gemini API quota exceeded (HTTP 429)." })

                statusCode == 404 || apiStatus.equals("NOT_FOUND", ignoreCase = true) ->
                    ModelNotFoundException(modelId, apiMessage.ifBlank { "Model '$modelId' was not found on this API endpoint." })

                statusCode == 408 || statusCode == 504 ->
                    TimeoutException(apiMessage.ifBlank { "Gemini API timed out (HTTP $statusCode)." })

                statusCode in listOf(500, 502, 503) ||
                    lower.contains("unavailable") ||
                    lower.contains("overloaded") ||
                    lower.contains("high demand") ->
                    ServerException(statusCode, apiMessage.ifBlank { "Gemini service temporarily unavailable (HTTP $statusCode)." }, isTransient = true)

                else ->
                    ServerException(statusCode, apiMessage.ifBlank { "Gemini API error (HTTP $statusCode)." }, isTransient = false)
            }
        }

        fun mapNetworkThrowable(t: Throwable): GeminiApiException {
            return when (t) {
                is GeminiApiException -> t
                is SocketTimeoutException -> TimeoutException("Connection to Gemini timed out.", t)
                is UnknownHostException,
                is ConnectException,
                is NoRouteToHostException,
                is UnknownServiceException -> OfflineException("Unable to reach Gemini servers. Please check your internet connection.", t)
                is SSLException -> OfflineException("Secure SSL connection to Gemini failed. Check your network or device clock.", t)
                is IOException -> OfflineException("Network error while communicating with Gemini: ${t.localizedMessage ?: "connection lost"}", t)
                else -> ServerException(0, t.localizedMessage ?: "Unexpected Gemini communication error.", isTransient = false)
            }
        }
    }
}
