package com.example.todolist

import java.util.concurrent.TimeUnit
import org.junit.rules.Timeout
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.todolist.data.local.AppDatabase
import com.example.todolist.data.local.TaskEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Compose UI tests for the main screen (MainActivity).
 *
 * MainActivity uses the real app database, so [CleanDatabaseRule] wipes it
 * BEFORE the activity launches and again after each test. This is what makes
 * the "empty state" test reliable no matter what was saved on the device before.
 */
@RunWith(AndroidJUnit4::class)
class MainScreenTest {

    /** Wipes the app's Room database so every test starts from an empty list. */
    private class CleanDatabaseRule : ExternalResource() {
        private fun clear() {
            val context = ApplicationProvider.getApplicationContext<Context>()
            AppDatabase.getDatabase(context).clearAllTables()
        }

        override fun before() = clear()
        override fun after() = clear()
    }

    private val composeRule = createAndroidComposeRule<MainActivity>()

    // The cleaner must run first (outer), then the activity launches (inner).
    @get:Rule
    val rules: RuleChain = RuleChain
        .outerRule(Timeout(60, TimeUnit.SECONDS))
        .around(CleanDatabaseRule())
        .around(composeRule)
    // ---------- constants taken from the app's UI strings ----------

    private val emptyStateText = "No tasks available. Tap + to add one!"

    // ---------- helpers ----------

    /** Room emits on a background thread, so wait until the text shows up. */
    private fun waitForText(text: String, timeoutMs: Long = 5_000) {
        composeRule.waitUntil(timeoutMs) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitUntilGone(text: String, timeoutMs: Long = 5_000) {
        composeRule.waitUntil(timeoutMs) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun openAddDialog() {
        composeRule.onNodeWithContentDescription("Add Task").performClick()
        composeRule.onNodeWithText("Add New Task").assertIsDisplayed()
    }

    /** Opens the dialog, types a title (+ optional description) and presses Add. */
    private fun addTask(title: String, description: String = "") {
        openAddDialog()
        composeRule.onNodeWithText("Task Title *").performTextInput(title)
        if (description.isNotEmpty()) {
            composeRule.onNodeWithText("Description").performTextInput(description)
        }
        composeRule.onNodeWithText("Add").performClick()
        waitForText(title)
    }

    // =====================================================================
    // 1. Empty state
    // =====================================================================

    @Test
    fun emptyState_isShown_whenThereAreNoTasks() {
        composeRule.onNodeWithText(emptyStateText).assertIsDisplayed()
    }

    @Test
    fun emptyState_hidesFilterChips() {
        composeRule.onNodeWithText("Active").assertDoesNotExist()
        composeRule.onNodeWithText("Completed").assertDoesNotExist()
    }

    // =====================================================================
    // 2. FAB opens the dialog
    // =====================================================================

    @Test
    fun fab_opensAddTaskDialog() {
        composeRule.onNodeWithContentDescription("Add Task").performClick()

        composeRule.onNodeWithText("Add New Task").assertIsDisplayed()
        composeRule.onNodeWithText("Task Title *").assertIsDisplayed()
        composeRule.onNodeWithText("Description").assertIsDisplayed()
        composeRule.onNodeWithText("Priority Level").assertIsDisplayed()
        composeRule.onNodeWithText("Add").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test
    fun cancel_closesDialog_andDoesNotAddTask() {
        openAddDialog()
        composeRule.onNodeWithText("Task Title *").performTextInput("Should not be saved")

        composeRule.onNodeWithText("Cancel").performClick()

        composeRule.onNodeWithText("Add New Task").assertDoesNotExist()
        composeRule.onNodeWithText("Should not be saved").assertDoesNotExist()
        composeRule.onNodeWithText(emptyStateText).assertIsDisplayed()
    }

    // =====================================================================
    // 3. Typing + saving a task displays it
    // =====================================================================

    @Test
    fun typingAndSaving_displaysTaskInList() {
        addTask(title = "Buy milk", description = "2 liters of milk")

        composeRule.onNodeWithText("Buy milk").assertIsDisplayed()
        composeRule.onNodeWithText("2 liters of milk").assertIsDisplayed()
        // dialog closed and empty state gone
        composeRule.onNodeWithText("Add New Task").assertDoesNotExist()
        composeRule.onNodeWithText(emptyStateText).assertDoesNotExist()
    }

    @Test
    fun savingTask_withSelectedPriority_showsPriorityBadge() {
        openAddDialog()
        composeRule.onNodeWithText("Task Title *").performTextInput("Finish report")
        composeRule.onNodeWithText("High").performClick()
        composeRule.onNodeWithText("Add").performClick()

        waitForText("Finish report")
        composeRule.onNodeWithText("High").assertIsDisplayed()
    }

    @Test
    fun savingTask_withBlankTitle_showsError_andKeepsDialogOpen() {
        openAddDialog()

        composeRule.onNodeWithText("Add").performClick()

        composeRule.onNodeWithText("Title cannot be empty").assertIsDisplayed()
        composeRule.onNodeWithText("Add New Task").assertIsDisplayed()
    }

    @Test
    fun savingMultipleTasks_displaysAllOfThem() {
        addTask("Task one")
        addTask("Task two")

        composeRule.onNodeWithText("Task one").assertIsDisplayed()
        composeRule.onNodeWithText("Task two").assertIsDisplayed()
    }

    // =====================================================================
    // 4. Edit / complete / delete
    // =====================================================================

    @Test
    fun editingTask_updatesItsTitle() {
        addTask("Buy milk")

        composeRule.onNode(hasContentDescription("Edit Task") and hasClickAction()).performClick()
        composeRule.onNodeWithText("Edit Task").assertIsDisplayed() // dialog title

        composeRule.onNodeWithText("Task Title *").performTextClearance()
        composeRule.onNodeWithText("Task Title *").performTextInput("Buy bread")
        composeRule.onNodeWithText("Save").performClick()

        waitForText("Buy bread")
        composeRule.onNodeWithText("Buy milk").assertDoesNotExist()
    }

    @Test
    fun togglingCheckbox_marksTaskCompleted_andHidesItFromActiveFilter() {
        addTask("Walk the dog")

        composeRule.onNode(isToggleable()).performClick()
        composeRule.waitUntil(5_000) {
            runCatching { composeRule.onNode(isToggleable()).assertIsOn() }.isSuccess
        }

        composeRule.onNodeWithText("Active").performClick()
        composeRule.onNodeWithText("No tasks in this filter.").assertIsDisplayed()
    }

    @Test
    fun deletingTask_removesIt_andShowsEmptyStateAgain() {
        addTask("Temporary task")

        composeRule.onNode(hasContentDescription("Delete Task") and hasClickAction()).performClick()

        waitUntilGone("Temporary task")
        waitForText(emptyStateText)
        composeRule.onNodeWithText(emptyStateText).assertIsDisplayed()
    }

    // =====================================================================
    // 5. Persistence (UI <-> Room)
    // =====================================================================

    @Test
    fun taskInsertedIntoDatabase_appearsInUi() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        runBlocking(Dispatchers.IO) {
            AppDatabase.getDatabase(context).taskDao().insertTask(
                TaskEntity(
                    title = "From database",
                    description = "inserted directly through the DAO",
                    priority = "Low",
                    dueDate = "2027-01-01"
                )
            )
        }

        waitForText("From database")
        composeRule.onNodeWithText("From database").assertIsDisplayed()
        composeRule.onNodeWithText(emptyStateText).assertDoesNotExist()
    }

    @Test
    fun savedTask_survivesActivityRecreation() {
        addTask("Persistent task")

        composeRule.activityRule.scenario.recreate()

        waitForText("Persistent task")
        composeRule.onNodeWithText("Persistent task").assertIsDisplayed()
    }
}
