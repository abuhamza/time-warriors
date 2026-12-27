package com.timewgui.viewmodel

import com.timewgui.domain.RecurrenceEngine
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.repository.TaskRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.io.File
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TaskViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var stubCli: StubTimewCli
    private lateinit var tempDir: File
    private lateinit var taskRepository: TaskRepository

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        stubCli = StubTimewCli()
        tempDir = File(System.getProperty("java.io.tmpdir"), "timewgui-test-${System.nanoTime()}")
        tempDir.mkdirs()
        taskRepository = object : TaskRepository() {
            private var stored: List<Task> = emptyList()
            override fun load(): List<Task> = stored
            override fun save(tasks: List<Task>): Result<Unit> {
                stored = tasks
                return Result.success(Unit)
            }
        }
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        tempDir.deleteRecursively()
    }

    @Test
    fun `createTask adds task with TODO status and generated tag`() = runTest(testDispatcher) {
        val vm = TaskViewModel(taskRepository, stubCli, testDispatcher)
        advanceUntilIdle()

        vm.createTask("Fix Login Bug", listOf("frontend"))
        advanceUntilIdle()

        assertEquals(1, vm.tasks.size)
        val task = vm.tasks.first()
        assertEquals("Fix Login Bug", task.title)
        assertEquals(TaskStatus.TODO, task.status)
        assertEquals("task:fix-login-bug", task.tag)
        assertEquals(listOf("frontend"), task.contextTags)
        assertNull(task.completedAt)
    }

    @Test
    fun `updateStatus to DONE sets completedAt`() = runTest(testDispatcher) {
        val vm = TaskViewModel(taskRepository, stubCli, testDispatcher)
        advanceUntilIdle()

        vm.createTask("My Task", emptyList())
        advanceUntilIdle()
        val taskId = vm.tasks.first().id

        vm.updateStatus(taskId, TaskStatus.DONE)
        advanceUntilIdle()

        val updated = vm.tasks.first()
        assertEquals(TaskStatus.DONE, updated.status)
        assertNotNull(updated.completedAt, "completedAt should be set when DONE")
    }

    @Test
    fun `updateStatus to IN_PROGRESS clears completedAt`() = runTest(testDispatcher) {
        val vm = TaskViewModel(taskRepository, stubCli, testDispatcher)
        advanceUntilIdle()

        vm.createTask("My Task", emptyList())
        advanceUntilIdle()
        val taskId = vm.tasks.first().id

        vm.updateStatus(taskId, TaskStatus.DONE)
        advanceUntilIdle()
        assertNotNull(vm.tasks.first().completedAt)

        vm.updateStatus(taskId, TaskStatus.IN_PROGRESS)
        advanceUntilIdle()

        val updated = vm.tasks.first()
        assertEquals(TaskStatus.IN_PROGRESS, updated.status)
        assertNull(updated.completedAt, "completedAt should be cleared for IN_PROGRESS")
    }

    @Test
    fun `deleteTask removes task from list`() = runTest(testDispatcher) {
        val vm = TaskViewModel(taskRepository, stubCli, testDispatcher)
        advanceUntilIdle()

        vm.createTask("Task 1", emptyList())
        vm.createTask("Task 2", emptyList())
        advanceUntilIdle()
        assertEquals(2, vm.tasks.size)

        val taskToDelete = vm.tasks.first().id
        vm.deleteTask(taskToDelete)
        advanceUntilIdle()

        assertEquals(1, vm.tasks.size)
        assertTrue(vm.tasks.none { it.id == taskToDelete })
    }

    @Test
    fun `reopening a task clears completedAt`() = runTest(testDispatcher) {
        val vm = TaskViewModel(taskRepository, stubCli, testDispatcher)
        vm.createTask("My Task", emptyList())
        val taskId = vm.tasks.first().id

        vm.updateStatus(taskId, TaskStatus.DONE)
        vm.updateStatus(taskId, TaskStatus.TODO)

        assertNull(vm.tasks.first().completedAt)
    }

    @Test
    fun `tasks with the same title get different tags`() = runTest(testDispatcher) {
        val vm = TaskViewModel(taskRepository, stubCli, testDispatcher)
        repeat(3) { vm.createTask("Fix bug", emptyList()) }

        assertEquals(listOf("task:fix-bug", "task:fix-bug-2", "task:fix-bug-3"), vm.tasks.map { it.tag })
    }

    @Test
    fun `a repeating task creates its task for today once, even if that is deleted`() = runTest(testDispatcher) {
        val vm = TaskViewModel(taskRepository, stubCli, testDispatcher)
        vm.createTask("Standup", listOf("team"), rule = RecurrenceRule(RecurrenceFrequency.DAILY))
        val instance = vm.tasks.single { it.recurrenceTemplateId != null }
        assertEquals("task:standup", instance.tag)

        vm.deleteTask(instance.id)
        vm.generateInstancesForToday()
        assertEquals(1, vm.tasks.size)
        assertEquals(1, TaskViewModel(taskRepository, stubCli, testDispatcher).tasks.size)
    }

    @Test
    fun `the running task is the open one of the latest day`() = runTest(testDispatcher) {
        val rule = RecurrenceRule(RecurrenceFrequency.DAILY)
        val template = Task("t", "Standup", "task:standup", createdAt = 0, recurrenceRule = rule)
        val yesterday = RecurrenceEngine.generateInstance(template, LocalDate.now().minusDays(1))
        val today = RecurrenceEngine.generateInstance(template, LocalDate.now())
        taskRepository.save(listOf(template, yesterday, today))
        val vm = TaskViewModel(taskRepository, stubCli, testDispatcher)

        assertEquals(today.id, vm.runningTask(listOf("team", "task:standup"))?.id)
        vm.updateStatus(today.id, TaskStatus.DONE)
        assertEquals(yesterday.id, vm.runningTask(listOf("task:standup"))?.id)
        assertNull(vm.runningTask(listOf("team")))
    }

    @Test
    fun `a task that can't be stored isn't shown as if it were`() = runTest(testDispatcher) {
        var fails = false
        val repository = object : TaskRepository() {
            override fun load(): List<Task> = emptyList()
            override fun save(tasks: List<Task>): Result<Unit> =
                if (fails) Result.failure(java.io.IOException("disk full")) else Result.success(Unit)
        }
        val errors = mutableListOf<String>()
        val vm = TaskViewModel(repository, stubCli, testDispatcher) { errors += it }
        vm.createTask("Stored", emptyList())
        fails = true

        assertEquals("disk full", vm.createTask("Lost", emptyList()).exceptionOrNull()?.message)
        val task = vm.tasks.single()
        assertEquals("disk full", vm.updateTask(task.copy(title = "Other")).exceptionOrNull()?.message)
        assertEquals(emptyList(), errors) // the dialog shows these
        vm.updateStatus(task.id, TaskStatus.DONE)
        vm.deleteTask(task.id)

        assertEquals(listOf("disk full", "disk full"), errors)
        assertEquals(listOf("Stored" to TaskStatus.TODO), vm.tasks.map { it.title to it.status })
    }

    @Test
    fun `times that can't be loaded are told once`() = runTest(testDispatcher) {
        val errors = mutableListOf<String>()
        stubCli.exportResult = Result.failure(Exception("broken"))
        val vm = TaskViewModel(taskRepository, stubCli, testDispatcher) { errors += it }
        repeat(2) { vm.refreshTimeAggregation(); advanceUntilIdle() }
        assertEquals(listOf("broken") to true, errors to vm.timesFailed)

        stubCli.exportResult = Result.success(emptyList())
        vm.refreshTimeAggregation()
        advanceUntilIdle()
        assertEquals(false, vm.timesFailed)
    }
}
