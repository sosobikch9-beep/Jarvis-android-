package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        MemoryEntryEntity::class,
        NoteEntity::class,
        TaskEntity::class,
        ChatMessageEntity::class,
        TimerAlarmEntity::class,
        ScheduledCallEntity::class,
        SmartDeviceEntity::class,
        RoutineEntity::class,
        HabitEntity::class,
        ExpenseEntity::class,
        ShoppingItemEntity::class,
        GoalEntity::class,
        JournalEntryEntity::class,
        MeetingRecordingEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class JarvisDatabase : RoomDatabase() {
    abstract fun jarvisDao(): JarvisDao

    companion object {
        @Volatile
        private var INSTANCE: JarvisDatabase? = null

        fun getInstance(context: Context): JarvisDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    JarvisDatabase::class.java,
                    "jarvis_local.db"
                )
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
