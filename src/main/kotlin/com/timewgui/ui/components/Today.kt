package com.timewgui.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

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
