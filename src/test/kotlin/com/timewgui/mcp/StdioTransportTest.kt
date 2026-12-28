package com.timewgui.mcp

import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import java.io.IOException
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive

/** The server as an AI app sees it: lines that go in and come out. */
class StdioTransportTest {

    private val stdin = PipedOutputStream()

    /** What the server writes, line by line, until [broken]. */
    private val answers = Channel<String>(Channel.UNLIMITED)
    private val broken = AtomicBoolean()
    private val stdout = object : OutputStream() {
        private val line = StringBuilder()

        override fun write(byte: Int) {
            if (broken.get()) throw IOException("Broken pipe")
            if (byte == '\n'.code) answers.trySend(line.toString()).also { line.clear() } else line.append(byte.toChar())
        }
    }

    private fun send(vararg lines: String) {
        stdin.write(lines.joinToString("") { "$it\n" }.toByteArray())
        stdin.flush()
    }

    private fun call(id: Int, tool: String) =
        """{"jsonrpc":"2.0","id":$id,"method":"tools/call","params":{"name":"$tool","arguments":{}}}"""

    /** Runs the server with a tool for each of [tools] and connects to it. */
    private fun test(
        context: ToolContext = testContext(), tools: Map<String, Pair<ToolKind, suspend () -> Unit>>,
        block: suspend CoroutineScope.(serving: Job) -> Unit
    ) = runBlocking {
        val server = createServer(context).apply {
            for ((name, tool) in tools) {
                val (kind, run) = tool
                tool(context, name, kind, "For tests.", ToolSchema()) {
                    run()
                    JsonPrimitive("$name is done")
                }
            }
        }
        val input = PipedInputStream(stdin)
        val serving = launch(Dispatchers.IO) { server.serve(context, StdioTransport(input, stdout)) }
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
        val context = testContext()
        val lookEnded = CompletableDeferred<Unit>()
        val look: suspend () -> Unit = {
            try {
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
}
