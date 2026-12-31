package com.timewgui.domain.system

import com.timewgui.domain.text.Explained
import com.timewgui.domain.text.ExplainedException
import com.timewgui.domain.text.Phrase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.OverlappingFileLockException
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Held by one program at a time. Not reentrant.
 *
 * The operating system locks [file] and lets go of it when the program ends, however that happens. The file itself
 * means nothing and stays: if it were deleted, two programs could each lock a file of that name.
 */
class SharedLock(private val file: File, private val timeout: Duration = 5.seconds) {

    /**
     * Runs [block] while holding the lock. Fails without running it if the lock isn't free within [timeout], or with a
     * [LockFileException] if there can be no lock at all.
     */
    suspend fun <T> withLock(block: suspend () -> Result<T>): Result<T> {
        val deadline = TimeSource.Monotonic.markNow() + timeout
        val inThisProgram = locksInThisProgram.computeIfAbsent(file.absoluteFile.normalize()) { Mutex() }
        if (!succeedsBefore(deadline) { inThisProgram.tryLock() }) return busy()

        // Set from within, not returned: a cancelled withContext drops its result, and the file would stay locked
        var channel: FileChannel? = null
        try {
            val locked = try {
                withContext(Dispatchers.IO) {
                    val opened = open().also { channel = it }
                    succeedsBefore(deadline) { opened.isLockedNow() }
                }
            } catch (e: IOException) {
                return Result.failure(LockFileException(file, e))
            }
            return if (locked) block() else busy()
        } finally {
            try {
                channel?.close()
            } catch (_: IOException) {
                // Nothing was written that could be lost
            }
            inThisProgram.unlock()
        }
    }

    private fun open(): FileChannel {
        file.absoluteFile.parentFile.mkdirs()
        return FileChannel.open(file.toPath(), CREATE, WRITE)
    }

    private fun FileChannel.isLockedNow(): Boolean =
        try {
            tryLock() != null
        } catch (_: OverlappingFileLockException) {
            false // Held by this program, under another path to the same file
        }

    private suspend fun succeedsBefore(deadline: TimeMark, attempt: () -> Boolean): Boolean {
        while (!attempt()) {
            if (deadline.hasPassedNow()) return false
            delay(20.milliseconds)
        }
        return true
    }

    private fun <T> busy(): Result<T> =
        Result.failure(ExplainedException(Phrase { it.errors.dataInUse }))

    private companion object {
        /**
         * Taken before the file is opened. On Linux and macOS a program loses its lock on a file as soon as it closes
         * any channel to it, so a second [SharedLock] that opened the file and gave up would free the first one's.
         */
        val locksInThisProgram = ConcurrentHashMap<File, Mutex>()
    }
}

/** The lock file can't be created, opened or locked, so waiting wouldn't help. */
class LockFileException private constructor(override val phrase: Phrase, cause: IOException) :
    IOException(phrase.english, cause), Explained {
    constructor(file: File, cause: IOException) : this(Phrase { it.errors.lockUnusable("$file") }, cause)
}

/** A file in the folder where TimewGUI keeps its own data. */
fun configFile(name: String): File = File(System.getProperty("user.home"), ".config/timewgui/$name")
