package com.timewgui.mcp

import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.io.TempDir

/** The server as an AI app sees it: lines that go in and come out. */
class StdioTransportTest {

    @TempDir
    lateinit var home: File

    private val stdin = PipedOutputStream()

    /** What the server writes, line by line, until it is [broken] or [unread]. */
    private val answers = Channel<String>(Channel.UNLIMITED)
    private val broken = AtomicBoolean()
    private val unread = AtomicBoolean()
    private val writeBlocks = CompletableDeferred<Unit>()
    private val readAgain = CountDownLatch(1)
    private val stdout = object : OutputStream() {
        private val line = ByteArrayOutputStream()

        override fun write(byte: Int) {
            if (broken.get()) throw IOException("Broken pipe")
            if (unread.get()) {
                writeBlocks.complete(Unit)
                readAgain.await()
            }
            if (byte == '\n'.code) answers.trySend(line.toString(Charsets.UTF_8)).also { line.reset() } else line.write(byte)
        }
    }

    @AfterTest
    fun releaseBlockedWrites() = readAgain.countDown()

    /** Interruptible, as it waits for a server that doesn't read. */
    private suspend fun send(vararg lines: String) = runInterruptible(Dispatchers.IO) {
        stdin.write(lines.joinToString("") { "$it\n" }.toByteArray())
        stdin.flush()
    }

    private fun call(id: Int, tool: String) =
        """{"jsonrpc":"2.0","id":$id,"method":"tools/call","params":{"name":"$tool","arguments":{}}}"""

    /** Runs the server with a tool for each of [tools] and connects to it. */
    private fun test(
        context: ToolContext = testContext(home), tools: Map<String, Pair<ToolKind, suspend () -> Unit>>,
        answerLimit: Duration = 30.seconds, maxLineSize: Int = 1000,
        block: suspend CoroutineScope.(serving: Job) -> Unit
    ) = runBlocking {
        val server = createServer(context).apply {
            for ((name, tool) in tools) {
                val (kind, run) = tool
                tool(context, name, kind, "For tests.", ToolSchema()) {
                    run()
                    JsonPrimitive("$name is done ✓ café 日本")
                }
            }
        }
        val input = PipedInputStream(stdin)
        val serving = launch(Dispatchers.IO) { server.serve(context, StdioTransport(input, stdout, answerLimit, maxLineSize)) }
        withTimeout(30.seconds) {
            send(
                """{"jsonrpc":"2.0","id":0,"method":"initialize","params":{"protocolVersion":"2025-06-18",""" +
                    """"capabilities":{},"clientInfo":{"name":"test","version":"1"}}}""",
                """{"jsonrpc":"2.0","method":"notifications/initialized"}"""
            )
            assertContains(answers.receive(), """"name":"timewgui"""")
            block(serving)
        }
    }

    @Test
    fun `the server ends when stdin closes`() = test(tools = emptyMap()) { serving ->
        stdin.close()
        serving.join()
    }

    @Test
    fun `running calls are answered after stdin closed`() {
        val started = Channel<Unit>(Channel.UNLIMITED)
        val mayGoOn = CompletableDeferred<Unit>()
        val run: suspend () -> Unit = { started.send(Unit); mayGoOn.await() }
        test(tools = mapOf("look" to (ToolKind.LOOK to run), "change" to (ToolKind.CHANGE to run))) { serving ->
            send(call(1, "look"), call(2, "change"))
            stdin.close()
            repeat(2) { started.receive() }
            assertFalse(serving.isCompleted)

            mayGoOn.complete(Unit)

            serving.join()
            val texts = List(2) { answers.receive() }.sorted()
            assertContains(texts[0], "look is done")
            assertContains(texts[1], "change is done")
        }
    }

    @Test
    fun `calls sent just before stdin closes are answered`() =
        test(tools = mapOf("look" to (ToolKind.LOOK to {}))) { serving ->
            send(*Array(20) { call(it + 1, "look") })
            stdin.close()
            serving.join()

            assertEquals(20, List(20) { answers.receive() }.toSet().size)
        }

    @Test
    fun `a change is finished although an answer can't be written`() {
        val started = CompletableDeferred<Unit>()
        val mayGoOn = CompletableDeferred<Unit>()
        val finished = AtomicBoolean()
        val change: suspend () -> Unit = {
            started.complete(Unit)
            mayGoOn.await()
            finished.set(true)
        }
        val context = testContext(home)
        val lookStarted = CompletableDeferred<Unit>()
        val lookEnded = CompletableDeferred<Unit>()
        val look: suspend () -> Unit = {
            try {
                lookStarted.complete(Unit)
                awaitCancellation()
            } finally {
                lookEnded.complete(Unit)
            }
        }
        test(
            context,
            mapOf("change" to (ToolKind.CHANGE to change), "look" to (ToolKind.LOOK to look), "fast" to (ToolKind.LOOK to {}))
        ) { serving ->
            send(call(1, "change"), call(2, "look"))
            started.await()
            lookStarted.await()
            broken.set(true)
            // Its answer hits the closed stdout, which ends the session
            send(call(3, "fast"))
            lookEnded.await()
            assertFalse(serving.isCompleted)

            mayGoOn.complete(Unit)

            serving.join()
            assertTrue(finished.get())
        }
    }

    @Test
    fun `a cancelled call doesn't keep the server from ending`() {
        val started = CompletableDeferred<Unit>()
        val look: suspend () -> Unit = {
            started.complete(Unit)
            awaitCancellation()
        }
        test(tools = mapOf("look" to (ToolKind.LOOK to look))) { serving ->
            send(call(1, "look"))
            started.await()
            send("""{"jsonrpc":"2.0","method":"notifications/cancelled","params":{"requestId":1}}""")
            stdin.close()
            serving.join()
        }
    }

    @Test
    fun `a line that is no message is skipped`() = test(tools = mapOf("look" to (ToolKind.LOOK to {}))) { serving ->
        send("not JSON", "", call(1, "look"))
        assertContains(answers.receive(), "look is done")
        stdin.close()
        serving.join()
    }

    @Test
    fun `texts in every script arrive`() = test(tools = mapOf("look" to (ToolKind.LOOK to {}))) {
        send(call(1, "look"))
        assertContains(answers.receive(), "look is done ✓ café 日本")
        stdin.close()
    }

    @Test
    fun `the server ends although nobody reads its answers`() =
        test(tools = mapOf("look" to (ToolKind.LOOK to {})), answerLimit = 50.milliseconds) { serving ->
            unread.set(true)
            // More than the SDK runs at once
            send(*Array(500) { call(it + 1, "look") })
            stdin.close()
            serving.join()
        }

    @Test
    fun `the server ends although nobody reads the answers before the session is set up`() = runBlocking {
        val context = testContext(home)
        val input = PipedInputStream(stdin)
        val serving = launch(Dispatchers.IO) {
            createServer(context).serve(context, StdioTransport(input, stdout, 50.milliseconds))
        }
        unread.set(true)
        withTimeout(30.seconds) {
            send(call(1, "get_status"), call(2, "get_status"))
            stdin.close()
            serving.join()
        }
    }

    @Test
    fun `a change is finished although nobody reads the answers`() {
        val mayGoOn = CompletableDeferred<Unit>()
        val finished = AtomicBoolean()
        val lookEnded = CompletableDeferred<Unit>()
        val change: suspend () -> Unit = {
            mayGoOn.await()
            finished.set(true)
        }
        val look: suspend () -> Unit = {
            try {
                awaitCancellation()
            } finally {
                lookEnded.complete(Unit)
            }
        }
        test(
            tools = mapOf(
                "change" to (ToolKind.CHANGE to change), "look" to (ToolKind.LOOK to look), "fast" to (ToolKind.LOOK to {})
            ),
            answerLimit = 50.milliseconds
        ) { serving ->
            unread.set(true)
            send(call(1, "change"), call(2, "look"), call(3, "fast"))
            writeBlocks.await()
            stdin.close()
            // The limit is over and the session closed
            lookEnded.await()
            assertFalse(serving.isCompleted)

            mayGoOn.complete(Unit)

            serving.join()
            assertTrue(finished.get())
        }
    }

    @Test
    fun `an unexpected exception while reading closes the connection`() = runBlocking {
        // Of all exceptions the one that coroutines don't report, which would fail another test
        val input = object : InputStream() {
            override fun read(): Int = throw CancellationException("Unexpected")
        }
        val closed = CompletableDeferred<Unit>()
        val transport = StdioTransport(input, stdout)
        transport.onClose { closed.complete(Unit) }

        transport.start()

        withTimeout(10.seconds) { closed.await() }
    }

    @Test
    fun `a line that is too long is skipped and reported`() {
        val mayGoOn = CompletableDeferred<Unit>()
        val slow: suspend () -> Unit = { mayGoOn.await() }
        val (_, log) = withStderr {
            test(tools = mapOf("slow" to (ToolKind.LOOK to slow), "look" to (ToolKind.LOOK to {}))) { serving ->
                // The next call follows in the same piece of input
                send(call(1, "slow"), call(2, "x".repeat(1000)), call(3, "look"))
                assertContains(answers.receive(), """"id":3""")
                mayGoOn.complete(Unit)
                assertContains(answers.receive(), """"id":1""")
                stdin.close()
                serving.join()
            }
        }
        assertEquals("Skipped a message of more than 1000 bytes.", log.trim())
    }
}
