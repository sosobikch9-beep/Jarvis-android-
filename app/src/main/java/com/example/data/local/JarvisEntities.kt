package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "memories")
data class MemoryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String = "General", // Personal, Preference, Routine, Person, General
    val fact: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val priority: String = "Normal",
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user", "jarvis", "system"
    val text: String,
    val imageUri: String? = null,
    val toolBadges: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "timers_alarms")
data class TimerAlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // "TIMER", "ALARM", "POMODORO"
    val label: String,
    val triggerAtMillis: Long,
    val durationSeconds: Long = 0,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "scheduled_calls")
data class ScheduledCallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val message: String,
    val triggerAtMillis: Long,
    val recurrence: String = "ONCE", // ONCE, DAILY, WEEKDAYS
    val category: String = "REMINDER", // WAKE_UP, REMINDER, MEETING, BRIEFING, BATTERY, CUSTOM
    val isEnabled: Boolean = true,
    val isEmergency: Boolean = false,
    val retryCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "smart_devices")
data class SmartDeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val provider: String = "HOME_ASSISTANT", // HOME_ASSISTANT, PHILIPS_HUE, WEBHOOK
    val entityIdOrUrl: String,
    val commandType: String = "LIGHT", // LIGHT, SWITCH, FAN, CLIMATE, SCENE, WEBHOOK
    val payloadJson: String = "{}",
    val isOn: Boolean = false,
    val lastState: String = "Standby",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val triggerPhrase: String,
    val actionsSummary: String,
    val targetMode: String = "",
    val isEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val streak: Int = 0,
    val lastCompletedDate: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amount: Double,
    val currency: String = "USD",
    val category: String = "General",
    val description: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "shopping_items")
data class ShoppingItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val quantity: String = "1",
    val isChecked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val targetDays: Int = 30,
    val currentStreak: Int = 0,
    val category: String = "Personal",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "journal_entries")
data class JournalEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val content: String,
    val aiSummary: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "meeting_recordings")
data class MeetingRecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val audioPath: String,
    val durationSeconds: Int = 0,
    val transcript: String = "",
    val summary: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
