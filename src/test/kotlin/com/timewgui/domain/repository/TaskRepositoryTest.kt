package com.timewgui.domain.repository

import com.timewgui.domain.model.Task
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir

class TaskRepositoryTest {

    private val repo = TaskRepository()

    @TempDir
    lateinit var home: File
    private lateinit var realHome: String

    private val file get() = File(home, ".config/timewgui/tasks.json")

    @BeforeTest
    fun useTempHome() {
        realHome = System.getProperty("user.home")
        System.setProperty("user.home", home.path)
    }

    @AfterTest
    fun restoreHome() {
        System.setProperty("user.home", realHome)
    }

    @Test
    fun `saving again replaces the stored tasks`() {
        repo.save(listOf(Task(id = "1", title = "Old", tag = "task:old", createdAt = 0)))
        repo.save(listOf(Task(id = "2", title = "New", tag = "task:new", createdAt = 0)))

        assertEquals(listOf("New"), repo.load().map { it.title })
        assertNull(repo.unreadableFile)
    }

    @Test
    fun `an unreadable file is kept when tasks are saved`() {
        file.parentFile.mkdirs()
        file.writeText("[{ broken")

        assertEquals(emptyList(), repo.load())
        repo.save(emptyList())

        assertEquals("[{ broken", repo.unreadableFile?.readText())
    }

    @Test
    fun `a file that can't be read or copied is never overwritten`() {
        file.parentFile.mkdirs()
        file.writeText("[{ broken")
        assumeTrue(file.parentFile.setWritable(false) && !File(file.parentFile, "x").runCatching { createNewFile() }.getOrDefault(false))
        try {
            assertEquals(emptyList(), repo.load())
        } finally {
            file.parentFile.setWritable(true)
        }
        assertTrue(repo.save(emptyList()).isFailure, "must refuse")
        assertEquals("[{ broken", file.readText())
    }

    @Test
    fun `a failed save is told and changes nothing`() {
        // A file where the folder should be
        File(home, ".config").writeText("")
        assertTrue(repo.save(emptyList()).isFailure, "must fail")
    }

    @Test
    fun `generateTag normal title`() {
        assertEquals("task:fix-login-bug", repo.generateTag("Fix Login Bug"))
    }

    @Test
    fun `generateTag special characters replaced with hyphens`() {
        assertEquals("task:hello-world-2024", repo.generateTag("Hello, World! 2024"))
    }

    @Test
    fun `generateTag leading and trailing hyphens stripped`() {
        assertEquals("task:test-title", repo.generateTag("--test title--"))
    }

    @Test
    fun `generateTag long title truncated to 50 chars`() {
        val longTitle = "a".repeat(100)
        val tag = repo.generateTag(longTitle)
        val slug = tag.removePrefix("task:")
        assertTrue(slug.length <= 50, "Slug should be at most 50 chars, was ${slug.length}")
    }

    @Test
    fun `generateTag consecutive special chars collapsed to single hyphen`() {
        assertEquals("task:foo-bar", repo.generateTag("foo!!!bar"))
    }

    @Test
    fun `generateTag mixed case converted to lowercase`() {
        assertEquals("task:my-awesome-task", repo.generateTag("My AWESOME Task"))
    }

    private fun assertTrue(condition: Boolean, message: String) {
        kotlin.test.assertTrue(condition, message)
    }
}
