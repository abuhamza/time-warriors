package com.timewgui.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RefresherTest {

    @Test
    fun `requests made while one loads are answered by a single further load`() {
        val loads = mutableListOf<CompletableDeferred<Unit>>()
        val refresher = Refresher(CoroutineScope(Job() + DirectDispatcher)) { CompletableDeferred<Unit>().also { loads += it }.await() }

        val first = refresher.request()
        val later = List(3) { refresher.request() }
        assertEquals(1, loads.size)

        loads[0].complete(Unit)
        assertTrue(first.isCompleted)
        assertEquals(2, loads.size)
        assertFalse(later.any { it.isCompleted })

        loads[1].complete(Unit)
        assertTrue(later.all { it.isCompleted })
        assertEquals(2, loads.size)
    }
}
