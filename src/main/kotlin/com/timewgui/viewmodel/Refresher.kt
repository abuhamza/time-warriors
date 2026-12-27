package com.timewgui.viewmodel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs [load] one at a time, so that an older answer never replaces a newer one. Requests made while one is waiting for
 * its turn share it: it will see everything that led to them. Only for use on the main thread.
 */
internal class Refresher(private val scope: CoroutineScope, private val load: suspend () -> Unit) {
    private val turn = Mutex()
    private var waiting: Job? = null

    /** The returned job ends when what is there now has been loaded. */
    fun request(): Job = waiting ?: scope.launch(start = CoroutineStart.LAZY) {
        turn.withLock {
            waiting = null
            load()
        }
    }.also {
        waiting = it
        it.start()
    }
}
