package com.timewgui.domain.repository

import com.timewgui.domain.TaskGoneException
import com.timewgui.domain.TaskRestoreException
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.system.LockFileException
import com.timewgui.domain.system.SharedLock
import com.timewgui.domain.system.configFile
import com.timewgui.domain.text.ExplainedException
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.withRestored
import com.timewgui.domain.withoutTask
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.CharacterCodingException
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.attribute.BasicFileAttributes
import java.time.LocalDate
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

/** The stored tasks. Other programs may change them too, so never change them from a list read earlier. */
open class TaskRepository(
    private val lockTimeout: Duration = 5.seconds,
    /** Where the file of a name is. Tests keep theirs apart from the user's. */
    private val fileOf: (name: String) -> File = ::configFile
) {

    /**
     * Where [load] put a file that it could not read, so that the next [change] does not overwrite it. The file itself if
     * it could not be copied either: then [change] fails until it can be read.
     */
    var unreadableFile: File? = null
        private set

    /**
     * The [stamp] of the file after the last successful change. A [stamp] taken after it could already belong to a
     * change of another program.
     */
    var changedStamp: FileStamp? = null
        private set

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val storageFile: File get() = fileOf("tasks.json")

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
                .onFailure { unreadableFile = file }
            emptyList()
        }
    }

    /** The tasks as they are stored now. Never writes or copies anything. */
    open fun read(): Result<List<Task>> {
        val file = storageFile
        return try {
            Result.success(readStored(file).tasks)
        } catch (e: Exception) {
            Result.failure(ExplainedException(Phrase { it.errors.tasksUnreadable("$file") }, e))
        }
    }

    /**
     * Stores what [transform] makes of the tasks as they are stored now, while no other program can change them. Returns
     * what is stored then. If [transform] throws, nothing is written and the result is that exception.
     */
    open suspend fun change(transform: (List<Task>) -> List<Task>): Result<List<Task>> = locked { stored ->
        val changed = transform(stored.tasks)
        Change(if (changed == stored.tasks) stored.objects else stored.encode(changed), changed)
    }

    /**
     * Deletes what [withoutTask] removes. Returns it as it was stored, with the fields that only a newer version knows,
     * for [restore]. Fails with a [TaskGoneException] if there is no such task.
     */
    open suspend fun delete(id: String, today: LocalDate): Result<List<JsonObject>> = locked { stored ->
        if (stored.tasks.none { it.id == id }) throw TaskGoneException()
        val left = stored.tasks.withoutTask(id, today).toSet()
        val (kept, deleted) = stored.tasks.zip(stored.objects).partition { (task, _) -> task in left }
        Change(kept.map { it.second }, deleted.map { it.second })
    }

    /** Stores [deleted] tasks again exactly as [delete] returned them, all or none. Returns all tasks that are stored then. */
    open suspend fun restore(deleted: List<JsonObject>): Result<List<Task>> = locked { stored ->
        val tasks = deleted.mapIndexed { index, task ->
            try {
                json.decodeFromJsonElement<Task>(task)
            } catch (_: IllegalArgumentException) {
                throw TaskRestoreException(index, "This isn't a valid task.")
            }
        }
        Change(stored.objects + deleted, stored.tasks.withRestored(tasks))
    }

    /** Makes a [change] while no other program can change the tasks. */
    private suspend fun <T> locked(change: (StoredTasks) -> Change<T>): Result<T> = changes.withLock {
        var locked = false
        val result = SharedLock(fileOf("tasks.lock"), lockTimeout).withLock {
            locked = true
            changeStored(change)
        }
        // Where the lock file can't be used, tasks still have to work
        if (!locked && result.exceptionOrNull() is LockFileException) changeStored(change) else result
    }

    /** Differs from an earlier one if the tasks were changed in between. Null without a file. */
    open fun stamp(): FileStamp? =
        try {
            stampOf(storageFile)
        } catch (_: IOException) {
            null
        }

    private fun stampOf(file: File): FileStamp {
        val attributes = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
        return FileStamp(attributes.lastModifiedTime().toMillis(), attributes.size())
    }

    private suspend fun <T> changeStored(change: (StoredTasks) -> Change<T>): Result<T> = withContext(Dispatchers.IO) {
        val file = storageFile
        val stamp = stamp()
        val stored = try {
            readStored(file)
        } catch (e: Exception) {
            // After any other error the file may be fine, and so may be its copy
            val startsAnew = e.isAboutContent() && isKept(file)
            if (!startsAnew) return@withContext Result.failure(
                ExplainedException(Phrase { it.errors.tasksUnchangeable("$file") }, e)
            )
            StoredTasks()
        }
        val changed = try {
            change(stored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        val written = if (changed.objects == stored.objects) Result.success(stamp)
        else write(file, json.encodeToString(JsonArray(changed.objects)))
        written.map {
            changedStamp = it
            changed.result
        }
    }

    private fun Exception.isAboutContent() =
        this is IllegalArgumentException || // From the parser, which has it as the parent of its own exceptions
            this is CharacterCodingException

    /** Whether [load] made a copy of the unreadable [file] as it is now. */
    private fun isKept(file: File): Boolean {
        val copy = unreadableFile
        if (copy == null || copy == file) return false
        return try {
            Files.mismatch(file.toPath(), copy.toPath()) == -1L
        } catch (_: IOException) {
            false
        }
    }

    /** [objects] are the [tasks] as they are in the file, with the fields that only a newer version knows. */
    private class StoredTasks(val tasks: List<Task> = emptyList(), val objects: List<JsonObject> = emptyList())

    /** The [objects] to store, and what the caller gets once they are. */
    private class Change<T>(val objects: List<JsonObject>, val result: T)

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
    private fun StoredTasks.encode(changed: List<Task>): List<JsonObject> {
        val storedById = tasks.zip(objects).associateBy { (task, _) -> task.id }
        return changed.map { task ->
            val (before, stored) = storedById[task.id] ?: return@map json.encodeToJsonElement(task).jsonObject
            if (task == before) stored else encode(task, stored)
        }
    }

    private fun encode(task: Task, stored: JsonObject): JsonObject {
        val encoded = json.encodeToJsonElement(task).jsonObject + stored.unknownTo(Task.serializer())
        val rule = encoded[RULE] as? JsonObject
        val storedRule = stored[RULE] as? JsonObject
        if (rule == null || storedRule == null) return JsonObject(encoded)
        return JsonObject(encoded + (RULE to JsonObject(rule + storedRule.unknownTo(RecurrenceRule.serializer()))))
    }

    private fun JsonObject.unknownTo(serializer: KSerializer<*>) = filterKeys { it !in serializer.descriptor.elementNames }

    /** Returns the [stamp] of what it wrote. */
    private fun write(file: File, text: String): Result<FileStamp> {
        file.parentFile.mkdirs()
        // A name of its own, as another program may write at the same time where the lock file can't be used
        val tempFile = File(file.parentFile, "${file.name}.${UUID.randomUUID()}.tmp")
        return try {
            FileOutputStream(tempFile).use {
                it.write(text.toByteArray())
                // Or else a power cut could leave an empty file in place of the old one
                it.fd.sync()
            }
            // Before others can change it. Moving a file keeps both.
            val stamp = stampOf(tempFile)
            replace(file, tempFile)
            Result.success(stamp)
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(ExplainedException(Phrase { it.errors.tasksUnsaved("${file.parentFile}") }, e))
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

    private companion object {
        const val RULE = "recurrenceRule"

        /** Lets one change at a time run in this program, also where the lock file can't be used. */
        val changes = Mutex()
    }
}
