package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.RecurrenceEngine
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.repository.TaskRepository
import com.timewgui.domain.timeByTask
import java.io.File
import java.time.LocalDate
import kotlin.time.Clock
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TaskViewModel(
    private val taskRepository: TaskRepository,
    private val timewCli: TimewCli,
    /** Where all entries are added up. */
    private val worker: CoroutineDispatcher = Dispatchers.Default,
    /** For what goes wrong while something is loaded that the user didn't ask for. */
    private val onLoadError: ((String) -> Unit)? = null,
    private val onError: (String) -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var tasks: List<Task> by mutableStateOf(emptyList())
        private set
    /** Tracked time by task id. */
    var timePerTask: Map<String, Duration> by mutableStateOf(emptyMap())
        private set

    /** True when the last load failed, so that [timePerTask] is missing or out of date. */
    var timesFailed: Boolean by mutableStateOf(false)
        private set

    /** Where the stored tasks are, if they can't be read. */
    val unreadableFile: File? get() = taskRepository.unreadableFile

    private val refresher = Refresher(scope, ::loadTimes)
    private var isStarting = false
    private var lastStartedTaskId: String? by mutableStateOf(null)

    init {
        loadTasks()
        generateInstancesForToday()
    }

    private fun loadTasks() {
        tasks = taskRepository.load()
        taskRepository.unreadableFile?.let { (onLoadError ?: onError)("Your tasks could not be read. The file was kept as $it") }
    }

    fun generateInstancesForToday() {
        val today = LocalDate.now()
        val todayStart = RecurrenceEngine.startOfDay(today)
        val templates = tasks.filter { it.recurrenceRule != null }
        var current = tasks
        var changed = false
        for (template in templates) {
            // Also when that instance was deleted since: it must not come back
            if (template.lastGeneratedDate == todayStart) continue
            val existingToday = current.any {
                it.recurrenceTemplateId == template.id && it.scheduledDate == todayStart
            }
            if (existingToday) continue
            val generatedCount = current.count { it.recurrenceTemplateId == template.id }
            if (RecurrenceEngine.shouldGenerateForDate(template, today, generatedCount)) {
                current = current.map { if (it.id == template.id) it.copy(lastGeneratedDate = todayStart) else it } +
                    RecurrenceEngine.generateInstance(template, today)
                changed = true
            }
        }
        if (changed) change(current).onFailure(::report)
    }

    fun deleteTemplate(templateId: String) {
        val todayStart = RecurrenceEngine.startOfDay(LocalDate.now())
        change(
            tasks.filter { task ->
                when {
                    task.id == templateId -> false
                    task.recurrenceTemplateId == templateId ->
                        task.scheduledDate != null && task.scheduledDate < todayStart
                    else -> true
                }
            }
        ).onFailure(::report)
    }

    /** Creates a task, or with a [rule] a repeating one, which creates its task for today right away. The caller tells the user about a failure. */
    fun createTask(title: String, contextTags: List<String>, note: String = "", rule: RecurrenceRule? = null): Result<Unit> {
        val task = Task(
            id = java.util.UUID.randomUUID().toString(),
            title = title,
            tag = unusedTag(title),
            contextTags = contextTags,
            note = note,
            createdAt = System.currentTimeMillis(),
            sortOrder = tasks.size,
            recurrenceRule = rule,
        )
        return change(tasks + task).onSuccess { if (rule != null) generateInstancesForToday() }
    }

    /** Replaces the task with the same id. A changed rule may create a task for today. The caller tells the user about a failure. */
    fun updateTask(task: Task, status: TaskStatus = task.status): Result<Unit> {
        val updated = if (status == task.status) task else task.moved(status)
        return change(tasks.map { if (it.id == task.id) updated else it })
            .onSuccess { if (task.recurrenceRule != null) generateInstancesForToday() }
    }

    fun updateStatus(taskId: String, status: TaskStatus) {
        change(tasks.map { if (it.id == taskId) it.moved(status) else it }).onFailure(::report)
    }

    private fun Task.moved(status: TaskStatus) = when (status) {
        TaskStatus.DONE -> copy(status = status, completedAt = System.currentTimeMillis())
        TaskStatus.TODO, TaskStatus.IN_PROGRESS -> copy(status = status, completedAt = null)
        TaskStatus.ARCHIVED -> copy(status = status)
    }

    fun deleteTask(taskId: String) {
        change(tasks.filter { it.id != taskId }).onFailure(::report)
    }

    fun startTimerForTask(task: Task, timerViewModel: TimerViewModel) {
        if (isStarting) return
        isStarting = true
        scope.launch {
            timewCli.start(tags = (task.contextTags + task.tag).distinct())
                .onSuccess {
                    lastStartedTaskId = task.id
                    if (task.status == TaskStatus.TODO) updateStatus(task.id, TaskStatus.IN_PROGRESS)
                    timerViewModel.refreshActiveState()
                }
                .onFailure { e ->
                    onError(e.message ?: "Failed to start timer for task")
                }
            isStarting = false
        }
    }

    /**
     * The task the running timer belongs to, told by its tag. All days of a repeating task share one tag, so of those
     * it is the one started here, or else the latest that is open.
     */
    fun runningTask(activeTags: List<String>): Task? {
        val candidates = tasks.filter { it.recurrenceRule == null && it.tag in activeTags }
        return candidates.find { it.id == lastStartedTaskId }
            ?: candidates.maxWithOrNull(
                compareBy({ it.status == TaskStatus.IN_PROGRESS }, { it.status == TaskStatus.TODO }, { it.scheduledDate ?: 0L })
            )
    }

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
            .onFailure { e -> if (!timesFailed) (onLoadError ?: onError)(e.message ?: "Failed to load the time of your tasks") }
        timesFailed = result.isFailure
    }

    /** Time is counted by tag, so two tasks with the same title need different ones. */
    private fun unusedTag(title: String): String {
        val tag = taskRepository.generateTag(title)
        val used = tasks.map { it.tag }.toSet()
        return generateSequence(2) { it + 1 }.map { "$tag-$it" }.let { sequenceOf(tag) + it }.first { it !in used }
    }

    /** Shows [changed] only once it is stored, so that the list never promises more than the file has. */
    private fun change(changed: List<Task>): Result<Unit> = taskRepository.save(changed).onSuccess { tasks = changed }

    private fun report(e: Throwable) = onError(e.message ?: "Your tasks can't be saved.")
}
