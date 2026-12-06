package com.example.data.repository

import android.content.Context
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.GoalEntity
import com.example.data.local.HabitEntity
import com.example.data.local.JarvisDao
import com.example.data.local.JournalEntryEntity
import com.example.data.local.MeetingRecordingEntity
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.NoteEntity
import com.example.data.local.RoutineEntity
import com.example.data.local.ScheduledCallEntity
import com.example.data.local.ShoppingItemEntity
import com.example.data.local.SmartDeviceEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TimerAlarmEntity
import com.example.data.prefs.GeminiPrebuiltVoice
import com.example.data.prefs.JarvisGeminiModel
import com.example.data.prefs.JarvisLanguage
import com.example.data.prefs.JarvisMode
import com.example.data.prefs.JarvisSettings
import com.example.data.prefs.JarvisTtsEngine
import com.example.data.prefs.SettingsRepository
import com.example.tools.JarvisAlertScheduler
import com.example.ui.theme.JarvisThemeVariant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JarvisRepository(
    private val dao: JarvisDao,
    val settingsRepo: SettingsRepository,
    private val appContext: Context? = null
) {
    val memories: Flow<List<MemoryEntryEntity>> = dao.observeMemories()
    val notes: Flow<List<NoteEntity>> = dao.observeNotes()
    val tasks: Flow<List<TaskEntity>> = dao.observeTasks()
    val chatMessages: Flow<List<ChatMessageEntity>> = dao.observeChatMessages()
    val activeTimers: Flow<List<TimerAlarmEntity>> = dao.observeActiveTimers()
    val scheduledCalls: Flow<List<ScheduledCallEntity>> = dao.observeScheduledCalls()
    val smartDevices: Flow<List<SmartDeviceEntity>> = dao.observeSmartDevices()
    val routines: Flow<List<RoutineEntity>> = dao.observeRoutines()
    val habits: Flow<List<HabitEntity>> = dao.observeHabits()
    val expenses: Flow<List<ExpenseEntity>> = dao.observeExpenses()
    val shoppingItems: Flow<List<ShoppingItemEntity>> = dao.observeShoppingItems()
    val goals: Flow<List<GoalEntity>> = dao.observeGoals()
    val journalEntries: Flow<List<JournalEntryEntity>> = dao.observeJournalEntries()
    val meetingRecordings: Flow<List<MeetingRecordingEntity>> = dao.observeMeetingRecordings()
    val settings: Flow<JarvisSettings> = settingsRepo.settingsFlow

    suspend fun getMemoriesOnce() = dao.getMemoriesOnce()
    suspend fun getNotesOnce() = dao.getNotesOnce()
    suspend fun getTasksOnce() = dao.getTasksOnce()
    suspend fun getChatMessagesOnce() = dao.getChatMessagesOnce()
    suspend fun getEnabledCallsOnce() = dao.getEnabledCallsOnce()
    suspend fun getAllCallsOnce() = dao.getAllCallsOnce()
    suspend fun getSmartDevicesOnce() = dao.getSmartDevicesOnce()
    suspend fun getRoutinesOnce() = dao.getRoutinesOnce()
    suspend fun getHabitsOnce() = dao.getHabitsOnce()
    suspend fun getExpensesOnce() = dao.getExpensesOnce()
    suspend fun getJournalEntriesOnce() = dao.getJournalEntriesOnce()
    suspend fun getMeetingRecordingsOnce() = dao.observeMeetingRecordings().first()

    // --- Memories ---
    suspend fun addMemory(fact: String, category: String = "General"): Long {
        val cleanFact = fact.trim()
        if (cleanFact.isEmpty()) return -1L
        val existing = dao.getMemoriesOnce().firstOrNull { it.fact.equals(cleanFact, ignoreCase = true) }
        return if (existing != null) {
            dao.updateMemory(existing.copy(category = category, updatedAt = System.currentTimeMillis()))
            existing.id
        } else {
            dao.insertMemory(MemoryEntryEntity(category = category, fact = cleanFact))
        }
    }

    suspend fun updateMemory(entry: MemoryEntryEntity) =
        dao.updateMemory(entry.copy(updatedAt = System.currentTimeMillis()))

    suspend fun deleteMemory(id: Long) = dao.deleteMemoryById(id)

    suspend fun forgetMemoryMatching(query: String): Int {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return 0
        val matches = dao.getMemoriesOnce().filter {
            it.fact.lowercase().contains(needle) || it.category.lowercase().contains(needle)
        }
        matches.forEach { dao.deleteMemoryById(it.id) }
        return matches.size
    }

    suspend fun exportMemoriesJson(): String {
        val all = dao.getMemoriesOnce()
        val notes = dao.getNotesOnce()
        val tasks = dao.getTasksOnce()
        val habits = dao.getHabitsOnce()
        val expenses = dao.getExpensesOnce()
        val shopping = dao.observeShoppingItems().first()
        val goals = dao.observeGoals().first()
        val journal = dao.getJournalEntriesOnce()
        val routines = dao.getRoutinesOnce()
        val calls = dao.getAllCallsOnce()

        val root = JSONObject()
        root.put("exportedAt", System.currentTimeMillis())
        root.put("memories", JSONArray().apply {
            all.forEach {
                put(JSONObject().apply {
                    put("category", it.category)
                    put("fact", it.fact)
                    put("createdAt", it.createdAt)
                })
            }
        })
        root.put("notes", JSONArray().apply {
            notes.forEach {
                put(JSONObject().apply {
                    put("title", it.title)
                    put("content", it.content)
                })
            }
        })
        root.put("tasks", JSONArray().apply {
            tasks.forEach {
                put(JSONObject().apply {
                    put("title", it.title)
                    put("priority", it.priority)
                    put("isCompleted", it.isCompleted)
                })
            }
        })
        root.put("habits", JSONArray().apply {
            habits.forEach {
                put(JSONObject().apply {
                    put("name", it.name)
                    put("streak", it.streak)
                    put("lastCompletedDate", it.lastCompletedDate)
                })
            }
        })
        root.put("expenses", JSONArray().apply {
            expenses.forEach {
                put(JSONObject().apply {
                    put("amount", it.amount)
                    put("currency", it.currency)
                    put("category", it.category)
                    put("description", it.description)
                })
            }
        })
        root.put("shopping", JSONArray().apply {
            shopping.forEach {
                put(JSONObject().apply {
                    put("name", it.name)
                    put("quantity", it.quantity)
                    put("isChecked", it.isChecked)
                })
            }
        })
        root.put("goals", JSONArray().apply {
            goals.forEach {
                put(JSONObject().apply {
                    put("title", it.title)
                    put("targetDays", it.targetDays)
                    put("currentStreak", it.currentStreak)
                    put("category", it.category)
                })
            }
        })
        root.put("journal", JSONArray().apply {
            journal.forEach {
                put(JSONObject().apply {
                    put("dateKey", it.dateKey)
                    put("content", it.content)
                    put("aiSummary", it.aiSummary)
                })
            }
        })
        root.put("routines", JSONArray().apply {
            routines.forEach {
                put(JSONObject().apply {
                    put("name", it.name)
                    put("triggerPhrase", it.triggerPhrase)
                    put("actionsSummary", it.actionsSummary)
                    put("targetMode", it.targetMode)
                })
            }
        })
        root.put("calls", JSONArray().apply {
            calls.forEach {
                put(JSONObject().apply {
                    put("title", it.title)
                    put("message", it.message)
                    put("triggerAtMillis", it.triggerAtMillis)
                    put("recurrence", it.recurrence)
                    put("category", it.category)
                    put("isEmergency", it.isEmergency)
                    put("isEnabled", it.isEnabled)
                })
            }
        })
        return root.toString(2)
    }

    suspend fun importMemoriesJson(jsonText: String): Int {
        var imported = 0
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return 0
        if (trimmed.startsWith("[")) {
            val arr = JSONArray(trimmed)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fact = obj.optString("fact").trim()
                val cat = obj.optString("category", "General")
                if (fact.isNotEmpty()) {
                    addMemory(fact, cat)
                    imported++
                }
            }
        } else {
            val root = JSONObject(trimmed)
            val memArr = root.optJSONArray("memories")
            if (memArr != null) {
                for (i in 0 until memArr.length()) {
                    val obj = memArr.optJSONObject(i) ?: continue
                    val fact = obj.optString("fact").trim()
                    val cat = obj.optString("category", "General")
                    if (fact.isNotEmpty()) {
                        addMemory(fact, cat)
                        imported++
                    }
                }
            }
            val existingNotes = dao.getNotesOnce()
            val notesArr = root.optJSONArray("notes")
            if (notesArr != null) {
                for (i in 0 until notesArr.length()) {
                    val obj = notesArr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val content = obj.optString("content").trim()
                    if (title.isNotEmpty() || content.isNotEmpty()) {
                        val duplicate = existingNotes.any { it.title == title && it.content == content }
                        if (!duplicate) {
                            addNote(title, content)
                            imported++
                        }
                    }
                }
            }
            val existingTasks = dao.getTasksOnce()
            val tasksArr = root.optJSONArray("tasks")
            if (tasksArr != null) {
                for (i in 0 until tasksArr.length()) {
                    val obj = tasksArr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val priority = obj.optString("priority", "Normal")
                    val done = obj.optBoolean("isCompleted", false)
                    if (title.isNotEmpty() && existingTasks.none { it.title.equals(title, ignoreCase = true) }) {
                        dao.insertTask(TaskEntity(title = title, priority = priority, isCompleted = done))
                        imported++
                    }
                }
            }
            val existingHabits = dao.getHabitsOnce()
            val habitsArr = root.optJSONArray("habits")
            if (habitsArr != null) {
                for (i in 0 until habitsArr.length()) {
                    val obj = habitsArr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isNotEmpty() && existingHabits.none { it.name.equals(name, ignoreCase = true) }) {
                        dao.insertHabit(
                            HabitEntity(
                                name = name,
                                streak = obj.optInt("streak", 0),
                                lastCompletedDate = obj.optString("lastCompletedDate", "")
                            )
                        )
                        imported++
                    }
                }
            }
            val existingExpenses = dao.observeExpenses().first()
            val expensesArr = root.optJSONArray("expenses")
            if (expensesArr != null) {
                for (i in 0 until expensesArr.length()) {
                    val obj = expensesArr.optJSONObject(i) ?: continue
                    val amount = obj.optDouble("amount", 0.0)
                    val currency = obj.optString("currency", "USD")
                    val category = obj.optString("category", "General")
                    val desc = obj.optString("description").trim()
                    if (amount > 0.0 && existingExpenses.none {
                            it.amount == amount && it.currency == currency && it.description.equals(desc, ignoreCase = true)
                        }
                    ) {
                        addExpense(
                            amount = amount,
                            currency = currency,
                            category = category,
                            description = desc
                        )
                        imported++
                    }
                }
            }
            val existingShop = dao.observeShoppingItems().first()
            val shopArr = root.optJSONArray("shopping")
            if (shopArr != null) {
                for (i in 0 until shopArr.length()) {
                    val obj = shopArr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isNotEmpty() && existingShop.none { it.name.equals(name, ignoreCase = true) }) {
                        dao.insertShoppingItem(
                            ShoppingItemEntity(
                                name = name,
                                quantity = obj.optString("quantity", "1"),
                                isChecked = obj.optBoolean("isChecked", false)
                            )
                        )
                        imported++
                    }
                }
            }
            val existingGoals = dao.observeGoals().first()
            val goalsArr = root.optJSONArray("goals")
            if (goalsArr != null) {
                for (i in 0 until goalsArr.length()) {
                    val obj = goalsArr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    if (title.isNotEmpty() && existingGoals.none { it.title.equals(title, ignoreCase = true) }) {
                        dao.insertGoal(
                            GoalEntity(
                                title = title,
                                targetDays = obj.optInt("targetDays", 30).coerceAtLeast(1),
                                currentStreak = obj.optInt("currentStreak", 0),
                                category = obj.optString("category", "Personal")
                            )
                        )
                        imported++
                    }
                }
            }
            val existingJournal = dao.getJournalEntriesOnce()
            val journalArr = root.optJSONArray("journal")
            if (journalArr != null) {
                for (i in 0 until journalArr.length()) {
                    val obj = journalArr.optJSONObject(i) ?: continue
                    val content = obj.optString("content").trim()
                    val dateKey = obj.optString("dateKey", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
                    if (content.isNotEmpty() && existingJournal.none { it.dateKey == dateKey && it.content == content }) {
                        dao.insertJournalEntry(
                            JournalEntryEntity(
                                dateKey = dateKey,
                                content = content,
                                aiSummary = obj.optString("aiSummary", "")
                            )
                        )
                        imported++
                    }
                }
            }
            val existingRoutines = dao.getRoutinesOnce()
            val routinesArr = root.optJSONArray("routines")
            if (routinesArr != null) {
                for (i in 0 until routinesArr.length()) {
                    val obj = routinesArr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    val actions = obj.optString("actionsSummary").trim()
                    if (name.isNotEmpty() && existingRoutines.none { it.name.equals(name, ignoreCase = true) }) {
                        dao.insertRoutine(
                            RoutineEntity(
                                name = name,
                                triggerPhrase = obj.optString("triggerPhrase", name),
                                actionsSummary = actions,
                                targetMode = obj.optString("targetMode", "")
                            )
                        )
                        imported++
                    }
                }
            }
            val existingCalls = dao.getAllCallsOnce()
            val callsArr = root.optJSONArray("calls")
            if (callsArr != null) {
                for (i in 0 until callsArr.length()) {
                    val obj = callsArr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val triggerAt = obj.optLong("triggerAtMillis", 0L)
                    if (title.isNotEmpty() && triggerAt > 0L && existingCalls.none { it.title == title && it.triggerAtMillis == triggerAt }) {
                        scheduleCall(
                            ScheduledCallEntity(
                                title = title,
                                message = obj.optString("message", "Sir, this is your scheduled JARVIS call."),
                                triggerAtMillis = triggerAt,
                                recurrence = obj.optString("recurrence", "ONCE"),
                                category = obj.optString("category", "REMINDER"),
                                isEmergency = obj.optBoolean("isEmergency", false),
                                isEnabled = obj.optBoolean("isEnabled", true)
                            )
                        )
                        imported++
                    }
                }
            }
        }
        return imported
    }

    // --- Notes ---
    suspend fun addNote(title: String, content: String): Long =
        dao.insertNote(NoteEntity(title = title.trim().ifEmpty { "Untitled Note" }, content = content.trim()))

    suspend fun updateNote(note: NoteEntity) = dao.updateNote(note.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteNote(id: Long) = dao.deleteNoteById(id)

    suspend fun deleteNoteMatching(query: String): String? {
        val needle = query.trim().lowercase()
        val match = dao.getNotesOnce().firstOrNull {
            it.title.lowercase().contains(needle) || it.content.lowercase().contains(needle)
        } ?: return null
        dao.deleteNoteById(match.id)
        return match.title
    }

    // --- Tasks ---
    suspend fun addTask(title: String, priority: String = "Normal"): Long =
        dao.insertTask(TaskEntity(title = title.trim(), priority = priority))

    suspend fun toggleTask(task: TaskEntity) = dao.updateTask(task.copy(isCompleted = !task.isCompleted))
    suspend fun deleteTask(id: Long) = dao.deleteTaskById(id)

    suspend fun completeTaskMatching(query: String): String? {
        val needle = query.trim().lowercase()
        val match = dao.getTasksOnce().firstOrNull {
            !it.isCompleted && it.title.lowercase().contains(needle)
        } ?: return null
        dao.updateTask(match.copy(isCompleted = true))
        return match.title
    }

    // --- Chat ---
    suspend fun addChatMessage(
        role: String,
        text: String,
        imageUri: String? = null,
        toolBadges: List<String> = emptyList()
    ): Long = dao.insertChatMessage(
        ChatMessageEntity(
            role = role,
            text = text,
            imageUri = imageUri,
            toolBadges = toolBadges.joinToString(",")
        )
    )

    suspend fun clearChatHistory() = dao.clearChatMessages()

    // --- Timers & Alarms ---
    suspend fun addTimerAlarm(
        type: String,
        label: String,
        triggerAtMillis: Long,
        durationSeconds: Long = 0
    ): Long {
        val id = dao.insertTimerAlarm(
            TimerAlarmEntity(
                type = type,
                label = label,
                triggerAtMillis = triggerAtMillis,
                durationSeconds = durationSeconds
            )
        )
        appContext?.let { ctx ->
            val title = when (type) {
                "ALARM" -> "Alarm: $label"
                "POMODORO" -> "Focus Sprint Complete: $label"
                else -> "Timer Complete: $label"
            }
            val message = "Pardon the interruption, Sir. Your ${type.lowercase()} '$label' has concluded."
            JarvisAlertScheduler.scheduleTimerAlert(ctx, id, triggerAtMillis, title, message)
        }
        return id
    }

    suspend fun markTimerCompleted(id: Long) {
        dao.markTimerCompleted(id)
        appContext?.let { JarvisAlertScheduler.cancelTimerAlert(it, id) }
    }

    suspend fun deleteTimerAlarm(id: Long) {
        dao.deleteTimerAlarmById(id)
        appContext?.let { JarvisAlertScheduler.cancelTimerAlert(it, id) }
    }

    // --- Scheduled Calls ---
    suspend fun scheduleCall(call: ScheduledCallEntity): Long {
        val id = dao.insertScheduledCall(call)
        appContext?.let { ctx ->
            if (call.isEnabled) {
                JarvisAlertScheduler.scheduleCallAlert(ctx, id, call.triggerAtMillis, call.title, call.message)
            }
        }
        return id
    }

    suspend fun updateScheduledCall(call: ScheduledCallEntity) {
        dao.updateScheduledCall(call)
        appContext?.let { ctx ->
            if (call.isEnabled) {
                JarvisAlertScheduler.scheduleCallAlert(ctx, call.id, call.triggerAtMillis, call.title, call.message)
            } else {
                JarvisAlertScheduler.cancelCallAlert(ctx, call.id)
            }
        }
    }

    suspend fun deleteScheduledCall(id: Long) {
        dao.deleteScheduledCallById(id)
        appContext?.let { JarvisAlertScheduler.cancelCallAlert(it, id) }
    }

    suspend fun cancelCallMatching(query: String): String? {
        val needle = query.trim().lowercase()
        val match = dao.getAllCallsOnce().firstOrNull {
            it.title.lowercase().contains(needle) || it.message.lowercase().contains(needle)
        } ?: return null
        deleteScheduledCall(match.id)
        return match.title
    }

    // --- Smart Home ---
    suspend fun addSmartDevice(device: SmartDeviceEntity): Long = dao.insertSmartDevice(device)
    suspend fun updateSmartDevice(device: SmartDeviceEntity) =
        dao.updateSmartDevice(device.copy(updatedAt = System.currentTimeMillis()))
    suspend fun deleteSmartDevice(id: Long) = dao.deleteSmartDeviceById(id)

    // --- Routines ---
    suspend fun addRoutine(routine: RoutineEntity): Long = dao.insertRoutine(routine)
    suspend fun updateRoutine(routine: RoutineEntity) = dao.updateRoutine(routine)
    suspend fun deleteRoutine(id: Long) = dao.deleteRoutineById(id)

    // --- Habits ---
    suspend fun addHabit(name: String): Long = dao.insertHabit(HabitEntity(name = name.trim()))
    suspend fun checkInHabit(habit: HabitEntity) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (habit.lastCompletedDate == today) return
        dao.updateHabit(habit.copy(streak = habit.streak + 1, lastCompletedDate = today))
    }
    suspend fun deleteHabit(id: Long) = dao.deleteHabitById(id)

    // --- Expenses ---
    suspend fun addExpense(amount: Double, currency: String, category: String, description: String): Long =
        dao.insertExpense(
            ExpenseEntity(
                amount = amount,
                currency = currency.ifBlank { "USD" },
                category = category.ifBlank { "General" },
                description = description.trim()
            )
        )
    suspend fun deleteExpense(id: Long) = dao.deleteExpenseById(id)

    // --- Shopping List ---
    suspend fun addShoppingItem(name: String, quantity: String = "1"): Long =
        dao.insertShoppingItem(ShoppingItemEntity(name = name.trim(), quantity = quantity.ifBlank { "1" }))
    suspend fun toggleShoppingItem(item: ShoppingItemEntity) =
        dao.updateShoppingItem(item.copy(isChecked = !item.isChecked))
    suspend fun deleteShoppingItem(id: Long) = dao.deleteShoppingItemById(id)

    // --- Goals ---
    suspend fun addGoal(title: String, targetDays: Int = 30, category: String = "Personal"): Long =
        dao.insertGoal(GoalEntity(title = title.trim(), targetDays = targetDays.coerceAtLeast(1), category = category))
    suspend fun incrementGoalStreak(goal: GoalEntity) =
        dao.updateGoal(goal.copy(currentStreak = goal.currentStreak + 1))
    suspend fun deleteGoal(id: Long) = dao.deleteGoalById(id)

    // --- Journal ---
    suspend fun addJournalEntry(content: String, aiSummary: String = ""): Long {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return dao.insertJournalEntry(JournalEntryEntity(dateKey = today, content = content.trim(), aiSummary = aiSummary))
    }
    suspend fun updateJournalEntry(entry: JournalEntryEntity) = dao.updateJournalEntry(entry)
    suspend fun deleteJournalEntry(id: Long) = dao.deleteJournalEntryById(id)

    // --- Meeting Recordings ---
    suspend fun addMeetingRecording(rec: MeetingRecordingEntity): Long = dao.insertMeetingRecording(rec)
    suspend fun updateMeetingRecording(rec: MeetingRecordingEntity) = dao.updateMeetingRecording(rec)
    suspend fun deleteMeetingRecording(id: Long) = dao.deleteMeetingRecordingById(id)

    // --- Settings Delegates ---
    suspend fun setLanguage(language: JarvisLanguage) = settingsRepo.setLanguage(language)
    suspend fun setVoiceName(name: String) = settingsRepo.setVoiceName(name)
    suspend fun setTtsEngine(engine: JarvisTtsEngine) = settingsRepo.setTtsEngine(engine)
    suspend fun setGeminiVoice(voice: GeminiPrebuiltVoice) = settingsRepo.setGeminiVoice(voice)
    suspend fun setSpeechRate(rate: Float) = settingsRepo.setSpeechRate(rate)
    suspend fun setSpeechPitch(pitch: Float) = settingsRepo.setSpeechPitch(pitch)
    suspend fun setElevenLabsConfig(apiKey: String, voiceId: String) = settingsRepo.setElevenLabsConfig(apiKey, voiceId)
    suspend fun setModel(model: JarvisGeminiModel) = settingsRepo.setModel(model)
    suspend fun setTheme(variant: JarvisThemeVariant) = settingsRepo.setTheme(variant)
    suspend fun setMode(mode: JarvisMode) = settingsRepo.setMode(mode)
    suspend fun setContinuousConversation(enabled: Boolean) = settingsRepo.setContinuousConversation(enabled)
    suspend fun setWakePhraseEnabled(enabled: Boolean) = settingsRepo.setWakePhraseEnabled(enabled)
    suspend fun setSoundEffectsEnabled(enabled: Boolean) = settingsRepo.setSoundEffectsEnabled(enabled)
    suspend fun setHapticsEnabled(enabled: Boolean) = settingsRepo.setHapticsEnabled(enabled)
    suspend fun setBatteryWarningsEnabled(enabled: Boolean) = settingsRepo.setBatteryWarningsEnabled(enabled)
    suspend fun setSmartHomeEnabled(enabled: Boolean) = settingsRepo.setSmartHomeEnabled(enabled)
    suspend fun setWorkspaceEnabled(enabled: Boolean) = settingsRepo.setWorkspaceEnabled(enabled)
    suspend fun setHomeAssistantConfig(baseUrl: String, token: String) = settingsRepo.setHomeAssistantConfig(baseUrl, token)
    suspend fun setHueConfig(ip: String, username: String) = settingsRepo.setHueConfig(ip, username)
    suspend fun setOAuthClientId(clientId: String) = settingsRepo.setOAuthClientId(clientId)
    suspend fun setOAuthTokens(accessToken: String, refreshToken: String, expiryMillis: Long) =
        settingsRepo.setOAuthTokens(accessToken, refreshToken, expiryMillis)
    suspend fun clearOAuthTokens() = settingsRepo.clearOAuthTokens()
    suspend fun setPinHash(hash: String) = settingsRepo.setPinHash(hash)
    suspend fun setBiometricEnabled(enabled: Boolean) = settingsRepo.setBiometricEnabled(enabled)
    suspend fun setVoiceConfirmSensitive(enabled: Boolean) = settingsRepo.setVoiceConfirmSensitive(enabled)

    suspend fun clearAllData() {
        appContext?.let { ctx ->
            dao.getActiveTimersOnce().forEach { JarvisAlertScheduler.cancelTimerAlert(ctx, it.id) }
            dao.getAllCallsOnce().forEach { JarvisAlertScheduler.cancelCallAlert(ctx, it.id) }
        }
        dao.clearAllLocalData()
        settingsRepo.resetSettings()
    }
}
