package com.timewgui.domain.cli

import org.junit.jupiter.api.Assumptions.assumeFalse
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Stands in for the real `timew` binary, which CI does not have: a shell script that logs its arguments,
 * then runs [body]. Skips the calling test on Windows, where a shell script can't be executed directly.
 */
class ScriptedTimew(dir: File, body: String = "") {
    init {
        assumeFalse(System.getProperty("os.name").startsWith("Windows"), "needs a POSIX shell")
    }

    private val log = File(dir, "calls.log").apply { createNewFile() }
    private val script = File(dir, "timew").apply {
        writeText("#!/bin/sh\necho \"$*\" >> '${log.path}'\n$body\n")
        setExecutable(true)
    }

    fun cli(timeout: Duration = 30.seconds) = TimewCli(script.path, timeout = timeout)

    fun calls(): List<String> = log.readLines()

    /** Waits for the view model's background work to have issued [count] calls. */
    fun awaitCalls(count: Int): List<String> {
        val deadline = System.nanoTime() + 10.seconds.inWholeNanoseconds
        while (calls().size < count && System.nanoTime() < deadline) Thread.sleep(10)
        return calls()
    }
}
