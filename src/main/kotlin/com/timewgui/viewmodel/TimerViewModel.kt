package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.Interval
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class TimerViewModel(
    private val timewCli: TimewCli,
    private val onError: (String) -> Unit = {}
) {
    var activeInterval: Interval? by mutableStateOf(null)
        private set

    var elapsedTime: Duration by mutableStateOf(Duration.ZERO)
        private set

    val isRunning: Boolean
        get() = activeInterval != null

    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.Main.immediate)
    private var tickJob: Job? = null
    private var pollFailed = false

    init {
        scope.launch {
            // Also notices timers started or stopped in the terminal
            while (isActive) {
                loadActiveState()
                delay(POLL_INTERVAL)
            }
        }
    }

    fun startTimer(tags: List<String> = emptyList()) {
        scope.launch { start(tags).onFailure { e -> onError(e.message ?: "Failed to start timer") } }
    }

    /**
     * Starts a timer now or at [startTime] ("HH:mm"). The caller tells the user about a failure.
     * Goes on when the caller is cancelled, so that the shown state always follows.
     */
    suspend fun start(tags: List<String>, startTime: String? = null): Result<Unit> = scope.async {
        timewCli.start(tags = tags, startTime = startTime).onSuccess { loadActiveState() }.map { }
    }.await()

    fun stopTimer() {
        scope.launch {
            timewCli.stop()
                .onSuccess { loadActiveState() }
                .onFailure { e ->
                    // Not an error if the timer was already stopped outside the app
                    val stillRunning = timewCli.getActiveInterval().getOrNull() != null
                    if (stillRunning) onError(e.message ?: "Failed to stop timer")
                    loadActiveState()
                }
        }
    }

    fun continueTimer(interval: Interval) {
        scope.launch {
            timewCli.onInterval(interval) { timewCli.continueTracking(it) }
                .onSuccess { loadActiveState() }
                .onFailure { e -> onError(e.message ?: "Failed to continue timer") }
        }
    }

    fun refreshActiveState() {
        scope.launch { loadActiveState() }
    }

    private suspend fun loadActiveState() {
        timewCli.getActiveInterval()
            .onSuccess { interval ->
                pollFailed = false
                activeInterval = interval
                tickJob?.cancel()
                if (interval == null) elapsedTime = Duration.ZERO else tick(interval)
            }
            .onFailure { e ->
                // Once is enough when every poll fails
                if (!pollFailed) onError(e.message ?: "Failed to get active state")
                pollFailed = true
            }
    }

    fun cancel() = job.cancel()

    private fun tick(interval: Interval) {
        tickJob = scope.launch {
            while (isActive) {
                elapsedTime = Clock.System.now() - interval.start
                delay(1.seconds)
            }
        }
    }

    private companion object {
        val POLL_INTERVAL = 10.seconds
    }
}
