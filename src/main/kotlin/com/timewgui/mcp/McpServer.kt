package com.timewgui.mcp

import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.cli.TimewException
import com.timewgui.domain.repository.TaskRepository
import com.timewgui.domain.settings.StoredSettings
import com.timewgui.domain.system.SharedLock
import com.timewgui.domain.system.appVersion
import com.timewgui.domain.system.configFile
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.shared.Transport
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlin.system.exitProcess
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private const val INSTRUCTIONS =
    "TimewGUI tracks the user's working time and tasks. Look before you change anything. Use existing tags. " +
        "Ask before you delete. Times are local. A gap between entries may be a break: ask, don't assume. " +
        "When you mention the overtime balance, also mention workdays without tracked time. If absence.io is on, " +
        "these may be absences that haven't been synced yet."

/** Answers an AI app over stdin and stdout, until that app closes stdin. Then ends the process. */
fun runMcpServer() {
    // Only protocol messages may reach stdout, so whatever a library prints goes to stderr
    System.setOut(System.err)
    System.setProperty("java.awt.headless", "true")
    // The SDK logs through these two, which otherwise announce themselves
    System.setProperty("kotlin-logging.logStartupMessage", "false")
    System.setProperty("slf4j.internal.verbosity", "ERROR")

    val context = ToolContext(
        timew = TimewCli(sharedLock = SharedLock(configFile("timew.lock"), 30.seconds)),
        tasks = TaskRepository(),
        settings = StoredSettings.ofApp(),
        clock = Clock.System,
        zone = TimeZone::currentSystemDefault,
        database = TimewDatabase(System.getenv(), File(System.getProperty("user.home")))
    )
    context.changes.finishBeforeShutdown()
    // Not System.out, which hides that nobody reads it anymore
    val transport = StdioTransport(System.`in`, FileOutputStream(FileDescriptor.out))
    runBlocking { createServer(context).serve(context, transport) }
    // Even if some thread is left, such as one that is still blocked by stdin or stdout
    exitProcess(0)
}

internal fun createServer(context: ToolContext): Server = Server(
    Implementation("timewgui", appVersion),
    ServerOptions(ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false))),
    INSTRUCTIONS
) {
    tool(context, "get_status", ToolKind.LOOK, "Returns the version of TimewGUI.", ToolSchema()) {
        buildJsonObject { put("version", appVersion) }
    }
}

/** Returns once [transport] is closed and no change is running anymore. */
internal suspend fun Server.serve(context: ToolContext, transport: Transport) {
    val closed = CompletableDeferred<Unit>()
    // Before connecting, as stdin may already be closed
    transport.onClose { closed.complete(Unit) }
    // The AI app gets no answer to such a message, and would find no reason for it
    transport.onError { if (it is LineTooLongException) System.err.println(it.message) }
    createSession(transport)
    closed.await()
    context.changes.awaitEnd()
}

/** What a tool does to the user's data. */
enum class ToolKind(readOnly: Boolean, destructive: Boolean) {
    LOOK(readOnly = true, destructive = false),
    CHANGE(readOnly = false, destructive = false),
    DESTRUCTIVE(readOnly = false, destructive = true);

    internal val hints = ToolAnnotations(readOnlyHint = readOnly, destructiveHint = destructive, openWorldHint = false)
}

/**
 * Adds a tool. The only way to do that, as this is where AI access is checked, before anything else. [run] gets [input]
 * without unknown fields. It may throw a [ToolError], and unless it only looks it is never cut off.
 */
internal fun Server.tool(
    context: ToolContext, name: String, kind: ToolKind, description: String, input: ToolSchema,
    run: suspend (ToolInput) -> JsonElement
) = addTool(name, description, input, toolAnnotations = kind.hints) { request ->
    if (!context.allowsAccess()) return@addTool failure("AI access is off. Turn it on in TimewGUI under Settings, AI access.")
    try {
        input.refuseUnknownFields(request.arguments)
        val toolInput = ToolInput(request.arguments, context.zone())
        val result = if (kind == ToolKind.LOOK) run(toolInput) else context.changes.runToEnd { run(toolInput) }
        CallToolResult(listOf(TextContent(result.toString())))
    } catch (e: ToolError) {
        failure(e.message)
    } catch (e: TimewException) {
        failure(e.message)
    } catch (e: Throwable) {
        // A cancelled call gets no answer, but a tool may also have run out of a time limit of its own
        if (e is CancellationException) currentCoroutineContext().ensureActive()
        System.err.println("The tool $name failed: ${e.stackTraceToString()}")
        failure("Something went wrong in TimewGUI.")
    }
}

/** Off as well if it can't be found out. */
private suspend fun ToolContext.allowsAccess(): Boolean = withContext(Dispatchers.IO) {
    runCatching { settings.refresh() && settings.aiAccess }.getOrDefault(false)
}

private fun failure(message: String?) = CallToolResult(listOf(TextContent(message.orEmpty())), isError = true)
