package com.example.todolist

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.todolist.data.local.AppDatabase
import com.example.todolist.data.local.TaskDao
import com.example.todolist.data.local.TaskEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented tests for [TaskDao] using an in-memory Room database.
 * The in-memory DB is created fresh for every test and never touches the
 * real "todo_database" file, so tests are isolated and repeatable.
 */
@RunWith(AndroidJUnit4::class)
class TaskDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: TaskDao

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.taskDao()
    }

    @After
    fun closeDb() {
        db.close()
    }

    // ---------- helpers ----------

    private fun newTask(
        title: String,
        description: String = "",
        priority: String = "Medium",
        dueDate: String = "2026-12-31",
        isCompleted: Boolean = false
    ) = TaskEntity(
        title = title,
        description = description,
        priority = priority,
        dueDate = dueDate,
        isCompleted = isCompleted
    )

    private fun getAll(): List<TaskEntity> = runBlocking { dao.getAllTasks().first() }

    // ---------- getAll ----------

    @Test
    fun getAll_onEmptyDatabase_returnsEmptyList() {
        assertTrue(getAll().isEmpty())
    }

    // ---------- insert ----------

    @Test
    fun insert_thenGetAll_returnsInsertedTaskWithAllFields() {
        runBlocking {
            dao.insertTask(
                newTask(
                    title = "Buy milk",
                    description = "2 liters",
                    priority = "High",
                    dueDate = "2027-01-15"
                )
            )
        }

        val tasks = getAll()

        assertEquals(1, tasks.size)
        val saved = tasks.first()
        assertEquals("Buy milk", saved.title)
        assertEquals("2 liters", saved.description)
        assertEquals("High", saved.priority)
        assertEquals("2027-01-15", saved.dueDate)
        assertFalse(saved.isCompleted)
        assertTrue("Room should auto-generate a positive id", saved.id > 0)
    }

    @Test
    fun insert_multipleTasks_generatesDistinctIds() {
        runBlocking {
            dao.insertTask(newTask("A"))
            dao.insertTask(newTask("B"))
            dao.insertTask(newTask("C"))
        }

        val ids = getAll().map { it.id }

        assertEquals(3, ids.size)
        assertEquals(3, ids.toSet().size)
    }

    @Test
    fun getAll_returnsNewestTaskFirst() {
        runBlocking {
            dao.insertTask(newTask("first"))
            dao.insertTask(newTask("second"))
            dao.insertTask(newTask("third"))
        }

        // Query is "ORDER BY id DESC"
        assertEquals(listOf("third", "second", "first"), getAll().map { it.title })
    }

    @Test
    fun insert_withExistingId_replacesTask() {
        runBlocking { dao.insertTask(newTask("Original")) }
        val original = getAll().single()

        runBlocking { dao.insertTask(original.copy(title = "Replaced")) }

        val tasks = getAll()
        assertEquals(1, tasks.size)
        assertEquals("Replaced", tasks.first().title)
        assertEquals(original.id, tasks.first().id)
    }

    // ---------- delete ----------

    @Test
    fun delete_removesTaskFromDatabase() {
        runBlocking { dao.insertTask(newTask("To delete")) }
        val saved = getAll().single()

        runBlocking { dao.deleteTask(saved) }

        assertTrue(getAll().isEmpty())
    }

    @Test
    fun delete_removesOnlyTheGivenTask() {
        runBlocking {
            dao.insertTask(newTask("Keep 1"))
            dao.insertTask(newTask("Remove me"))
            dao.insertTask(newTask("Keep 2"))
        }
        val toRemove = getAll().first { it.title == "Remove me" }

        runBlocking { dao.deleteTask(toRemove) }

        val remaining = getAll().map { it.title }
        assertEquals(2, remaining.size)
        assertTrue(remaining.containsAll(listOf("Keep 1", "Keep 2")))
        assertFalse(remaining.contains("Remove me"))
    }

    @Test
    fun deleteCompleted_removesOnlyCompletedTasks() {
        runBlocking {
            dao.insertTask(newTask("Done 1", isCompleted = true))
            dao.insertTask(newTask("Pending"))
            dao.insertTask(newTask("Done 2", isCompleted = true))
        }

        runBlocking { dao.deleteCompletedTasks() }

        val remaining = getAll()
        assertEquals(1, remaining.size)
        assertEquals("Pending", remaining.first().title)
    }

    // ---------- update ----------

    @Test
    fun update_persistsChangedFields() {
        runBlocking { dao.insertTask(newTask("Draft", priority = "Low")) }
        val saved = getAll().single()

        runBlocking {
            dao.updateTask(saved.copy(title = "Final", priority = "High", isCompleted = true))
        }

        val updated = getAll().single()
        assertEquals(saved.id, updated.id)
        assertEquals("Final", updated.title)
        assertEquals("High", updated.priority)
        assertTrue(updated.isCompleted)
    }

    // ---------- getTaskById ----------

    @Test
    fun getTaskById_returnsMatchingTask() {
        runBlocking { dao.insertTask(newTask("Find me")) }
        val saved = getAll().single()

        val found = runBlocking { dao.getTaskById(saved.id) }

        assertNotNull(found)
        assertEquals("Find me", found!!.title)
    }

    @Test
    fun getTaskById_withUnknownId_returnsNull() {
        assertNull(runBlocking { dao.getTaskById(9999) })
    }

    // ---------- search ----------

    @Test
    fun search_matchesTitleAndDescription() {
        runBlocking {
            dao.insertTask(newTask("Buy milk", description = "from the store"))
            dao.insertTask(newTask("Call mom", description = "ask about milk recipe"))
            dao.insertTask(newTask("Gym", description = "leg day"))
        }

        val results = runBlocking { dao.searchTasks("milk").first() }

        assertEquals(2, results.size)
        assertEquals(setOf("Buy milk", "Call mom"), results.map { it.title }.toSet())
    }

    @Test
    fun search_withNoMatch_returnsEmptyList() {
        runBlocking { dao.insertTask(newTask("Buy milk")) }

        val results = runBlocking { dao.searchTasks("zzz").first() }

        assertTrue(results.isEmpty())
    }

    // ---------- sanity ----------

    @Test
    fun twoSeparateInserts_ofSameContent_areTwoDifferentRows() {
        runBlocking {
            dao.insertTask(newTask("Same"))
            dao.insertTask(newTask("Same"))
        }

        val tasks = getAll()

        assertEquals(2, tasks.size)
        assertNotEquals(tasks[0].id, tasks[1].id)
    }
}
