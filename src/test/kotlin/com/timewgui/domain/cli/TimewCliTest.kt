package com.timewgui.domain.cli

import com.timewgui.domain.model.Interval
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue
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
        val message = cli.start(listOf("foo")).exceptionOrNull()?.message
        assertEquals("timew start failed: You cannot overlap intervals.", message)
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
}
