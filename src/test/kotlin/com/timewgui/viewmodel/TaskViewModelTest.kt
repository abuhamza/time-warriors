package com.timewgui.viewmodel

import com.timewgui.domain.RecurrenceEngine
import com.timewgui.domain.TaskEdit
import com.timewgui.domain.cli.ScriptedTimew
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.repository.TaskRepository
import com.timewgui.domain.system.configFile
import com.timewgui.domain.withTasksForToday
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toKotlinLocalDate
import org.junit.jupiter.api.io.TempDir

@OptIn(ExperimentalCoroutinesApi::class)
class TaskViewModelTest {

    /** Stores in the real file, but holds the test's clock meanwhile, so that nothing depends on how long that takes. */
    private open class TestRepository : TaskRepository() {
        var failing = false
        var reads = 0
        /** What another program does right after a change of the app. */
        var afterChange: () -> Unit = {}

        override fun read(): Result<List<Task>> = super.read().also { reads++ }

        override suspend fun change(transform: (List<Task>) -> List<Task>): Result<List<Task>> {
            if (failing) return Result.failure(IOException("disk full"))
            return runBlocking { super.change(transform) }.also { afterChange() }
        }
    }

    /** Changes nothing until it is [free], like while another program holds the lock. */
    private class SlowRepository : TestRepository() {
        val free = CompletableDeferred<Unit>()

        override suspend fun change(transform: (List<Task>) -> List<Task>): Result<List<Task>> {
            free.await()
            return super.change(transform)
        }
    }

    @TempDir
    lateinit var home: File
    private lateinit var realHome: String

    private val testDispatcher = StandardTestDispatcher()
    private val stubCli = StubTimewCli()
    private val repository = TestRepository()
    private val errors = mutableListOf<String>()
    private val loadErrors = mutableListOf<String>()
    private val cancelAll = mutableListOf<() -> Unit>()

    @BeforeTest
    fun setUp() {
        realHome = System.getProperty("user.home")
        System.setProperty("user.home", home.path)
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        System.setProperty("user.home", realHome)
    }

    /** View models look at the file until they are cancelled, and `runTest` only ends when nothing is left to do. */
    private fun test(body: suspend TestScope.() -> Unit) = runTest(testDispatcher) {
        try {
            body()
        } finally {
            cancelAll.forEach { it() }
        }
    }

    private fun viewModel(repository: TaskRepository = this.repository, timewCli: TimewCli = stubCli) =
        TaskViewModel(repository, timewCli, testDispatcher, testDispatcher, onLoadError = { loadErrors += it.english }) { errors += it.english }
            .also { cancelAll += it::cancel }

    private fun otherProgram(change: (List<Task>) -> List<Task>) {
        runBlocking { TaskRepository().change(change).getOrThrow() }
    }

    private fun stored() = TaskRepository().read().getOrThrow()

    /** For what a real process has to answer first. */
    private fun TestScope.awaitUntil(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 10.seconds.inWholeNanoseconds
        while (!condition() && System.nanoTime() < deadline) {
            Thread.sleep(10)
            runCurrent()
        }
    }

    private fun TestScope.nextPoll() {
        advanceTimeBy(10.seconds)
        runCurrent()
    }

    private val today = LocalDate.now().toKotlinLocalDate()

    private fun task(id: String) = Task(id, "Title $id", "task:$id", createdAt = 0)

    private fun timer(vararg tags: String) = Interval(1, Clock.System.now(), null, tags.toList())

    @Test
    fun `createTask adds task with TODO status and generated tag`() = test {
        val vm = viewModel()
        vm.createTask("Fix Login Bug", listOf("frontend"))

        val task = vm.tasks.single()
        assertEquals("Fix Login Bug", task.title)
        assertEquals(TaskStatus.TODO, task.status)
        assertEquals("task:fix-login-bug", task.tag)
        assertEquals(listOf("frontend"), task.contextTags)
        assertNull(task.completedAt)
        assertEquals(vm.tasks, stored())
    }

    @Test
    fun `updateStatus sets and clears completedAt`() = test {
        otherProgram { listOf(task("1")) }
        val vm = viewModel()

        vm.updateStatus("1", TaskStatus.DONE)
        runCurrent()
        assertEquals(TaskStatus.DONE, vm.tasks.single().status)
        assertNotNull(vm.tasks.single().completedAt, "completedAt should be set when DONE")

        vm.updateStatus("1", TaskStatus.IN_PROGRESS)
        runCurrent()
        assertEquals(TaskStatus.IN_PROGRESS, vm.tasks.single().status)
        assertNull(vm.tasks.single().completedAt, "completedAt should be cleared for IN_PROGRESS")
    }

    @Test
    fun `actions take effect in the order in which they were made`() = test {
        otherProgram { listOf(task("1"), task("2")) }
        val vm = viewModel()

        vm.updateStatus("1", TaskStatus.DONE)
        vm.updateStatus("1", TaskStatus.TODO)
        vm.updateStatus("2", TaskStatus.DONE)
        vm.deleteTask("2")
        runCurrent()

        assertEquals(listOf(task("1")), vm.tasks)
        assertEquals(emptyList(), errors)
    }

    @Test
    fun `a repeating task creates its task for today once, even if that is deleted`() = test {
        val vm = viewModel()
        vm.createTask("Standup", listOf("team"), rule = RecurrenceRule(RecurrenceFrequency.DAILY))
        val instance = vm.tasks.single { it.recurrenceTemplateId != null }
        assertEquals("task:standup", instance.tag)

        vm.deleteTask(instance.id)
        vm.generateInstancesForToday()
        runCurrent()
        assertEquals(1, vm.tasks.size)
        val restarted = viewModel()
        runCurrent()
        assertEquals(1, restarted.tasks.size)
    }

    @Test
    fun `a repeating task creates its task for today when the app starts`() = test {
        val template = task("t").copy(recurrenceRule = RecurrenceRule(RecurrenceFrequency.DAILY))
        otherProgram { listOf(template) }
        val vm = viewModel()
        runCurrent()

        assertEquals(RecurrenceEngine.startOfDay(LocalDate.now()), vm.tasks.single { it.recurrenceTemplateId == "t" }.scheduledDate)
        assertEquals(vm.tasks, stored())
    }

    @Test
    fun `a task that can't be stored isn't shown as if it were`() = test {
        val vm = viewModel()
        vm.createTask("Stored", emptyList())
        repository.failing = true

        assertEquals("disk full", vm.createTask("Lost", emptyList()).exceptionOrNull()?.message)
        val task = vm.tasks.single()
        assertEquals("disk full", vm.updateTask(task, TaskEdit(title = "Other")).exceptionOrNull()?.message)
        assertEquals(emptyList(), errors) // the dialog shows these
        vm.updateStatus(task.id, TaskStatus.DONE)
        vm.deleteTask(task.id)
        runCurrent()

        assertEquals(listOf("disk full", "disk full"), errors)
        assertEquals(listOf("Stored" to TaskStatus.TODO), vm.tasks.map { it.title to it.status })
    }

    @Test
    fun `a task added by another program shows up`() = test {
        val vm = viewModel()
        otherProgram { it + task("1") }
        runCurrent()
        assertEquals(emptyList(), vm.tasks)

        nextPoll()
        assertEquals(listOf(task("1")), vm.tasks)
        repeat(3) { nextPoll() }
        assertEquals(1, repository.reads, "read only when the file changed")
    }

    @Test
    fun `a change of the app keeps what another program added and shows it at once`() = test {
        val vm = viewModel()
        otherProgram { it + task("1") }
        vm.createTask("Own", emptyList())

        assertEquals(listOf("Title 1", "Own"), vm.tasks.map { it.title })
        assertEquals(vm.tasks, stored())
        nextPoll()
        assertEquals(0, repository.reads, "the app's own change needs no reading")
    }

    @Test
    fun `a change right after one of the app is noticed`() = test {
        val vm = viewModel()
        repository.afterChange = { otherProgram { it + task("1") } }
        vm.createTask("Own", emptyList())
        assertEquals(listOf("Own"), vm.tasks.map { it.title })

        nextPoll()
        assertEquals(listOf("Own", "Title 1"), vm.tasks.map { it.title })
    }

    @Test
    fun `a list read before a change of the app doesn't replace the newer one`() = test {
        lateinit var vm: TaskViewModel
        val slow = object : TestRepository() {
            override fun read(): Result<List<Task>> {
                val before = super.read()
                if (reads == 1) backgroundScope.launch { vm.createTask("Own", emptyList()) }.also { runCurrent() }
                return before
            }
        }
        vm = viewModel(slow)
        otherProgram { it + task("1") }
        nextPoll()
        assertEquals(listOf("Title 1", "Own"), vm.tasks.map { it.title })
    }

    @Test
    fun `saving a dialog keeps what changed meanwhile`() = test {
        otherProgram { listOf(task("1")) }
        val vm = viewModel()
        val opened = vm.tasks.single()
        otherProgram { tasks -> tasks.map { it.copy(status = TaskStatus.DONE, completedAt = 7) } }

        vm.updateTask(opened, TaskEdit(title = "New")).getOrThrow()

        assertEquals(listOf(task("1").copy(title = "New", status = TaskStatus.DONE, completedAt = 7)), vm.tasks)
        assertEquals(vm.tasks, stored())
    }

    @Test
    fun `saving a task that was deleted meanwhile fails in the dialog`() = test {
        otherProgram { listOf(task("1")) }
        val vm = viewModel()
        otherProgram { emptyList() }

        val failure = vm.updateTask(vm.tasks.single(), TaskEdit(title = "New")).exceptionOrNull()
        assertEquals("This task was deleted in the meantime.", failure?.message)
        assertEquals(emptyList(), errors)
    }

    @Test
    fun `closing a dialog while it saves loses neither the change nor its error`() = test {
        val slow = SlowRepository()
        otherProgram { listOf(task("1")) }
        val vm = viewModel(slow)
        val dialogs = listOf(
            launch { vm.createTask("Own", emptyList()) },
            launch { vm.updateTask(task("gone"), TaskEdit(title = "New")) }
        )
        runCurrent()
        dialogs.forEach { it.cancel() }
        slow.free.complete(Unit)
        runCurrent()

        assertEquals(listOf("Title 1", "Own"), vm.tasks.map { it.title })
        assertEquals(listOf("This task was deleted in the meantime."), errors)
    }

    @Test
    fun `finishing waits until a pending change is stored`() = test {
        val slow = SlowRepository()
        otherProgram { listOf(task("1")) }
        val vm = viewModel(slow)
        vm.updateStatus("1", TaskStatus.DONE)
        val finishing = launch { vm.finishChanges() }
        advanceTimeBy(5.seconds)
        assertTrue(finishing.isActive, "the change is still pending")

        slow.free.complete(Unit)
        runCurrent()
        assertTrue(finishing.isCompleted)
        assertEquals(TaskStatus.DONE, stored().single().status)
    }

    @Test
    fun `finishing waits for all changes in their order, also for that of a closed dialog`() = test {
        val slow = SlowRepository()
        otherProgram { listOf(task("1"), task("2")) }
        val vm = viewModel(slow)
        vm.updateStatus("1", TaskStatus.DONE)
        val dialog = launch { vm.updateTask(task("2"), TaskEdit(title = "Renamed")) }
        runCurrent()
        dialog.cancel()
        vm.updateStatus("1", TaskStatus.TODO)
        launch { slow.free.complete(Unit) }

        vm.finishChanges()
        assertEquals(listOf(task("1"), task("2").copy(title = "Renamed")), stored())
    }

    @Test
    fun `finishing takes no time when nothing is pending`() = test {
        val vm = viewModel()
        vm.createTask("Stored", emptyList())
        val before = testScheduler.currentTime
        vm.finishChanges()
        assertEquals(before, testScheduler.currentTime)
    }

    @Test
    fun `finishing gives up on a change that hangs`() = test {
        val vm = viewModel(SlowRepository())
        vm.deleteTask("1")
        val before = testScheduler.currentTime
        vm.finishChanges()
        assertEquals(7.seconds.inWholeMilliseconds, testScheduler.currentTime - before)
    }

    @Test
    fun `an unreadable file keeps the list`() = test {
        otherProgram { listOf(task("1")) }
        val vm = viewModel()
        configFile("tasks.json").writeText("[{ broken")
        repeat(3) { nextPoll() }

        assertEquals(listOf(task("1")), vm.tasks)
        assertEquals(1, loadErrors.size, "told once: $loadErrors")
        vm.updateStatus("1", TaskStatus.DONE)
        runCurrent()
        assertTrue(errors.single().startsWith("Your tasks can't be changed"), errors.single())
    }

    @Test
    fun `tasks that couldn't be read at the start appear once they can`() = test {
        var fails = true
        val unlucky = object : TaskRepository() {
            override fun readText(file: File) = if (fails) throw IOException("Input/output error") else super.readText(file)
        }
        otherProgram { listOf(task("1")) }
        val vm = viewModel(unlucky)
        nextPoll()
        assertEquals(emptyList(), vm.tasks)
        assertEquals(listOf("Your tasks could not be read. The file was kept as ${vm.unreadableFile}"), loadErrors)

        // The file itself doesn't change
        fails = false
        nextPoll()
        assertEquals(listOf(task("1")), vm.tasks)
    }

    @Test
    fun `a task that is done while its timer starts stays done`() = test {
        val started = File(home, "started")
        val timew = ScriptedTimew(home, "[ \"$1\" = start ] && while [ ! -e '$started' ]; do sleep 0.01; done; exit 0")
        // Of several, the first one counts as running until another was started here
        otherProgram { listOf(task("0").copy(status = TaskStatus.IN_PROGRESS), task("1"), task("2")) }
        val vm = viewModel(timewCli = timew.cli())
        val timer = TimerViewModel(stubCli).also { cancelAll += it::cancel }

        fun start(id: String) {
            started.delete()
            vm.startTimerForTask(task(id), timer)
            runCurrent()
        }
        fun awaitStatus(id: String, status: TaskStatus) {
            started.createNewFile()
            awaitUntil { vm.runningTask(timer("task:0", "task:1", "task:2"))?.id == id }
            assertEquals(status, vm.tasks.single { it.id == id }.status)
        }

        start("1")
        vm.updateStatus("1", TaskStatus.DONE)
        awaitStatus("1", TaskStatus.DONE)
        start("2")
        awaitStatus("2", TaskStatus.IN_PROGRESS)
        assertEquals(emptyList(), errors)
    }

    @Test
    fun `the day can be planned and tasks put in order`() = test {
        otherProgram { listOf(task("a"), task("b"), task("c")) }
        val vm = viewModel()

        vm.createTask("New", emptyList(), planned = today, due = today)
        vm.plan(setOf("a", "b"), today)
        vm.plan(setOf("a"), null)
        vm.move("c", "a", after = false)
        runCurrent()

        assertEquals(listOf("c", "a", "b"), vm.tasks.take(3).map { it.id })
        assertEquals(listOf(null, null, today, today), vm.tasks.map { it.plannedDate })
        assertEquals(today, vm.tasks.last().dueDate)
        assertEquals(vm.tasks, stored())
        assertEquals(emptyList(), errors)
    }

    @Test
    fun `of the tasks left from earlier the chosen ones are planned and the others no more`() = test {
        val yesterday = today.minus(1, DateTimeUnit.DAY)
        otherProgram { listOf(task("a"), task("b")).map { it.copy(plannedDate = yesterday) } }
        val vm = viewModel()

        vm.chooseLeft(chosen = setOf("b"), others = setOf("a"), today)
        runCurrent()

        assertEquals(listOf(null, today), stored().map { it.plannedDate })
    }

    @Test
    fun `a task that another program planned anew is not left from earlier any more`() = test {
        val yesterday = today.minus(1, DateTimeUnit.DAY)
        val friday = today.plus(2, DateTimeUnit.DAY)
        otherProgram { listOf(task("a"), task("b")).map { it.copy(plannedDate = yesterday) } }
        val vm = viewModel()
        otherProgram { tasks -> tasks.map { it.copy(plannedDate = friday) } }

        vm.chooseLeft(chosen = setOf("b"), others = setOf("a"), today)
        runCurrent()

        assertEquals(listOf(friday, friday), stored().map { it.plannedDate })
    }

    @Test
    fun `a plan that can't be stored is told and not shown`() = test {
        otherProgram { listOf(task("a")) }
        val vm = viewModel()
        repository.failing = true

        vm.plan(setOf("a"), today)
        runCurrent()

        assertEquals(listOf("disk full"), errors)
        assertNull(vm.tasks.single().plannedDate)
    }

    @Test
    fun `a task whose timer was started elsewhere joins today`() = test {
        otherProgram { listOf(task("a"), task("done").copy(status = TaskStatus.DONE, completedAt = 5)) }
        val vm = viewModel()

        vm.noticeRunning(timer("task:a"), today)
        runCurrent()
        assertEquals(TaskStatus.IN_PROGRESS to today, stored().first().run { status to plannedDate })

        val stamp = repository.stamp()
        for (timer in listOf(timer("task:a"), timer("task:done"), timer("other"), timer(), null)) vm.noticeRunning(timer, today)
        runCurrent()
        assertEquals(stamp, repository.stamp())
        assertEquals(TaskStatus.DONE, stored().last().status)
    }

    @Test
    fun `a running task joins today once the file has it`() = test {
        val vm = viewModel()
        vm.noticeRunning(timer("task:a"), today)
        otherProgram { listOf(task("a")) }

        nextPoll()
        assertEquals(TaskStatus.IN_PROGRESS to today, stored().single().run { status to plannedDate })

        // Only once: what the user does with it while it runs stays
        vm.plan(setOf("a"), null)
        runCurrent()
        otherProgram { it + task("b") }
        nextPoll()
        assertEquals(listOf(null, null), stored().map { it.plannedDate })
    }

    @Test
    fun `the day of a repeating task that was started before is forgotten when its timer ends`() = test {
        fun standup(id: String, daysAgo: Int) = task(id).copy(
            tag = "task:standup", recurrenceTemplateId = "standup",
            scheduledDate = RecurrenceEngine.startOfDay(LocalDate.now().minusDays(daysAgo.toLong()))
        )
        otherProgram { listOf(standup("yesterday", 1), standup("today", 0)) }
        val vm = viewModel(timewCli = ScriptedTimew(home, "exit 0").cli())
        val timer = timer("task:standup")
        vm.startTimerForTask(vm.tasks.first(), TimerViewModel(stubCli).also { cancelAll += it::cancel })
        awaitUntil { vm.tasks.first().status == TaskStatus.IN_PROGRESS }
        vm.noticeRunning(timer, today)
        assertEquals("yesterday", vm.runningTask(timer)?.id)
        vm.updateStatus("yesterday", TaskStatus.DONE)
        runCurrent()

        vm.noticeRunning(null, today)
        vm.noticeRunning(timer, today)
        runCurrent()

        assertEquals("today", vm.runningTask(timer)?.id)
        assertEquals(TaskStatus.IN_PROGRESS to today, stored().last().run { status to plannedDate })
    }

    @Test
    fun `a timer that ran overnight while the app was closed stays with its day of a repeating task`() = test {
        val yesterday = LocalDate.now().minusDays(1)
        val template = task("standup").copy(recurrenceRule = RecurrenceRule(RecurrenceFrequency.DAILY))
        otherProgram {
            listOf(template).withTasksForToday(yesterday).map {
                if (it.recurrenceRule != null) it
                else it.copy(status = TaskStatus.IN_PROGRESS, plannedDate = yesterday.toKotlinLocalDate())
            }
        }
        val vm = viewModel()
        runCurrent()
        val start = yesterday.toKotlinLocalDate().atTime(22, 0).toInstant(TimeZone.currentSystemDefault())

        vm.noticeRunning(Interval(1, start, null, listOf("task:standup")), today)
        runCurrent()

        val days = stored().filter { it.recurrenceTemplateId != null }.sortedBy { it.scheduledDate }
        assertEquals(listOf(TaskStatus.IN_PROGRESS to today, TaskStatus.TODO to null), days.map { it.status to it.plannedDate })
    }

    @Test
    fun `times that can't be loaded are told once`() = test {
        stubCli.exportResult = Result.failure(Exception("broken"))
        val vm = viewModel()
        repeat(2) { vm.refreshTimeAggregation(); runCurrent() }
        assertEquals(listOf("broken") to true, loadErrors to vm.timesFailed)

        stubCli.exportResult = Result.success(emptyList())
        vm.refreshTimeAggregation()
        runCurrent()
        assertEquals(false, vm.timesFailed)
    }
}
