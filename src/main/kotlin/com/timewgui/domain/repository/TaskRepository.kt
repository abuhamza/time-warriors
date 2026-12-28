package com.timewgui.domain.repository

import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.system.LockFileException
import com.timewgui.domain.system.SharedLock
import com.timewgui.domain.system.configFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.CharacterCodingException
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.elementNames
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** Tells whether the task file was replaced since. */
data class FileStamp(val modified: Long, val size: Long)

/** The stored tasks. Other programs may change them too, so change them with [change] and never from a list read earlier. */
open class TaskRepository(private val lockTimeout: Duration = 5.seconds) {

    /** Where [load] put a file that it could not read, so that the next [save] or [change] does not overwrite it. */
    var unreadableFile: File? = null
        private set

    /**
     * Set when the stored file can neither be read nor copied. [save] then refuses, as it would destroy it. This stays so
     * until the next start, even if the file can be read again: the tasks in it are not in the list that would replace it.
     * [change] works again as soon as the file can be read, because it starts from the tasks in it.
     */
    private var blocked = false

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val storageFile: File get() = configFile("tasks.json")

    /** For the start of the app only: keeps a copy of a file that can't be read, and lets the tasks start anew. */
    open fun load(): List<Task> {
        val file = storageFile
        if (!file.exists()) return emptyList()
        return try {
            readStored(file).tasks
        } catch (_: Exception) {
            val copy = File(file.parentFile, "tasks-unreadable-${System.currentTimeMillis()}.json")
            runCatching { Files.copy(file.toPath(), copy.toPath()) }
                .onSuccess { unreadableFile = copy }
                .onFailure {
                    blocked = true
                    unreadableFile = file
                }
            emptyList()
        }
    }

    /** The tasks as they are stored now. Never writes or copies anything. */
    open fun read(): Result<List<Task>> {
        val file = storageFile
        return try {
            Result.success(readStored(file).tasks)
        } catch (e: Exception) {
            Result.failure(IOException("Your tasks couldn't be read. Check $file, then try again.", e))
        }
    }

    /**
     * Stores what [transform] makes of the tasks as they are stored now, while no other program can change them. Returns
     * what is stored then. If [transform] throws, nothing is written and the result is that exception.
     */
    open suspend fun change(transform: (List<Task>) -> List<Task>): Result<List<Task>> = changes.withLock {
        var locked = false
        val result = SharedLock(configFile("tasks.lock"), lockTimeout).withLock {
            locked = true
            changeStored(transform)
        }
        // Where the lock file can't be used, tasks still have to work
        if (!locked && result.exceptionOrNull() is LockFileException) changeStored(transform) else result
    }

    /** Differs from an earlier one if the tasks were changed in between. Null without a file. */
    open fun stamp(): FileStamp? =
        try {
            val attributes = Files.readAttributes(storageFile.toPath(), BasicFileAttributes::class.java)
            FileStamp(attributes.lastModifiedTime().toMillis(), attributes.size())
        } catch (_: IOException) {
            null
        }

    open fun save(tasks: List<Task>): Result<Unit> {
        val file = storageFile
        if (blocked) return Result.failure(IOException("Your tasks can't be saved, because $file couldn't be read. Check its access rights, then restart the app."))
        return write(file, json.encodeToString(tasks))
    }

    private suspend fun changeStored(transform: (List<Task>) -> List<Task>): Result<List<Task>> = withContext(Dispatchers.IO) {
        val file = storageFile
        val stored = try {
            readStored(file)
        } catch (e: Exception) {
            // After any other error the file may be fine, and so may be its copy
            val startsAnew = e.isAboutContent() && isKept(file)
            if (!startsAnew) return@withContext Result.failure(
                IOException("Your tasks can't be changed, because $file couldn't be read. Check it, then try again.", e)
            )
            StoredTasks()
        }
        val changed = try {
            transform(stored.tasks)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        if (changed == stored.tasks) Result.success(changed)
        else write(file, json.encodeToString(stored.encode(changed))).map { changed }
    }

    private fun Exception.isAboutContent() =
        this is IllegalArgumentException || // From the parser, which has it as the parent of its own exceptions
            this is CharacterCodingException

    /** Whether [load] made a copy of the unreadable [file] as it is now. */
    private fun isKept(file: File): Boolean {
        val copy = unreadableFile
        if (blocked || copy == null) return false
        return try {
            Files.mismatch(file.toPath(), copy.toPath()) == -1L
        } catch (_: IOException) {
            false
        }
    }

    /** [objects] are the [tasks] as they are in the file, with the fields that only a newer version knows. */
    private class StoredTasks(val tasks: List<Task> = emptyList(), val objects: List<JsonObject> = emptyList())

    /** Not [File.readText]: on Windows it keeps other programs from replacing the file meanwhile. */
    protected open fun readText(file: File): String = Files.readString(file.toPath())

    private fun readStored(file: File): StoredTasks {
        val text = try {
            readText(file)
        } catch (_: NoSuchFileException) {
            return StoredTasks()
        }
        val objects = json.parseToJsonElement(text).jsonArray.map { it.jsonObject }
        return StoredTasks(objects.map { json.decodeFromJsonElement<Task>(it) }, objects)
    }

    /** Keeps the fields this version doesn't know: it may still run after an update of the app, which then uses them. */
    private fun StoredTasks.encode(changed: List<Task>): JsonArray {
        val storedById = tasks.zip(objects).associateBy { (task, _) -> task.id }
        return JsonArray(changed.map { task ->
            val (before, stored) = storedById[task.id] ?: return@map json.encodeToJsonElement(task)
            if (task == before) stored else encode(task, stored)
        })
    }

    private fun encode(task: Task, stored: JsonObject): JsonObject {
        val encoded = json.encodeToJsonElement(task).jsonObject + stored.unknownTo(Task.serializer())
        val rule = encoded[RULE] as? JsonObject
        val storedRule = stored[RULE] as? JsonObject
        if (rule == null || storedRule == null) return JsonObject(encoded)
        return JsonObject(encoded + (RULE to JsonObject(rule + storedRule.unknownTo(RecurrenceRule.serializer()))))
    }

    private fun JsonObject.unknownTo(serializer: KSerializer<*>) = filterKeys { it !in serializer.descriptor.elementNames }

    private fun write(file: File, text: String): Result<Unit> {
        file.parentFile.mkdirs()
        // A name of its own, as another program may write at the same time where the lock file can't be used
        val tempFile = File(file.parentFile, "${file.name}.${UUID.randomUUID()}.tmp")
        return try {
            FileOutputStream(tempFile).use {
                it.write(text.toByteArray())
                // Or else a power cut could leave an empty file in place of the old one
                it.fd.sync()
            }
            replace(file, tempFile)
            Result.success(Unit)
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(IOException("Your tasks can't be saved. Check the free space and the access rights of ${file.parentFile}.", e))
        }
    }

    /** Windows refuses for as long as another program has [file] open. */
    private fun replace(file: File, newFile: File) {
        val deadline = TimeSource.Monotonic.markNow() + 1.seconds
        while (true) {
            try {
                // Not REPLACE_EXISTING: it deletes the old file first, so a reader could find none
                Files.move(newFile.toPath(), file.toPath(), ATOMIC_MOVE)
                return
            } catch (e: FileSystemException) {
                // Which type it is on Windows depends on how the other program opened the file
                if (e is NoSuchFileException || deadline.hasPassedNow()) throw e
                Thread.sleep(20)
            }
        }
    }

    fun generateTag(title: String): String {
        val slug = title
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "-")
            .replace(Regex("-+"), "-")
            .trim('-')
            .take(50)
        return "task:$slug"
    }

    private companion object {
        const val RULE = "recurrenceRule"

        /** Lets one change at a time run in this program, also where the lock file can't be used. */
        val changes = Mutex()
    }
}
