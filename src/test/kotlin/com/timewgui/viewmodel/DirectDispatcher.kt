package com.timewgui.viewmodel

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlin.coroutines.CoroutineContext

/**
 * Runs everything on the calling thread. As main dispatcher it replaces `Dispatchers.Unconfined`, which throws when a
 * command that outlived its test resumes just as the next test sets another main dispatcher.
 */
object DirectDispatcher : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) = block.run()
}
