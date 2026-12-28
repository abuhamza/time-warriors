package com.timewgui.mcp

import com.timewgui.domain.system.appVersion
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.StdioServerTransport
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.io.asSink
import kotlinx.io.asSource
import kotlinx.io.buffered

/** Answers an AI app over stdin and stdout, until that app closes stdin. */
fun runMcpServer() {
    // Only protocol messages may reach stdout, so whatever a library prints goes to stderr
    val protocolOut = System.out
    System.setOut(System.err)
    System.setProperty("java.awt.headless", "true")

    runBlocking {
        val closed = CompletableDeferred<Unit>()
        val transport = StdioServerTransport(System.`in`.asSource().buffered(), protocolOut.asSink().buffered())
        // Before connecting, as stdin may already be closed
        transport.onClose { closed.complete(Unit) }
        createServer().createSession(transport)
        closed.await()
    }
}

internal fun createServer(): Server = Server(
    Implementation("timewgui", appVersion),
    ServerOptions(ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false)))
) {
    addTool(name = "get_status", description = "Returns the version of TimewGUI.") {
        CallToolResult(listOf(TextContent("TimewGUI $appVersion")))
    }
}
