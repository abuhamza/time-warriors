package com.timewgui.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.timewgui.viewmodel.TimerViewModel
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/** Today's date, also after midnight in an app that stays open. */
@Composable
fun rememberToday(): LocalDate {
    fun today() = Clock.System.todayIn(TimeZone.currentSystemDefault())
    val date by produceState(today()) {
        while (true) {
            value = today()
            delay(20.seconds)
        }
    }
    return date
}

/** Changes once a minute: together with the shown minutes while a timer runs, or else with the clock. */
@Composable
internal fun rememberMinute(timerViewModel: TimerViewModel): State<Long> {
    val clock = produceState(0L) {
        while (true) {
            val millis = Clock.System.now().toEpochMilliseconds()
            value = millis / 60_000
            delay(60_000 - millis % 60_000)
        }
    }
    return remember { derivedStateOf { if (timerViewModel.isRunning) timerViewModel.elapsedTime.inWholeMinutes else clock.value } }
}

/** True once [busy] has lasted long enough to be worth telling. */
@Composable
internal fun rememberIsSlow(busy: Boolean): Boolean {
    val isSlow by produceState(false, busy) {
        value = false
        if (busy) {
            delay(400)
            value = true
        }
    }
    return isSlow
}
