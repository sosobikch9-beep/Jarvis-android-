package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.core.ensureAppCheckTokenReady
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
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val TAG = "JarvisAiService"
private const val PRIMARY_TIMEOUT_MS = 20_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val LIVE_CAM_TIMEOUT_MS = 8_000L
private const val MAX_TOOL_HOPS = 5

private val CONFIRM_WORD_REGEX = Regex("\\b(?:confirm|confirmed|yes|yeah|yep|proceed|go ahead|do it|execute|approve|oui|confirme|sí|si)\\b")
private val CONFIRM_STRONG_REGEX = Regex("\\b(?:confirm|confirmed|proceed|go ahead|do it|execute|approve)\\b")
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
    private val weatherService: WeatherService,
    private val smartHomeService: SmartHomeService,
    private val workspaceService: GoogleWorkspaceService,
    private val researchService: ResearchAndUtilityService
) {
    private val toolDeclarations: List<FunctionDeclaration> = listOf(
        // Timers & Alarms & Pomodoro
        FunctionDeclaration(
            name = "set_timer",
            description = "Set a countdown timer with a duration in seconds and an optional label.",
            parameters = mapOf(
                "duration_seconds" to Schema.integer("Total duration in seconds."),
                "label" to Schema.string("Short descriptive label for the timer.")
            ),
            optionalParameters = listOf("label")
        ),
        FunctionDeclaration(
            name = "set_alarm",
            description = "Set an alarm for a specific hour and minute (24-hour clock).",
            parameters = mapOf(
                "hour" to Schema.integer("Hour 0-23."),
                "minute" to Schema.integer("Minute 0-59."),
                "label" to Schema.string("Short label.")
            ),
            optionalParameters = listOf("label")
        ),
        FunctionDeclaration(
            name = "start_pomodoro",
            description = "Start a Pomodoro focus timer session (default 25 minutes).",
            parameters = mapOf(
                "minutes" to Schema.integer("Focus session duration in minutes."),
                "label" to Schema.string("Focus topic or task label.")
            ),
            optionalParameters = listOf("minutes", "label")
        ),
        // Calls Manager ("JARVIS calls me")
        FunctionDeclaration(
            name = "schedule_call",
            description = "Schedule JARVIS to proactively call Sir with a spoken message at a specific time or after a delay (e.g. 'call me in 10 minutes', wake-up call, meeting alert, briefing).",
            parameters = mapOf(
                "title" to Schema.string("Call subject or title."),
                "message" to Schema.string("Message JARVIS will speak aloud when Sir answers."),
                "delay_minutes" to Schema.integer("Minutes from now to place the call, if relative."),
                "hour" to Schema.integer("Hour 0-23 if scheduled for a clock time."),
                "minute" to Schema.integer("Minute 0-59 if scheduled for a clock time."),
                "recurrence" to Schema.enumeration(listOf("ONCE", "DAILY", "WEEKDAYS"), "Call repeat cadence."),
                "category" to Schema.enumeration(listOf("WAKE_UP", "REMINDER", "MEETING", "BRIEFING", "CUSTOM"), "Category."),
                "is_emergency" to Schema.boolean("If true, retries up to 3 times if unanswered.")
            ),
            optionalParameters = listOf("delay_minutes", "hour", "minute", "recurrence", "category", "is_emergency")
        ),
        FunctionDeclaration(
            name = "cancel_call",
            description = "Cancel a scheduled JARVIS call matching a keyword or title.",
            parameters = mapOf(
                "query" to Schema.string("Title or keyword of the call to cancel.")
            )
        ),
        FunctionDeclaration(
            name = "list_calls",
            description = "List all scheduled JARVIS calls.",
            parameters = emptyMap()
        ),
        // Notes & Tasks
        FunctionDeclaration(
            name = "add_note",
            description = "Save a new note for Sir.",
            parameters = mapOf(
                "title" to Schema.string("Concise note title."),
                "content" to Schema.string("Full body content.")
            )
        ),
        FunctionDeclaration(
            name = "list_notes",
            description = "Retrieve all saved local notes.",
            parameters = emptyMap()
        ),
        FunctionDeclaration(
            name = "delete_note",
            description = "Delete a note matching a title or keyword.",
            parameters = mapOf("query" to Schema.string("Keyword or title to delete."))
        ),
        FunctionDeclaration(
            name = "add_task",
            description = "Add a new to-do task or reminder for Sir.",
            parameters = mapOf(
                "title" to Schema.string("Task description."),
                "priority" to Schema.enumeration(listOf("High", "Normal", "Low"), "Task priority.")
            ),
            optionalParameters = listOf("priority")
        ),
        FunctionDeclaration(
            name = "complete_task",
            description = "Mark an existing open task as completed.",
            parameters = mapOf("query" to Schema.string("Keyword or title of the task."))
        ),
        // Productivity
        FunctionDeclaration(
            name = "add_habit",
            description = "Create a daily habit to track.",
            parameters = mapOf("name" to Schema.string("Habit name, e.g., Drink 2L water."))
        ),
        FunctionDeclaration(
            name = "check_habit",
            description = "Mark a habit done for today and increment its streak.",
            parameters = mapOf("query" to Schema.string("Habit name or keyword."))
        ),
        FunctionDeclaration(
            name = "log_expense",
            description = "Record a financial expense for Sir.",
            parameters = mapOf(
                "amount" to Schema.double("Expense amount."),
                "currency" to Schema.string("Currency code e.g. USD, EUR, GBP."),
                "category" to Schema.string("Category e.g. Dining, Travel, Tech."),
                "description" to Schema.string("Short description.")
            ),
            optionalParameters = listOf("currency", "category")
        ),
        FunctionDeclaration(
            name = "add_shopping_item",
            description = "Add an item to Sir's shopping list.",
            parameters = mapOf(
                "name" to Schema.string("Item name."),
                "quantity" to Schema.string("Quantity string, e.g. 2x or 1 kg.")
            ),
            optionalParameters = listOf("quantity")
        ),
        FunctionDeclaration(
            name = "add_goal",
            description = "Add a long-term goal with a target number of days.",
            parameters = mapOf(
                "title" to Schema.string("Goal title."),
                "target_days" to Schema.integer("Target duration in days."),
                "category" to Schema.string("Category.")
            ),
            optionalParameters = listOf("target_days", "category")
        ),
        FunctionDeclaration(
            name = "add_journal_entry",
            description = "Record a journal entry for today.",
            parameters = mapOf("content" to Schema.string("Journal entry text."))
        ),
        FunctionDeclaration(
            name = "weekly_review",
            description = "Gather completed tasks, open tasks, habits, expenses, goals, and journal stats for Sir's weekly review.",
            parameters = emptyMap()
        ),
        // Memory
        FunctionDeclaration(
            name = "remember_fact",
            description = "Store a long-term memory fact, contact/person detail, preference, or routine about Sir.",
            parameters = mapOf(
                "fact" to Schema.string("Clear factual statement."),
                "category" to Schema.enumeration(listOf("Personal", "Preference", "Routine", "Person", "General"), "Category.")
            ),
            optionalParameters = listOf("category")
        ),
        FunctionDeclaration(
            name = "forget_fact",
            description = "Remove stored memory entries matching a keyword.",
            parameters = mapOf("query" to Schema.string("Keyword or topic to forget."))
        ),
        // Smart Home & Phone Awareness
        FunctionDeclaration(
            name = "control_device",
            description = "Turn a configured smart home device (light, plug, fan, AC) on, off, or toggle it.",
            parameters = mapOf(
                "device_name" to Schema.string("Name of the configured device."),
                "action" to Schema.enumeration(listOf("on", "off", "toggle"), "Desired state action.")
            )
        ),
        FunctionDeclaration(
            name = "run_scene",
            description = "Activate a configured smart home scene or read a Home Assistant sensor.",
            parameters = mapOf("scene_or_sensor" to Schema.string("Scene name or Home Assistant sensor entity_id."))
        ),
        FunctionDeclaration(
            name = "run_webhook",
            description = "Trigger a configured custom webhook command (IFTTT, Make, Zapier, or custom URL).",
            parameters = mapOf("command_name" to Schema.string("Name of the configured webhook device/command or full https URL."))
        ),
        FunctionDeclaration(
            name = "get_device_status",
            description = "Read phone telemetry: battery level, charging state, network type, orientation, date and time.",
            parameters = emptyMap()
        ),
        // Gmail & Calendar
        FunctionDeclaration(
            name = "summarize_inbox",
            description = "Fetch and summarize Sir's unread Gmail messages via Google OAuth.",
            parameters = mapOf("max_results" to Schema.integer("Max unread emails to inspect (default 5).")),
            optionalParameters = listOf("max_results")
        ),
        FunctionDeclaration(
            name = "draft_email",
            description = "Create an email draft in Gmail (if OAuth connected) or open the user's email client.",
            parameters = mapOf(
                "to" to Schema.string("Recipient email address."),
                "subject" to Schema.string("Email subject."),
                "body" to Schema.string("Polished email body.")
            )
        ),
        FunctionDeclaration(
            name = "list_agenda",
            description = "Check Sir's upcoming Google Calendar schedule.",
            parameters = mapOf("days_ahead" to Schema.integer("Number of days ahead (default 2).")),
            optionalParameters = listOf("days_ahead")
        ),
        FunctionDeclaration(
            name = "create_event",
            description = "Create a new Google Calendar event using ISO-8601 timestamps.",
            parameters = mapOf(
                "summary" to Schema.string("Event title."),
                "start_iso" to Schema.string("Start time in ISO-8601 format e.g. 2026-12-05T15:00:00."),
                "end_iso" to Schema.string("End time in ISO-8601 format e.g. 2026-12-05T16:00:00."),
                "description" to Schema.string("Optional event notes.")
            ),
            optionalParameters = listOf("description")
        ),
        // Information & Research
        FunctionDeclaration(
            name = "get_weather",
            description = "Fetch real-time weather and 3-day forecast via Open-Meteo.",
            parameters = mapOf("location" to Schema.string("City name or 'current'.")),
            optionalParameters = listOf("location")
        ),
        FunctionDeclaration(
            name = "web_search",
            description = "Search the live web using Google Search grounding for news, stocks, sports scores, or current facts.",
            parameters = mapOf("query" to Schema.string("Concise search query."))
        ),
        FunctionDeclaration(
            name = "deep_research",
            description = "Conduct multi-angle grounded web research and return a structured executive summary.",
            parameters = mapOf("topic" to Schema.string("Research question or topic."))
        ),
        FunctionDeclaration(
            name = "lookup_wikipedia",
            description = "Fetch a concise Wikipedia summary for a topic or person.",
            parameters = mapOf("topic" to Schema.string("Topic title."))
        ),
        FunctionDeclaration(
            name = "get_crypto_price",
            description = "Fetch live cryptocurrency price and 24h change.",
            parameters = mapOf(
                "coin" to Schema.string("Coin name or symbol e.g. bitcoin, btc, eth, sol."),
                "currency" to Schema.string("Quote currency e.g. usd, eur.")
            ),
            optionalParameters = listOf("currency")
        ),
        FunctionDeclaration(
            name = "convert_currency",
            description = "Convert between world currencies using live exchange rates.",
            parameters = mapOf(
                "amount" to Schema.double("Amount to convert."),
                "from" to Schema.string("Source currency code e.g. USD."),
                "to" to Schema.string("Target currency code e.g. EUR.")
            )
        ),
        FunctionDeclaration(
            name = "convert_units",
            description = "Convert between units of temperature, length, or mass.",
            parameters = mapOf(
                "value" to Schema.double("Numeric value."),
                "from_unit" to Schema.string("Source unit e.g. km, miles, C, F, kg, lbs."),
                "to_unit" to Schema.string("Target unit.")
            )
        ),
        FunctionDeclaration(
            name = "evaluate_math",
            description = "Evaluate an arithmetic expression accurately.",
            parameters = mapOf("expression" to Schema.string("Math expression e.g. (125 * 4.5) / 2."))
        ),
        FunctionDeclaration(
            name = "open_app_link",
            description = "Open external apps/links: youtube, spotify, whatsapp, telegram, maps, flight, package, tel:, sms:, mailto:, or https URL.",
            parameters = mapOf(
                "target" to Schema.string("Target app or URI scheme."),
                "query_or_url" to Schema.string("Query, phone number, email, tracking code, or URL.")
            ),
            optionalParameters = listOf("query_or_url")
        ),
        // Briefing, Routines & Modes
        FunctionDeclaration(
            name = "run_briefing",
            description = "Compile Sir's Good Morning / Daily Briefing (weather, open tasks, scheduled calls, device status, and news).",
            parameters = emptyMap()
        ),
        FunctionDeclaration(
            name = "create_routine",
            description = "Save a custom voice routine (e.g. 'when I say goodnight: dim lights, set alarm, sleep mode').",
            parameters = mapOf(
                "name" to Schema.string("Routine name."),
                "trigger_phrase" to Schema.string("Phrase that activates the routine."),
                "actions_summary" to Schema.string("Human-readable actions to perform."),
                "target_mode" to Schema.string("Optional JARVIS mode to switch into: focus, work, gaming, sleep, travel, study, party, stealth, or empty.")
            ),
            optionalParameters = listOf("target_mode")
        ),
        FunctionDeclaration(
            name = "run_routine",
            description = "Execute a saved custom routine by name or trigger phrase.",
            parameters = mapOf("query" to Schema.string("Routine name or trigger phrase."))
        ),
        FunctionDeclaration(
            name = "set_mode",
            description = "Switch JARVIS operating mode/protocol: standard, focus, work, gaming, sleep, travel, study, party, stealth.",
            parameters = mapOf(
                "mode" to Schema.enumeration(
                    listOf("standard", "focus", "work", "gaming", "sleep", "travel", "study", "party", "stealth"),
                    "Target operating protocol."
                )
            )
        ),
        FunctionDeclaration(
            name = "get_time_date",
            description = "Get the current local date, day of week, time, and timezone.",
            parameters = emptyMap()
        )
    )

    private val primaryTools = listOf(Tool.functionDeclarations(toolDeclarations))

    // Cache built GenerativeModel instances to avoid re-serializing 37 tool schemas every turn.
    private val modelCache = LruCache<String, GenerativeModel>(8)

    private val groundedPrimaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = JarvisGeminiModel.FLASH_LITE_3_5.modelId,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                maxOutputTokens = 768
            },
            tools = listOf(Tool.googleSearch(GoogleSearch()))
        )
    }

    private val groundedDeepModel by lazy {
        Firebase.ai.generativeModel(
            modelName = JarvisGeminiModel.HYDROGEN.modelId,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
                maxOutputTokens = 2048
            },
            tools = listOf(Tool.googleSearch(GoogleSearch()))
        )
    }

    private val liveVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = JarvisGeminiModel.FLASH_LITE_3_5.modelId,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                maxOutputTokens = 120
            },
            systemInstruction = content {
                text(
                    "You are JARVIS observing through Sir's live camera feed. " +
                        "Provide crisp 1-sentence tactical observations addressed to Sir."
                )
            }
        )
    }

    private fun thinkingLevelFor(modelId: String): ThinkingLevel = when (modelId) {
        JarvisGeminiModel.FLASH_LITE_3_5.modelId -> ThinkingLevel.MINIMAL
        else -> ThinkingLevel.LOW
    }

    private fun buildModel(
        modelId: String,
        systemPrompt: String,
        includeTools: Boolean,
        maxTokens: Int = 768
    ): GenerativeModel {
        val key = "$modelId|$includeTools|$maxTokens|${systemPrompt.hashCode()}"
        modelCache.get(key)?.let { return it }
        val built = Firebase.ai.generativeModel(
            modelName = modelId,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = thinkingLevelFor(modelId)
                }
                maxOutputTokens = maxTokens
            },
            systemInstruction = content { text(systemPrompt) },
            tools = if (includeTools) primaryTools else null
        )
        modelCache.put(key, built)
        return built
    }

    private suspend fun requireFirebaseReady() {
        ensureAppCheckTokenReady(context)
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

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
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
            Log.w(TAG, "Primary model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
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
        requireFirebaseReady()
        val devicesDeferred = async(Dispatchers.IO) { repository.getSmartDevicesOnce() }
        val routinesDeferred = async(Dispatchers.IO) { repository.getRoutinesOnce() }
        val callsDeferred = async(Dispatchers.IO) { repository.getAllCallsOnce() }

        val recentHistory: List<Content> = historyMessages
            .filter { it.role == "user" || it.role == "jarvis" }
            .takeLast(8)
            .map { msg ->
                content(role = if (msg.role == "user") "user" else "model") {
                    text(msg.text.take(600))
                }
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
        val primary = buildModel(settings.model.modelId, systemPrompt, includeTools, maxTokens)
        val fallback = buildModel(JarvisGeminiModel.FLASH_LITE_3_5.modelId, systemPrompt, includeTools, maxTokens)

        val userContent = content("user") {
            if (imageBitmap != null) {
                image(imageBitmap)
            }
            text(userText)
        }

        val userConfirmedNow = isUserConfirmation(userText, historyMessages.lastOrNull()?.text.orEmpty())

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

            val preToolFallback = StringBuilder()
            var hops = 0
            while (pendingCalls.isNotEmpty() && hops < MAX_TOOL_HOPS) {
                hops++
                val callsToRun = pendingCalls.toList()
                pendingCalls.clear()
                if (streamBuffer.isNotEmpty()) {
                    preToolFallback.clear()
                    preToolFallback.append(streamBuffer)
                }
                streamBuffer.clear()

                val responseParts = mutableListOf<FunctionResponsePart>()
                for (call in callsToRun) {
                    val (jsonResult, badge) = executeTool(call, settings, userConfirmedNow, onToolActivity)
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
        requireFirebaseReady()
        val systemPrompt = buildSystemPrompt(memories, emptyList(), emptyList(), emptyList(), settings)
        val primary = buildModel(settings.model.modelId, systemPrompt, includeTools = false)
        val fallback = buildModel(JarvisGeminiModel.FLASH_LITE_3_5.modelId, systemPrompt, includeTools = false)

        val userContent = content("user") {
            if (mimeType.startsWith("text/") || mimeType == "application/json" || fileName.endsWith(".txt") || fileName.endsWith(".md") || fileName.endsWith(".csv")) {
                val decoded = fileBytes.toString(Charsets.UTF_8).take(45_000)
                text("Document ($fileName):\n\n$decoded\n\nRequest: $promptText")
            } else {
                inlineData(fileBytes, mimeType.ifBlank { "application/pdf" })
                text("Inspect attached file '$fileName' and answer Sir's request: $promptText")
            }
        }

        val reply = runWithFallback(primary, fallback) { model ->
            val buf = StringBuilder()
            model.generateContentStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buf.append(delta)
                    onStreamChunk(buf.toString())
                }
            }
            buf.toString().trim()
        }

        return JarvisReplyResult(
            text = reply.ifBlank { "I reviewed '$fileName', Sir, though it yielded no readable details." },
            toolBadges = listOf("Document • $fileName")
        )
    }

    suspend fun analyzeLiveCameraFrame(bitmap: Bitmap): String {
        requireFirebaseReady()
        return withTimeout(LIVE_CAM_TIMEOUT_MS) {
            val contentInput = content("user") {
                image(bitmap)
                text("Briefly describe what is notable in front of Sir right now in 1 concise sentence.")
            }
            val resp = liveVisionModel.generateContent(contentInput)
            resp.text?.trim().orEmpty()
        }
    }

    suspend fun generateSummary(prompt: String, fallbackModelOnly: Boolean = true): String {
        requireFirebaseReady()
        val model = if (fallbackModelOnly) {
            buildModel(JarvisGeminiModel.FLASH_LITE_3_5.modelId, "You are JARVIS, a crisp British butler.", includeTools = false)
        } else {
            buildModel(JarvisGeminiModel.HYDROGEN.modelId, "You are JARVIS, a crisp British butler.", includeTools = false)
        }
        return withTimeout(PRIMARY_TIMEOUT_MS) {
            model.generateContent(prompt).text?.trim().orEmpty()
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

    private fun needsSensitiveConfirmation(settings: JarvisSettings, userConfirmed: Boolean): Pair<JsonObject, String?>? {
        if (!settings.voiceConfirmSensitive || userConfirmed) return null
        return JsonObject(
            mapOf(
                "status" to JsonPrimitive("confirmation_required"),
                "instruction" to JsonPrimitive("Voice confirmation is enabled in Settings. Ask Sir concisely if he wants you to proceed with this external action.")
            )
        ) to "Awaiting Confirm"
    }

    private suspend fun executeTool(
        call: FunctionCallPart,
        settings: JarvisSettings,
        userConfirmed: Boolean,
        onToolActivity: (String) -> Unit
    ): Pair<JsonObject, String?> {
        val args = call.args
        return when (call.name) {
            "set_timer" -> {
                val seconds = (args["duration_seconds"]?.jsonPrimitive?.intOrNull ?: 60).coerceAtLeast(1)
                val label = args["label"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Timer" } ?: "Timer"
                onToolActivity("Setting timer: $label")
                repository.addTimerAlarm("TIMER", label, System.currentTimeMillis() + seconds * 1000L, seconds.toLong())
                JsonObject(mapOf("status" to JsonPrimitive("success"), "label" to JsonPrimitive(label))) to "Timer • ${formatDurationShort(seconds)}"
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
                    if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                }
                repository.addTimerAlarm("ALARM", label, cal.timeInMillis, 0L)
                val formatted = String.format(Locale.US, "%02d:%02d", hour, minute)
                JsonObject(mapOf("status" to JsonPrimitive("success"), "time" to JsonPrimitive(formatted))) to "Alarm • $formatted"
            }

            "start_pomodoro" -> {
                val mins = (args["minutes"]?.jsonPrimitive?.intOrNull ?: 25).coerceIn(5, 90)
                val label = args["label"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Focus Sprint" } ?: "Focus Sprint"
                onToolActivity("Starting Pomodoro: $mins min")
                repository.addTimerAlarm("POMODORO", label, System.currentTimeMillis() + mins * 60_000L, mins * 60L)
                JsonObject(mapOf("status" to JsonPrimitive("started"), "minutes" to JsonPrimitive(mins))) to "Pomodoro • ${mins}m"
            }

            "schedule_call" -> {
                val title = args["title"]?.jsonPrimitive?.contentOrNull?.ifBlank { "JARVIS Check-In" } ?: "JARVIS Check-In"
                val message = args["message"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Sir, you requested a reminder call." }
                    ?: "Sir, you requested a reminder call."
                val delayMins = args["delay_minutes"]?.jsonPrimitive?.intOrNull
                val hour = args["hour"]?.jsonPrimitive?.intOrNull
                val minute = args["minute"]?.jsonPrimitive?.intOrNull ?: 0
                val recurrence = args["recurrence"]?.jsonPrimitive?.contentOrNull ?: "ONCE"
                val category = args["category"]?.jsonPrimitive?.contentOrNull ?: "REMINDER"
                val isEmergency = args["is_emergency"]?.jsonPrimitive?.booleanOrNull ?: false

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
                JsonObject(mapOf("status" to JsonPrimitive("scheduled"), "title" to JsonPrimitive(title), "time" to JsonPrimitive(timeStr))) to "Call • $timeStr"
            }

            "cancel_call" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Canceling call")
                val canceled = repository.cancelCallMatching(query)
                if (canceled != null) {
                    JsonObject(mapOf("status" to JsonPrimitive("canceled"), "title" to JsonPrimitive(canceled))) to "Call Canceled"
                } else {
                    JsonObject(mapOf("status" to JsonPrimitive("not_found"))) to null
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
                JsonObject(mapOf("count" to JsonPrimitive(calls.size), "calls" to JsonPrimitive(text))) to "Calls (${calls.size})"
            }

            "add_note" -> {
                val title = args["title"]?.jsonPrimitive?.contentOrNull ?: "Quick Note"
                val body = args["content"]?.jsonPrimitive?.contentOrNull ?: title
                onToolActivity("Saving note: $title")
                repository.addNote(title, body)
                JsonObject(mapOf("status" to JsonPrimitive("saved"), "title" to JsonPrimitive(title))) to "Note Saved"
            }

            "list_notes" -> {
                onToolActivity("Reading notes")
                val notes = repository.getNotesOnce()
                val summary = if (notes.isEmpty()) "No notes stored." else notes.joinToString(" | ") { "${it.title}: ${it.content}" }
                JsonObject(mapOf("count" to JsonPrimitive(notes.size), "notes" to JsonPrimitive(summary))) to "Notes (${notes.size})"
            }

            "delete_note" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Deleting note")
                val deleted = repository.deleteNoteMatching(query)
                JsonObject(mapOf("status" to JsonPrimitive(if (deleted != null) "deleted" else "not_found"))) to if (deleted != null) "Note Deleted" else null
            }

            "add_task" -> {
                val title = args["title"]?.jsonPrimitive?.contentOrNull ?: "Untitled Task"
                val priority = args["priority"]?.jsonPrimitive?.contentOrNull ?: "Normal"
                onToolActivity("Adding task: $title")
                repository.addTask(title, priority)
                JsonObject(mapOf("status" to JsonPrimitive("added"), "title" to JsonPrimitive(title))) to "Task Added"
            }

            "complete_task" -> {
                val query = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Updating task")
                val done = repository.completeTaskMatching(query)
                JsonObject(mapOf("status" to JsonPrimitive(if (done != null) "completed" else "not_found"), "title" to JsonPrimitive(done.orEmpty()))) to if (done != null) "Task Done" else null
            }

            "add_habit" -> {
                val name = args["name"]?.jsonPrimitive?.contentOrNull ?: "Daily Habit"
                onToolActivity("Adding habit: $name")
                repository.addHabit(name)
                JsonObject(mapOf("status" to JsonPrimitive("added"), "name" to JsonPrimitive(name))) to "Habit Added"
            }

            "check_habit" -> {
                val q = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                onToolActivity("Checking in habit")
                val habit = repository.getHabitsOnce().firstOrNull { it.name.lowercase().contains(q) }
                if (habit != null) {
                    repository.checkInHabit(habit)
                    JsonObject(mapOf("status" to JsonPrimitive("checked_in"), "habit" to JsonPrimitive(habit.name), "streak" to JsonPrimitive(habit.streak + 1))) to "Streak +1"
                } else {
                    JsonObject(mapOf("status" to JsonPrimitive("not_found"))) to null
                }
            }

            "log_expense" -> {
                val amount = args["amount"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                val cur = args["currency"]?.jsonPrimitive?.contentOrNull ?: "USD"
                val cat = args["category"]?.jsonPrimitive?.contentOrNull ?: "General"
                val desc = args["description"]?.jsonPrimitive?.contentOrNull ?: cat
                onToolActivity("Logging expense")
                repository.addExpense(amount, cur, cat, desc)
                JsonObject(mapOf("status" to JsonPrimitive("logged"), "amount" to JsonPrimitive(amount), "currency" to JsonPrimitive(cur))) to "Expense • $amount $cur"
            }

            "add_shopping_item" -> {
                val name = args["name"]?.jsonPrimitive?.contentOrNull ?: "Item"
                val qty = args["quantity"]?.jsonPrimitive?.contentOrNull ?: "1"
                onToolActivity("Adding to shopping list")
                repository.addShoppingItem(name, qty)
                JsonObject(mapOf("status" to JsonPrimitive("added"), "item" to JsonPrimitive(name))) to "Shopping +1"
            }

            "add_goal" -> {
                val title = args["title"]?.jsonPrimitive?.contentOrNull ?: "Goal"
                val days = args["target_days"]?.jsonPrimitive?.intOrNull ?: 30
                val cat = args["category"]?.jsonPrimitive?.contentOrNull ?: "Personal"
                onToolActivity("Saving goal")
                repository.addGoal(title, days, cat)
                JsonObject(mapOf("status" to JsonPrimitive("added"), "title" to JsonPrimitive(title))) to "Goal Added"
            }

            "add_journal_entry" -> {
                val body = args["content"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Recording journal entry")
                repository.addJournalEntry(body)
                JsonObject(mapOf("status" to JsonPrimitive("saved"))) to "Journal Saved"
            }

            "weekly_review" -> {
                onToolActivity("Compiling weekly review")
                val tasks = repository.getTasksOnce()
                val habits = repository.getHabitsOnce()
                val expenses = repository.getExpensesOnce()
                val journal = repository.getJournalEntriesOnce()
                val weekAgo = System.currentTimeMillis() - 7 * 86_400_000L
                val recentSpend = expenses.filter { it.createdAt >= weekAgo }.sumOf { it.amount }
                JsonObject(
                    mapOf(
                        "completed_tasks" to JsonPrimitive(tasks.count { it.isCompleted }),
                        "open_tasks" to JsonPrimitive(tasks.count { !it.isCompleted }),
                        "habits_count" to JsonPrimitive(habits.size),
                        "top_streak" to JsonPrimitive(habits.maxOfOrNull { it.streak } ?: 0),
                        "weekly_expenses_total" to JsonPrimitive(String.format(Locale.US, "%.2f", recentSpend)),
                        "journal_entries" to JsonPrimitive(journal.size)
                    )
                ) to "Weekly Review"
            }

            "remember_fact" -> {
                val fact = args["fact"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val cat = args["category"]?.jsonPrimitive?.contentOrNull ?: "General"
                onToolActivity("Updating long-term memory")
                repository.addMemory(fact, cat)
                JsonObject(mapOf("status" to JsonPrimitive("remembered"), "fact" to JsonPrimitive(fact))) to "Memory Stored"
            }

            "forget_fact" -> {
                val q = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Purging memory")
                val removed = repository.forgetMemoryMatching(q)
                JsonObject(mapOf("status" to JsonPrimitive(if (removed > 0) "forgotten" else "not_found"), "removed" to JsonPrimitive(removed))) to if (removed > 0) "Memory Forgotten" else null
            }

            "control_device" -> {
                if (!settings.smartHomeEnabled) {
                    return JsonObject(mapOf("error" to JsonPrimitive("Smart Home module is disabled in Settings."))) to null
                }
                needsSensitiveConfirmation(settings, userConfirmed)?.let { return it }
                val name = args["device_name"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                val action = args["action"]?.jsonPrimitive?.contentOrNull ?: "toggle"
                onToolActivity("Commanding smart device: $name")
                val device = repository.getSmartDevicesOnce().firstOrNull {
                    it.name.lowercase().contains(name) || it.entityIdOrUrl.lowercase().contains(name)
                } ?: return JsonObject(mapOf("error" to JsonPrimitive("No configured smart device matched '$name'. Add it in Hub -> Smart Home."))) to null

                val res = smartHomeService.controlDevice(device, action, settings)
                res.fold(
                    onSuccess = { msg ->
                        val nextOn = when (action.lowercase()) {
                            "on" -> true
                            "off" -> false
                            else -> !device.isOn
                        }
                        repository.updateSmartDevice(device.copy(isOn = nextOn, lastState = msg))
                        JsonObject(mapOf("status" to JsonPrimitive("success"), "detail" to JsonPrimitive(msg))) to "Smart Home • ${device.name}"
                    },
                    onFailure = { err ->
                        JsonObject(mapOf("error" to JsonPrimitive(err.message ?: "Smart home request failed"))) to null
                    }
                )
            }

            "run_scene" -> {
                if (!settings.smartHomeEnabled) {
                    return JsonObject(mapOf("error" to JsonPrimitive("Smart Home module is disabled in Settings."))) to null
                }
                val q = args["scene_or_sensor"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Querying Home Assistant: $q")
                val device = repository.getSmartDevicesOnce().firstOrNull {
                    it.name.equals(q, ignoreCase = true) || it.entityIdOrUrl.equals(q, ignoreCase = true)
                }
                if (device != null) {
                    needsSensitiveConfirmation(settings, userConfirmed)?.let { return it }
                    val res = smartHomeService.controlDevice(device, "scene", settings)
                    res.fold(
                        onSuccess = { JsonObject(mapOf("status" to JsonPrimitive("executed"), "detail" to JsonPrimitive(it))) to "Scene • ${device.name}" },
                        onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "Scene error"))) to null }
                    )
                } else {
                    val sensorRes = smartHomeService.readHomeAssistantSensor(q, settings)
                    sensorRes.fold(
                        onSuccess = { JsonObject(mapOf("sensor" to JsonPrimitive(q), "reading" to JsonPrimitive(it))) to "Sensor • $it" },
                        onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "Sensor unavailable"))) to null }
                    )
                }
            }

            "run_webhook" -> {
                if (!settings.smartHomeEnabled) {
                    return JsonObject(mapOf("error" to JsonPrimitive("Smart Home module is disabled in Settings."))) to null
                }
                needsSensitiveConfirmation(settings, userConfirmed)?.let { return it }
                val cmd = args["command_name"]?.jsonPrimitive?.contentOrNull.orEmpty()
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
                    onSuccess = { JsonObject(mapOf("status" to JsonPrimitive("triggered"), "detail" to JsonPrimitive(it))) to "Webhook" },
                    onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "Webhook failed"))) to null }
                )
            }

            "get_device_status" -> {
                onToolActivity("Reading phone telemetry")
                val t = DeviceTelemetryHelper.readTelemetry(context)
                JsonObject(
                    mapOf(
                        "battery_percent" to JsonPrimitive(t.batteryPercent),
                        "is_charging" to JsonPrimitive(t.isCharging),
                        "network" to JsonPrimitive(t.networkType),
                        "orientation" to JsonPrimitive(t.orientation),
                        "time" to JsonPrimitive(t.formattedTime),
                        "date" to JsonPrimitive(t.formattedDate)
                    )
                ) to "Telemetry • ${t.batteryPercent}%"
            }

            "summarize_inbox" -> {
                if (!settings.workspaceEnabled) {
                    return JsonObject(mapOf("error" to JsonPrimitive("Workspace integration is disabled in Settings."))) to null
                }
                val max = (args["max_results"]?.jsonPrimitive?.intOrNull ?: 5).coerceIn(1, 10)
                onToolActivity("Checking unread Gmail")
                workspaceService.summarizeUnreadInbox(settings, max).fold(
                    onSuccess = { items ->
                        val summary = if (items.isEmpty()) "Inbox zero, Sir. No unread messages."
                        else items.joinToString("\n") { "From ${it.from} | Subject: ${it.subject} | Snippet: ${it.snippet}" }
                        JsonObject(mapOf("count" to JsonPrimitive(items.size), "emails" to JsonPrimitive(summary))) to "Gmail (${items.size})"
                    },
                    onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "Gmail unavailable"))) to null }
                )
            }

            "draft_email" -> {
                if (!settings.workspaceEnabled) {
                    return JsonObject(mapOf("error" to JsonPrimitive("Workspace integration is disabled in Settings."))) to null
                }
                needsSensitiveConfirmation(settings, userConfirmed)?.let { return it }
                val to = args["to"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val subject = args["subject"]?.jsonPrimitive?.contentOrNull ?: "Message from Sir"
                val body = args["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Preparing email draft")
                if (settings.googleAccessToken.isNotBlank()) {
                    workspaceService.createGmailDraft(settings, to, subject, body).fold(
                        onSuccess = { JsonObject(mapOf("status" to JsonPrimitive("draft_created"), "detail" to JsonPrimitive(it))) to "Gmail Draft" },
                        onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "Draft failed"))) to null }
                    )
                } else {
                    val mailUri = "mailto:$to?subject=${android.net.Uri.encode(subject)}&body=${android.net.Uri.encode(body)}"
                    val (opened, detail) = AppLinkHelper.openAppOrLink(context, mailUri, null)
                    JsonObject(mapOf("status" to JsonPrimitive(if (opened) "composer_opened" else "failed"), "detail" to JsonPrimitive(detail))) to "Email Draft"
                }
            }

            "list_agenda" -> {
                if (!settings.workspaceEnabled) {
                    return JsonObject(mapOf("error" to JsonPrimitive("Workspace integration is disabled in Settings."))) to null
                }
                val days = (args["days_ahead"]?.jsonPrimitive?.intOrNull ?: 2).coerceIn(1, 14)
                onToolActivity("Checking Google Calendar")
                workspaceService.listAgenda(settings, days).fold(
                    onSuccess = { events ->
                        val text = if (events.isEmpty()) "No upcoming calendar events."
                        else events.joinToString(" | ") { "${it.summary} @ ${it.startTime}" }
                        JsonObject(mapOf("count" to JsonPrimitive(events.size), "events" to JsonPrimitive(text))) to "Agenda (${events.size})"
                    },
                    onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "Calendar unavailable"))) to null }
                )
            }

            "create_event" -> {
                if (!settings.workspaceEnabled) {
                    return JsonObject(mapOf("error" to JsonPrimitive("Workspace integration is disabled in Settings."))) to null
                }
                needsSensitiveConfirmation(settings, userConfirmed)?.let { return it }
                val summary = args["summary"]?.jsonPrimitive?.contentOrNull ?: "JARVIS Event"
                val startIso = args["start_iso"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val endIso = args["end_iso"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val desc = args["description"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Scheduling Calendar event")
                workspaceService.createCalendarEvent(settings, summary, startIso, endIso, desc).fold(
                    onSuccess = { JsonObject(mapOf("status" to JsonPrimitive("created"), "detail" to JsonPrimitive(it))) to "Event Created" },
                    onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "Calendar create failed"))) to null }
                )
            }

            "get_weather" -> {
                val loc = args["location"]?.jsonPrimitive?.contentOrNull
                onToolActivity("Fetching Open-Meteo telemetry")
                weatherService.getWeather(loc).fold(
                    onSuccess = { w ->
                        val forecastStr = w.forecastDays.joinToString("; ") { "${it.date}: ${it.condition} (${it.minCelsius}..${it.maxCelsius}C)" }
                        JsonObject(
                            mapOf(
                                "location" to JsonPrimitive(w.locationName),
                                "temp_c" to JsonPrimitive(w.temperatureCelsius),
                                "feels_like_c" to JsonPrimitive(w.apparentCelsius),
                                "humidity_pct" to JsonPrimitive(w.humidityPercent),
                                "wind_kmh" to JsonPrimitive(w.windKmh),
                                "condition" to JsonPrimitive(w.condition),
                                "forecast_3day" to JsonPrimitive(forecastStr)
                            )
                        ) to "Weather • ${w.locationName.substringBefore(",")}"
                    },
                    onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "Weather unavailable"))) to null }
                )
            }

            "web_search" -> {
                val q = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Searching live web")
                val res = performGroundedWebSearch("Search the web and provide concise, factual, up-to-date findings for: $q")
                JsonObject(mapOf("query" to JsonPrimitive(q), "results" to JsonPrimitive(res))) to "Web Grounded"
            }

            "deep_research" -> {
                val topic = args["topic"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Conducting deep research")
                val res = performGroundedWebSearch(
                    "Conduct thorough multi-source research on '$topic'. Provide key verified findings, numbers, and bulleted synthesis with sources.",
                    deep = true
                )
                JsonObject(mapOf("topic" to JsonPrimitive(topic), "synthesis" to JsonPrimitive(res))) to "Deep Research"
            }

            "lookup_wikipedia" -> {
                val topic = args["topic"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Querying Wikipedia")
                researchService.lookupWikipedia(topic).fold(
                    onSuccess = { JsonObject(mapOf("summary" to JsonPrimitive(it))) to "Wikipedia" },
                    onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "Not found"))) to null }
                )
            }

            "get_crypto_price" -> {
                val coin = args["coin"]?.jsonPrimitive?.contentOrNull ?: "bitcoin"
                val cur = args["currency"]?.jsonPrimitive?.contentOrNull ?: "usd"
                onToolActivity("Fetching market quote")
                researchService.getCryptoPrice(coin, cur).fold(
                    onSuccess = { JsonObject(mapOf("quote" to JsonPrimitive(it))) to "Market" },
                    onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "Quote unavailable"))) to null }
                )
            }

            "convert_currency" -> {
                val amt = args["amount"]?.jsonPrimitive?.doubleOrNull ?: 1.0
                val from = args["from"]?.jsonPrimitive?.contentOrNull ?: "USD"
                val to = args["to"]?.jsonPrimitive?.contentOrNull ?: "EUR"
                onToolActivity("Converting currency")
                researchService.convertCurrency(amt, from, to).fold(
                    onSuccess = { JsonObject(mapOf("conversion" to JsonPrimitive(it))) to "FX $from->$to" },
                    onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "FX unavailable"))) to null }
                )
            }

            "convert_units" -> {
                val v = args["value"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                val from = args["from_unit"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val to = args["to_unit"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val res = researchService.convertUnits(v, from, to)
                JsonObject(mapOf("result" to JsonPrimitive(res))) to "Units"
            }

            "evaluate_math" -> {
                val expr = args["expression"]?.jsonPrimitive?.contentOrNull.orEmpty()
                researchService.evaluateMath(expr).fold(
                    onSuccess = { JsonObject(mapOf("result" to JsonPrimitive(it))) to "Calculator" },
                    onFailure = { JsonObject(mapOf("error" to JsonPrimitive(it.message ?: "Invalid math"))) to null }
                )
            }

            "open_app_link" -> {
                val target = args["target"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val q = args["query_or_url"]?.jsonPrimitive?.contentOrNull
                onToolActivity("Launching $target")
                val (opened, detail) = AppLinkHelper.openAppOrLink(context, target, q)
                JsonObject(mapOf("opened" to JsonPrimitive(opened), "detail" to JsonPrimitive(detail))) to if (opened) "Launched $target" else null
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
                    JsonObject(
                        mapOf(
                            "weather" to JsonPrimitive(w?.let { "${it.locationName}: ${it.temperatureCelsius}C, ${it.condition}" } ?: "Weather unavailable"),
                            "open_tasks_count" to JsonPrimitive(tasks.size),
                            "top_tasks" to JsonPrimitive(tasks.joinToString("; ") { it.title }),
                            "upcoming_calls" to JsonPrimitive(calls.joinToString("; ") { it.title }),
                            "battery" to JsonPrimitive("${telemetry.batteryPercent}%"),
                            "headlines" to JsonPrimitive(news)
                        )
                    ) to "Daily Briefing"
                }
            }

            "create_routine" -> {
                val name = args["name"]?.jsonPrimitive?.contentOrNull ?: "Custom Routine"
                val phrase = args["trigger_phrase"]?.jsonPrimitive?.contentOrNull ?: name
                val actions = args["actions_summary"]?.jsonPrimitive?.contentOrNull ?: "Execute routine"
                val targetMode = args["target_mode"]?.jsonPrimitive?.contentOrNull.orEmpty()
                onToolActivity("Saving routine: $name")
                repository.addRoutine(RoutineEntity(name = name, triggerPhrase = phrase, actionsSummary = actions, targetMode = targetMode))
                JsonObject(mapOf("status" to JsonPrimitive("saved"), "name" to JsonPrimitive(name))) to "Routine Saved"
            }

            "run_routine" -> {
                val q = args["query"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                onToolActivity("Running routine")
                val match = repository.getRoutinesOnce().firstOrNull {
                    it.name.lowercase().contains(q) || it.triggerPhrase.lowercase().contains(q)
                }
                if (match != null) {
                    if (match.targetMode.isNotBlank()) {
                        repository.setMode(JarvisMode.fromId(match.targetMode))
                    }
                    JsonObject(
                        mapOf(
                            "status" to JsonPrimitive("executed"),
                            "routine" to JsonPrimitive(match.name),
                            "actions_to_confirm" to JsonPrimitive(match.actionsSummary),
                            "mode_switched_to" to JsonPrimitive(match.targetMode)
                        )
                    ) to "Routine • ${match.name}"
                } else {
                    JsonObject(mapOf("status" to JsonPrimitive("not_found"))) to null
                }
            }

            "set_mode" -> {
                val modeStr = args["mode"]?.jsonPrimitive?.contentOrNull ?: "standard"
                val mode = JarvisMode.fromId(modeStr)
                onToolActivity("Engaging ${mode.label} protocol")
                repository.setMode(mode)
                JsonObject(mapOf("status" to JsonPrimitive("mode_changed"), "mode" to JsonPrimitive(mode.label))) to "Mode • ${mode.label}"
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

            else -> JsonObject(mapOf("error" to JsonPrimitive("Unknown tool ${call.name}"))) to null
        }
    }

    private suspend fun performGroundedWebSearch(promptText: String, deep: Boolean = false): String {
        return try {
            requireFirebaseReady()
            val primary = if (deep) groundedDeepModel else groundedPrimaryModel
            runWithFallback(primary, groundedPrimaryModel) { model ->
                model.generateContent(promptText).text ?: "No live web summary returned."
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
