package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.ensureFirebaseInitialized
import com.example.data.local.JarvisDatabase
import com.example.data.prefs.SettingsRepository
import com.example.data.repository.JarvisRepository
import com.example.ui.OrbState
import com.example.ui.components.JarvisOrb
import com.example.ui.theme.JarvisTheme
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `app name matches JARVIS`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("JARVIS", appName)
    }

    @Test
    fun `repository stores and clears memories notes and tasks`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = JarvisRepository(db.jarvisDao(), SettingsRepository(context))

        repo.addMemory("User prefers black coffee", "Preference")
        assertEquals(1, repo.getMemoriesOnce().size)

        repo.addNote("Briefing", "Check weather in London")
        assertEquals(1, repo.getNotesOnce().size)

        repo.addTask("Calibrate HUD", "High")
        val completed = repo.completeTaskMatching("Calibrate")
        assertEquals("Calibrate HUD", completed)
        assertTrue(repo.getTasksOnce().first().isCompleted)

        val forgotten = repo.forgetMemoryMatching("coffee")
        assertEquals(1, forgotten)
        assertTrue(repo.getMemoriesOnce().isEmpty())

        repo.clearAllData()
        assertTrue(repo.getNotesOnce().isEmpty())
        assertTrue(repo.getTasksOnce().isEmpty())
        db.close()
    }

    @Test
    fun `jarvis orb renders all animation states`() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            JarvisTheme {
                JarvisOrb(
                    state = OrbState.THINKING,
                    rmsLevel = 0.5f,
                    isWakeActive = false,
                    onClick = {}
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(200L)
        composeTestRule.onNodeWithTag("jarvis_orb").assertIsDisplayed()
        composeTestRule.onNodeWithText("PROCESSING…").assertIsDisplayed()
    }

    @Test
    fun `firebase app initializes from google services config`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = ensureFirebaseInitialized(context)
        assertNotNull("Expected FirebaseApp to initialize from google-services.json", app)
        assertTrue(FirebaseApp.getApps(context).isNotEmpty())
    }

    @Test
    fun `repository exports and re-imports full backup without duplicates`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, JarvisDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repo = JarvisRepository(db.jarvisDao(), SettingsRepository(context))

        repo.addMemory("Sir prefers tea at 5pm", "Routine")
        repo.addNote("Mission Log", "Orb calibration complete")
        repo.addTask("Test backup roundtrip", "High")
        repo.addHabit("Hydrate")
        repo.addExpense(14.5, "USD", "Coffee", "Espresso")
        repo.addShoppingItem("AA Batteries", "2")
        repo.addGoal("Zero Inbox", 14)
        repo.addJournalEntry("Diagnostics smooth today.")

        val json = repo.exportMemoriesJson()
        assertTrue(json.contains("Mission Log"))
        assertTrue(json.contains("Espresso"))
        assertFalse(json.contains("apiKey", ignoreCase = true))

        repo.clearAllData()
        assertTrue(repo.getNotesOnce().isEmpty())

        val firstImportCount = repo.importMemoriesJson(json)
        assertEquals(8, firstImportCount)
        assertEquals(1, repo.getNotesOnce().size)
        assertEquals(1, repo.getHabitsOnce().size)

        val secondImportCount = repo.importMemoriesJson(json)
        assertEquals(0, secondImportCount)
        db.close()
    }
}
