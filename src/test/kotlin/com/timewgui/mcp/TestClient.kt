package com.timewgui.mcp

import com.timewgui.InMemoryPreferences
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.repository.TaskRepository
import com.timewgui.domain.settings.SettingKeys
import com.timewgui.domain.settings.StoredSettings
import com.timewgui.viewmodel.StubTimewCli
import io.modelcontextprotocol.kotlin.sdk.ExperimentalMcpApi
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.testing.ChannelTransport
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import java.io.File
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

internal fun testContext(
    timew: TimewCli = StubTimewCli(),
    settings: StoredSettings = testPreferences().let { StoredSettings { it } },
    clock: Clock = Clock.System,
    zone: TimeZone = TimeZone.of("Europe/Berlin"),
    database: TimewDatabase = TimewDatabase(emptyMap(), File("no-home")),
) = ToolContext(timew, TaskRepository(), settings, clock, { zone }, database)

/** The only text of the answer. */
internal val CallToolResult.text: String get() = (content.single() as TextContent).text
