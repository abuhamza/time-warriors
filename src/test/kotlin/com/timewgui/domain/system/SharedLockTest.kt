package com.timewgui.domain.system

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertIsNot
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val BUSY = "TimewGUI's data is in use by another program. Try again."

class SharedLockTest {

    @TempDir
    lateinit var dir: File

    // In a folder that doesn't exist yet, as on the first start
    private val file get() = File(dir, "config/test.lock")

    private suspend fun isFree() = SharedLock(file, Duration.ZERO).withLock { Result.success(Unit) }.isSuccess

    @Test
    fun `a second lock waits until the first is free`() = runBlocking {
        val events = mutableListOf<String>()
        val second = SharedLock(file).withLock {
            val waiting = launch(start = CoroutineStart.UNDISPATCHED) {
                SharedLock(file).withLock { Result.success(events.add("second")) }
            }
            delay(100)
            events.add("first")
            Result.success(waiting)
        }
        second.getOrThrow().join()
        assertEquals(listOf("first", "second"), events)
    }

    @Test
    fun `it fails after the timeout`() = runBlocking<Unit> {
        SharedLock(file).withLock {
            var ran = false
            val result = SharedLock(file, 100.milliseconds).withLock { Result.success(Unit).also { ran = true } }
            assertEquals(BUSY, result.exceptionOrNull()?.message)
            assertIsNot<LockFileException>(result.exceptionOrNull())
            assertEquals(false, ran)
            Result.success(Unit)
        }.getOrThrow()
    }

    @Test
    fun `it is free again after a failure in the block`() = runBlocking {
        val lock = SharedLock(file)
        val failed = lock.withLock<Unit> {
            assertEquals(false, isFree())
            Result.failure(IllegalStateException("failed"))
        }
        assertEquals("failed", failed.exceptionOrNull()?.message)
        assertTrue(isFree())

        assertFailsWith<IllegalStateException> { lock.withLock<Unit> { throw IllegalStateException() } }
        assertTrue(isFree())
    }

    @Test
    fun `it is free again after the block is cancelled`() = runBlocking {
        val held = CompletableDeferred<Unit>()
        val holder = launch {
            SharedLock(file).withLock<Unit> {
                held.complete(Unit)
                awaitCancellation()
            }
        }
        held.await()
        assertEquals(false, isFree())
        holder.cancelAndJoin()
        assertTrue(isFree())
    }

    @Test
    fun `another process holds it`() = runBlocking {
        val process = lockInAnotherProcess()
        try {
            assertEquals("locked", process.inputReader().readLine())
            assertEquals(false, isFree())
        } finally {
            process.destroyForcibly().waitFor()
        }
        // The process had no chance to clean up
        assertTrue(file.exists())
        // Not isFree(): Windows may release the lock a moment after the process has ended
        assertTrue(SharedLock(file).withLock { Result.success(Unit) }.isSuccess)
    }

    @Test
    fun `giving up leaves the lock with its holder`() = runBlocking<Unit> {
        SharedLock(file).withLock {
            assertEquals(false, isFree())
            val process = lockInAnotherProcess()
            process.outputStream.close()
            assertEquals(BUSY, process.inputReader().readLine())
            assertTrue(process.waitFor(10, TimeUnit.SECONDS))
            Result.success(Unit)
        }.getOrThrow()
    }

    @Test
    fun `a lock file that can't be created is not reported as busy`() = runBlocking {
        val notAFolder = File(dir, "file").apply { createNewFile() }
        var ran = false
        val result = SharedLock(File(notAFolder, "test.lock")).withLock { Result.success(Unit).also { ran = true } }
        assertIs<LockFileException>(result.exceptionOrNull())
        assertEquals(false, ran)
    }

    @Test
    fun `config files are in the home folder of the moment`() {
        val realHome = System.getProperty("user.home")
        try {
            System.setProperty("user.home", dir.path)
            assertEquals(File(dir, ".config/timewgui/timew.lock"), configFile("timew.lock"))
        } finally {
            System.setProperty("user.home", realHome)
        }
    }

    private fun lockInAnotherProcess(): Process = ProcessBuilder(
        File(System.getProperty("java.home"), "bin/java").path,
        "-cp", System.getProperty("java.class.path"),
        LockingProcess::class.java.name, file.path
    ).redirectError(ProcessBuilder.Redirect.INHERIT).start()
}

/** Prints "locked" and holds the lock until stdin closes, or prints why it didn't get it. */
object LockingProcess {
    @JvmStatic
    fun main(args: Array<String>) = runBlocking<Unit> {
        SharedLock(File(args.single()), 100.milliseconds).withLock {
            println("locked")
            Result.success(readlnOrNull())
        }.onFailure { println(it.message) }
    }
}
