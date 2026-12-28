package com.timewgui.domain.repository

import com.timewgui.domain.model.Task
import com.timewgui.domain.system.LockFileException
import com.timewgui.domain.system.SharedLock
import com.timewgui.domain.system.configFile
import java.io.File
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.attribute.BasicFileAttributes
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    open suspend fun change(transform: (List<Task>) -> List<Task>): Result<List<Task>> {
        var locked = false
        val result = SharedLock(configFile("tasks.lock"), lockTimeout).withLock {
            locked = true
            changeStored(transform)
        }
        // Where the lock file can't be used, tasks still have to work
        return if (!locked && result.exceptionOrNull() is LockFileException) changeStored(transform) else result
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
            if (!isKept(file)) return@withContext Result.failure(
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

    private fun readStored(file: File): StoredTasks {
        val text = try {
            // Not File.readText: on Windows it keeps other programs from replacing the file meanwhile
            Files.readString(file.toPath())
        } catch (_: NoSuchFileException) {
            return StoredTasks()
        }
        val objects = json.parseToJsonElement(text).jsonArray.map { it.jsonObject }
        return StoredTasks(objects.map { json.decodeFromJsonElement<Task>(it) }, objects)
    }

    /** Keeps the fields this version doesn't know: it may still run after an update of the app, which then uses them. */
    private fun StoredTasks.encode(changed: List<Task>): JsonArray {
        val known = Task.serializer().descriptor.elementNames.toSet()
        val unknownById = tasks.zip(objects).associate { (task, stored) -> task.id to stored.filterKeys { it !in known } }
        return JsonArray(changed.map { JsonObject(json.encodeToJsonElement(it).jsonObject + unknownById[it.id].orEmpty()) })
    }

    private fun write(file: File, text: String): Result<Unit> {
        file.parentFile.mkdirs()
        val tempFile = File(file.parentFile, "${file.name}.tmp")
        return try {
            tempFile.writeText(text)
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
            } catch (e: AccessDeniedException) {
                if (deadline.hasPassedNow()) throw e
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
}
