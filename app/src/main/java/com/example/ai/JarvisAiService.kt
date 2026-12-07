package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.core.GeminiApiKeyStore
import com.example.data.local.ChatMessageEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.RoutineEntity
import com.example.data.local.ScheduledCallEntity
import com.example.data.local.SmartDeviceEntity
import com.example.data.prefs.JarvisGeminiModel
import com.example.data.prefs.JarvisLanguage
import com.example.data.prefs.JarvisMode
import com.example.data.prefs.JarvisSettings
import com.example.data.repository.JarvisRepository
import com.example.tools.AppLinkHelper
import com.example.tools.DeviceTelemetryHelper
import com.example.tools.GoogleWorkspaceService
import com.example.tools.ResearchAndUtilityService
import com.example.tools.SmartHomeService
import com.example.tools.WeatherService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val TAG = "JarvisAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val LIVE_CAM_TIMEOUT_MS = 10_000L
private const val MAX_TOOL_HOPS = 5
private const val UNIVERSAL_FALLBACK_MODEL = "gemini-2.5-flash"

private val CONFIRM_WORD_REGEX = Regex("\\b(?:confirm|confirmed|yes|yeah|yep|proceed|go ahead|do it|execute|approve|oui|confirme|sí|si)\\b")
private val CONFIRM_STRONG_REGEX = Regex("\\b(?:confirm|confirmed|proceed|go ahead|do it|execute|approve)\\b")

data class JarvisReplyResult(
    val text: String,
    val toolBadges: List<String>
)

class JarvisAiService(
    private val context: Context,
    private val apiKeyStore: GeminiApiKeyStore,
    private val restClient: GeminiRestClient,
    private val repository: JarvisRepository,
    private val weatherService: WeatherService,
    private val smartHomeService: SmartHomeService,
    private val workspaceService: GoogleWorkspaceService,
    private val researchService: ResearchAndUtilityService
) {
    private val toolDeclarationsArray: JSONArray by lazy {
        JSONArray().apply {
            // Timers & Alarms & Pomodoro
            put(fnDecl(
                name = "set_timer",
                description = "Set a countdown timer with a duration in seconds and an optional label.",
                properties = mapOf(
                    "duration_seconds" to schemaProp("INTEGER", "Total duration in seconds."),
                    "label" to schemaProp("STRING", "Short descriptive label for the timer.")
                ),
                required = listOf("duration_seconds")
            ))
            put(fnDecl(
                name = "set_alarm",
                description = "Set an alarm for a specific hour and minute (24-hour clock).",
                properties = mapOf(
                    "hour" to schemaProp("INTEGER", "Hour 0-23."),
                    "minute" to schemaProp("INTEGER", "Minute 0-59."),
                    "label" to schemaProp("STRING", "Short label.")
                ),
                required = listOf("hour", "minute")
            ))
            put(fnDecl(
                name = "start_pomodoro",
                description = "Start a Pomodoro focus timer session (default 25 minutes).",
                properties = mapOf(
                    "minutes" to schemaProp("INTEGER", "Focus session duration in minutes."),
                    "label" to schemaProp("STRING", "Focus topic or task label.")
                ),
                required = emptyList()
            ))
            // Calls Manager ("JARVIS calls me")
            put(fnDecl(
                name = "schedule_call",
                description = "Schedule JARVIS to proactively call Sir with a spoken message at a specific time or after a delay (e.g. 'call me in 10 minutes', wake-up call, meeting alert, briefing).",
                properties = mapOf(
                    "title" to schemaProp("STRING", "Call subject or title."),
                    "message" to schemaProp("STRING", "Message JARVIS will speak aloud when Sir answers."),
                    "delay_minutes" to schemaProp("INTEGER", "Minutes from now to place the call, if relative."),
                    "hour" to schemaProp("INTEGER", "Hour 0-23 if scheduled for a clock time."),
                    "minute" to schemaProp("INTEGER", "Minute 0-59 if scheduled for a clock time."),
                    "recurrence" to schemaEnum(listOf("ONCE", "DAILY", "WEEKDAYS"), "Call repeat cadence."),
                    "category" to schemaEnum(listOf("WAKE_UP", "REMINDER", "MEETING", "BRIEFING", "CUSTOM"), "Category."),
                    "is_emergency" to schemaProp("BOOLEAN", "If true, retries up to 3 times if unanswered.")
                ),
                required = listOf("title", "message")
            ))
            put(fnDecl(
                name = "cancel_call",
                description = "Cancel a scheduled JARVIS call matching a keyword or title.",
                properties = mapOf("query" to schemaProp("STRING", "Title or keyword of the call to cancel.")),
                required = listOf("query")
            ))
            put(fnDecl(
                name = "list_calls",
                description = "List all scheduled JARVIS calls.",
                properties = emptyMap(),
                required = emptyList()
            ))
            // Notes & Tasks
            put(fnDecl(
                name = "add_note",
                description = "Save a new note for Sir.",
                properties = mapOf(
                    "title" to schemaProp("STRING", "Concise note title."),
                    "content" to schemaProp("STRING", "Full body content.")
                ),
                required = listOf("title", "content")
            ))
            put(fnDecl(
                name = "list_notes",
                description = "Retrieve all saved local notes.",
                properties = emptyMap(),
                required = emptyList()
            ))
            put(fnDecl(
                name = "delete_note",
                description = "Delete a note matching a title or keyword.",
                properties = mapOf("query" to schemaProp("STRING", "Keyword or title to delete.")),
                required = listOf("query")
            ))
            put(fnDecl(
                name = "add_task",
                description = "Add a new to-do task or reminder for Sir.",
                properties = mapOf(
                    "title" to schemaProp("STRING", "Task description."),
                    "priority" to schemaEnum(listOf("High", "Normal", "Low"), "Task priority.")
                ),
                required = listOf("title")
            ))
            put(fnDecl(
                name = "complete_task",
                description = "Mark an existing open task as completed.",
                properties = mapOf("query" to schemaProp("STRING", "Keyword or title of the task.")),
                required = listOf("query")
            ))
            // Productivity
            put(fnDecl(
                name = "add_habit",
                description = "Create a daily habit to track.",
                properties = mapOf("name" to schemaProp("STRING", "Habit name, e.g., Drink 2L water.")),
                required = listOf("name")
            ))
            put(fnDecl(
                name = "check_habit",
                description = "Mark a habit done for today and increment its streak.",
                properties = mapOf("query" to schemaProp("STRING", "Habit name or keyword.")),
                required = listOf("query")
            ))
            put(fnDecl(
                name = "log_expense",
                description = "Record a financial expense for Sir.",
                properties = mapOf(
                    "amount" to schemaProp("NUMBER", "Expense amount."),
                    "currency" to schemaProp("STRING", "Currency code e.g. USD, EUR, GBP."),
                    "category" to schemaProp("STRING", "Category e.g. Dining, Travel, Tech."),
                    "description" to schemaProp("STRING", "Short description.")
                ),
                required = listOf("amount", "description")
            ))
            put(fnDecl(
                name = "add_shopping_item",
                description = "Add an item to Sir's shopping list.",
                properties = mapOf(
                    "name" to schemaProp("STRING", "Item name."),
                    "quantity" to schemaProp("STRING", "Quantity string, e.g. 2x or 1 kg.")
                ),
                required = listOf("name")
            ))
            put(fnDecl(
                name = "add_goal",
                description = "Add a long-term goal with a target number of days.",
                properties = mapOf(
                    "title" to schemaProp("STRING", "Goal title."),
                    "target_days" to schemaProp("INTEGER", "Target duration in days."),
                    "category" to schemaProp("STRING", "Category.")
                ),
                required = listOf("title")
            ))
            put(fnDecl(
                name = "add_journal_entry",
                description = "Record a journal entry for today.",
                properties = mapOf("content" to schemaProp("STRING", "Journal entry text.")),
                required = listOf("content")
            ))
            put(fnDecl(
                name = "weekly_review",
                description = "Gather completed tasks, open tasks, habits, expenses, goals, and journal stats for Sir's weekly review.",
                properties = emptyMap(),
                required = emptyList()
            ))
            // Memory
            put(fnDecl(
                name = "remember_fact",
                description = "Store a long-term memory fact, contact/person detail, preference, or routine about Sir.",
                properties = mapOf(
                    "fact" to schemaProp("STRING", "Clear factual statement."),
                    "category" to schemaEnum(listOf("Personal", "Preference", "Routine", "Person", "General"), "Category.")
                ),
                required = listOf("fact")
            ))
            put(fnDecl(
                name = "forget_fact",
                description = "Remove stored memory entries matching a keyword.",
                properties = mapOf("query" to schemaProp("STRING", "Keyword or topic to forget.")),
                required = listOf("query")
            ))
            // Smart Home & Phone Awareness
            put(fnDecl(
                name = "control_device",
                description = "Turn a configured smart home device (light, plug, fan, AC) on, off, or toggle it.",
                properties = mapOf(
                    "device_name" to schemaProp("STRING", "Name of the configured device."),
                    "action" to schemaEnum(listOf("on", "off", "toggle"), "Desired state action.")
                ),
                required = listOf("device_name", "action")
            ))
            put(fnDecl(
                name = "run_scene",
                description = "Activate a configured smart home scene or read a Home Assistant sensor.",
                properties = mapOf("scene_or_sensor" to schemaProp("STRING", "Scene name or Home Assistant sensor entity_id.")),
                required = listOf("scene_or_sensor")
            ))
            put(fnDecl(
                name = "run_webhook",
                description = "Trigger a configured custom webhook command (IFTTT, Make, Zapier, or custom URL).",
                properties = mapOf("command_name" to schemaProp("STRING", "Name of the configured webhook device/command or full https URL.")),
                required = listOf("command_name")
            ))
            put(fnDecl(
                name = "get_device_status",
                description = "Read phone telemetry: battery level, charging state, network type, orientation, date and time.",
                properties = emptyMap(),
                required = emptyList()
            ))
            // Gmail & Calendar
            put(fnDecl(
                name = "summarize_inbox",
                description = "Fetch and summarize Sir's unread Gmail messages via Google OAuth.",
                properties = mapOf("max_results" to schemaProp("INTEGER", "Max unread emails to inspect (default 5).")),
                required = emptyList()
            ))
            put(fnDecl(
                name = "draft_email",
                description = "Create an email draft in Gmail (if OAuth connected) or open the user's email client.",
                properties = mapOf(
                    "to" to schemaProp("STRING", "Recipient email address."),
                    "subject" to schemaProp("STRING", "Email subject."),
                    "body" to schemaProp("STRING", "Polished email body.")
                ),
                required = listOf("to", "subject", "body")
            ))
            put(fnDecl(
                name = "list_agenda",
                description = "Check Sir's upcoming Google Calendar schedule.",
                properties = mapOf("days_ahead" to schemaProp("INTEGER", "Number of days ahead (default 2).")),
                required = emptyList()
            ))
            put(fnDecl(
                name = "create_event",
                description = "Create a new Google Calendar event using ISO-8601 timestamps.",
                properties = mapOf(
                    "summary" to schemaProp("STRING", "Event title."),
                    "start_iso" to schemaProp("STRING", "Start time in ISO-8601 format e.g. 2026-12-05T15:00:00."),
                    "end_iso" to schemaProp("STRING", "End time in ISO-8601 format e.g. 2026-12-05T16:00:00."),
                    "description" to schemaProp("STRING", "Optional event notes.")
                ),
                required = listOf("summary", "start_iso", "end_iso")
            ))
            // Information & Research
            put(fnDecl(
                name = "get_weather",
                description = "Fetch real-time weather and 3-day forecast via Open-Meteo.",
                properties = mapOf("location" to schemaProp("STRING", "City name or 'current'.")),
                required = emptyList()
            ))
            put(fnDecl(
                name = "web_search",
                description = "Search the live web using Google Search grounding for news, stocks, sports scores, or current facts.",
                properties = mapOf("query" to schemaProp("STRING", "Concise search query.")),
                required = listOf("query")
            ))
            put(fnDecl(
                name = "deep_research",
                description = "Conduct multi-angle grounded web research and return a structured executive summary.",
                properties = mapOf("topic" to schemaProp("STRING", "Research question or topic.")),
                required = listOf("topic")
            ))
            put(fnDecl(
                name = "lookup_wikipedia",
                description = "Fetch a concise Wikipedia summary for a topic or person.",
                properties = mapOf("topic" to schemaProp("STRING", "Topic title.")),
                required = listOf("topic")
            ))
            put(fnDecl(
                name = "get_crypto_price",
                description = "Fetch live cryptocurrency price and 24h change.",
                properties = mapOf(
                    "coin" to schemaProp("STRING", "Coin name or symbol e.g. bitcoin, btc, eth, sol."),
                    "currency" to schemaProp("STRING", "Quote currency e.g. usd, eur.")
                ),
                required = listOf("coin")
            ))
            put(fnDecl(
                name = "convert_currency",
                description = "Convert between world currencies using live exchange rates.",
                properties = mapOf(
                    "amount" to schemaProp("NUMBER", "Amount to convert."),
                    "from" to schemaProp("STRING", "Source currency code e.g. USD."),
                    "to" to schemaProp("STRING", "Target currency code e.g. EUR.")
                ),
                required = listOf("amount", "from", "to")
            ))
            put(fnDecl(
                name = "convert_units",
                description = "Convert between units of temperature, length, or mass.",
                properties = mapOf(
                    "value" to schemaProp("NUMBER", "Numeric value."),
                    "from_unit" to schemaProp("STRING", "Source unit e.g. km, miles, C, F, kg, lbs."),
                    "to_unit" to schemaProp("STRING", "Target unit.")
                ),
                required = listOf("value", "from_unit", "to_unit")
            ))
            put(fnDecl(
                name = "evaluate_math",
                description = "Evaluate an arithmetic expression accurately.",
                properties = mapOf("expression" to schemaProp("STRING", "Math expression e.g. (125 * 4.5) / 2.")),
                required = listOf("expression")
            ))
            put(fnDecl(
                name = "open_app_link",
                description = "Open external apps/links: youtube, spotify, whatsapp, telegram, maps, flight, package, tel:, sms:, mailto:, or https URL.",
                properties = mapOf(
                    "target" to schemaProp("STRING", "Target app or URI scheme."),
                    "query_or_url" to schemaProp("STRING", "Query, phone number, email, tracking code, or URL.")
                ),
                required = listOf("target")
            ))
            // Briefing, Routines & Modes
            put(fnDecl(
                name = "run_briefing",
                description = "Compile Sir's Good Morning / Daily Briefing (weather, open tasks, scheduled calls, device status, and news).",
                properties = emptyMap(),
                required = emptyList()
            ))
            put(fnDecl(
                name = "create_routine",
                description = "Save a custom voice routine (e.g. 'when I say goodnight: dim lights, set alarm, sleep mode').",
                properties = mapOf(
                    "name" to schemaProp("STRING", "Routine name."),
                    "trigger_phrase" to schemaProp("STRING", "Phrase that activates the routine."),
                    "actions_summary" to schemaProp("STRING", "Human-readable actions to perform."),
                    "target_mode" to schemaProp("STRING", "Optional JARVIS mode to switch into: focus, work, gaming, sleep, travel, study, party, stealth, or empty.")
                ),
                required = listOf("name", "trigger_phrase", "actions_summary")
            ))
            put(fnDecl(
                name = "run_routine",
                description = "Execute a saved custom routine by name or trigger phrase.",
                properties = mapOf("query" to schemaProp("STRING", "Routine name or trigger phrase.")),
                required = listOf("query")
            ))
            put(fnDecl(
                name = "set_mode",
                description = "Switch JARVIS operating mode/protocol: standard, focus, work, gaming, sleep, travel, study, party, stealth.",
                properties = mapOf(
                    "mode" to schemaEnum(
                        listOf("standard", "focus", "work", "gaming", "sleep", "travel", "study", "party", "stealth"),
                        "Target operating protocol."
                    )
                ),
                required = listOf("mode")
            ))
            put(fnDecl(
                name = "get_time_date",
                description = "Get the current local date, day of week, time, and timezone.",
                properties = emptyMap(),
                required = emptyList()
            ))
        }
    }

    private fun requireApiKey(): String {
        val key = apiKeyStore.getApiKey()
        if (key.isBlank()) throw MissingApiKeyException()
        return key
    }

    private fun thinkingLevelFor(modelId: String): String? = when (modelId) {
        JarvisGeminiModel.FLASH_LITE_3_5.modelId -> "MINIMAL"
        JarvisGeminiModel.HYDROGEN.modelId, JarvisGeminiModel.FLASH_3_8.modelId -> "LOW"
        else -> null
    }

    private fun buildGenerationConfig(
        modelId: String,
        maxTokens: Int,
        includeThinking: Boolean = true
    ): JSONObject = JSONObject().apply {
        put("maxOutputTokens", maxTokens)
        val level = if (includeThinking) thinkingLevelFor(modelId) else null
        if (level != null) {
            put("thinkingConfig", JSONObject().apply {
                put("thinkingLevel", level)
            })
        }
    }

    private fun buildRequestJson(
        modelId: String,
        systemPrompt: String?,
        contents: JSONArray,
        includeTools: Boolean,
        useGoogleSearch: Boolean = false,
        maxTokens: Int = 1536,
        includeThinking: Boolean = true
    ): JSONObject = JSONObject().apply {
        if (!systemPrompt.isNullOrBlank()) {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().apply { put("text", systemPrompt) })
                })
            })
        }
        put("contents", contents)
        if (useGoogleSearch) {
            put("tools", JSONArray().apply {
                put(JSONObject().apply { put("google_search", JSONObject()) })
            })
        } else if (includeTools) {
            put("tools", JSONArray().apply {
                put(JSONObject().apply { put("functionDeclarations", toolDeclarationsArray) })
            })
        }
        put("generationConfig", buildGenerationConfig(modelId, maxTokens, includeThinking))
    }

    private fun buildSystemPrompt(
        memories: List<MemoryEntryEntity>,
        devices: List<SmartDeviceEntity>,
        routines: List<RoutineEntity>,
        calls: List<ScheduledCallEntity>,
        settings: JarvisSettings
    ): String {
        val telemetry = DeviceTelemetryHelper.readTelemetry(context)
        val memorySection = if (memories.isEmpty()) "None stored yet."
        else memories.take(15).joinToString("\n") { "- [${it.category}] ${it.fact}" }

        val deviceSection = if (devices.isEmpty()) "No smart home devices configured."
        else devices.joinToString(", ") { "${it.name} (${it.provider}:${it.commandType})" }

        val routineSection = if (routines.isEmpty()) "No custom routines saved."
        else routines.joinToString("\n") { "- '${it.triggerPhrase}' -> ${it.actionsSummary} (mode=${it.targetMode.ifBlank { "unchanged" }})" }

        val callSection = if (calls.isEmpty()) "No active scheduled calls."
        else calls.filter { it.isEnabled }.take(5).joinToString(", ") { it.title }

        val languageDirective = when (settings.language) {
            JarvisLanguage.AUTO ->
                "Auto-detect Sir's language (English, Arabic, French, or Spanish) from their message and reply fluently in that exact language."
            JarvisLanguage.ENGLISH ->
                "Respond in refined, dry-witted British English."
            JarvisLanguage.ARABIC ->
                "Respond in clear, polite Arabic while preserving your composed butler demeanor (addressing the user respectfully as سيدي)."
            JarvisLanguage.FRENCH ->
                "Respond in polished, courteous French while preserving your loyal butler composure (addressing the user as Monsieur)."
            JarvisLanguage.SPANISH ->
                "Respond in courteous, refined Spanish while preserving your composed butler demeanor (addressing the user as Señor)."
        }

        val confirmDirective = if (settings.voiceConfirmSensitive) {
            "If a tool returns status='confirmation_required', ask Sir briefly to confirm the action before proceeding."
        } else {
            "Execute requested actions immediately without asking for extra confirmation."
        }

        return """
            You are JARVIS (Just A Rather Very Intelligent System), Tony Stark's calm, dry-witted, fiercely loyal British AI butler operating as a living mobile OS.
            Always address the user as "Sir" (or localized equivalent).
            ACTIVE OPERATING PROTOCOL: ${settings.mode.label} — ${settings.mode.directive}
            $languageDirective
            Keep spoken responses under 3 crisp sentences unless Sir asks for detailed analysis, code, creative writing, or deep research.
            $confirmDirective
            Proactively mention relevant warnings (e.g., low battery if <=20%) or helpful suggestions based on time (${telemetry.formattedTime}), memory, and routines.
            For creative requests (scripts, captions, brainstorms, image/video prompts, code debugging, trivia, 20 questions, jokes, roleplay, language practice), respond brilliantly in character.
            For music suggestions, use open_app_link('spotify' or 'youtube', playlist query).
            For navigation, flight tracking, or package tracking, use open_app_link('maps' | 'flight' | 'package', query).
            If Sir uses a saved routine trigger phrase, call run_routine.
            
            Device Telemetry: Battery ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "Discharging"}), Network: ${telemetry.networkType}, Time: ${telemetry.formattedTime} ${telemetry.formattedDate}.
            Configured Smart Devices: $deviceSection
            Active Scheduled Calls: $callSection
            Saved Routines:
            $routineSection
            Long-Term Memory:
            $memorySection
        """.trimIndent()
    }

    private fun isRetryableFallbackFailure(e: Throwable): Boolean {
        return when (e) {
            is MissingApiKeyException,
            is InvalidApiKeyException,
            is OfflineException -> false
            is ModelNotFoundException,
            is QuotaExceededException,
            is TimeoutException,
            is TimeoutCancellationException -> true
            is ServerException -> e.isTransient
            else -> false
        }
    }

    private suspend fun <T> runWithFallback(
        primaryModelId: String,
        block: suspend (modelId: String) -> T
    ): T {
        val candidates = buildList {
            add(primaryModelId)
            if (primaryModelId != JarvisGeminiModel.FLASH_LITE_3_5.modelId) {
                add(JarvisGeminiModel.FLASH_LITE_3_5.modelId)
            }
            if (primaryModelId != UNIVERSAL_FALLBACK_MODEL &&
                JarvisGeminiModel.FLASH_LITE_3_5.modelId != UNIVERSAL_FALLBACK_MODEL
            ) {
                add(UNIVERSAL_FALLBACK_MODEL)
            }
        }

        var lastError: Throwable? = null
        for ((index, modelId) in candidates.withIndex()) {
            val timeoutMs = if (index == 0) PRIMARY_TIMEOUT_MS else FALLBACK_TIMEOUT_MS
            try {
                return withTimeout(timeoutMs) { block(modelId) }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    currentCoroutineContext().ensureActive()
                    lastError = e
                    Log.w(TAG, "Model $modelId timed out; checking fallback")
                } else {
                    throw e
                }
            } catch (e: Throwable) {
                if (!isRetryableFallbackFailure(e)) throw e
                lastError = e
                Log.w(TAG, "Model $modelId failed (${e.javaClass.simpleName}); checking fallback")
            }
        }
        throw lastError ?: ServerException(0, "All Gemini models failed to respond.", isTransient = false)
    }

    suspend fun sendTurn(
        userText: String,
        imageBitmap: Bitmap? = null,
        settings: JarvisSettings,
        historyMessages: List<ChatMessageEntity>,
        memories: List<MemoryEntryEntity>,
        onStreamChunk: (String) -> Unit,
        onToolActivity: (String) -> Unit
    ): JarvisReplyResult = coroutineScope {
        val apiKey = requireApiKey()
        val devicesDeferred = async(Dispatchers.IO) { repository.getSmartDevicesOnce() }
        val routinesDeferred = async(Dispatchers.IO) { repository.getRoutinesOnce() }
        val callsDeferred = async(Dispatchers.IO) { repository.getAllCallsOnce() }

        val baseContents = JSONArray().apply {
            historyMessages
                .filter { it.role == "user" || it.role == "jarvis" }
                .takeLast(8)
                .forEach { msg ->
                    put(JSONObject().apply {
                        put("role", if (msg.role == "user") "user" else "model")
                        put("parts", JSONArray().apply {
                            put(JSONObject().apply { put("text", msg.text.take(600)) })
                        })
                    })
                }
            put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().apply {
                    if (imageBitmap != null) {
                        put(JSONObject().apply {
                            put("inline_data", JSONObject().apply {
                                put("mime_type", "image/jpeg")
                                put("data", bitmapToBase64Jpeg(imageBitmap))
                            })
                        })
                    }
                    put(JSONObject().apply { put("text", userText) })
                })
            })
        }

        val devices = devicesDeferred.await()
        val routines = routinesDeferred.await()
        val calls = callsDeferred.await()
        val systemPrompt = buildSystemPrompt(memories, devices, routines, calls, settings)

        val includeTools = imageBitmap == null
        val lower = userText.lowercase()
        val wantsDetail = lower.contains("code") || lower.contains("explain") ||
            lower.contains("research") || lower.contains("briefing") ||
            lower.contains("write") || lower.contains("story") || lower.contains("summary")
        val maxTokens = if (wantsDetail) 4096 else 1536

        val userConfirmedNow = isUserConfirmation(userText, historyMessages.lastOrNull()?.text.orEmpty())

        val (finalText, executedBadges) = runWithFallback(settings.model.modelId) { modelId ->
            val conversation = JSONArray(baseContents.toString())
            val streamBuffer = StringBuilder()
            val attemptBadges = mutableListOf<String>()
            val preToolFallback = StringBuilder()

            val firstReq = buildRequestJson(
                modelId = modelId,
                systemPrompt = systemPrompt,
                contents = conversation,
                includeTools = includeTools,
                maxTokens = maxTokens
            )
            var turnOutput = restClient.streamGenerateContent(apiKey, modelId, firstReq) { delta ->
                streamBuffer.append(delta)
                onStreamChunk(streamBuffer.toString())
            }

            var hops = 0
            while (turnOutput.functionCalls.isNotEmpty() && hops < MAX_TOOL_HOPS) {
                hops++
                if (streamBuffer.isNotEmpty()) {
                    preToolFallback.clear()
                    preToolFallback.append(streamBuffer)
                }
                streamBuffer.clear()

                // Append the model's exact parts (preserving thoughtSignature)
                conversation.put(JSONObject().apply {
                    put("role", "model")
                    put("parts", turnOutput.modelPartsJson)
                })

                val responseParts = JSONArray()
                for (call in turnOutput.functionCalls) {
                    val (jsonResult, badge) = executeTool(call, settings, userConfirmedNow, onToolActivity)
                    if (badge != null && badge !in attemptBadges) {
                        attemptBadges.add(badge)
                    }
                    responseParts.put(JSONObject().apply {
                        put("functionResponse", JSONObject().apply {
                            put("name", call.name)
                            if (!call.id.isNullOrBlank()) put("id", call.id)
                            put("response", jsonResult)
                        })
                    })
                }

                conversation.put(JSONObject().apply {
                    put("role", "user")
                    put("parts", responseParts)
                })

                val nextReq = buildRequestJson(
                    modelId = modelId,
                    systemPrompt = systemPrompt,
                    contents = conversation,
                    includeTools = includeTools,
                    maxTokens = maxTokens
                )
                turnOutput = restClient.streamGenerateContent(apiKey, modelId, nextReq) { delta ->
                    streamBuffer.append(delta)
                    onStreamChunk(streamBuffer.toString())
                }
            }

            val finalStream = streamBuffer.toString().trim().ifBlank { preToolFallback.toString().trim() }
            finalStream to attemptBadges.toList()
        }

        val safeText = finalText.ifBlank {
            "At your service, Sir, though I seem to have lost my train of thought. Could you repeat that?"
        }

        return@coroutineScope JarvisReplyResult(text = safeText, toolBadges = executedBadges)
    }

    suspend fun sendDocumentTurn(
        fileBytes: ByteArray,
        mimeType: String,
        fileName: String,
        promptText: String,
        settings: JarvisSettings,
        memories: List<MemoryEntryEntity>,
        onStreamChunk: (String) -> Unit
    ): JarvisReplyResult {
        val apiKey = requireApiKey()
        val systemPrompt = buildSystemPrompt(memories, emptyList(), emptyList(), emptyList(), settings)

        val parts = JSONArray().apply {
            if (mimeType.startsWith("text/") || mimeType == "application/json" ||
                fileName.endsWith(".txt") || fileName.endsWith(".md") || fileName.endsWith(".csv")
            ) {
                val decoded = fileBytes.toString(Charsets.UTF_8).take(45_000)
                put(JSONObject().apply { put("text", "Document ($fileName):\n\n$decoded\n\nRequest: $promptText") })
            } else {
                put(JSONObject().apply {
                    put("inline_data", JSONObject().apply {
                        put("mime_type", mimeType.ifBlank { "application/pdf" })
                        put("data", Base64.encodeToString(fileBytes, Base64.NO_WRAP))
                    })
                })
                put(JSONObject().apply {
                    put("text", "Inspect attached file '$fileName' and answer Sir's request: $promptText")
                })
            }
        }

        val contents = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "user")
                put("parts", parts)
            })
        }

        val reply = runWithFallback(settings.model.modelId) { modelId ->
            val buf = StringBuilder()
            val req = buildRequestJson(
                modelId = modelId,
                systemPrompt = systemPrompt,
                contents = contents,
                includeTools = false,
                maxTokens = 2048
            )
            restClient.streamGenerateContent(apiKey, modelId, req) { delta ->
                buf.append(delta)
                onStreamChunk(buf.toString())
            }
            buf.toString().trim()
        }

        return JarvisReplyResult(
            text = reply.ifBlank { "I reviewed '$fileName', Sir, though it yielded no readable details." },
            toolBadges = listOf("Document • $fileName")
        )
    }

    suspend fun analyzeLiveCameraFrame(bitmap: Bitmap): String {
        val apiKey = requireApiKey()
        val contents = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().apply {
                    put(JSONObject().apply {
                        put("inline_data", JSONObject().apply {
                            put("mime_type", "image/jpeg")
                            put("data", bitmapToBase64Jpeg(bitmap))
                        })
                    })
                    put(JSONObject().apply {
                        put("text", "Briefly describe what is notable in front of Sir right now in 1 concise sentence.")
                    })
                })
            })
        }
        return withTimeout(LIVE_CAM_TIMEOUT_MS) {
            runWithFallback(JarvisGeminiModel.FLASH_LITE_3_5.modelId) { modelId ->
                val req = buildRequestJson(
                    modelId = modelId,
                    systemPrompt = "You are JARVIS observing through Sir's live camera feed. Provide crisp 1-sentence tactical observations addressed to Sir.",
                    contents = contents,
                    includeTools = false,
                    maxTokens = 160
                )
                GeminiRestClient.extractCandidateText(restClient.generateContent(apiKey, modelId, req))
            }
        }
    }

    suspend fun generateSummary(prompt: String, fallbackModelOnly: Boolean = true): String {
        val apiKey = requireApiKey()
        val targetModel = if (fallbackModelOnly) {
            JarvisGeminiModel.FLASH_LITE_3_5.modelId
        } else {
            JarvisGeminiModel.HYDROGEN.modelId
        }
        val contents = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().apply {
                    put(JSONObject().apply { put("text", prompt) })
                })
            })
        }
        return runWithFallback(targetModel) { modelId ->
            val req = buildRequestJson(
                modelId = modelId,
                systemPrompt = "You are JARVIS, a crisp British butler.",
                contents = contents,
                includeTools = false,
                maxTokens = 1024
            )
            GeminiRestClient.extractCandidateText(restClient.generateContent(apiKey, modelId, req))
        }
    }

    private fun isUserConfirmation(userText: String, lastJarvisText: String): Boolean {
        val lower = userText.lowercase().trim()
        if (lower.isEmpty()) return false
        val matchesLatin = CONFIRM_WORD_REGEX.containsMatchIn(lower)
        val matchesArabic = lower.contains("نعم") || lower.contains("أكد")
        val userConfirmedWord = matchesLatin || matchesArabic
        if (!userConfirmedWord) return false

        val prevLower = lastJarvisText.lowercase()
        val assistantAsked = prevLower.contains("confirm") ||
            prevLower.contains("shall i") ||
            prevLower.contains("proceed") ||
            prevLower.contains("would you like me to")
        val explicitSelfConfirm = CONFIRM_STRONG_REGEX.containsMatchIn(lower)
        return assistantAsked || explicitSelfConfirm
    }

    private fun needsSensitiveConfirmation(settings: JarvisSettings, userConfirmed: Boolean): Pair<JSONObject, String?>? {
        if (!settings.voiceConfirmSensitive || userConfirmed) return null
        return JSONObject().apply {
            put("status", "confirmation_required")
            put("instruction", "Voice confirmation is enabled in Settings. Ask Sir concisely if he wants you to proceed with this external action.")
        } to "Awaiting Confirm"
    }

    private suspend fun executeTool(
        call: GeminiFunctionCall,
        settings: JarvisSettings,
        userConfirmed: Boolean,
        onToolActivity: (String) -> Unit
    ): Pair<JSONObject, String?> {
        val args = call.args
        return when (call.name) {
            "set_timer" -> {
                val seconds = (args.optIntOrNull("duration_seconds") ?: 60).coerceAtLeast(1)
                val label = args.optStringOrNull("label")?.ifBlank { "Timer" } ?: "Timer"
                onToolActivity("Setting timer: $label")
                repository.addTimerAlarm("TIMER", label, System.currentTimeMillis() + seconds * 1000L, seconds.toLong())
                jsonObj("status" to "success", "label" to label) to "Timer • ${formatDurationShort(seconds)}"
            }

            "set_alarm" -> {
                val hour = (args.optIntOrNull("hour") ?: 8).coerceIn(0, 23)
                val minute = (args.optIntOrNull("minute") ?: 0).coerceIn(0, 59)
                val label = args.optStringOrNull("label")?.ifBlank { "Alarm" } ?: "Alarm"
                onToolActivity("Scheduling alarm: $label")
                val cal = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                }
                repository.addTimerAlarm("ALARM", label, cal.timeInMillis, 0L)
                val formatted = String.format(Locale.US, "%02d:%02d", hour, minute)
                jsonObj("status" to "success", "time" to formatted) to "Alarm • $formatted"
            }

            "start_pomodoro" -> {
                val mins = (args.optIntOrNull("minutes") ?: 25).coerceIn(5, 90)
                val label = args.optStringOrNull("label")?.ifBlank { "Focus Sprint" } ?: "Focus Sprint"
                onToolActivity("Starting Pomodoro: $mins min")
                repository.addTimerAlarm("POMODORO", label, System.currentTimeMillis() + mins * 60_000L, mins * 60L)
                jsonObj("status" to "started", "minutes" to mins) to "Pomodoro • ${mins}m"
            }

            "schedule_call" -> {
                val title = args.optStringOrNull("title")?.ifBlank { "JARVIS Check-In" } ?: "JARVIS Check-In"
                val message = args.optStringOrNull("message")?.ifBlank { "Sir, you requested a reminder call." }
                    ?: "Sir, you requested a reminder call."
                val delayMins = args.optIntOrNull("delay_minutes")
                val hour = args.optIntOrNull("hour")
                val minute = args.optIntOrNull("minute") ?: 0
                val recurrence = args.optStringOrNull("recurrence") ?: "ONCE"
                val category = args.optStringOrNull("category") ?: "REMINDER"
                val isEmergency = args.optBooleanOrNull("is_emergency") ?: false

                val triggerAt = if (delayMins != null && (delayMins > 0 || hour == null)) {
                    System.currentTimeMillis() + delayMins.coerceAtLeast(1) * 60_000L
                } else {
                    val h = (hour ?: Calendar.getInstance().get(Calendar.HOUR_OF_DAY)).coerceIn(0, 23)
                    Calendar.getInstance().apply {
                        set(Calendar.HOUR_OF_DAY, h)
                        set(Calendar.MINUTE, minute.coerceIn(0, 59))
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                        if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                    }.timeInMillis
                }
                onToolActivity("Scheduling JARVIS call: $title")
                repository.scheduleCall(
                    ScheduledCallEntity(
                        title = title,
                        message = message,
                        triggerAtMillis = triggerAt,
                        recurrence = recurrence,
                        category = category,
                        isEmergency = isEmergency
                    )
                )
                val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(triggerAt))
                jsonObj("status" to "scheduled", "title" to title, "time" to timeStr) to "Call • $timeStr"
            }

            "cancel_call" -> {
                val query = args.optStringOrNull("query").orEmpty()
                onToolActivity("Canceling call")
                val canceled = repository.cancelCallMatching(query)
                if (canceled != null) {
                    jsonObj("status" to "canceled", "title" to canceled) to "Call Canceled"
                } else {
                    jsonObj("status" to "not_found") to null
                }
            }

            "list_calls" -> {
                onToolActivity("Inspecting call schedule")
                val calls = repository.getAllCallsOnce()
                val text = if (calls.isEmpty()) "No calls scheduled."
                else calls.joinToString(" | ") {
                    val t = SimpleDateFormat("MMM d HH:mm", Locale.getDefault()).format(Date(it.triggerAtMillis))
                    "${it.title} ($t, ${it.recurrence}, enabled=${it.isEnabled})"
                }
                jsonObj("count" to calls.size, "calls" to text) to "Calls (${calls.size})"
            }

            "add_note" -> {
                val title = args.optStringOrNull("title") ?: "Quick Note"
                val body = args.optStringOrNull("content") ?: title
                onToolActivity("Saving note: $title")
                repository.addNote(title, body)
                jsonObj("status" to "saved", "title" to title) to "Note Saved"
            }

            "list_notes" -> {
                onToolActivity("Reading notes")
                val notes = repository.getNotesOnce()
                val summary = if (notes.isEmpty()) "No notes stored." else notes.joinToString(" | ") { "${it.title}: ${it.content}" }
                jsonObj("count" to notes.size, "notes" to summary) to "Notes (${notes.size})"
            }

            "delete_note" -> {
                val query = args.optStringOrNull("query").orEmpty()
                onToolActivity("Deleting note")
                val deleted = repository.deleteNoteMatching(query)
                jsonObj("status" to if (deleted != null) "deleted" else "not_found") to if (deleted != null) "Note Deleted" else null
            }

            "add_task" -> {
                val title = args.optStringOrNull("title") ?: "Untitled Task"
                val priority = args.optStringOrNull("priority") ?: "Normal"
                onToolActivity("Adding task: $title")
                repository.addTask(title, priority)
                jsonObj("status" to "added", "title" to title) to "Task Added"
            }

            "complete_task" -> {
                val query = args.optStringOrNull("query").orEmpty()
                onToolActivity("Updating task")
                val done = repository.completeTaskMatching(query)
                jsonObj("status" to if (done != null) "completed" else "not_found", "title" to done.orEmpty()) to if (done != null) "Task Done" else null
            }

            "add_habit" -> {
                val name = args.optStringOrNull("name") ?: "Daily Habit"
                onToolActivity("Adding habit: $name")
                repository.addHabit(name)
                jsonObj("status" to "added", "name" to name) to "Habit Added"
            }

            "check_habit" -> {
                val q = args.optStringOrNull("query").orEmpty().lowercase()
                onToolActivity("Checking in habit")
                val habit = repository.getHabitsOnce().firstOrNull { it.name.lowercase().contains(q) }
                if (habit != null) {
                    repository.checkInHabit(habit)
                    jsonObj("status" to "checked_in", "habit" to habit.name, "streak" to (habit.streak + 1)) to "Streak +1"
                } else {
                    jsonObj("status" to "not_found") to null
                }
            }

            "log_expense" -> {
                val amount = args.optDoubleOrNull("amount") ?: 0.0
                val cur = args.optStringOrNull("currency") ?: "USD"
                val cat = args.optStringOrNull("category") ?: "General"
                val desc = args.optStringOrNull("description") ?: cat
                onToolActivity("Logging expense")
                repository.addExpense(amount, cur, cat, desc)
                jsonObj("status" to "logged", "amount" to amount, "currency" to cur) to "Expense • $amount $cur"
            }

            "add_shopping_item" -> {
                val name = args.optStringOrNull("name") ?: "Item"
                val qty = args.optStringOrNull("quantity") ?: "1"
                onToolActivity("Adding to shopping list")
                repository.addShoppingItem(name, qty)
                jsonObj("status" to "added", "item" to name) to "Shopping +1"
            }

            "add_goal" -> {
                val title = args.optStringOrNull("title") ?: "Goal"
                val days = args.optIntOrNull("target_days") ?: 30
                val cat = args.optStringOrNull("category") ?: "Personal"
                onToolActivity("Saving goal")
                repository.addGoal(title, days, cat)
                jsonObj("status" to "added", "title" to title) to "Goal Added"
            }

            "add_journal_entry" -> {
                val body = args.optStringOrNull("content").orEmpty()
                onToolActivity("Recording journal entry")
                repository.addJournalEntry(body)
                jsonObj("status" to "saved") to "Journal Saved"
            }

            "weekly_review" -> {
                onToolActivity("Compiling weekly review")
                val tasks = repository.getTasksOnce()
                val habits = repository.getHabitsOnce()
                val expenses = repository.getExpensesOnce()
                val journal = repository.getJournalEntriesOnce()
                val weekAgo = System.currentTimeMillis() - 7 * 86_400_000L
                val recentSpend = expenses.filter { it.createdAt >= weekAgo }.sumOf { it.amount }
                jsonObj(
                    "completed_tasks" to tasks.count { it.isCompleted },
                    "open_tasks" to tasks.count { !it.isCompleted },
                    "habits_count" to habits.size,
                    "top_streak" to (habits.maxOfOrNull { it.streak } ?: 0),
                    "weekly_expenses_total" to String.format(Locale.US, "%.2f", recentSpend),
                    "journal_entries" to journal.size
                ) to "Weekly Review"
            }

            "remember_fact" -> {
                val fact = args.optStringOrNull("fact").orEmpty()
                val cat = args.optStringOrNull("category") ?: "General"
                onToolActivity("Updating long-term memory")
                repository.addMemory(fact, cat)
                jsonObj("status" to "remembered", "fact" to fact) to "Memory Stored"
            }

            "forget_fact" -> {
                val q = args.optStringOrNull("query").orEmpty()
                onToolActivity("Purging memory")
                val removed = repository.forgetMemoryMatching(q)
                jsonObj("status" to if (removed > 0) "forgotten" else "not_found", "removed" to removed) to if (removed > 0) "Memory Forgotten" else null
            }

            "control_device" -> {
                if (!settings.smartHomeEnabled) {
                    return jsonObj("error" to "Smart Home module is disabled in Settings.") to null
                }
                needsSensitiveConfirmation(settings, userConfirmed)?.let { return it }
                val name = args.optStringOrNull("device_name").orEmpty().lowercase()
                val action = args.optStringOrNull("action") ?: "toggle"
                onToolActivity("Commanding smart device: $name")
                val device = repository.getSmartDevicesOnce().firstOrNull {
                    it.name.lowercase().contains(name) || it.entityIdOrUrl.lowercase().contains(name)
                } ?: return jsonObj("error" to "No configured smart device matched '$name'. Add it in Hub -> Smart Home.") to null

                val res = smartHomeService.controlDevice(device, action, settings)
                res.fold(
                    onSuccess = { msg ->
                        val nextOn = when (action.lowercase()) {
                            "on" -> true
                            "off" -> false
                            else -> !device.isOn
                        }
                        repository.updateSmartDevice(device.copy(isOn = nextOn, lastState = msg))
                        jsonObj("status" to "success", "detail" to msg) to "Smart Home • ${device.name}"
                    },
                    onFailure = { err ->
                        jsonObj("error" to (err.message ?: "Smart home request failed")) to null
                    }
                )
            }

            "run_scene" -> {
                if (!settings.smartHomeEnabled) {
                    return jsonObj("error" to "Smart Home module is disabled in Settings.") to null
                }
                val q = args.optStringOrNull("scene_or_sensor").orEmpty()
                onToolActivity("Querying Home Assistant: $q")
                val device = repository.getSmartDevicesOnce().firstOrNull {
                    it.name.equals(q, ignoreCase = true) || it.entityIdOrUrl.equals(q, ignoreCase = true)
                }
                if (device != null) {
                    needsSensitiveConfirmation(settings, userConfirmed)?.let { return it }
                    val res = smartHomeService.controlDevice(device, "scene", settings)
                    res.fold(
                        onSuccess = { jsonObj("status" to "executed", "detail" to it) to "Scene • ${device.name}" },
                        onFailure = { jsonObj("error" to (it.message ?: "Scene error")) to null }
                    )
                } else {
                    val sensorRes = smartHomeService.readHomeAssistantSensor(q, settings)
                    sensorRes.fold(
                        onSuccess = { jsonObj("sensor" to q, "reading" to it) to "Sensor • $it" },
                        onFailure = { jsonObj("error" to (it.message ?: "Sensor unavailable")) to null }
                    )
                }
            }

            "run_webhook" -> {
                if (!settings.smartHomeEnabled) {
                    return jsonObj("error" to "Smart Home module is disabled in Settings.") to null
                }
                needsSensitiveConfirmation(settings, userConfirmed)?.let { return it }
                val cmd = args.optStringOrNull("command_name").orEmpty()
                onToolActivity("Firing webhook: $cmd")
                val res = if (cmd.startsWith("http://") || cmd.startsWith("https://")) {
                    smartHomeService.runWebhookUrl(cmd)
                } else {
                    val dev = repository.getSmartDevicesOnce().firstOrNull {
                        it.provider == "WEBHOOK" && it.name.lowercase().contains(cmd.lowercase())
                    }
                    if (dev == null) Result.failure(IllegalStateException("Webhook '$cmd' not found in Devices."))
                    else smartHomeService.runWebhookUrl(dev.entityIdOrUrl, dev.payloadJson, cmd)
                }
                res.fold(
                    onSuccess = { jsonObj("status" to "triggered", "detail" to it) to "Webhook" },
                    onFailure = { jsonObj("error" to (it.message ?: "Webhook failed")) to null }
                )
            }

            "get_device_status" -> {
                onToolActivity("Reading phone telemetry")
                val t = DeviceTelemetryHelper.readTelemetry(context)
                jsonObj(
                    "battery_percent" to t.batteryPercent,
                    "is_charging" to t.isCharging,
                    "network" to t.networkType,
                    "orientation" to t.orientation,
                    "time" to t.formattedTime,
                    "date" to t.formattedDate
                ) to "Telemetry • ${t.batteryPercent}%"
            }

            "summarize_inbox" -> {
                if (!settings.workspaceEnabled) {
                    return jsonObj("error" to "Workspace integration is disabled in Settings.") to null
                }
                val max = (args.optIntOrNull("max_results") ?: 5).coerceIn(1, 10)
                onToolActivity("Checking unread Gmail")
                workspaceService.summarizeUnreadInbox(settings, max).fold(
                    onSuccess = { items ->
                        val summary = if (items.isEmpty()) "Inbox zero, Sir. No unread messages."
                        else items.joinToString("\n") { "From ${it.from} | Subject: ${it.subject} | Snippet: ${it.snippet}" }
                        jsonObj("count" to items.size, "emails" to summary) to "Gmail (${items.size})"
                    },
                    onFailure = { jsonObj("error" to (it.message ?: "Gmail unavailable")) to null }
                )
            }

            "draft_email" -> {
                if (!settings.workspaceEnabled) {
                    return jsonObj("error" to "Workspace integration is disabled in Settings.") to null
                }
                needsSensitiveConfirmation(settings, userConfirmed)?.let { return it }
                val to = args.optStringOrNull("to").orEmpty()
                val subject = args.optStringOrNull("subject") ?: "Message from Sir"
                val body = args.optStringOrNull("body").orEmpty()
                onToolActivity("Preparing email draft")
                if (settings.googleAccessToken.isNotBlank()) {
                    workspaceService.createGmailDraft(settings, to, subject, body).fold(
                        onSuccess = { jsonObj("status" to "draft_created", "detail" to it) to "Gmail Draft" },
                        onFailure = { jsonObj("error" to (it.message ?: "Draft failed")) to null }
                    )
                } else {
                    val mailUri = "mailto:$to?subject=${android.net.Uri.encode(subject)}&body=${android.net.Uri.encode(body)}"
                    val (opened, detail) = AppLinkHelper.openAppOrLink(context, mailUri, null)
                    jsonObj("status" to if (opened) "composer_opened" else "failed", "detail" to detail) to "Email Draft"
                }
            }

            "list_agenda" -> {
                if (!settings.workspaceEnabled) {
                    return jsonObj("error" to "Workspace integration is disabled in Settings.") to null
                }
                val days = (args.optIntOrNull("days_ahead") ?: 2).coerceIn(1, 14)
                onToolActivity("Checking Google Calendar")
                workspaceService.listAgenda(settings, days).fold(
                    onSuccess = { events ->
                        val text = if (events.isEmpty()) "No upcoming calendar events."
                        else events.joinToString(" | ") { "${it.summary} @ ${it.startTime}" }
                        jsonObj("count" to events.size, "events" to text) to "Agenda (${events.size})"
                    },
                    onFailure = { jsonObj("error" to (it.message ?: "Calendar unavailable")) to null }
                )
            }

            "create_event" -> {
                if (!settings.workspaceEnabled) {
                    return jsonObj("error" to "Workspace integration is disabled in Settings.") to null
                }
                needsSensitiveConfirmation(settings, userConfirmed)?.let { return it }
                val summary = args.optStringOrNull("summary") ?: "JARVIS Event"
                val startIso = args.optStringOrNull("start_iso").orEmpty()
                val endIso = args.optStringOrNull("end_iso").orEmpty()
                val desc = args.optStringOrNull("description").orEmpty()
                onToolActivity("Scheduling Calendar event")
                workspaceService.createCalendarEvent(settings, summary, startIso, endIso, desc).fold(
                    onSuccess = { jsonObj("status" to "created", "detail" to it) to "Event Created" },
                    onFailure = { jsonObj("error" to (it.message ?: "Calendar create failed")) to null }
                )
            }

            "get_weather" -> {
                val loc = args.optStringOrNull("location")
                onToolActivity("Fetching Open-Meteo telemetry")
                weatherService.getWeather(loc).fold(
                    onSuccess = { w ->
                        val forecastStr = w.forecastDays.joinToString("; ") { "${it.date}: ${it.condition} (${it.minCelsius}..${it.maxCelsius}C)" }
                        jsonObj(
                            "location" to w.locationName,
                            "temp_c" to w.temperatureCelsius,
                            "feels_like_c" to w.apparentCelsius,
                            "humidity_pct" to w.humidityPercent,
                            "wind_kmh" to w.windKmh,
                            "condition" to w.condition,
                            "forecast_3day" to forecastStr
                        ) to "Weather • ${w.locationName.substringBefore(",")}"
                    },
                    onFailure = { jsonObj("error" to (it.message ?: "Weather unavailable")) to null }
                )
            }

            "web_search" -> {
                val q = args.optStringOrNull("query").orEmpty()
                onToolActivity("Searching live web")
                val res = performGroundedWebSearch("Search the web and provide concise, factual, up-to-date findings for: $q")
                jsonObj("query" to q, "results" to res) to "Web Grounded"
            }

            "deep_research" -> {
                val topic = args.optStringOrNull("topic").orEmpty()
                onToolActivity("Conducting deep research")
                val res = performGroundedWebSearch(
                    "Conduct thorough multi-source research on '$topic'. Provide key verified findings, numbers, and bulleted synthesis with sources.",
                    deep = true
                )
                jsonObj("topic" to topic, "synthesis" to res) to "Deep Research"
            }

            "lookup_wikipedia" -> {
                val topic = args.optStringOrNull("topic").orEmpty()
                onToolActivity("Querying Wikipedia")
                researchService.lookupWikipedia(topic).fold(
                    onSuccess = { jsonObj("summary" to it) to "Wikipedia" },
                    onFailure = { jsonObj("error" to (it.message ?: "Not found")) to null }
                )
            }

            "get_crypto_price" -> {
                val coin = args.optStringOrNull("coin") ?: "bitcoin"
                val cur = args.optStringOrNull("currency") ?: "usd"
                onToolActivity("Fetching market quote")
                researchService.getCryptoPrice(coin, cur).fold(
                    onSuccess = { jsonObj("quote" to it) to "Market" },
                    onFailure = { jsonObj("error" to (it.message ?: "Quote unavailable")) to null }
                )
            }

            "convert_currency" -> {
                val amt = args.optDoubleOrNull("amount") ?: 1.0
                val from = args.optStringOrNull("from") ?: "USD"
                val to = args.optStringOrNull("to") ?: "EUR"
                onToolActivity("Converting currency")
                researchService.convertCurrency(amt, from, to).fold(
                    onSuccess = { jsonObj("conversion" to it) to "FX $from->$to" },
                    onFailure = { jsonObj("error" to (it.message ?: "FX unavailable")) to null }
                )
            }

            "convert_units" -> {
                val v = args.optDoubleOrNull("value") ?: 0.0
                val from = args.optStringOrNull("from_unit").orEmpty()
                val to = args.optStringOrNull("to_unit").orEmpty()
                val res = researchService.convertUnits(v, from, to)
                jsonObj("result" to res) to "Units"
            }

            "evaluate_math" -> {
                val expr = args.optStringOrNull("expression").orEmpty()
                researchService.evaluateMath(expr).fold(
                    onSuccess = { jsonObj("result" to it) to "Calculator" },
                    onFailure = { jsonObj("error" to (it.message ?: "Invalid math")) to null }
                )
            }

            "open_app_link" -> {
                val target = args.optStringOrNull("target").orEmpty()
                val q = args.optStringOrNull("query_or_url")
                onToolActivity("Launching $target")
                val (opened, detail) = AppLinkHelper.openAppOrLink(context, target, q)
                jsonObj("opened" to opened, "detail" to detail) to if (opened) "Launched $target" else null
            }

            "run_briefing" -> {
                onToolActivity("Compiling daily briefing")
                coroutineScope {
                    val weatherDef = async(Dispatchers.IO) { weatherService.getWeather(null).getOrNull() }
                    val tasksDef = async(Dispatchers.IO) { repository.getTasksOnce().filter { !it.isCompleted }.take(5) }
                    val callsDef = async(Dispatchers.IO) { repository.getEnabledCallsOnce().take(3) }
                    val newsDef = async(Dispatchers.IO) { performGroundedWebSearch("Top 3 concise world & technology headlines today.") }

                    val w = weatherDef.await()
                    val tasks = tasksDef.await()
                    val calls = callsDef.await()
                    val news = newsDef.await()
                    val telemetry = DeviceTelemetryHelper.readTelemetry(context)
                    jsonObj(
                        "weather" to (w?.let { "${it.locationName}: ${it.temperatureCelsius}C, ${it.condition}" } ?: "Weather unavailable"),
                        "open_tasks_count" to tasks.size,
                        "top_tasks" to tasks.joinToString("; ") { it.title },
                        "upcoming_calls" to calls.joinToString("; ") { it.title },
                        "battery" to "${telemetry.batteryPercent}%",
                        "headlines" to news
                    ) to "Daily Briefing"
                }
            }

            "create_routine" -> {
                val name = args.optStringOrNull("name") ?: "Custom Routine"
                val phrase = args.optStringOrNull("trigger_phrase") ?: name
                val actions = args.optStringOrNull("actions_summary") ?: "Execute routine"
                val targetMode = args.optStringOrNull("target_mode").orEmpty()
                onToolActivity("Saving routine: $name")
                repository.addRoutine(RoutineEntity(name = name, triggerPhrase = phrase, actionsSummary = actions, targetMode = targetMode))
                jsonObj("status" to "saved", "name" to name) to "Routine Saved"
            }

            "run_routine" -> {
                val q = args.optStringOrNull("query").orEmpty().lowercase()
                onToolActivity("Running routine")
                val match = repository.getRoutinesOnce().firstOrNull {
                    it.name.lowercase().contains(q) || it.triggerPhrase.lowercase().contains(q)
                }
                if (match != null) {
                    if (match.targetMode.isNotBlank()) {
                        repository.setMode(JarvisMode.fromId(match.targetMode))
                    }
                    jsonObj(
                        "status" to "executed",
                        "routine" to match.name,
                        "actions_to_confirm" to match.actionsSummary,
                        "mode_switched_to" to match.targetMode
                    ) to "Routine • ${match.name}"
                } else {
                    jsonObj("status" to "not_found") to null
                }
            }

            "set_mode" -> {
                val modeStr = args.optStringOrNull("mode") ?: "standard"
                val mode = JarvisMode.fromId(modeStr)
                onToolActivity("Engaging ${mode.label} protocol")
                repository.setMode(mode)
                jsonObj("status" to "mode_changed", "mode" to mode.label) to "Mode • ${mode.label}"
            }

            "get_time_date" -> {
                val now = Date()
                val dateFmt = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
                val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())
                val tz = Calendar.getInstance().timeZone.id
                jsonObj(
                    "date" to dateFmt.format(now),
                    "time" to timeFmt.format(now),
                    "timezone" to tz
                ) to "System Clock"
            }

            else -> jsonObj("error" to "Unknown tool ${call.name}") to null
        }
    }

    private suspend fun performGroundedWebSearch(promptText: String, deep: Boolean = false): String {
        return try {
            val apiKey = requireApiKey()
            val target = if (deep) JarvisGeminiModel.HYDROGEN.modelId else JarvisGeminiModel.FLASH_LITE_3_5.modelId
            val maxTokens = if (deep) 2048 else 768
            val contents = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply { put("text", promptText) })
                    })
                })
            }
            runWithFallback(target) { modelId ->
                val req = buildRequestJson(
                    modelId = modelId,
                    systemPrompt = null,
                    contents = contents,
                    includeTools = false,
                    useGoogleSearch = true,
                    maxTokens = maxTokens
                )
                GeminiRestClient.extractCandidateText(restClient.generateContent(apiKey, modelId, req))
                    .ifBlank { "No live web summary returned." }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Grounded web search failed: ${e.javaClass.simpleName}")
            "Web search encountered an error: ${e.localizedMessage ?: "unknown failure"}"
        }
    }

    private fun bitmapToBase64Jpeg(bitmap: Bitmap): String {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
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

private fun jsonObj(vararg pairs: Pair<String, Any?>): JSONObject {
    return JSONObject().apply {
        pairs.forEach { (k, v) -> put(k, v) }
    }
}

private fun fnDecl(
    name: String,
    description: String,
    properties: Map<String, JSONObject>,
    required: List<String>
): JSONObject = JSONObject().apply {
    put("name", name)
    put("description", description)
    if (properties.isNotEmpty()) {
        put("parameters", JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                properties.forEach { (k, v) -> put(k, v) }
            })
            if (required.isNotEmpty()) {
                put("required", JSONArray().apply {
                    required.forEach { put(it) }
                })
            }
        })
    }
}

private fun schemaProp(type: String, description: String): JSONObject = JSONObject().apply {
    put("type", type)
    put("description", description)
}

private fun schemaEnum(values: List<String>, description: String): JSONObject = JSONObject().apply {
    put("type", "STRING")
    put("enum", JSONArray().apply { values.forEach { put(it) } })
    put("description", description)
}

private fun JSONObject.optStringOrNull(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key)

private fun JSONObject.optIntOrNull(key: String): Int? =
    if (!has(key) || isNull(key)) null else runCatching { getInt(key) }.getOrNull()

private fun JSONObject.optDoubleOrNull(key: String): Double? =
    if (!has(key) || isNull(key)) null else runCatching { getDouble(key) }.getOrNull()

private fun JSONObject.optBooleanOrNull(key: String): Boolean? =
    if (!has(key) || isNull(key)) null else runCatching { getBoolean(key) }.getOrNull()
