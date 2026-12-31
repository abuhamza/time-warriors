package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.cli.TimewException
import com.timewgui.domain.idle.IdleDetector
import com.timewgui.domain.model.Interval
import com.timewgui.domain.text.ErrorTexts
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.reasonIn
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class IdleViewModel(
    private val timewCli: TimewCli,
    private val timerViewModel: TimerViewModel,
    private val appState: AppState,
    private val idleDetector: IdleDetector = IdleDetector(),
    private val onError: (Phrase) -> Unit = {}
) {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.Main.immediate)

    /** False if this desktop doesn't tell how long the user has been away. */
    var isAvailable: Boolean by mutableStateOf(false)
        private set

    var isIdleDialogShowing: Boolean by mutableStateOf(false)
        private set

    var idleDurationMinutes: Long by mutableStateOf(0)
        private set

    private var idleStartEpochMs: Long = 0L
    private var idleInterval: Interval? = null

    init {
        scope.launch {
            while (isActive) {
                val canPrompt = timerViewModel.isRunning && appState.idleDetectionEnabled && !isIdleDialogShowing
                // Settings shows the availability even when no timer runs, so keep trying until it works
                if (canPrompt || !isAvailable) {
                    val idleSecs = idleDetector.getIdleSeconds()
                    val thresholdSecs = appState.idleThresholdMinutes * 60L
                    isAvailable = idleSecs != null

                    if (canPrompt && idleSecs != null && idleSecs >= thresholdSecs) {
                        idleStartEpochMs = System.currentTimeMillis() - (idleSecs * 1000)
                        idleDurationMinutes = idleSecs / 60
                        idleInterval = timerViewModel.activeInterval
                        isIdleDialogShowing = true
                    }
                }
                if (isIdleDialogShowing) updateIdleDuration()
                delay(30.seconds)
            }
        }
    }

    /** The user may stay away long after the dialog opened. Once they are back, the duration stays as it is. */
    private suspend fun updateIdleDuration() {
        val idleSecs = idleDetector.getIdleSeconds() ?: return
        val stillAway = System.currentTimeMillis() - idleSecs * 1000 <= idleStartEpochMs + 5_000
        if (stillAway) idleDurationMinutes = idleSecs / 60
    }

    fun keepTracking() {
        isIdleDialogShowing = false
    }

    fun pauseAndResume() = endWhenIdleBegan { interval ->
        timewCli.start(tags = interval.tags)
            .onFailure { e -> onError(e.reasonIn(ErrorTexts::timerNotRestarted)) }
    }

    fun discardIdleTime() = endWhenIdleBegan()

    /** Ends the timer at the time the user left. If another one was started in the meantime, that one is left alone. */
    private fun endWhenIdleBegan(then: suspend (Interval) -> Unit = {}) {
        val interval = timerViewModel.activeInterval?.takeIf { it.start == idleInterval?.start } ?: idleInterval ?: return keepTracking()
        scope.launch {
            timewCli.onInterval(interval) {
                // It is also found when it has ended, and stopping would then hit the timer that runs now
                val running = timewCli.getActiveInterval()
                when {
                    running.isFailure -> running.map { }
                    running.getOrNull()?.start == interval.start -> timewCli.stop().onSuccess {
                        // Still under the lock, as a timer that another program starts would then be @1
                        timewCli.modifyEnd(1, formatEpochForTimew(idleStartEpochMs))
                            .onFailure { e -> onError(e.reasonIn(ErrorTexts::timerNotAdjusted)) }
                    }
                    else -> Result.failure(TimewException(Phrase { it.errors.awayTimerEnded }))
                }
            }
                .onSuccess { then(interval) }
                .onFailure { e -> onError(e.reasonIn(ErrorTexts::awayTimerNotStopped)) }
            timerViewModel.refreshActiveState()

            isIdleDialogShowing = false
        }
    }

    fun cancel() {
        job.cancel()
    }

    private fun formatEpochForTimew(epochMs: Long): String {
        val instant = java.time.Instant.ofEpochMilli(epochMs)
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
            .withZone(ZoneId.systemDefault())
        return formatter.format(instant)
    }
}
