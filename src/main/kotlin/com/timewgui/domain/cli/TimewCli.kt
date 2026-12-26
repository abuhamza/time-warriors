package com.timewgui.domain.cli

import com.timewgui.domain.model.Interval
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * CLI integration service that wraps all `timew` commands.
 * This is the ONLY way the app communicates with Timewarrior.
 */
open class TimewCli(
    private val timewCommand: String = resolveTimewPath(),
    private val workingDirectory: File? = null,
    private val timeout: Duration = 30.seconds
) {
    companion object {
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

    /**
     * Executes a timew command and captures stdout/stderr.
     * The lock is taken before switching dispatcher so commands run in the order callers issue them.
     */
    private suspend fun execute(vararg args: String): Result<String> =
        if (currentCoroutineContext()[LockHeld] != null) run(args) else executeMutex.withLock { run(args) }

    private suspend fun run(args: Array<out String>): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val process = ProcessBuilder(listOf(timewCommand) + args)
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
                        TimewException("timew ${args.joinToString(" ")} timed out after $timeout")
                    )
                }

                val exitCode = process.exitValue()
                if (exitCode == 0) {
                    Result.success(output)
                } else {
                    Result.failure(
                        TimewException(
                            "timew ${args.joinToString(" ")} failed: ${output.ifEmpty { "exit code $exitCode" }}",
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

    /** Marks a coroutine that already holds [executeMutex], which is not reentrant. */
    private object LockHeld : CoroutineContext.Element, CoroutineContext.Key<LockHeld> {
        override val key get() = this
    }

    /**
     * Runs [action] with the ID [interval] has now. timew renumbers intervals whenever one is added or removed,
     * so an ID read earlier may belong to another interval. Fails without running [action] if the interval was
     * removed or changed since it was read; a timer that has only been stopped still counts as the same interval.
     * The lock is held throughout, so no other command from the app can shift the ID in between.
     */
    suspend fun onInterval(interval: Interval, action: suspend (id: Int) -> Result<Unit>): Result<Unit> =
        executeMutex.withLock {
            withContext(LockHeld) {
                exportIntervals().fold(
                    onSuccess = { current ->
                        val match = current.find {
                            it.start == interval.start && (interval.isActive || it.end == interval.end) &&
                                it.tags == interval.tags && it.annotation == interval.annotation
                        }
                        if (match != null) action(match.id)
                        else Result.failure(
                            TimewException("This interval was changed or removed since you opened it. Open it again and retry.")
                        )
                    },
                    onFailure = { Result.failure(it) }
                )
            }
        }

    suspend fun start(tags: List<String> = emptyList(), startTime: String? = null): Result<Unit> {
        val args = mutableListOf<String>()
        startTime?.let { args.add(it) }
        args.addAll(tags)
        return execute("start", *args.toTypedArray()).map { }
    }

    suspend fun stop(): Result<Unit> = execute("stop").map { }

    suspend fun cancel(): Result<Unit> = execute("cancel").map { }

    suspend fun continueTracking(id: Int? = null): Result<Unit> {
        val args = if (id != null) listOf("@$id") else emptyList()
        return execute("continue", *args.toTypedArray()).map { }
    }

    suspend fun track(startTime: String, endTime: String, tags: List<String>): Result<Unit> {
        val args = mutableListOf(startTime, "-", endTime)
        args.addAll(tags)
        return execute("track", *args.toTypedArray()).map { }
    }

    suspend fun deleteInterval(id: Int): Result<Unit> =
        execute("delete", "@$id").map { }

    suspend fun modifyStart(id: Int, newTime: String): Result<Unit> =
        execute("modify", "start", "@$id", newTime).map { }

    suspend fun modifyEnd(id: Int, newTime: String): Result<Unit> =
        execute("modify", "end", "@$id", newTime).map { }

    suspend fun moveInterval(id: Int, newStart: String): Result<Unit> =
        execute("move", "@$id", newStart).map { }

    suspend fun lengthen(id: Int, duration: String): Result<Unit> =
        execute("lengthen", "@$id", duration).map { }

    suspend fun shorten(id: Int, duration: String): Result<Unit> =
        execute("shorten", "@$id", duration).map { }

    suspend fun splitInterval(id: Int): Result<Unit> =
        execute("split", "@$id").map { }

    suspend fun joinIntervals(id1: Int, id2: Int): Result<Unit> =
        execute("join", "@$id1", "@$id2").map { }

    suspend fun addTags(id: Int, tags: List<String>): Result<Unit> {
        if (tags.isEmpty()) return Result.success(Unit)
        val args = listOf("@$id") + tags
        return execute("tag", *args.toTypedArray()).map { }
    }

    suspend fun removeTags(id: Int, tags: List<String>): Result<Unit> {
        if (tags.isEmpty()) return Result.success(Unit)
        val args = listOf("@$id") + tags
        return execute("untag", *args.toTypedArray()).map { }
    }

    suspend fun replaceTags(id: Int, tags: List<String>): Result<Unit> {
        val args = listOf("@$id") + tags
        return execute("retag", *args.toTypedArray()).map { }
    }

    suspend fun annotate(id: Int, annotation: String): Result<Unit> =
        execute("annotate", "@$id", annotation).map { }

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
            }
        }
    }

    suspend fun getActiveTags(): Result<List<String>> =
        getActiveInterval().map { interval ->
            interval?.tags ?: emptyList()
        }

    suspend fun undo(): Result<Unit> = execute("undo").map { }

    suspend fun getActiveInterval(): Result<Interval?> =
        exportIntervals().map { intervals ->
            intervals.firstOrNull { it.isActive }
        }
}

/**
 * Exception thrown when a timew command fails.
 */
class TimewException(
    message: String,
    val output: String? = null,
    cause: Throwable? = null
) : Exception(message, cause)
