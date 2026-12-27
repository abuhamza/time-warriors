package com.timewgui.domain.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.time.Duration

class AbsenceIoClient(
    private val keyId: String,
    private val keySecret: String
) {
    private val httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build()
    private val json = Json { ignoreUnknownKeys = true }

    private val host = "app.absence.io"
    private val baseUrl = "https://$host"

    suspend fun fetchAbsences(from: LocalDate, to: LocalDate): Result<List<AbsenceEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = absenceQuery(keyId, from, to)

                val parsed = post("/api/v2/absences", body)
                val response = json.decodeFromString<AbsenceResponse>(parsed)
                // Filter: approved + not countsAsWork (excludes "mobile Arbeit" / home office)
                response.data.filter { entry ->
                    entry.forwardHistory.any { it.action == "approved" } &&
                        entry.reason?.countsAsWork != true
                }
            }
        }

    suspend fun testConnection(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = """{"skip": 0, "limit": 1, "filter": {"assignedToId": "$keyId"}}"""
            val parsed = post("/api/v2/absences", body)
            val response = json.decodeFromString<AbsenceResponse>(parsed)
            if (response.totalCount < 0) error("Unexpected response")
        }
    }

    private fun post(path: String, body: String): String {
        val contentType = "application/json"
        val authHeader = HawkAuth.generateHeader(
            id = keyId,
            key = keySecret,
            method = "POST",
            path = path,
            host = host,
            port = 443,
            contentType = contentType,
            payload = body
        )

        val request = HttpRequest.newBuilder()
            .uri(URI.create("$baseUrl$path"))
            .timeout(Duration.ofSeconds(30))
            .header("Content-Type", contentType)
            .header("Authorization", authHeader)
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()

        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in 200..299) {
            throw AbsenceIoStatusException(response.statusCode())
        }
        return response.body()
    }
}

/** Asks for every absence with at least one day between [from] and [to], so also for one that isn’t over yet. */
internal fun absenceQuery(keyId: String, from: LocalDate, to: LocalDate): String =
    // The API key ID doubles as the user's ID in absence.io.
    // Filter by assignedToId to get only this user's absences (not the whole company).
    """
    {
      "skip": 0,
      "limit": 1000,
      "filter": {
        "assignedToId": "$keyId",
        "start": { "${'$'}lte": "${to}T23:59:59.999Z" },
        "end": { "${'$'}gte": "${from}T00:00:00.000Z" }
      },
      "relations": ["reasonId"]
    }
    """.trimIndent()

class AbsenceIoStatusException(val status: Int) : IOException("absence.io API returned $status")

/** Says in words what went wrong. Never repeats the message of an unknown error, as it may contain the request's credentials. */
fun absenceErrorText(error: Throwable): String = when {
    error is AbsenceIoStatusException && error.status in listOf(401, 403) -> "absence.io doesn\u2019t accept this key ID and secret."
    error is AbsenceIoStatusException -> "absence.io answered with error ${error.status}. Try again later."
    error is HttpTimeoutException -> "absence.io didn\u2019t answer in time. Try again later."
    error is IOException -> "absence.io can\u2019t be reached. Check the internet connection."
    error is SerializationException -> "absence.io sent an answer this version can\u2019t read."
    else -> "The request couldn\u2019t be sent. Check the key ID and secret."
}

@Serializable
data class AbsenceResponse(
    val data: List<AbsenceEntry> = emptyList(),
    val totalCount: Int = 0
)

@Serializable
data class AbsenceEntry(
    @SerialName("_id") val id: String = "",
    val start: String = "",
    val end: String = "",
    val assignedToId: String = "",
    val reason: AbsenceReason? = null,
    val reasonId: String? = null,
    val daysCount: Double = 0.0,
    val forwardHistory: List<ForwardHistoryEntry> = emptyList()
)

@Serializable
data class ForwardHistoryEntry(
    val action: String = "",
    val admin: String = "",
    val date: String = ""
)

@Serializable
data class AbsenceReason(
    @SerialName("_id") val id: String = "",
    val name: String = "",
    val countsAsWork: Boolean = false
)
