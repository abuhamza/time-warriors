package com.timewgui.mcp

import io.modelcontextprotocol.kotlin.sdk.shared.AbstractTransport
import io.modelcontextprotocol.kotlin.sdk.shared.ReadBuffer
import io.modelcontextprotocol.kotlin.sdk.shared.TransportSendOptions
import io.modelcontextprotocol.kotlin.sdk.shared.serializeMessage
import io.modelcontextprotocol.kotlin.sdk.types.CancelledNotificationParams
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCError
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCMessage
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCNotification
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCRequest
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCResponse
import io.modelcontextprotocol.kotlin.sdk.types.McpJson
import io.modelcontextprotocol.kotlin.sdk.types.Method
import io.modelcontextprotocol.kotlin.sdk.types.RequestId
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * Exchanges messages with an AI app, one per line. It closes once [input] has ended and every call is answered, though at
 * most [answerLimit] after the end, as nobody may read the answers. It also closes when [output] can't be written to
 * anymore. The one of the SDK closes with [input] and drops the answers of running calls.
 */
internal class StdioTransport(
    input: InputStream,
    private val output: OutputStream,
    private val answerLimit: Duration = 10.seconds,
    private val maxLineSize: Int = 16 * 1024 * 1024
) : AbstractTransport() {
    private val input = input.buffered()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Has no limit, so that reading goes on and finds the end of [input] also while writing is blocked. */
    private val outgoing = Channel<Outgoing>(Channel.UNLIMITED)
    private val unanswered = MutableStateFlow(emptySet<RequestId>())

    private class Outgoing(val message: JSONRPCMessage, val line: ByteArray)

    override suspend fun start() {
        scope.launch { writeAll() }
        scope.launch {
            try {
                try {
                    receiveAll()
                } catch (e: IOException) {
                    // As good as its end
                    invokeOnErrorCallback(e)
                }
                withTimeoutOrNull(answerLimit) { unanswered.first { it.isEmpty() } }
            } finally {
                close()
            }
        }
    }

    private suspend fun receiveAll() {
        val received = ReadBuffer()
        while (true) {
            val line = try {
                readLine() ?: return
            } catch (e: LineTooLongException) {
                invokeOnErrorCallback(e)
                continue
            }
            received.append(line)
            // Null if the line is blank or no message
            receive(received.readMessage() ?: continue)
        }
    }

    /** The next line with its end, or null if there is none. */
    private fun readLine(): ByteArray? {
        val line = ByteArrayOutputStream()
        var size = 0L
        while (true) {
            val byte = input.read()
            if (byte < 0) return null
            size++
            // The rest of a line that is too long is read, but not kept
            if (size <= maxLineSize) line.write(byte)
            if (byte == '\n'.code) return if (size <= maxLineSize) line.toByteArray() else throw LineTooLongException(maxLineSize)
        }
    }

    private suspend fun receive(message: JSONRPCMessage) {
        if (message is JSONRPCRequest) unanswered.update { it + message.id }
        try {
            _onMessage(message)
            // A cancelled call gets no answer
            if (message is JSONRPCNotification && message.method == Method.Defined.NotificationsCancelled.value) {
                val params = message.params?.let { McpJson.decodeFromJsonElement<CancelledNotificationParams>(it) }
                unanswered.update { it - setOfNotNull(params?.requestId) }
            }
        } catch (e: Exception) {
            // One bad message doesn't end the session
            currentCoroutineContext().ensureActive()
            invokeOnErrorCallback(e)
        }
    }

    /** Doesn't wait until [message] is written. */
    override suspend fun send(message: JSONRPCMessage, options: TransportSendOptions?) {
        val accepted = outgoing.trySend(Outgoing(message, serializeMessage(message).toByteArray())).isSuccess
        if (!accepted) throw IOException("The connection to the AI app is closed")
    }

    private suspend fun writeAll() {
        try {
            for (next in outgoing) {
                output.write(next.line)
                output.flush()
                when (val message = next.message) {
                    is JSONRPCResponse -> unanswered.update { it - message.id }
                    is JSONRPCError -> unanswered.update { it - setOfNotNull(message.id) }
                    else -> {}
                }
            }
        } catch (e: IOException) {
            invokeOnErrorCallback(e)
            close()
        }
    }

    /** Leaves both streams open: closing them could wait for a read or write that is still blocked. */
    override suspend fun close() {
        scope.cancel()
        outgoing.close()
        invokeOnCloseCallback()
    }
}

/** Its message was skipped. */
internal class LineTooLongException(maxSize: Int) : IOException("Skipped a message of more than $maxSize bytes.")
