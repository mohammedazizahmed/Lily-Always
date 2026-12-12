package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.data.db.LilyDatabase
import com.example.core.model.AutonomyLevel
import com.example.core.model.MemoryCategory
import com.example.core.model.MemoryPrivacyTier
import com.example.core.model.TaskState
import com.example.core.repository.MemoryRepository
import com.example.core.repository.TaskRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LilyCoreUnitTests {

    private lateinit var db: LilyDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, LilyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `memory repository consolidates duplicates respects vault tier and exports JSON`() = runTest {
        val repo = MemoryRepository(db.memoryDao())
        repo.saveOrConsolidateMemory(
            category = MemoryCategory.PREFERENCE,
            title = "Answer Style",
            content = "Prefer concise bullet points",
            provenance = "User",
            isApproved = true
        )
        repo.saveOrConsolidateMemory(
            category = MemoryCategory.PREFERENCE,
            title = "Answer Style",
            content = "Prefer concise bullet points",
            provenance = "User",
            isApproved = true
        )
        repo.saveOrConsolidateMemory(
            category = MemoryCategory.CONTEXT,
            title = "Secret Token Note",
            content = "Hidden vault item",
            provenance = "User",
            isApproved = true,
            privacyTier = MemoryPrivacyTier.VAULT
        )

        val relevant = repo.retrieveRelevantMemories("give me bullet points please")
        assertEquals(1, relevant.size)

        val withoutVault = repo.searchAllNotesAndMemories("item", includeVault = false)
        assertTrue(withoutVault.none { it.title == "Secret Token Note" })

        val withVault = repo.searchAllNotesAndMemories("item", includeVault = true)
        assertEquals(1, withVault.size)

        val json = repo.exportMemoriesJson()
        assertTrue(json.contains("Prefer concise bullet points"))
    }

    @Test
    fun `task repository recovers running tasks after process restart`() = runTest {
        val repo = TaskRepository(db.lilyTaskDao())
        val task = repo.createTask(
            title = "Long Goal",
            goal = "Research workflow",
            autonomyLevel = AutonomyLevel.SUPERVISED,
            initialState = TaskState.RUNNING
        )
        val recoveredCount = repo.recoverInterruptedTasksOnStartup()
        assertEquals(1, recoveredCount)
        val reloaded = repo.getTask(task.id)
        assertEquals(TaskState.PAUSED.name, reloaded?.state)
    }
}
