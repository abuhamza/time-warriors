package com.timewgui.domain.cli

import com.timewgui.domain.model.Interval
import com.timewgui.domain.system.SharedLock
import com.timewgui.domain.text.asPhrase
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.measureTime

class TimewCliTest {

    @TempDir
    lateinit var dir: File

    @Test
    fun `non-existent command returns Result failure with TimewException`() = runTest {
        val cli = TimewCli(timewCommand = "timew-nonexistent-command-xyz")
        val result = cli.exportIntervals()
        assertTrue(result.isFailure, "Should fail for non-existent command")
        val exception = result.exceptionOrNull()
        assertTrue(exception is TimewException, "Should be TimewException, was ${exception?.javaClass}")
    }

    @Test
    fun `zero exit is a success`() = runBlocking {
        assertTrue(ScriptedTimew(dir, "exit 0").cli().stop().isSuccess)
    }

    @Test
    fun `version is what timew prints`() = runBlocking {
        val timew = ScriptedTimew(dir, "echo 1.7.1")
        assertEquals("1.7.1", timew.cli().version().getOrNull())
        assertEquals(listOf("--version"), timew.calls())
    }

    @Test
    fun `non-zero exit is a failure carrying timew's own output`() = runBlocking {
        val cli = ScriptedTimew(dir, "echo 'You cannot overlap intervals.'; exit 255").cli()
        val error = cli.start(listOf("foo")).exceptionOrNull() as TimewException
        assertEquals("timew start failed: You cannot overlap intervals.", error.message)
        assertEquals(error.message, error.asPhrase().english)
        assertEquals("You cannot overlap intervals.", error.output)
    }

    @Test
    fun `other errors keep their own words, and one without any still says something`() {
        assertEquals("disk full", IOException("disk full").asPhrase().english)
        assertEquals("Unknown error", IOException().asPhrase().english)
        assertEquals("Failed to load tags", IOException(" ").asPhrase { it.errors.tagsNotLoaded }.english)
    }

    @Test
    fun `hung command is killed after the timeout and does not block later commands`() = runBlocking {
        // `sleep` is a child of the script, so this also covers a grandchild keeping stdout open
        val cli = ScriptedTimew(dir, "[ \"$1\" = stop ] && sleep 20\nexit 0").cli(timeout = 500.milliseconds)
        val elapsed = measureTime {
            assertContains(cli.stop().exceptionOrNull()?.message.orEmpty(), "timed out")
            assertTrue(cli.undo().isSuccess)
        }
        assertTrue(elapsed < 10.seconds, "took $elapsed")
    }

    @Test
    fun `concurrent commands run in the order they were issued`() = runBlocking {
        val timew = ScriptedTimew(dir)
        val cli = timew.cli()
        // UNDISPATCHED matches view models launching on Dispatchers.Main.immediate
        (1..30).map { launch(start = CoroutineStart.UNDISPATCHED) { cli.deleteInterval(it) } }.joinAll()
        assertEquals((1..30).map { "delete @$it" }, timew.calls())
    }

    @Test
    fun `no other command runs between looking up an interval's id and acting on it`() = runBlocking {
        val interval = Interval(7, Instant.parse("2026-01-15T08:00:00Z"), Instant.parse("2026-01-15T09:00:00Z"))
        val timew = ScriptedTimew(dir, intervals = listOf(interval))
        val cli = timew.cli()
        (1..10).flatMap {
            listOf(
                launch(start = CoroutineStart.UNDISPATCHED) { cli.onInterval(interval) { id -> cli.deleteInterval(id) } },
                launch(start = CoroutineStart.UNDISPATCHED) { cli.start() }
            )
        }.joinAll()
        assertEquals(List(10) { listOf("export", "delete @7", "start") }.flatten(), timew.calls())
    }

    @Test
    fun `stop passes the end time`() = runBlocking {
        val timew = ScriptedTimew(dir)
        timew.cli().stop("20260105T090000Z").getOrThrow()
        assertEquals(listOf("stop 20260105T090000Z"), timew.calls())
    }

    @Test
    fun `commands wait for the shared lock`() = runBlocking {
        val timew = ScriptedTimew(dir)
        val cli = timew.cli(sharedLock = SharedLock(lockFile))
        val waiting = SharedLock(lockFile).withLock {
            val command = async(start = CoroutineStart.UNDISPATCHED) { cli.stop() }
            delay(100)
            assertEquals(emptyList(), timew.calls())
            Result.success(command)
        }
        waiting.getOrThrow().await().getOrThrow()
        assertEquals(listOf("stop"), timew.calls())
    }

    @Test
    fun `a command that doesn't get the shared lock is not run and says why`() = runBlocking<Unit> {
        val timew = ScriptedTimew(dir)
        val cli = timew.cli(sharedLock = SharedLock(lockFile, 50.milliseconds))
        SharedLock(lockFile).withLock {
            for (result in listOf(cli.stop(), cli.exportIntervals())) {
                val error = result.exceptionOrNull()
                assertTrue(error is TimewException, "Should be TimewException, was ${error?.javaClass}")
                assertEquals("TimewGUI's data is in use by another program. Try again.", error.message)
            }
            Result.success(Unit)
        }.getOrThrow()
        assertEquals(emptyList(), timew.calls())
    }

    @Test
    fun `nested commands take the shared lock once`() = runBlocking {
        val timew = ScriptedTimew(dir)
        // The lock isn't reentrant, so taking it again would fail
        val cli = timew.cli(sharedLock = SharedLock(lockFile, 100.milliseconds))
        cli.exclusively {
            cli.stop().getOrThrow()
            val other = SharedLock(lockFile, Duration.ZERO).withLock { Result.success(Unit) }
            assertTrue(other.isFailure, "The lock was free between two commands")
            cli.exclusively { cli.undo() }
        }.getOrThrow()
        assertEquals(listOf("stop", "undo"), timew.calls())
    }

    @Test
    fun `another instance takes its own lock`() = runBlocking<Unit> {
        val timew = ScriptedTimew(dir)
        val outer = timew.cli()
        val inner = timew.cli(sharedLock = SharedLock(lockFile, 50.milliseconds))
        SharedLock(lockFile).withLock {
            assertTrue(outer.exclusively { inner.stop() }.isFailure, "The command ran without the shared lock")
            Result.success(Unit)
        }.getOrThrow()
        assertEquals(emptyList(), timew.calls())
    }

    @Test
    fun `without a writable folder commands still run`() = runBlocking {
        val timew = ScriptedTimew(dir)
        timew.cli(sharedLock = SharedLock(impossibleLockFile())).stop().getOrThrow()
        assertEquals(listOf("stop"), timew.calls())
    }

    @Test
    fun `a block that fails on another lock file is not run again`() = runBlocking {
        val cli = ScriptedTimew(dir).cli(sharedLock = SharedLock(lockFile))
        var runs = 0
        val result = cli.exclusively {
            runs++
            SharedLock(impossibleLockFile()).withLock { Result.success(Unit) }
        }
        assertTrue(result.isFailure)
        assertEquals(1, runs)
    }

    private val lockFile get() = File(dir, "timew.lock")

    private fun impossibleLockFile() = File(File(dir, "file").apply { createNewFile() }, "timew.lock")
}
