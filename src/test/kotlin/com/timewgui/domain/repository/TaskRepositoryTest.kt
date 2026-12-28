package com.timewgui.domain.repository

import com.timewgui.domain.model.RecurrenceFrequency
import com.timewgui.domain.model.RecurrenceRule
import com.timewgui.domain.model.Task
import com.timewgui.domain.system.SharedLock
import com.timewgui.domain.system.configFile
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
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
    fun `changing again starts from the stored tasks`() = runBlocking {
        assertEquals(listOf("Old"), repo.change { it + task("1", "Old") }.getOrThrow().map { it.title })
        val stored = repo.change { tasks -> tasks.map { it.copy(title = "New") } + task("2", "Other") }.getOrThrow()

        assertEquals(listOf("New", "Other"), stored.map { it.title })
        assertEquals(stored, repo.read().getOrThrow())
        assertEquals(stored, repo.load())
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
    fun `an unreadable file is kept when tasks are changed`() = runBlocking {
        write("[{ broken")

        assertEquals(emptyList(), repo.load())
        val stored = repo.change { it + task("1") }.getOrThrow()

        assertEquals(listOf(task("1")), stored)
        assertEquals(stored, repo.read().getOrThrow())
        assertEquals("[{ broken", repo.unreadableFile?.readText())
    }

    @Test
    fun `an unreadable file that is not the one that was kept is not overwritten`() = runBlocking {
        write("[{ broken")
        repo.load()
        write("[{ broken by someone else")

        assertEquals(cantChange, repo.change { it + task("1") }.exceptionOrNull()?.message)
        assertEquals("[{ broken by someone else", file.readText())
    }

    @Test
    fun `a file that can't be read or copied is never overwritten`() {
        loadWithoutCopy()
        assertTrue(repo.save(emptyList()).isFailure, "must refuse")
        assertEquals("[{ broken", file.readText())
    }

    @Test
    fun `a change never overwrites a file that can't be read or copied`() = runBlocking {
        loadWithoutCopy()
        assertEquals(cantChange, repo.change { it + task("1") }.exceptionOrNull()?.message)
        assertEquals("[{ broken", file.readText())
    }

    @Test
    fun `tasks can be changed again once the file is repaired`() = runBlocking {
        loadWithoutCopy()
        write("""[{"id":"1","title":"Title","tag":"task:1","createdAt":0}]""")
        assertEquals(listOf(task("1"), task("2")), repo.change { it + task("2") }.getOrThrow())
    }

    @Test
    fun `a failed save is told and changes nothing`() {
        // A file where the folder should be
        File(home, ".config").writeText("")
        assertTrue(repo.save(emptyList()).isFailure, "must fail")
    }

    @Test
    fun `a failed change is told and changes nothing`() = runBlocking {
        repo.change { it + task("1") }.orFail()
        val before = file.readText()
        // Also without the lock file, which then can't be created
        configFile("tasks.lock").delete()
        inReadOnlyFolder {
            val message = repo.change { it + task("2") }.exceptionOrNull()?.message
            assertEquals("Your tasks can't be saved. Check the free space and the access rights of ${file.parentFile}.", message)
        }
        assertEquals(before, file.readText())
        assertEquals(listOf(file.name), folder())
    }

    @Test
    fun `without a usable lock file tasks can still be changed`() = runBlocking {
        configFile("tasks.lock").mkdirs()
        repo.change { it + task("1") }.orFail()
        assertEquals(listOf(task("1")), repo.read().getOrThrow())
    }

    @Test
    fun `nothing is changed while another program holds the lock`() = runBlocking {
        SharedLock(configFile("tasks.lock")).withLock {
            val message = TaskRepository(lockTimeout = 50.milliseconds).change { it + task("1") }.exceptionOrNull()?.message
            assertEquals("TimewGUI's data is in use by another program. Try again.", message)
            Result.success(Unit)
        }.getOrThrow()
        assertEquals(emptyList(), repo.read().getOrThrow())
    }

    @Test
    fun `two repositories lose nothing`() = runBlocking {
        withContext(Dispatchers.IO) {
            listOf("a", "b").map { name ->
                async {
                    val own = TaskRepository()
                    repeat(50) { i -> own.change { it + task("$name$i") }.orFail() }
                }
            }.awaitAll()
        }
        val expected = listOf("a", "b").flatMap { name -> List(50) { "$name$it" } }
        assertEquals(expected.sorted(), repo.read().getOrThrow().map { it.id }.sorted())
    }

    @Test
    fun `two repositories lose nothing without a usable lock file`() = runBlocking {
        configFile("tasks.lock").mkdirs()
        lateinit var second: Deferred<Result<List<Task>>>
        repo.change {
            second = async(Dispatchers.IO) { TaskRepository().change { it + task("2") } }
            // Long enough for the second to be through, if nothing held it back
            Thread.sleep(200)
            it + task("1")
        }.orFail()
        assertEquals(listOf(task("1"), task("2")), second.await().getOrThrow())
        assertEquals(listOf(task("1"), task("2")), repo.read().getOrThrow())
    }

    @Test
    fun `reading while the file is replaced never fails`() = runBlocking {
        repo.change { it + task("1") }.orFail()
        val done = AtomicBoolean()
        val reader = async(Dispatchers.IO) {
            val seen = mutableListOf<Result<List<Task>>>()
            while (!done.get()) seen += TaskRepository().read()
            seen
        }
        try {
            repeat(200) { i -> repo.change { listOf(task("1", "Title $i")) }.orFail() }
        } finally {
            done.set(true)
        }
        val results = reader.await()
        assertTrue(results.isNotEmpty(), "must have read")
        // A list without the task would mean that the file was missing for a moment
        assertEquals(emptyList(), results.filter { it.getOrNull()?.size != 1 })
    }

    @Test
    fun `fields of a newer version survive`() = runBlocking {
        write("""[{"id":"1","title":"Old","tag":"task:old","note":"gone","createdAt":0,"priority":"HIGH"},{"id":"2","title":"Two","tag":"task:two","createdAt":0}]""")

        repo.change { tasks -> tasks.map { if (it.id == "1") it.copy(title = "New", note = "") else it } + task("3") }.orFail()

        val stored = Json.parseToJsonElement(file.readText()).jsonArray.map { it.jsonObject }
        assertEquals(listOf("\"HIGH\"", null, null), stored.map { it["priority"]?.toString() })
        assertEquals(listOf("New", "Two", "Title"), repo.read().getOrThrow().map { it.title })
        // Back to its default, so it is no longer stored
        assertEquals("", repo.read().getOrThrow().first().note)
    }

    @Test
    fun `fields of a newer version survive in the rule of a repeating task`() = runBlocking {
        val rule = """{"frequency":"WEEKLY","daysOfWeek":[1],"interval":2}"""
        write((1..4).joinToString(",", "[", "]") { """{"id":"$it","title":"Title","tag":"task:$it","createdAt":0,"recurrenceRule":$rule}""" })

        repo.change { (untouched, renamed, moved, once) ->
            listOf(
                untouched,
                renamed.copy(title = "New"),
                moved.copy(recurrenceRule = RecurrenceRule(RecurrenceFrequency.DAILY)),
                once.copy(recurrenceRule = null)
            )
        }.orFail()

        val rules = Json.parseToJsonElement(file.readText()).jsonArray.map { it.jsonObject["recurrenceRule"]?.toString() }
        assertEquals(listOf(rule, rule, """{"frequency":"DAILY","interval":2}""", null), rules)
    }

    @Test
    fun `a task that didn't change is stored as it was`() = runBlocking {
        // A default that this version would leave out, but that may be another one in a newer version
        val stored = """{"id":"1","title":"Title","tag":"task:1","note":"","createdAt":0}"""
        write("[$stored]")
        repo.change { it + task("2") }.orFail()
        assertEquals(stored, Json.parseToJsonElement(file.readText()).jsonArray.first().toString())
    }

    @Test
    fun `an error while reading never makes the tasks start anew`() = runBlocking {
        repo.change { it + task("1") }.orFail()
        val before = file.readText()
        var fails = true
        val unlucky = object : TaskRepository() {
            override fun readText(file: File) = if (fails) throw IOException("Input/output error") else super.readText(file)
        }
        assertEquals(emptyList(), unlucky.load())
        assertEquals(before, unlucky.unreadableFile?.readText())

        assertEquals(cantChange, unlucky.change { it + task("2") }.exceptionOrNull()?.message)
        assertEquals(before, file.readText())

        fails = false
        assertEquals(listOf(task("1"), task("2")), unlucky.change { it + task("2") }.getOrThrow())
    }

    @Test
    fun `tasks can start anew when the file is not even text`() = runBlocking {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0)
        write("")
        file.writeBytes(bytes)

        assertEquals(emptyList(), repo.load())
        assertEquals(listOf(task("1")), repo.change { it + task("1") }.getOrThrow())
        assertContentEquals(bytes, repo.unreadableFile?.readBytes())
    }

    @Test
    fun `a file that can't be replaced for a moment is replaced after it`() = runBlocking {
        // A folder in its place, as only Windows refuses to replace a file that is open
        val stored = repo.change {
            file.mkdirs()
            launch(Dispatchers.IO) {
                delay(200)
                file.delete()
            }
            it + task("1")
        }.getOrThrow()
        assertEquals(stored, repo.read().getOrThrow())
    }

    @Test
    fun `a change that can't be stored leaves no temporary file`() = runBlocking {
        val message = repo.change { file.mkdirs(); it + task("1") }.exceptionOrNull()?.message
        assertEquals("Your tasks can't be saved. Check the free space and the access rights of ${file.parentFile}.", message)
        assertEquals(listOf(file.name), folder() - "tasks.lock")
    }

    @Test
    fun `a temporary file of another program is left alone`() = runBlocking {
        val other = configFile("tasks.json.tmp")
        write("[]")
        other.writeText("half writ")
        repo.change { it + task("1") }.orFail()
        assertEquals("half writ", other.readText())
    }

    @Test
    fun `read never touches an unreadable file`() = runBlocking {
        write("[{ broken")

        assertEquals("Your tasks couldn't be read. Check $file, then try again.", repo.read().exceptionOrNull()?.message)
        assertEquals(cantChange, repo.change { it + task("1") }.exceptionOrNull()?.message)

        assertEquals("[{ broken", file.readText())
        assertEquals(listOf(file.name), folder() - "tasks.lock")
    }

    @Test
    fun `a transform that throws changes nothing`() = runBlocking {
        repo.change { it + task("1") }.orFail()
        val before = file.readText()
        val error = IllegalStateException("This task was deleted in the meantime.")

        assertSame(error, repo.change { throw error }.exceptionOrNull())
        assertFailsWith<CancellationException> { repo.change { throw CancellationException() } }

        assertEquals(before, file.readText())
    }

    @Test
    fun `a change that changes nothing doesn't write`() = runBlocking {
        assertEquals(emptyList(), repo.change { it }.getOrThrow())
        assertNull(repo.stamp())

        // Not as the app would write it
        val text = """[ {"id":"1","title":"Title","tag":"task:1","createdAt":0} ]"""
        write(text)
        assertEquals(listOf(task("1")), repo.change { tasks -> tasks.map { it.copy() } }.getOrThrow())
        assertEquals(text, file.readText())
    }

    @Test
    fun `the stamp tells that the file changed`() = runBlocking {
        assertNull(repo.stamp())
        repo.change { it + task("1") }.orFail()
        val first = repo.stamp()
        assertEquals(FileStamp(file.lastModified(), file.length()), first)
        assertEquals(first, repo.stamp())

        repo.change { it + task("2") }.orFail()
        assertNotEquals(first, repo.stamp())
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

    private fun task(id: String, title: String = "Title") = Task(id = id, title = title, tag = "task:$id", createdAt = 0)

    private fun Result<*>.orFail() {
        exceptionOrNull()?.let { throw it }
    }

    private val cantChange get() = "Your tasks can't be changed, because $file couldn't be read. Check it, then try again."

    private fun write(text: String) {
        file.parentFile.mkdirs()
        file.writeText(text)
    }

    private fun folder() = file.parentFile.list().orEmpty().toList()

    /** Skips the test where the folder stays writable, as on Windows or for root. */
    private inline fun inReadOnlyFolder(block: () -> Unit) {
        val folder = file.parentFile
        try {
            assumeTrue(folder.setWritable(false) && !File(folder, "x").runCatching { createNewFile() }.getOrDefault(false))
            block()
        } finally {
            folder.setWritable(true)
        }
    }

    /** Leaves the repository with an unreadable file of which there is no copy. */
    private fun loadWithoutCopy() {
        write("[{ broken")
        inReadOnlyFolder { assertEquals(emptyList(), repo.load()) }
    }

    private fun assertTrue(condition: Boolean, message: String) {
        kotlin.test.assertTrue(condition, message)
    }
}
