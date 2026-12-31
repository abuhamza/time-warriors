package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.Interval
import com.timewgui.domain.text.ErrorTexts
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.asPhrase
import com.timewgui.domain.text.reasonIn
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class TimerViewModel(
    private val timewCli: TimewCli,
    /** For what goes wrong while something is loaded that the user didn't ask for. */
    private val onLoadError: ((Phrase) -> Unit)? = null,
    private val onError: (Phrase) -> Unit = {}
) {
    var activeInterval: Interval? by mutableStateOf(null)
        private set

    /** In whole minutes, as it is shown, so that the window isn't drawn again every second. */
    var elapsedTime: Duration by mutableStateOf(Duration.ZERO)
        private set

    val isRunning: Boolean
        get() = activeInterval != null

    /** True while timew can't be asked. Then [activeInterval] may be out of date, and null doesn't mean that none runs. */
    var loadFailed: Boolean by mutableStateOf(false)
        private set

    /** False until timew has answered for the first time, or failed to. */
    var hasAnswered: Boolean by mutableStateOf(false)
        private set

    var isStopping: Boolean by mutableStateOf(false)
        private set

    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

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
        scope.launch { start(tags).onFailure { e -> onError(e.reasonIn(ErrorTexts::timerNotStarted)) } }
    }

    /**
     * Starts a timer now or at [startTime] ("HH:mm"). The caller tells the user about a failure.
     * Goes on when the caller is cancelled, so that the shown state always follows.
     */
    suspend fun start(tags: List<String>, startTime: String? = null): Result<Unit> = scope.async {
        timewCli.start(tags = tags, startTime = startTime).onSuccess { loadActiveState() }.map { }
    }.await()

    /** Stops the running timer. If [shown] is given, only that one, as another may have been started elsewhere since. */
    fun stopTimer(shown: Interval? = null) {
        if (isStopping) return
        isStopping = true
        scope.launch {
            (if (shown == null) timewCli.stop() else timewCli.stopIfRunning(shown))
                .onSuccess { loadActiveState() }
                .onFailure { e ->
                    loadActiveState()
                    // Not an error if the timer was already stopped outside the app
                    if (isRunning || loadFailed) onError(e.reasonIn(ErrorTexts::timerNotStopped))
                }
            isStopping = false
        }
    }

    fun continueTimer(interval: Interval) {
        scope.launch {
            timewCli.onInterval(interval) { timewCli.continueTracking(it) }
                .onSuccess { loadActiveState() }
                .onFailure { e -> onError(e.reasonIn(ErrorTexts::timerNotStarted)) }
        }
    }

    fun refreshActiveState() {
        scope.launch { loadActiveState() }
    }

    private suspend fun loadActiveState() {
        timewCli.getActiveInterval()
            .onSuccess { interval ->
                loadFailed = false
                activeInterval = interval
                tickJob?.cancel()
                if (interval == null) elapsedTime = Duration.ZERO else tick(interval)
            }
            .onFailure { e ->
                // Once is enough when every poll fails
                if (!loadFailed) (onLoadError ?: onError)(e.asPhrase { it.errors.timerNotRead })
                loadFailed = true
            }
        hasAnswered = true
    }

    fun cancel() = job.cancel()

    private fun tick(interval: Interval) {
        tickJob = scope.launch {
            while (isActive) {
                elapsedTime = (Clock.System.now() - interval.start).inWholeMinutes.minutes
                delay(1.seconds)
            }
        }
    }

    private companion object {
        val POLL_INTERVAL = 10.seconds
    }
}
