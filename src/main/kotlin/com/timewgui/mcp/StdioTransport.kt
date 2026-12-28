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
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.decodeFromJsonElement

/**
 * Exchanges messages with an AI app, one per line. It closes once [input] has ended and every call is answered, or when
 * [output] can't be written to anymore. The one of the SDK closes with [input] and drops the answers of running calls.
 */
internal class StdioTransport(private val input: InputStream, private val output: OutputStream) : AbstractTransport() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writing = Mutex()
    private val unanswered = MutableStateFlow(emptySet<RequestId>())

    override suspend fun start() {
        scope.launch {
            try {
                receiveAll()
                unanswered.first { it.isEmpty() }
            } catch (e: IOException) {
                invokeOnErrorCallback(e)
            } finally {
                close()
            }
        }
    }

    private suspend fun receiveAll() {
        val received = ReadBuffer()
        val chunk = ByteArray(8192)
        while (true) {
            val size = input.read(chunk)
            if (size < 0) return
            received.append(chunk.copyOf(size))
            while (true) receive(received.readMessage() ?: break)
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

    override suspend fun send(message: JSONRPCMessage, options: TransportSendOptions?) {
        val line = serializeMessage(message).toByteArray()
        try {
            writing.withLock {
                withContext(Dispatchers.IO) {
                    output.write(line)
                    output.flush()
                }
            }
        } catch (e: IOException) {
            close()
            throw e
        }
        when (message) {
            is JSONRPCResponse -> unanswered.update { it - message.id }
            is JSONRPCError -> unanswered.update { it - setOfNotNull(message.id) }
            else -> {}
        }
    }

    /** Leaves both streams open: closing [input] would wait for a read that is still blocked. */
    override suspend fun close() {
        scope.cancel()
        invokeOnCloseCallback()
    }
}
