package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.RecurrenceEngine
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.timeByTask
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.model.TaskStatus
import com.timewgui.domain.repository.TaskRepository
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration

class TaskViewModel(
    private val taskRepository: TaskRepository,
    private val timewCli: TimewCli,
    private val onError: (String) -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var tasks: List<Task> by mutableStateOf(emptyList())
        private set
    /** Tracked time by task id. */
    var timePerTask: Map<String, Duration> by mutableStateOf(emptyMap())
        private set
    var isLoadingTime: Boolean by mutableStateOf(false)
        private set

    private var lastStartedTaskId: String? by mutableStateOf(null)

    init {
        loadTasks()
        generateInstancesForToday()
    }

    private fun loadTasks() {
        tasks = taskRepository.load()
        taskRepository.unreadableFile?.let { onError("Your tasks could not be read. The file was kept as $it") }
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
        if (changed) {
            tasks = current
            saveTasks()
        }
    }

    fun deleteTemplate(templateId: String) {
        val todayStart = RecurrenceEngine.startOfDay(LocalDate.now())
        tasks = tasks.filter { task ->
            when {
                task.id == templateId -> false
                task.recurrenceTemplateId == templateId ->
                    task.scheduledDate != null && task.scheduledDate < todayStart
                else -> true
            }
        }
        saveTasks()
    }

    /** Creates a task, or with a [rule] a repeating one, which creates its task for today right away. */
    fun createTask(title: String, contextTags: List<String>, note: String = "", rule: RecurrenceRule? = null) {
        tasks = tasks + Task(
            id = java.util.UUID.randomUUID().toString(),
            title = title,
            tag = unusedTag(title),
            contextTags = contextTags,
            note = note,
            createdAt = System.currentTimeMillis(),
            sortOrder = tasks.size,
            recurrenceRule = rule,
        )
        saveTasks()
        if (rule != null) generateInstancesForToday()
    }

    /** Replaces the task with the same id. A changed rule may create a task for today. */
    fun updateTask(task: Task) {
        tasks = tasks.map { if (it.id == task.id) task else it }
        saveTasks()
        if (task.recurrenceRule != null) generateInstancesForToday()
    }

    fun updateStatus(taskId: String, status: TaskStatus) {
        tasks = tasks.map { task ->
            if (task.id == taskId) {
                when (status) {
                    TaskStatus.DONE -> task.copy(
                        status = status,
                        completedAt = System.currentTimeMillis()
                    )
                    TaskStatus.TODO, TaskStatus.IN_PROGRESS -> task.copy(
                        status = status,
                        completedAt = null
                    )
                    TaskStatus.ARCHIVED -> task.copy(status = status)
                }
            } else {
                task
            }
        }
        saveTasks()
    }

    fun deleteTask(taskId: String) {
        tasks = tasks.filter { it.id != taskId }
        saveTasks()
    }

    fun startTimerForTask(task: Task, timerViewModel: TimerViewModel) {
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
        isLoadingTime = true
        scope.launch {
            timewCli.exportIntervals()
                .onSuccess { intervals -> timePerTask = timeByTask(tasks, intervals, Clock.System.now()) }
                .onFailure { e -> onError(e.message ?: "Failed to load time aggregation") }
            isLoadingTime = false
        }
    }

    /** Time is counted by tag, so two tasks with the same title need different ones. */
    private fun unusedTag(title: String): String {
        val tag = taskRepository.generateTag(title)
        val used = tasks.map { it.tag }.toSet()
        return generateSequence(2) { it + 1 }.map { "$tag-$it" }.let { sequenceOf(tag) + it }.first { it !in used }
    }

    private fun saveTasks() {
        taskRepository.save(tasks)
    }
}
