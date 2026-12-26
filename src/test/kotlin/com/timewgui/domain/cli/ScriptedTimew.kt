package com.timewgui.domain.cli

import com.timewgui.domain.model.Interval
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
        writeText("#!/bin/sh\necho \"$*\" >> '${log.path}'\n$answerExport\n$body\n")
        setExecutable(true)
    }

    init {
        setIntervals(intervals.orEmpty())
    }

    /** Changes what `export` answers, as if another program had used timew. */
    fun setIntervals(intervals: List<Interval>) = export.writeText(Json.encodeToString(intervals))

    fun cli(timeout: Duration = 30.seconds) = TimewCli(script.path, timeout = timeout)

    fun calls(): List<String> = log.readLines()

    /** Waits for the view model's background work to have issued [count] calls. */
    fun awaitCalls(count: Int): List<String> {
        val deadline = System.nanoTime() + 10.seconds.inWholeNanoseconds
        while (calls().size < count && System.nanoTime() < deadline) Thread.sleep(10)
        return calls()
    }
}
