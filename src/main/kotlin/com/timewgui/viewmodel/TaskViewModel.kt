package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.TaskEdit
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.repository.FileStamp
import com.timewgui.domain.repository.TaskRepository
import com.timewgui.domain.runningTask
import com.timewgui.domain.text.ErrorTexts
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.asPhrase
import com.timewgui.domain.text.reasonIn
import com.timewgui.domain.timeByTask
import com.timewgui.domain.timerTags
import com.timewgui.domain.withEdit
import com.timewgui.domain.withMoved
import com.timewgui.domain.withNewTask
import com.timewgui.domain.withLeftChosen
import com.timewgui.domain.withPlanned
import com.timewgui.domain.withStarted
import com.timewgui.domain.withTasksForToday
import com.timewgui.domain.withoutTask
import java.io.File
import java.time.LocalDate
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.toKotlinLocalDate

class TaskViewModel(
    private val taskRepository: TaskRepository,
    private val timewCli: TimewCli,
    /** Where all entries are added up. */
    private val worker: CoroutineDispatcher = Dispatchers.Default,
    /** Where the stored tasks are checked for changes of another program. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** For what goes wrong while something is loaded that the user didn't ask for. */
    private val onLoadError: ((Phrase) -> Unit)? = null,
    private val onError: (Phrase) -> Unit = {}
) {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.Main.immediate)

    /** Parent of all that changes tasks, so that [finishChanges] can wait for it. */
    private val changes = SupervisorJob(job)

    var tasks: List<Task> by mutableStateOf(emptyList())
        private set
    /** Tracked time by task id. */
    var timePerTask: Map<String, Duration> by mutableStateOf(emptyMap())
        private set

    /** True when the last load failed, so that [timePerTask] is missing or out of date. */
    var timesFailed: Boolean by mutableStateOf(false)
        private set

    /** Where the stored tasks are, if they couldn't be read when the app started. */
    val unreadableFile: File? get() = taskRepository.unreadableFile

    private val refresher = Refresher(scope, ::loadTimes)
    private var isStarting = false
    private var lastStartedTaskId: String? by mutableStateOf(null)

    /** For a running timer without a task: another program may have started it for a new one that isn't read yet. */
    private var noticeOnceRead: (() -> Unit)? = null

    /** Of the file that [tasks] were read from. */
    private var shownStamp: FileStamp? = null

    /** True when the file couldn't be read the last time. Then its stamp doesn't tell whether it can be now. */
    private var readFailed = false

    init {
        loadTasks()
        generateInstancesForToday()
        scope.launch {
            // Notices what another program changed
            while (isActive) {
                delay(POLL_INTERVAL)
                readIfChanged()
            }
        }
    }

    private fun loadTasks() {
        // Before reading, so that a change right after it isn't missed
        shownStamp = taskRepository.stamp()
        tasks = taskRepository.load()
        taskRepository.unreadableFile?.let { file ->
            readFailed = true
            (onLoadError ?: onError)(Phrase { it.errors.tasksKeptAs("$file") })
        }
    }

    private suspend fun readIfChanged() {
        val before = shownStamp
        val (stamp, result) = withContext(io) {
            val stamp = taskRepository.stamp()
            if (stamp == before && !readFailed) null else stamp to taskRepository.read()
        } ?: return
        // The app changed the tasks meanwhile, and shows a newer list than this one
        if (shownStamp != before) return
        result
            .onSuccess {
                show(it, stamp)
                noticeOnceRead?.invoke()
                generateInstancesForToday()
            }
            .onFailure { e ->
                // Once is enough when every poll fails
                if (!readFailed) (onLoadError ?: onError)(e.asPhrase { it.errors.tasksNotRead })
                readFailed = true
            }
    }

    private fun show(stored: List<Task>, stamp: FileStamp?) {
        tasks = stored
        shownStamp = stamp
        readFailed = false
    }

    fun generateInstancesForToday() {
        val today = LocalDate.now()
        if (tasks.withTasksForToday(today) != tasks) launchChange { it.withTasksForToday(today) }
    }

    /** Creates a task, or with a [rule] a repeating one, which creates its task for today right away. The caller tells the user about a failure. */
    suspend fun createTask(
        title: String,
        contextTags: List<String>,
        note: String = "",
        rule: RecurrenceRule? = null,
        planned: kotlinx.datetime.LocalDate? = null,
        due: kotlinx.datetime.LocalDate? = null,
    ): Result<Unit> =
        changeOrReport {
            it.withNewTask(title, contextTags, note, TaskStatus.TODO, rule, System.currentTimeMillis(), planned, due)
                .withTasksForToday(LocalDate.now())
        }

    /**
     * Changes the fields that [input] names in the task that the user opened as [before]. A changed rule may create a
     * task for today. The caller tells the user about a failure.
     */
    suspend fun updateTask(before: Task, input: TaskEdit): Result<Unit> =
        changeOrReport { it.withEdit(before.id, input, System.currentTimeMillis()).withTasksForToday(LocalDate.now()) }

    fun updateStatus(taskId: String, status: TaskStatus) =
        launchChange { it.withEdit(taskId, TaskEdit(status = status), System.currentTimeMillis()) }

    /** Plans the open ones of these tasks for [date], or for no day. */
    fun plan(ids: Set<String>, date: kotlinx.datetime.LocalDate?) = launchChange { it.withPlanned(ids, date) }

    /** Of the tasks left from an earlier day, plans the [chosen] ones for [today] and takes the [others] off any list. */
    fun chooseLeft(chosen: Set<String>, others: Set<String>, today: kotlinx.datetime.LocalDate) =
        launchChange { it.withLeftChosen(chosen, others, today) }

    /** Puts a task directly before or [after] another one. */
    fun move(id: String, targetId: String, after: Boolean) = launchChange { it.withMoved(id, targetId, after) }

    /**
     * Lets the task of the running [timer] join [today]'s list, wherever that timer was started. Also call it with none
     * when the timer stops: the next one with the same tag may be for another day of a repeating task.
     */
    fun noticeRunning(timer: Interval?, today: kotlinx.datetime.LocalDate) {
        if (tasks.none { it.id == lastStartedTaskId && it.tag in timer?.tags.orEmpty() }) lastStartedTaskId = null
        val task = runningTask(timer)
        noticeOnceRead = if (task == null && timer != null) ({ noticeRunning(timer, today) }) else null
        if (task == null) return
        val now = System.currentTimeMillis()
        if (tasks.withStarted(task.id, now, today) != tasks) launchChange { it.withStarted(task.id, now, today) }
    }

    /** Deletes a task, and with a repeating one also its task for today. */
    fun deleteTask(taskId: String) = launchChange { it.withoutTask(taskId, LocalDate.now()) }

    fun startTimerForTask(task: Task, timerViewModel: TimerViewModel) {
        if (isStarting) return
        isStarting = true
        scope.launch(changes) {
            timewCli.start(tags = task.timerTags())
                .onSuccess {
                    lastStartedTaskId = task.id
                    launchChange { it.withStarted(task.id, System.currentTimeMillis(), LocalDate.now().toKotlinLocalDate()) }
                    timerViewModel.refreshActiveState()
                }
                .onFailure { e ->
                    onError(e.reasonIn(ErrorTexts::timerNotStarted))
                }
            isStarting = false
        }
    }

    /** The task that the running [timer] belongs to. */
    fun runningTask(timer: Interval?): Task? = timer?.let { runningTask(tasks, it, preferredId = lastStartedTaskId) }

    fun refreshTimeAggregation() {
        refresher.request()
    }

    private suspend fun loadTimes() {
        val result = timewCli.exportIntervals()
        result
            .onSuccess { intervals ->
                val current = tasks
                timePerTask = withContext(worker) { timeByTask(current, intervals, Clock.System.now()) }
            }
            // Once is enough when every refresh fails
            .onFailure { e -> if (!timesFailed) (onLoadError ?: onError)(e.asPhrase { it.errors.taskTimesNotLoaded }) }
        timesFailed = result.isFailure
    }

    fun cancel() = job.cancel()

    /** For the end of the app: returns once all changes asked for so far are through, or when that takes too long. */
    suspend fun finishChanges() {
        withTimeoutOrNull(FINISH_LIMIT) {
            // Again, as starting a timer changes its task only afterwards
            while (true) {
                val pending = changes.children.toList().ifEmpty { break }
                pending.joinAll()
            }
        }
    }

    /** Changes take effect in the order of the calls, as the repository makes them one at a time. */
    private fun launchChange(transform: (List<Task>) -> List<Task>) {
        scope.launch(changes) { change(transform).onFailure(::report) }
    }

    /** Goes on when the caller is gone, such as a closed dialog. Then a failure is reported here. */
    private suspend fun changeOrReport(transform: (List<Task>) -> List<Task>): Result<Unit> {
        val change = scope.async(changes) { change(transform) }
        return try {
            change.await()
        } catch (e: CancellationException) {
            scope.launch { change.await().onFailure(::report) }
            throw e
        }
    }

    /** Shows what is stored then, so that the list never promises more than the file has. */
    private suspend fun change(transform: (List<Task>) -> List<Task>): Result<Unit> =
        taskRepository.change(transform).map { show(it, taskRepository.changedStamp) }

    private fun report(e: Throwable) = onError(e.asPhrase { it.errors.tasksNotSaved })

    private companion object {
        val POLL_INTERVAL = 10.seconds

        /** A little longer than the repository waits for its lock. */
        val FINISH_LIMIT = 7.seconds
    }
}
