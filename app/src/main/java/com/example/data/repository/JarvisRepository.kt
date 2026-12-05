package com.example.data.repository

import com.example.data.local.ChatMessageEntity
import com.example.data.local.JarvisDao
import com.example.data.local.MemoryEntryEntity
import com.example.data.local.NoteEntity
import com.example.data.local.TaskEntity
import com.example.data.local.TimerAlarmEntity
import com.example.data.prefs.JarvisGeminiModel
import com.example.data.prefs.JarvisLanguage
import com.example.data.prefs.JarvisSettings
import com.example.data.prefs.SettingsRepository
import kotlinx.coroutines.flow.Flow

class JarvisRepository(
    private val dao: JarvisDao,
    private val settingsRepo: SettingsRepository
) {
    val memories: Flow<List<MemoryEntryEntity>> = dao.observeMemories()
    val notes: Flow<List<NoteEntity>> = dao.observeNotes()
    val tasks: Flow<List<TaskEntity>> = dao.observeTasks()
    val chatMessages: Flow<List<ChatMessageEntity>> = dao.observeChatMessages()
    val activeTimers: Flow<List<TimerAlarmEntity>> = dao.observeActiveTimers()
    val settings: Flow<JarvisSettings> = settingsRepo.settingsFlow

    suspend fun getMemoriesOnce(): List<MemoryEntryEntity> = dao.getMemoriesOnce()
    suspend fun getNotesOnce(): List<NoteEntity> = dao.getNotesOnce()
    suspend fun getTasksOnce(): List<TaskEntity> = dao.getTasksOnce()
    suspend fun getChatMessagesOnce(): List<ChatMessageEntity> = dao.getChatMessagesOnce()

    suspend fun addMemory(fact: String, category: String = "General"): Long {
        val cleanFact = fact.trim()
        if (cleanFact.isEmpty()) return -1L
        val existing = dao.getMemoriesOnce().firstOrNull {
            it.fact.equals(cleanFact, ignoreCase = true)
        }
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

    suspend fun addNote(title: String, content: String): Long =
        dao.insertNote(NoteEntity(title = title.trim().ifEmpty { "Untitled Note" }, content = content.trim()))

    suspend fun updateNote(note: NoteEntity) =
        dao.updateNote(note.copy(updatedAt = System.currentTimeMillis()))

    suspend fun deleteNote(id: Long) = dao.deleteNoteById(id)

    suspend fun deleteNoteMatching(query: String): String? {
        val needle = query.trim().lowercase()
        val match = dao.getNotesOnce().firstOrNull {
            it.title.lowercase().contains(needle) || it.content.lowercase().contains(needle)
        } ?: return null
        dao.deleteNoteById(match.id)
        return match.title
    }

    suspend fun addTask(title: String, priority: String = "Normal"): Long =
        dao.insertTask(TaskEntity(title = title.trim(), priority = priority))

    suspend fun toggleTask(task: TaskEntity) =
        dao.updateTask(task.copy(isCompleted = !task.isCompleted))

    suspend fun deleteTask(id: Long) = dao.deleteTaskById(id)

    suspend fun completeTaskMatching(query: String): String? {
        val needle = query.trim().lowercase()
        val match = dao.getTasksOnce().firstOrNull {
            !it.isCompleted && it.title.lowercase().contains(needle)
        } ?: return null
        dao.updateTask(match.copy(isCompleted = true))
        return match.title
    }

    suspend fun addChatMessage(
        role: String,
        text: String,
        imageUri: String? = null,
        toolBadges: List<String> = emptyList()
    ): Long {
        return dao.insertChatMessage(
            ChatMessageEntity(
                role = role,
                text = text,
                imageUri = imageUri,
                toolBadges = toolBadges.joinToString(",")
            )
        )
    }

    suspend fun clearChatHistory() = dao.clearChatMessages()

    suspend fun addTimerAlarm(
        type: String,
        label: String,
        triggerAtMillis: Long,
        durationSeconds: Long = 0
    ): Long {
        return dao.insertTimerAlarm(
            TimerAlarmEntity(
                type = type,
                label = label,
                triggerAtMillis = triggerAtMillis,
                durationSeconds = durationSeconds
            )
        )
    }

    suspend fun markTimerCompleted(id: Long) = dao.markTimerCompleted(id)
    suspend fun deleteTimerAlarm(id: Long) = dao.deleteTimerAlarmById(id)

    suspend fun setLanguage(language: JarvisLanguage) = settingsRepo.setLanguage(language)
    suspend fun setVoiceName(voiceName: String) = settingsRepo.setVoiceName(voiceName)
    suspend fun setSpeechRate(rate: Float) = settingsRepo.setSpeechRate(rate)
    suspend fun setModel(model: JarvisGeminiModel) = settingsRepo.setModel(model)
    suspend fun setContinuousConversation(enabled: Boolean) = settingsRepo.setContinuousConversation(enabled)
    suspend fun setWakePhraseEnabled(enabled: Boolean) = settingsRepo.setWakePhraseEnabled(enabled)

    suspend fun clearAllData() {
        dao.clearAllLocalData()
        settingsRepo.resetSettings()
    }
}
