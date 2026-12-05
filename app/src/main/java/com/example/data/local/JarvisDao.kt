package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface JarvisDao {
    // --- Memories ---
    @Query("SELECT * FROM memories ORDER BY updatedAt DESC")
    fun observeMemories(): Flow<List<MemoryEntryEntity>>

    @Query("SELECT * FROM memories ORDER BY updatedAt DESC")
    suspend fun getMemoriesOnce(): List<MemoryEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemory(entry: MemoryEntryEntity): Long

    @Update
    suspend fun updateMemory(entry: MemoryEntryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteMemoryById(id: Long)

    @Query("DELETE FROM memories")
    suspend fun clearMemories()

    // --- Notes ---
    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    suspend fun getNotesOnce(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: NoteEntity): Long

    @Update
    suspend fun updateNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNoteById(id: Long)

    @Query("DELETE FROM notes")
    suspend fun clearNotes()

    // --- Tasks ---
    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, createdAt DESC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY isCompleted ASC, createdAt DESC")
    suspend fun getTasksOnce(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Long)

    @Query("DELETE FROM tasks")
    suspend fun clearTasks()

    // --- Chat History ---
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC, id ASC")
    fun observeChatMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC, id ASC")
    suspend fun getChatMessagesOnce(): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearChatMessages()

    // --- Timers & Alarms ---
    @Query("SELECT * FROM timers_alarms WHERE isCompleted = 0 ORDER BY triggerAtMillis ASC")
    fun observeActiveTimers(): Flow<List<TimerAlarmEntity>>

    @Query("SELECT * FROM timers_alarms WHERE isCompleted = 0 ORDER BY triggerAtMillis ASC")
    suspend fun getActiveTimersOnce(): List<TimerAlarmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTimerAlarm(item: TimerAlarmEntity): Long

    @Query("UPDATE timers_alarms SET isCompleted = 1 WHERE id = :id")
    suspend fun markTimerCompleted(id: Long)

    @Query("DELETE FROM timers_alarms WHERE id = :id")
    suspend fun deleteTimerAlarmById(id: Long)

    @Query("DELETE FROM timers_alarms")
    suspend fun clearTimers()

    // --- Scheduled Calls ---
    @Query("SELECT * FROM scheduled_calls ORDER BY triggerAtMillis ASC")
    fun observeScheduledCalls(): Flow<List<ScheduledCallEntity>>

    @Query("SELECT * FROM scheduled_calls WHERE isEnabled = 1 ORDER BY triggerAtMillis ASC")
    suspend fun getEnabledCallsOnce(): List<ScheduledCallEntity>

    @Query("SELECT * FROM scheduled_calls ORDER BY triggerAtMillis ASC")
    suspend fun getAllCallsOnce(): List<ScheduledCallEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScheduledCall(call: ScheduledCallEntity): Long

    @Update
    suspend fun updateScheduledCall(call: ScheduledCallEntity)

    @Query("DELETE FROM scheduled_calls WHERE id = :id")
    suspend fun deleteScheduledCallById(id: Long)

    @Query("DELETE FROM scheduled_calls")
    suspend fun clearScheduledCalls()

    // --- Smart Devices & Webhooks ---
    @Query("SELECT * FROM smart_devices ORDER BY updatedAt DESC")
    fun observeSmartDevices(): Flow<List<SmartDeviceEntity>>

    @Query("SELECT * FROM smart_devices ORDER BY updatedAt DESC")
    suspend fun getSmartDevicesOnce(): List<SmartDeviceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSmartDevice(device: SmartDeviceEntity): Long

    @Update
    suspend fun updateSmartDevice(device: SmartDeviceEntity)

    @Query("DELETE FROM smart_devices WHERE id = :id")
    suspend fun deleteSmartDeviceById(id: Long)

    @Query("DELETE FROM smart_devices")
    suspend fun clearSmartDevices()

    // --- Routines ---
    @Query("SELECT * FROM routines ORDER BY createdAt DESC")
    fun observeRoutines(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routines ORDER BY createdAt DESC")
    suspend fun getRoutinesOnce(): List<RoutineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutine(routine: RoutineEntity): Long

    @Update
    suspend fun updateRoutine(routine: RoutineEntity)

    @Query("DELETE FROM routines WHERE id = :id")
    suspend fun deleteRoutineById(id: Long)

    @Query("DELETE FROM routines")
    suspend fun clearRoutines()

    // --- Habits ---
    @Query("SELECT * FROM habits ORDER BY createdAt DESC")
    fun observeHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits ORDER BY createdAt DESC")
    suspend fun getHabitsOnce(): List<HabitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabit(habit: HabitEntity): Long

    @Update
    suspend fun updateHabit(habit: HabitEntity)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteHabitById(id: Long)

    @Query("DELETE FROM habits")
    suspend fun clearHabits()

    // --- Expenses ---
    @Query("SELECT * FROM expenses ORDER BY createdAt DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY createdAt DESC")
    suspend fun getExpensesOnce(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: Long)

    @Query("DELETE FROM expenses")
    suspend fun clearExpenses()

    // --- Shopping List ---
    @Query("SELECT * FROM shopping_items ORDER BY isChecked ASC, createdAt DESC")
    fun observeShoppingItems(): Flow<List<ShoppingItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShoppingItem(item: ShoppingItemEntity): Long

    @Update
    suspend fun updateShoppingItem(item: ShoppingItemEntity)

    @Query("DELETE FROM shopping_items WHERE id = :id")
    suspend fun deleteShoppingItemById(id: Long)

    @Query("DELETE FROM shopping_items")
    suspend fun clearShoppingItems()

    // --- Goals ---
    @Query("SELECT * FROM goals ORDER BY createdAt DESC")
    fun observeGoals(): Flow<List<GoalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: GoalEntity): Long

    @Update
    suspend fun updateGoal(goal: GoalEntity)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun deleteGoalById(id: Long)

    @Query("DELETE FROM goals")
    suspend fun clearGoals()

    // --- Voice Journal ---
    @Query("SELECT * FROM journal_entries ORDER BY createdAt DESC")
    fun observeJournalEntries(): Flow<List<JournalEntryEntity>>

    @Query("SELECT * FROM journal_entries ORDER BY createdAt DESC")
    suspend fun getJournalEntriesOnce(): List<JournalEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournalEntry(entry: JournalEntryEntity): Long

    @Update
    suspend fun updateJournalEntry(entry: JournalEntryEntity)

    @Query("DELETE FROM journal_entries WHERE id = :id")
    suspend fun deleteJournalEntryById(id: Long)

    @Query("DELETE FROM journal_entries")
    suspend fun clearJournalEntries()

    // --- Meeting Recordings ---
    @Query("SELECT * FROM meeting_recordings ORDER BY createdAt DESC")
    fun observeMeetingRecordings(): Flow<List<MeetingRecordingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMeetingRecording(rec: MeetingRecordingEntity): Long

    @Update
    suspend fun updateMeetingRecording(rec: MeetingRecordingEntity)

    @Query("DELETE FROM meeting_recordings WHERE id = :id")
    suspend fun deleteMeetingRecordingById(id: Long)

    @Query("DELETE FROM meeting_recordings")
    suspend fun clearMeetingRecordings()

    @Transaction
    suspend fun clearAllLocalData() {
        clearMemories()
        clearNotes()
        clearTasks()
        clearChatMessages()
        clearTimers()
        clearScheduledCalls()
        clearSmartDevices()
        clearRoutines()
        clearHabits()
        clearExpenses()
        clearShoppingItems()
        clearGoals()
        clearJournalEntries()
        clearMeetingRecordings()
    }
}
