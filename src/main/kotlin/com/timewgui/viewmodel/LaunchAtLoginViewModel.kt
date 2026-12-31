package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.system.LaunchAtLogin
import com.timewgui.domain.text.ErrorTexts
import com.timewgui.domain.text.Phrase
import com.timewgui.domain.text.reasonIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LaunchAtLoginViewModel(
    private val launchAtLogin: LaunchAtLogin = LaunchAtLogin(),
    private val onError: (Phrase) -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val canEnable: Boolean = launchAtLogin.canEnable

    var isEnabled: Boolean by mutableStateOf(false)
        private set

    fun refresh() {
        scope.launch { readState() }
    }

    fun updateEnabled(enabled: Boolean) {
        scope.launch {
            val change = if (enabled) launchAtLogin.enable() else launchAtLogin.disable()
            change.onFailure { e -> onError(e.reasonIn(ErrorTexts::loginNotChanged)) }
            readState()
        }
    }

    private suspend fun readState() {
        launchAtLogin.isEnabled()
            .onSuccess { isEnabled = it }
            .onFailure { e -> onError(e.reasonIn(ErrorTexts::loginNotRead)) }
    }
}
