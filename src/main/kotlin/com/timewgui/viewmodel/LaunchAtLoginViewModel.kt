package com.timewgui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.timewgui.domain.system.LaunchAtLogin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LaunchAtLoginViewModel(
    private val launchAtLogin: LaunchAtLogin = LaunchAtLogin(),
    private val onError: (String) -> Unit = {}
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
            change.onFailure { e -> onError("Failed to change launch at login: ${e.message}") }
            readState()
        }
    }

    private suspend fun readState() {
        launchAtLogin.isEnabled()
            .onSuccess { isEnabled = it }
            .onFailure { e -> onError("Failed to read launch at login: ${e.message}") }
    }
}
