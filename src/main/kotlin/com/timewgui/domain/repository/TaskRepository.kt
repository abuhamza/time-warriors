package com.timewgui.domain.repository

import com.timewgui.domain.model.Task
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

open class TaskRepository {

    /** Where [load] put a file that it could not read, so that the next [save] does not overwrite it. */
    var unreadableFile: File? = null
        private set

    /**
     * Set when the stored file can neither be read nor copied. [save] then refuses, as it would destroy it. This stays so
     * until the next start, even if the file can be read again: the tasks in it are not in the list that would replace it.
     */
    private var blocked = false

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val storageFile: File
        get() = File(System.getProperty("user.home"), ".config/timewgui/tasks.json")

    open fun load(): List<Task> {
        val file = storageFile
        if (!file.exists()) return emptyList()
        return try {
            json.decodeFromString<List<Task>>(file.readText())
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

    open fun save(tasks: List<Task>): Result<Unit> {
        val file = storageFile
        if (blocked) return Result.failure(IOException("Your tasks can't be saved, because $file couldn't be read. Check its access rights, then restart the app."))
        file.parentFile.mkdirs()
        val tempFile = File(file.parentFile, "${file.name}.tmp")
        return try {
            tempFile.writeText(json.encodeToString(tasks))
            // Not File.renameTo: on Windows it fails without an error when the target exists
            Files.move(tempFile.toPath(), file.toPath(), REPLACE_EXISTING)
            Result.success(Unit)
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(IOException("Your tasks can't be saved. Check the free space and the access rights of ${file.parentFile}.", e))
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
