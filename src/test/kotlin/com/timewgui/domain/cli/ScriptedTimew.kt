package com.timewgui.domain.cli

import com.timewgui.domain.model.Interval
import com.timewgui.domain.system.SharedLock
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assumptions.assumeFalse
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Stands in for the real `timew` binary, which CI does not have: a shell script that logs its arguments,
 * answers `export` with [intervals] if given, then runs [body]. Skips the calling test on Windows, where a
 * shell script can't be executed directly.
 */
class ScriptedTimew(dir: File, body: String = "", intervals: List<Interval>? = null) {
    init {
        assumeFalse(System.getProperty("os.name").startsWith("Windows"), "needs a POSIX shell")
    }

    private val log = File(dir, "calls.log").apply { createNewFile() }
    private val export = File(dir, "export.json")
    private val answerExport = if (intervals == null) "" else "if [ \"$1\" = export ]; then exec cat '${export.path}'; fi"
    private val script = File(dir, "timew").apply {
        // Accepts every tag when asked whether it would store it, without logging the question
        writeText("#!/bin/sh\n[ \"$2\" = @999999999 ] && exit 1\necho \"$*\" >> '${log.path}'\n$answerExport\n$body\n")
        setExecutable(true)
    }

    init {
        setIntervals(intervals.orEmpty())
    }

    /** Changes what `export` answers, as if another program had used timew. */
    fun setIntervals(intervals: List<Interval>) = export.writeText(Json.encodeToString(intervals))

    private val clis = mutableListOf<TimewCli>()

    fun cli(timeout: Duration = 30.seconds, sharedLock: SharedLock? = null) =
        TimewCli(script.path, timeout = timeout, sharedLock = sharedLock).also { clis += it }

    fun calls(): List<String> = log.readLines().filterNot { it == "start $DRAIN" }

    /**
     * Waits until the view model's background work has issued [count] calls and timew is through with them. The view
     * model may still be reading the last answer: to check its state or errors, wait for its own state instead.
     */
    fun awaitCalls(count: Int): List<String> = awaitCalls { it.size >= count }

    fun awaitCalls(done: (List<String>) -> Boolean): List<String> {
        val deadline = System.nanoTime() + 10.seconds.inWholeNanoseconds
        while (!done(calls()) && System.nanoTime() < deadline) Thread.sleep(10)
        // Commands run one at a time, so once this one is through, the ones before it are too.
        // Without this a test could end first, and the leftover work would fail whichever test runs next.
        runBlocking { clis.forEach { it.start(listOf(DRAIN)) } }
        return calls()
    }

    private companion object {
        const val DRAIN = "drain-marker"
    }
}
