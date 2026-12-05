package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.prefs.JarvisGeminiModel
import com.example.data.prefs.JarvisLanguage
import com.example.data.repository.JarvisRepository
import com.example.tools.AppLinkHelper
import com.example.tools.WeatherService
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GoogleSearch
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val TAG = "JarvisAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_TOOL_HOPS = 5

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class JarvisReplyResult(
    val text: String,
    val toolBadges: List<String>
)

class JarvisAiService(
    private val context: Context,
    private val repository: JarvisRepository,
    private val weatherService: WeatherService
) {
    private val toolDeclarations: List<FunctionDeclaration> = listOf(
        FunctionDeclaration(
            name = "set_timer",
            description = "Set a countdown timer with a duration in seconds and an optional label.",
            parameters = mapOf(
                "duration_seconds" to Schema.integer("Total duration of the timer in seconds."),
                "label" to Schema.string("Short descriptive label for the timer, e.g., Tea or Workout.")
            ),
            optionalParameters = listOf("label")
        ),
        FunctionDeclaration(
            name = "set_alarm",
            description = "Set an alarm for a specific hour and minute (24-hour clock) today or tomorrow.",
            parameters = mapOf(
                "hour" to Schema.integer("Hour in 24-hour format (0-23)."),
                "minute" to Schema.integer("Minute (0-59)."),
                "label" to Schema.string("Short label for the alarm.")
            ),
            optionalParameters = listOf("label")
        ),
        FunctionDeclaration(
            name = "add_note",
            description = "Save a new note for Sir in local notes.",
            parameters = mapOf(
                "title" to Schema.string("Concise note title."),
                "content" to Schema.string("Full body content of the note.")
            )
        ),
        FunctionDeclaration(
            name = "list_notes",
            description = "Retrieve all saved local notes.",
            parameters = emptyMap()
        ),
        FunctionDeclaration(
            name = "delete_note",
            description = "Delete a note matching a title or keyword query.",
            parameters = mapOf(
                "query" to Schema.string("Keyword or title of the note to delete.")
            )
        ),
        FunctionDeclaration(
            name = "add_task",
            description = "Add a new to-do task for Sir.",
            parameters = mapOf(
                "title" to Schema.string("Task description."),
                "priority" to Schema.enumeration(
                    values = listOf("High", "Normal", "Low"),
                    description = "Task priority level."
                )
            ),
            optionalParameters = listOf("priority")
        ),
        FunctionDeclaration(
            name = "complete_task",
            description = "Mark an existing open task as completed matching a query.",
            parameters = mapOf(
                "query" to Schema.string("Title or keyword of the task to complete.")
            )
        ),
        FunctionDeclaration(
            name = "remember_fact",
            description = "Store a persistent memory fact about Sir (name, preferences, routines, or important personal details) when the user says remember that or shares personal facts.",
            parameters = mapOf(
                "fact" to Schema.string("Clear factual statement about the user."),
                "category" to Schema.enumeration(
                    values = listOf("Personal", "Preference", "Routine", "General"),
                    description = "Category of the memory entry."
                )
            ),
            optionalParameters = listOf("category")
        ),
        FunctionDeclaration(
            name = "forget_fact",
            description = "Remove stored memory entries matching a keyword or topic when the user says forget that.",
            parameters = mapOf(
                "query" to Schema.string("Keyword or topic of the memory to forget.")
            )
        ),
        FunctionDeclaration(
            name = "get_weather",
            description = "Fetch current real-time weather using Open-Meteo for a city or current location.",
            parameters = mapOf(
                "location" to Schema.string("City name (e.g., London, Paris, Cairo) or 'current' for device location.")
            ),
            optionalParameters = listOf("location")
        ),
        FunctionDeclaration(
            name = "web_search",
            description = "Search the live web using Google Search grounding for up-to-date news, facts, sports scores, or current events.",
            parameters = mapOf(
                "query" to Schema.string("Concise search query.")
            )
        ),
        FunctionDeclaration(
            name = "open_app_link",
            description = "Open an external URL, app, or Android deep link such as youtube, whatsapp, maps, tel:, sms:, or mailto:.",
            parameters = mapOf(
                "target" to Schema.string("Target app or URI scheme: youtube, whatsapp, maps, tel:, sms:, mailto:, or full https URL."),
                "query_or_url" to Schema.string("Search query, phone number, email address, location, or message.")
            ),
            optionalParameters = listOf("query_or_url")
        ),
        FunctionDeclaration(
            name = "get_time_date",
            description = "Get the current local date, day of the week, time, and timezone.",
            parameters = emptyMap()
        )
    )

    private val primaryTools = listOf(Tool.functionDeclarations(toolDeclarations))

    // Separate grounded models for web_search tool execution (Google Search grounding)
    private val groundedPrimaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = JarvisGeminiModel.HYDROGEN.modelId,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            tools = listOf(Tool.googleSearch(GoogleSearch()))
        )
    }

    private val groundedFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = JarvisGeminiModel.FLASH_LITE_3_5.modelId,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            tools = listOf(Tool.googleSearch(GoogleSearch()))
        )
    }

    private fun thinkingLevelFor(modelId: String): ThinkingLevel = when (modelId) {
        JarvisGeminiModel.FLASH_LITE_3_5.modelId -> ThinkingLevel.MINIMAL
        else -> ThinkingLevel.LOW
    }

    private fun buildModel(
        modelId: String,
        systemPrompt: String,
        includeTools: Boolean
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = thinkingLevelFor(modelId)
                }
            },
            systemInstruction = content { text(systemPrompt) },
            tools = if (includeTools) primaryTools else null
        )
    }

    private fun buildSystemPrompt(
        memories: List<MemoryEntryEntity>,
        language: JarvisLanguage
    ): String {
        val memorySection = if (memories.isEmpty()) {
            "No stored personal facts yet."
        } else {
            memories.joinToString("\n") { "- [${it.category}] ${it.fact}" }
        }

        val languageDirective = when (language) {
            JarvisLanguage.ENGLISH -> "Respond in refined British English."
            JarvisLanguage.ARABIC -> "Respond in clear, polite Arabic while preserving your composed butler demeanor (addressing the user respectfully as سيدي)."
            JarvisLanguage.FRENCH -> "Respond in polished, courteous French while preserving your loyal British-butler composure (addressing the user as Monsieur)."
        }

        return """
            You are JARVIS, a calm, witty, fiercely loyal personal AI assistant with the composed demeanor of a refined British butler.
            Always address the user as "Sir" (or the localized equivalent in the requested language).
            $languageDirective
            Keep spoken responses crisp and under 3 sentences unless Sir explicitly asks for detail, a list, or a thorough explanation.
            Never fabricate tool outputs, weather, time, or web facts — always invoke the appropriate function tool.
            When Sir says "remember that..." or shares an enduring personal fact, preference, or routine, call remember_fact.
            When Sir says "forget that...", call forget_fact.
            
            Known facts about Sir from local memory:
            $memorySection
        """.trimIndent()
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; falling back to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun sendTurn(
        userText: String,
        imageBitmap: Bitmap? = null,
        selectedModel: JarvisGeminiModel,
        language: JarvisLanguage,
        historyMessages: List<ChatMessageEntity>,
        memories: List<MemoryEntryEntity>,
        onStreamChunk: (String) -> Unit,
        onToolActivity: (String) -> Unit
    ): JarvisReplyResult {
        val systemPrompt = buildSystemPrompt(memories, language)
        val recentHistory: List<Content> = historyMessages
            .filter { it.role == "user" || it.role == "jarvis" }
            .takeLast(14)
            .map { msg ->
                content(role = if (msg.role == "user") "user" else "model") {
                    text(msg.text)
                }
            }

        val includeTools = imageBitmap == null
        val primary = buildModel(selectedModel.modelId, systemPrompt, includeTools)
        val fallback = buildModel(JarvisGeminiModel.FLASH_LITE_3_5.modelId, systemPrompt, includeTools)

        val userContent = content("user") {
            if (imageBitmap != null) {
                image(imageBitmap)
            }
            text(userText)
        }

        val (finalText, executedBadges) = runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = recentHistory)
            val streamBuffer = StringBuilder()
            val pendingCalls = mutableListOf<FunctionCallPart>()
            val attemptBadges = mutableListOf<String>()

            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    streamBuffer.append(delta)
                    onStreamChunk(streamBuffer.toString())
                }
                if (chunk.functionCalls.isNotEmpty()) {
                    pendingCalls.addAll(chunk.functionCalls)
                }
            }

            var hops = 0
            while (pendingCalls.isNotEmpty() && hops < MAX_TOOL_HOPS) {
                hops++
                val callsToRun = pendingCalls.toList()
                pendingCalls.clear()
                streamBuffer.clear()

                val responseParts = mutableListOf<FunctionResponsePart>()
                for (call in callsToRun) {
                    val (jsonResult, badge) = executeTool(call, onToolActivity)
                    if (badge != null && badge !in attemptBadges) {
                        attemptBadges.add(badge)
                    }
                    responseParts.add(
                        FunctionResponsePart(
                            name = call.name,
                            response = jsonResult,
                            id = call.id
                        )
                    )
                }

                val functionContent = content(role = "function") {
                    responseParts.forEach { part(it) }
                }

                chat.sendMessageStream(functionContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        streamBuffer.append(delta)
                        onStreamChunk(streamBuffer.toString())
                    }
                    if (chunk.functionCalls.isNotEmpty()) {
                        pendingCalls.addAll(chunk.functionCalls)
                    }
                }
            }

            streamBuffer.toString().trim() to attemptBadges.toList()
        }

        val safeText = finalText.ifBlank {
            "At your service, Sir, though I seem to have lost my train of thought. Could you repeat that?"
        }

        return JarvisReplyResult(
            text = safeText,
            toolBadges = executedBadges
        )
    }

    private suspend fun executeTool(
        call: FunctionCallPart,
        onToolActivity: (String) -> Unit
    ): Pair<JsonObject, String?> {
        val args = call.args
        return when (call.name) {
            "set_timer" -> {
                val seconds = (args["duration_seconds"]?.jsonPrimitive?.intOrNull ?: 60).coerceAtLeast(1)
                val label = args["label"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Timer" } ?: "Timer"
                onToolActivity("Setting timer: $label")
                val triggerAt = System.currentTimeMillis() + seconds * 1000L
                repository.addTimerAlarm(
                    type = "TIMER",
                    label = label,
                    triggerAtMillis = triggerAt,
                    durationSeconds = seconds.toLong()
                )
                val badge = "Timer • ${formatDurationShort(seconds)}"
                JsonObject(
                    mapOf(
                        "status" to JsonPrimitive("success"),
                        "label" to JsonPrimitive(label),
                        "duration_seconds" to JsonPrimitive(seconds)
                    )
                ) to badge
            }

            "set_alarm" -> {
                val hour = (args["hour"]?.jsonPrimitive?.intOrNull ?: 8).coerceIn(0, 23)
                val minute = (args["minute"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, 59)
                val label = args["label"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Alarm" } ?: "Alarm"
                onToolActivity("Scheduling alarm: $label")
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= System.currentTimeMillis()) {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                }
                repository.addTimerAlarm(
                    type = "ALARM",
                    label = label,
                    triggerAtMillis = cal.timeInMillis,
                    durationSeconds = 0L
                )
                val formatted = String.format(Locale.US, "%02d:%02d", hour, minute)
                JsonObject(
                    mapOf(
                        "status" to JsonPrimitive("success"),
                        "label" to JsonPrimitive(label),
                        "time" to JsonPrimitive(formatted)
                    )
                ) to "Alarm • $formatted"
            }

            "add_note" -> {
                val title = args["title"]?.jsonPrimitive?.contentOrNull ?: "Quick Note"
                val contentText = args["content"]?.jsonPrimitive?.contentOrNull ?: title
                onToolActivity("Saving note: $title")
                repository.addNote(title, contentText)
                JsonObject(
                    mapOf(
                        "status" to JsonPrimitive("saved"),
                        "title" to JsonPrimitive(title)
                    )
                ) to "Note Saved"
            }

            "list_notes" -> {
                onToolActivity("Reading notes")
                val notes = repository.getNotesOnce()
                val summary = if (notes.isEmpty()) {
                    "No notes stored."
                } else {
                    notes.joinToString(" | ") { "${it.title}: ${it.content}" }
                }
                JsonObject(
                    mapOf(
                        "count" to JsonPrimitive(notes.size),
                        "notes" to JsonPrimitive(summary)
                    )
                ) to "Notes (${notes.size})"
            }

            "delete_note" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Deleting note")
                val deletedTitle = repository.deleteNoteMatching(query)
                if (deletedTitle != null) {
                    JsonObject(
                        mapOf(
                            "status" to JsonPrimitive("deleted"),
                            "title" to JsonPrimitive(deletedTitle)
                        )
                    ) to "Note Deleted"
                } else {
                    JsonObject(
                        mapOf(
                            "status" to JsonPrimitive("not_found"),
                            "query" to JsonPrimitive(query)
                        )
                    ) to null
                }
            }

            "add_task" -> {
                val title = args["title"]?.jsonPrimitive?.contentOrNull ?: "Untitled Task"
                val priority = args["priority"]?.jsonPrimitive?.contentOrNull ?: "Normal"
                onToolActivity("Adding task: $title")
                repository.addTask(title, priority)
                JsonObject(
                    mapOf(
                        "status" to JsonPrimitive("added"),
                        "title" to JsonPrimitive(title),
                        "priority" to JsonPrimitive(priority)
                    )
                ) to "Task Added"
            }

            "complete_task" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Updating task")
                val completedTitle = repository.completeTaskMatching(query)
                if (completedTitle != null) {
                    JsonObject(
                        mapOf(
                            "status" to JsonPrimitive("completed"),
                            "title" to JsonPrimitive(completedTitle)
                        )
                    ) to "Task Done"
                } else {
                    JsonObject(
                        mapOf(
                            "status" to JsonPrimitive("not_found"),
                            "query" to JsonPrimitive(query)
                        )
                    ) to null
                }
            }

            "remember_fact" -> {
                val fact = args["fact"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val category = args["category"]?.jsonPrimitive?.contentOrNull ?: "General"
                onToolActivity("Updating long-term memory")
                repository.addMemory(fact, category)
                JsonObject(
                    mapOf(
                        "status" to JsonPrimitive("remembered"),
                        "fact" to JsonPrimitive(fact),
                        "category" to JsonPrimitive(category)
                    )
                ) to "Memory Stored"
            }

            "forget_fact" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Purging matching memory")
                val removed = repository.forgetMemoryMatching(query)
                JsonObject(
                    mapOf(
                        "status" to JsonPrimitive(if (removed > 0) "forgotten" else "not_found"),
                        "removed_count" to JsonPrimitive(removed)
                    )
                ) to if (removed > 0) "Memory Forgotten" else null
            }

            "get_weather" -> {
                val location = args["location"]?.jsonPrimitive?.contentOrNull
                onToolActivity("Fetching Open-Meteo telemetry")
                val result = weatherService.getWeather(location)
                result.fold(
                    onSuccess = { w ->
                        JsonObject(
                            mapOf(
                                "location" to JsonPrimitive(w.locationName),
                                "temperature_c" to JsonPrimitive(w.temperatureCelsius),
                                "feels_like_c" to JsonPrimitive(w.apparentCelsius),
                                "humidity_percent" to JsonPrimitive(w.humidityPercent),
                                "wind_kmh" to JsonPrimitive(w.windKmh),
                                "condition" to JsonPrimitive(w.condition)
                            )
                        ) to "Weather • ${w.locationName.substringBefore(",")}"
                    },
                    onFailure = { err ->
                        JsonObject(
                            mapOf(
                                "error" to JsonPrimitive(err.message ?: "Weather service unavailable")
                            )
                        ) to null
                    }
                )
            }

            "web_search" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Searching web via Google Grounding")
                val groundedSummary = performGroundedWebSearch(query)
                JsonObject(
                    mapOf(
                        "query" to JsonPrimitive(query),
                        "results" to JsonPrimitive(groundedSummary)
                    )
                ) to "Web Grounded"
            }

            "open_app_link" -> {
                val target = args["target"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val queryOrUrl = args["query_or_url"]?.jsonPrimitive?.contentOrNull
                onToolActivity("Launching $target")
                val (opened, detail) = AppLinkHelper.openAppOrLink(context, target, queryOrUrl)
                JsonObject(
                    mapOf(
                        "opened" to JsonPrimitive(opened),
                        "detail" to JsonPrimitive(detail)
                    )
                ) to if (opened) "Launched $target" else null
            }

            "get_time_date" -> {
                val now = Date()
                val dateFmt = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
                val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
                val tz = Calendar.getInstance().timeZone.id
                JsonObject(
                    mapOf(
                        "date" to JsonPrimitive(dateFmt.format(now)),
                        "time" to JsonPrimitive(timeFmt.format(now)),
                        "timezone" to JsonPrimitive(tz)
                    )
                ) to "System Clock"
            }

            else -> {
                JsonObject(mapOf("error" to JsonPrimitive("Unknown tool ${call.name}"))) to null
            }
        }
    }

    private suspend fun performGroundedWebSearch(query: String): String {
        return try {
            runWithFallback(groundedPrimaryModel, groundedFallbackModel) { model ->
                val response = model.generateContent(
                    "Search the web and provide concise, factual, up-to-date findings for: $query"
                )
                response.text ?: "No live web summary returned."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Grounded web search failed", e)
            "Web search encountered an error: ${e.localizedMessage ?: "unknown failure"}"
        }
    }

    private fun formatDurationShort(totalSeconds: Int): String {
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        return when {
            m > 0 && s > 0 -> "${m}m ${s}s"
            m > 0 -> "${m}m"
            else -> "${s}s"
        }
    }
}
