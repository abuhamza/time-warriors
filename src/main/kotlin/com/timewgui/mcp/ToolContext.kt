package com.timewgui.mcp

import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.Task
import com.timewgui.domain.repository.TaskRepository
import com.timewgui.domain.settings.StoredSettings
import com.timewgui.domain.withTasksForToday
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toLocalDateTime

/** What the tools work with. */
class ToolContext(
    val timew: TimewCli,
    val tasks: TaskRepository,
    val settings: StoredSettings,
    val clock: Clock,
    val zone: () -> TimeZone,
    val database: TimewDatabase
) {
    internal val changes = RunningChanges()
}

/** When a tool was called. Taken once, so that everything in its answer fits together. */
internal class CallTime(context: ToolContext) {
    val now: Instant = context.clock.now()
    val tz: TimeZone = context.zone()
    val today: LocalDate = now.toLocalDateTime(tz).date
}

internal suspend fun ToolContext.allEntries(): List<Interval> {
    database.requireExisting()
    return timew.exportIntervals().orToolError()
}

internal fun List<Interval>.running(): Interval? = find { it.isActive }

internal suspend fun ToolContext.readTasks(): Result<List<Task>> = withContext(Dispatchers.IO) { tasks.read() }

/** Stores the tasks that repeating ones still have to create for [today], since the app may be closed. */
internal suspend fun ToolContext.tasksWithToday(today: LocalDate): List<Task> {
    val stored = readTasks().orToolError()
    val day = today.toJavaLocalDate()
    return if (stored.withTasksForToday(day) == stored) stored
    else tasks.change { it.withTasksForToday(day) }.orToolError()
}

/** Where `timew` keeps its data. Only looks: `timew` itself would ask whether to create it, and wait for an answer. */
class TimewDatabase(private val env: Map<String, String>, private val home: File) {

    /** The same choice as that of `timew`. */
    private val folder: File
        get() {
            env["TIMEWARRIORDB"]?.let { return File(it) }
            val old = File(home, ".timewarrior")
            if (old.exists()) return old
            return File(env["XDG_DATA_HOME"]?.let { File(it) } ?: File(home, ".local/share"), "timewarrior")
        }

    val label: String get() = folder.path

    val exists: Boolean get() = folder.exists()

    /** For every tool that runs `timew`. */
    fun requireExisting() {
        if (exists) return
        val orCorrect = if ("TIMEWARRIORDB" in env) ", or correct TIMEWARRIORDB in the setup of this server" else ""
        throw ToolError("Timewarrior has no data in $label. Open TimewGUI once$orCorrect.")
    }
}

/** Lets changes that have started come to their end, whatever happens to the AI app that asked for them. */
internal class RunningChanges {
    private data class State(val running: Int = 0, val ending: Boolean = false)

    private val state = MutableStateFlow(State())

    suspend fun <T> runToEnd(change: suspend () -> T): T {
        currentCoroutineContext().ensureActive()
        val before = state.getAndUpdate { if (it.ending) it else it.copy(running = it.running + 1) }
        if (before.ending) throw CancellationException("The server is about to end")
        try {
            return withContext(NonCancellable) { change() }
        } finally {
            state.update { it.copy(running = it.running - 1) }
        }
    }

    /** Lets no other change start, and waits for those that have. */
    suspend fun awaitEnd() {
        state.update { it.copy(ending = true) }
        state.first { it.running == 0 }
    }

    /** Like [awaitEnd], but blocks the thread and gives up after [limit]. False if changes are still running then. */
    fun awaitEndFor(limit: Duration): Boolean = runBlocking { withTimeoutOrNull(limit) { awaitEnd() } != null }

    /**
     * Also lets them finish when the system tells the process to end, which AI apps may do soon after closing stdin.
     * After [awaitEnd] this takes no time.
     */
    fun finishBeforeShutdown() = Runtime.getRuntime().addShutdownHook(Thread { awaitEndFor(10.seconds) })
}
