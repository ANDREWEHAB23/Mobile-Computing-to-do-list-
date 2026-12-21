package com.example.todolist
import android.app.Application
import com.example.todolist.data.repository.TaskRepository
import com.example.todolist.model.Task
import com.example.todolist.viewmodel.TaskViewModel
import com.example.todolist.viewmodel.toTaskEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.MockitoAnnotations
import org.mockito.Mockito.verify
class TaskViewModelTest {
    @Mock //a3mely noskha wahmeya mn elApplication
    lateinit var application: Application
    @Mock
    lateinit var repository: TaskRepository
    @InjectMocks //a3mel instance mn TaskViewModel
    lateinit var viewModel: TaskViewModel
    private lateinit var mocks: AutoCloseable//3lshan a'fel elresorces b3d ma akhls elTest
    private lateinit var testDispatcher: TestDispatcher
    private val sampleTask = Task(
        id = 1,
        title = "Study Android",
        description = "Complete testing",
        priority = "High",
        dueDate = "2026-12-25",
        isCompleted = false
    )
    @Before
    fun setUp() {
        testDispatcher = StandardTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        mocks = MockitoAnnotations.openMocks(this)
    }
    @After
    fun tearDown() {
        if (::mocks.isInitialized) {//3lshan at'ked ano et3mlo Initialization asln la'eno kan lateinit
            mocks.close()
        }
        Dispatchers.resetMain()
    }
    @Test
    fun addTask_callsRepositoryInsert() = runTest {
        viewModel.addTask(sampleTask)
        testDispatcher.scheduler.advanceUntilIdle()
        //et'ked an Viewmodel 3aml Call le insert elly fe Repository
        verify(repository).insert(sampleTask.toTaskEntity())
    }
    @Test
    fun updateTask_callsRepositoryUpdate() = runTest {
        viewModel.updateTask(sampleTask)
        testDispatcher.scheduler.advanceUntilIdle()
        verify(repository).update(sampleTask.toTaskEntity())
    }
    @Test
    fun deleteTask_callsRepositoryDelete() = runTest {
        viewModel.deleteTask(sampleTask)
        testDispatcher.scheduler.advanceUntilIdle()
        verify(repository).delete(sampleTask.toTaskEntity())
    }
    @Test
    fun toggleTaskCompletion_changesCompletionStatus() = runTest {
        val completedTask = sampleTask.copy(isCompleted = true)
        viewModel.toggleTaskCompletion(sampleTask)
        testDispatcher.scheduler.advanceUntilIdle()
        verify(repository).update(completedTask.toTaskEntity())
    }
    @Test
    fun tasks_returnsMappedTasks() = runTest {
        val taskEntity = sampleTask.toTaskEntity()
        Mockito.`when`(repository.allTasks).thenReturn(flowOf(listOf(taskEntity)))
        backgroundScope.launch(UnconfinedTestDispatcher(testDispatcher.scheduler)) {
            viewModel.tasks.collect { }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(listOf(sampleTask), viewModel.tasks.value)
    }
}
