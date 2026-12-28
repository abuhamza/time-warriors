package com.timewgui.mcp

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assumptions.assumeFalse
import org.junit.jupiter.api.io.TempDir

class RunningChangesTest {

    private val changes = RunningChanges()

    private fun test(block: suspend () -> Unit) = runBlocking { withTimeout(30.seconds) { block() } }

    @Test
    fun `no change starts once the process is about to end`() = test {
        assertTrue(changes.awaitEndFor(30.seconds))

        assertFailsWith<CancellationException> { changes.runToEnd { error("It started") } }
    }

    /** Runs [block] during a change that goes on when it completes its argument, or at the latest after it. */
    private fun duringChange(block: suspend (mayGoOn: CompletableDeferred<Unit>) -> Unit) = test {
        val mayGoOn = CompletableDeferred<Unit>()
        coroutineScope {
            launch(start = CoroutineStart.UNDISPATCHED) { changes.runToEnd { mayGoOn.await() } }
            try {
                block(mayGoOn)
            } finally {
                mayGoOn.complete(Unit)
            }
        }
    }

    @Test
    fun `waiting with a limit lets a change finish`() = duringChange { mayGoOn ->
        coroutineScope {
            val end = async(Dispatchers.IO) { changes.awaitEndFor(20.seconds) }
            withTimeout(10.seconds) { while (!changes.areEnding()) delay(5) }
            assertFalse(end.isCompleted)

            mayGoOn.complete(Unit)

            assertTrue(end.await())
        }
    }

    @Test
    fun `waiting with a limit gives up on a change that takes longer`() = duringChange {
        assertFalse(withContext(Dispatchers.IO) { changes.awaitEndFor(20.milliseconds) })
    }

    @Test
    fun `a change is finished when the system ends the process`(@TempDir folder: File) {
        assumeFalse(System.getProperty("os.name").startsWith("Windows"), "ends a process without telling it")
        val result = File(folder, "result")
        val process = ProcessBuilder(
            File(System.getProperty("java.home"), "bin/java").path, "-cp", System.getProperty("java.class.path"),
            ChangingProcess::class.java.name, result.path
        ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        try {
            assertEquals("started", process.inputReader().readLine())
            process.destroy()
            assertTrue(process.waitFor(30, TimeUnit.SECONDS))
        } finally {
            process.destroyForcibly()
        }
        assertEquals("finished", result.readText())
    }
}

/** Another change is refused as soon as they are to end. */
private suspend fun RunningChanges.areEnding(): Boolean =
    try {
        runToEnd { false }
    } catch (_: CancellationException) {
        true
    }

/** Has a change of which the second step only comes after the process was told to end. */
object ChangingProcess {
    @JvmStatic
    fun main(args: Array<String>) = runBlocking {
        val changes = RunningChanges()
        changes.finishBeforeShutdown()
        changes.runToEnd {
            println("started")
            while (!changes.areEnding()) delay(5)
            File(args.single()).writeText("finished")
        }
    }
}
