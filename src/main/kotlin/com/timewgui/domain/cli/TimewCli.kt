package com.timewgui.domain.cli

import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.TimewarriorDateFormat
import com.timewgui.domain.system.LockFileException
import com.timewgui.domain.system.SharedLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.charset.Charset
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * CLI integration service that wraps all `timew` commands.
 * This is the ONLY way the app communicates with Timewarrior.
 *
 * [sharedLock] keeps other programs that use the same one from running commands at the same time.
 */
open class TimewCli(
    private val timewCommand: String = resolveTimewPath(),
    private val workingDirectory: File? = null,
    private val timeout: Duration = 30.seconds,
    private val sharedLock: SharedLock? = null
) {
    companion object {
        private const val NO_INTERVAL = "@999999999"

        /**
         * Ensures Timewarrior config and data directories exist so that
         * `timew` doesn't prompt interactively on first run.
         */
        fun ensureInitialized() {
            val configDir = File(System.getenv("TIMEWARRIORDB")
                ?: "${System.getProperty("user.home")}/.config/timewarrior")
            val dataDir = File(System.getenv("TIMEWARRIORDB")?.let { "$it/data" }
                ?: "${System.getProperty("user.home")}/.local/share/timewarrior/data")
            configDir.mkdirs()
            dataDir.mkdirs()
        }

        fun resolveTimewPath(): String {
            val candidates = listOf(
                "/opt/homebrew/bin/timew",      // macOS ARM Homebrew
                "/usr/local/bin/timew",          // macOS Intel Homebrew / Linux
                "/usr/bin/timew",                // Linux system package
                "/snap/bin/timew",               // Linux snap
            )
            return candidates.firstOrNull { File(it).canExecute() } ?: "timew"
        }

        /**
         * Java encodes arguments in the system's locale, so without a UTF-8 one "café" would arrive as "caf?".
         * In that case a shell rebuilds them from their UTF-8 bytes. Windows passes arguments as UTF-16.
         */
        private fun commandLine(command: List<String>): List<String> {
            val passedIntact = File.separatorChar == '\\' || command.all { arg -> arg.all { it.code < 128 } } ||
                Charset.forName(System.getProperty("sun.jnu.encoding")) == Charsets.UTF_8
            if (passedIntact) return command
            val words = command.joinToString(" ") { arg ->
                val bytes = arg.toByteArray().joinToString("") { "\\0%03o".format(it.toInt() and 0xFF) }
                "\"$(printf %b '$bytes')\""
            }
            return listOf("/bin/sh", "-c", "exec $words")
        }

        fun isAvailable(): Boolean {
            val path = resolveTimewPath()
            if (path != "timew") return true
            // Bare "timew" — check if it's on PATH
            return try {
                val p = ProcessBuilder("timew", "--version")
                    .redirectErrorStream(true)
                    .start()
                p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
                p.exitValue() == 0
            } catch (_: Exception) {
                false
            }
        }
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val executeMutex = Mutex()
    private val lockHeld = LockHeld()

    /**
     * Executes a timew command and captures stdout/stderr.
     * The lock is taken before switching dispatcher so commands run in the order callers issue them.
     */
    private suspend fun execute(vararg args: String): Result<String> = exclusively { run(args) }

    /** Lets no other command run during [block], which may itself run commands. Fails without running it if the lock stays busy. */
    suspend fun <T> exclusively(block: suspend () -> Result<T>): Result<T> =
        if (currentCoroutineContext()[lockHeld] != null) block()
        else executeMutex.withLock { withContext(lockHeld) { withSharedLock(block) } }

    /** Where the lock file can't be used, tracking time still has to work, so [block] then runs without it. */
    private suspend fun <T> withSharedLock(block: suspend () -> Result<T>): Result<T> {
        if (sharedLock == null) return block()
        var started = false
        val result = sharedLock.withLock {
            started = true
            block()
        }
        if (started) return result
        val error = result.exceptionOrNull()
        return if (error is LockFileException) block() else Result.failure(TimewException(error?.message.orEmpty(), cause = error))
    }

    private suspend fun run(args: Array<out String>): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val process = ProcessBuilder(commandLine(listOf(timewCommand) + args))
                    .redirectErrorStream(true)
                    .directory(workingDirectory)
                    .start()

                // Read on another thread: a hung process never closes stdout, so reading here would block forever.
                val stdout = CompletableFuture.supplyAsync(
                    { process.inputStream.bufferedReader().use { it.readText() }.trim() },
                    Dispatchers.IO.asExecutor()
                )
                val output = try {
                    if (!process.waitFor(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)) throw TimeoutException()
                    stdout.get(timeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                } catch (_: TimeoutException) {
                    process.descendants().forEach { it.destroyForcibly() }
                    process.destroyForcibly()
                    return@withContext Result.failure(
                        TimewTimeoutException("timew ${args.first()} timed out after $timeout")
                    )
                }

                val exitCode = process.exitValue()
                if (exitCode == 0) {
                    Result.success(output)
                } else {
                    Result.failure(
                        TimewException(
                            "timew ${args.first()} failed: ${output.ifEmpty { "exit code $exitCode" }}",
                            output
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(
                    TimewException(
                        "Failed to execute timew: ${e.message}",
                        null,
                        e
                    )
                )
            }
        }

    /** Marks a coroutine that already holds [executeMutex], which is not reentrant. Its own key, as every instance has its own mutex. */
    private class LockHeld : CoroutineContext.Element, CoroutineContext.Key<LockHeld> {
        override val key get() = this
    }

    /**
     * Runs [action] with the ID [interval] has now. timew renumbers intervals whenever one is added or removed,
     * so an ID read earlier may belong to another interval. Fails without running [action] if the interval was
     * removed or changed since it was read; a timer that has only been stopped still counts as the same interval.
     * The lock is held throughout, so no other command from TimewGUI can shift the ID in between.
     */
    suspend fun onInterval(interval: Interval, action: suspend (id: Int) -> Result<Unit>): Result<Unit> =
        exclusively {
            exportIntervals().fold(
                onSuccess = { current ->
                    val match = current.find {
                        it.start == interval.start && (interval.isActive || it.end == interval.end) &&
                            it.tags == interval.tags && it.annotation == interval.annotation
                    }
                    if (match != null) action(match.id)
                    else Result.failure(
                        TimewException("This interval was changed or removed in the meantime. Select it again and retry.")
                    )
                },
                onFailure = { Result.failure(it) }
            )
        }

    /**
     * Fails if timew would take one of the [tags] or the [note] for something else than text, with a message that names
     * it. It reads "week" as a date and "@2" as another interval, has no way to escape them, and then drops the text or
     * changes the wrong interval, often without an error. Commands that store texts check that themselves. This is for
     * changes of several steps, to find out before the first one. Changes nothing.
     */
    suspend fun checkTexts(tags: List<String> = emptyList(), note: String = ""): Result<Unit> = exclusively {
        val misread = (tags + listOf(note).filter { it.isNotBlank() }).firstOrNull { isMisread(it) }
        when {
            // timew takes a backslash as the start of an escape: it stores "C:\Users" as "C:Users", without an error
            '\\' in note -> Result.failure(TimewException("Timewarrior can't store a backslash (\\) in a note. Try / instead."))
            misread != null -> Result.failure(
                TimewException("Timewarrior reads \"$misread\" as a date, time or option. Try \"#$misread\" instead.")
            )
            else -> Result.success(Unit)
        }
    }

    /** Runs a command that stores [tags] or a [note], unless [checkTexts] refuses them. */
    private suspend fun executeStoring(tags: List<String>, note: String, vararg args: String): Result<Unit> = exclusively {
        val check = checkTexts(tags, note)
        if (check.isFailure) check else execute(*args).map { }
    }

    /**
     * Asks timew itself, since what it recognizes is a long list. Tagging an interval that can't exist changes
     * nothing: timew complains about the missing interval if [text] is a tag, and about a missing tag if it isn't.
     */
    private suspend fun isMisread(text: String): Boolean =
        execute("tag", NO_INTERVAL, text).fold(
            onSuccess = { true }, // An option such as --help
            onFailure = { "At least one tag must be specified" in (it as? TimewException)?.output.orEmpty() }
        )

    /** The version of timew itself, such as "1.7.1". */
    suspend fun version(): Result<String> = execute("--version")

    suspend fun start(tags: List<String> = emptyList(), startTime: String? = null): Result<Unit> {
        val args = mutableListOf<String>()
        startTime?.let { args.add(it) }
        args.addAll(tags)
        return executeStoring(tags, "", "start", *args.toTypedArray())
    }

    /** Stops the timer now, or as if it had been stopped at [endTime]. */
    suspend fun stop(endTime: String? = null): Result<Unit> =
        execute(*listOfNotNull("stop", endTime).toTypedArray()).map { }

    /** Stops [interval], but never another timer. Succeeds if none runs any more. */
    suspend fun stopIfRunning(interval: Interval): Result<Unit> = exclusively {
        val running = getActiveInterval().getOrElse { return@exclusively Result.failure(it) }
        when (running?.start) {
            null -> Result.success(Unit)
            interval.start -> stop()
            else -> Result.failure(TimewException("Another timer was started in the meantime."))
        }
    }

    suspend fun continueTracking(id: Int? = null): Result<Unit> {
        val args = if (id != null) listOf("@$id") else emptyList()
        return execute("continue", *args.toTypedArray()).map { }
    }

    suspend fun track(startTime: String, endTime: String, tags: List<String>): Result<Unit> {
        val args = mutableListOf(startTime, "-", endTime)
        args.addAll(tags)
        return executeStoring(tags, "", "track", *args.toTypedArray())
    }

    /**
     * Adds an interval without hiding a running timer. Timewarrior can report success without storing anything
     * when the whole interval is excluded, so check the result against the intervals before the change.
     */
    suspend fun addInterval(start: Instant, end: Instant, tags: List<String>): Result<Unit> = exclusively {
        val before = exportIntervals().getOrElse { return@exclusively Result.failure(it) }
        val after = trackKeepingTimer(before, start, end, tags).getOrElse { return@exclusively Result.failure(it) }
        if (after == before) {
            Result.failure(TimewException("The interval wasn't added. This time may be excluded in Timewarrior."))
        } else Result.success(Unit)
    }

    /** Returns the intervals after tracking. Call under [exclusively] with the intervals just read. */
    internal suspend fun trackKeepingTimer(
        before: List<Interval>, start: Instant, end: Instant, tags: List<String>
    ): Result<List<Interval>> {
        val running = before.find { it.isActive }
        if (running != null && running.start >= end && before.hasPartOf(running, start)) {
            // Separate intervals with the same tags and note can look like parts of one timer.
            val config = execute("config").getOrElse { return Result.failure(it) }
            if (config.hasExclusions()) {
                checkTexts(tags).getOrElse { return Result.failure(it) }
                storeAsShown(running).getOrElse { return Result.failure(it) }
            }
        }
        track(TimewarriorDateFormat.format(start), TimewarriorDateFormat.format(end), tags)
            .getOrElse { return Result.failure(it) }
        val after = exportIntervals().getOrElse {
            return Result.failure(
                TimewException(
                    "The interval may have been added, but Timewarrior couldn't confirm it. Check the intervals before trying again.",
                    cause = it
                )
            )
        }

        // While the current time is excluded, timew can show only ended parts of the timer. Re-saving a note
        // then would end it. If tracking exposed the open interval behind the new one, undo just the track.
        if (after.hasHiddenTimer() && !before.hasHiddenTimer()) {
            undo().getOrElse {
                return Result.failure(
                    TimewException(
                        "Timewarrior couldn't undo the change. The interval may have been added and hidden the running timer. " +
                            "Check the intervals before trying again.",
                        cause = it
                    )
                )
            }
            return Result.failure(
                TimewException("The interval wasn't added because it would hide the running timer. Try again once the excluded time is over.")
            )
        }
        return Result.success(after)
    }

    /** Timewarrior only recognizes a running timer on its newest interval. */
    private fun List<Interval>.hasHiddenTimer(): Boolean = any { it.isActive && it.id != 1 }

    private fun String.hasExclusions(): Boolean = lineSequence().any { line ->
        val setting = line.trim()
        setting == "define exclusions:" || setting == "define holidays:" ||
            setting.startsWith("exclusions.") || setting.startsWith("holidays.")
    }

    /** Whether an interval that ended by [time] can belong to the same timer as the [running] one. */
    private fun List<Interval>.hasPartOf(running: Interval, time: Instant): Boolean = any {
        val end = it.end
        end != null && end <= time && it.tags == running.tags && it.annotation == running.annotation
    }

    /**
     * Timewarrior shows a timer across excluded times as several intervals but stores it as one. Adding an interval
     * between them would hide the timer. Re-saving its note makes Timewarrior store the parts as shown.
     */
    private suspend fun storeAsShown(running: Interval): Result<Unit> =
        onInterval(running) { id -> annotate(id, running.annotation.orEmpty()) }

    suspend fun deleteInterval(id: Int): Result<Unit> =
        execute("delete", "@$id").map { }

    suspend fun modifyStart(id: Int, newTime: String): Result<Unit> =
        execute("modify", "start", "@$id", newTime).map { }

    suspend fun modifyEnd(id: Int, newTime: String): Result<Unit> =
        execute("modify", "end", "@$id", newTime).map { }

    suspend fun moveInterval(id: Int, newStart: String): Result<Unit> =
        execute("move", "@$id", newStart).map { }

    suspend fun splitInterval(id: Int): Result<Unit> =
        execute("split", "@$id").map { }

    suspend fun addTags(id: Int, tags: List<String>): Result<Unit> {
        if (tags.isEmpty()) return Result.success(Unit)
        val args = listOf("@$id") + tags
        return executeStoring(tags, "", "tag", *args.toTypedArray())
    }

    suspend fun removeTags(id: Int, tags: List<String>): Result<Unit> {
        if (tags.isEmpty()) return Result.success(Unit)
        val args = listOf("@$id") + tags
        return executeStoring(tags, "", "untag", *args.toTypedArray())
    }

    suspend fun replaceTags(id: Int, tags: List<String>): Result<Unit> {
        val args = listOf("@$id") + tags
        return executeStoring(tags, "", "retag", *args.toTypedArray())
    }

    /** An empty annotation removes the current one. */
    suspend fun annotate(id: Int, annotation: String): Result<Unit> =
        executeStoring(emptyList(), annotation, "annotate", "@$id", annotation)

    open suspend fun exportIntervals(range: String? = null, tags: List<String> = emptyList()): Result<List<Interval>> {
        val args = mutableListOf<String>()
        range?.let { args.addAll(it.split(" ")) }
        args.addAll(tags)
        val result = execute("export", *args.toTypedArray())
        return withContext(Dispatchers.IO) {
            result.mapCatching { output ->
                val trimmed = output.trim()
                if (trimmed.isBlank() || trimmed == "[]") {
                    emptyList()
                } else {
                    json.decodeFromString<List<Interval>>(trimmed)
                }
            }.recoverCatching { e ->
                throw if (e is TimewException) e else TimewException("Timewarrior's answer can't be read. Does \"timew export\" work in a terminal?", null, e)
            }
        }
    }

    suspend fun undo(): Result<Unit> = execute("undo").map { }

    suspend fun getActiveInterval(): Result<Interval?> =
        // Only the newest interval can be running
        exportIntervals(range = "@1").map { intervals -> intervals.firstOrNull { it.isActive } }
}

/**
 * Exception thrown when a timew command fails.
 */
open class TimewException(
    message: String,
    val output: String? = null,
    cause: Throwable? = null
) : Exception(message, cause)

/** The command was ended after its time limit. What it was to change may have been changed. */
class TimewTimeoutException(message: String) : TimewException(message)
