package com.timewgui.mcp

import com.timewgui.InMemoryPreferences
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.repository.TaskRepository
import com.timewgui.domain.settings.SettingKeys
import com.timewgui.domain.settings.StoredSettings
import com.timewgui.domain.system.SharedLock
import com.timewgui.viewmodel.StubTimewCli
import io.modelcontextprotocol.kotlin.sdk.ExperimentalMcpApi
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.testing.ChannelTransport
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.util.prefs.Preferences
import kotlin.time.Clock
import kotlinx.datetime.TimeZone

/** Connects the client of the SDK to the server, which gets [moreTools] besides its own. */
@OptIn(ExperimentalMcpApi::class)
internal suspend fun testClient(context: ToolContext, moreTools: Server.() -> Unit = {}): Client {
    val (clientTransport, serverTransport) = ChannelTransport.createLinkedPair()
    createServer(context).apply(moreTools).createSession(serverTransport)
    return Client(Implementation("test", "1")).apply { connect(clientTransport) }
}

/** Settings of their own, in memory. */
internal fun testPreferences(aiAccess: Boolean = true): Preferences =
    InMemoryPreferences(null, "").apply { putBoolean(SettingKeys.AI_ACCESS, aiAccess) }

/**
 * Everything it stores is in [home], a temporary folder of the test: the tasks, the database of `timew`, which exists,
 * and the lock file, which [timew] gets.
 */
internal fun testContext(
    home: File,
    timew: (SharedLock) -> TimewCli = { StubTimewCli() },
    settings: StoredSettings = testPreferences().let { StoredSettings { it } },
    clock: Clock = Clock.System,
    zone: TimeZone = TimeZone.of("Europe/Berlin"),
) = ToolContext(
    timew(SharedLock(File(home, "timew.lock"))),
    TaskRepository { File(home, it) },
    settings,
    clock,
    { zone },
    TimewDatabase(mapOf("TIMEWARRIORDB" to File(home, "timewarrior").apply { mkdirs() }.path), home)
)

/** The only text of the answer. */
internal val CallToolResult.text: String get() = (content.single() as TextContent).text

/** The result of [block] and what was written to stderr meanwhile. */
internal inline fun <T> withStderr(block: () -> T): Pair<T, String> {
    val original = System.err
    val written = ByteArrayOutputStream()
    System.setErr(PrintStream(written, true))
    try {
        return block() to written.toString()
    } finally {
        System.setErr(original)
    }
}
