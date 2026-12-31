package com.timewgui.viewmodel

import com.timewgui.domain.settings.decodeTags
import com.timewgui.domain.model.Interval
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TagViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var stubCli: StubTimewCli

    private val sampleIntervals = listOf(
        Interval(1, Instant.parse("2026-02-27T08:00:00Z"), Instant.parse("2026-02-27T09:00:00Z"), listOf("coding", "review")),
        Interval(2, Instant.parse("2026-02-27T09:00:00Z"), Instant.parse("2026-02-27T10:00:00Z"), listOf("meeting")),
        Interval(3, Instant.parse("2026-02-27T10:00:00Z"), Instant.parse("2026-02-27T11:00:00Z"), listOf("coding")),
    )

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        stubCli = StubTimewCli(exportResult = Result.success(sampleIntervals))
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `only intervals with an unknown tag load the tags again`() = runTest(testDispatcher) {
        var loads = 0
        stubCli.onExport = { loads++ }
        val vm = TagViewModel(stubCli, testDispatcher)
        advanceUntilIdle()
        vm.noticeTags(sampleIntervals)
        advanceUntilIdle()
        assertEquals(1, loads)

        val added = sampleIntervals + sampleIntervals[0].copy(id = 4, tags = listOf("new"))
        stubCli.exportResult = Result.success(added)
        vm.noticeTags(added)
        advanceUntilIdle()
        assertEquals(2, loads)
        assertTrue("new" in vm.activeTags)
    }

    @Test
    fun `archiveTag and unarchiveTag toggle`() = runTest(testDispatcher) {
        val vm = TagViewModel(stubCli, testDispatcher)
        advanceUntilIdle()

        vm.archiveTag("meeting")
        assertTrue(vm.isTagArchived("meeting"))
        val afterArchive = vm.activeTags
        assertFalse(afterArchive.contains("meeting"))

        vm.unarchiveTag("meeting")
        assertFalse(vm.isTagArchived("meeting"))
        val afterUnarchive = vm.activeTags
        assertTrue(afterUnarchive.contains("meeting"))
    }

    @Test
    fun `an archived tag with a comma is still archived after a restart`() = runTest(testDispatcher) {
        val tag = "Meier, Schmidt & Co"
        TagViewModel(stubCli, testDispatcher).archiveTag(tag)

        val restarted = TagViewModel(stubCli, testDispatcher)
        assertTrue(restarted.isTagArchived(tag))
        assertFalse(restarted.isTagArchived("Meier"))
        restarted.unarchiveTag(tag)
        assertFalse(TagViewModel(stubCli, testDispatcher).isTagArchived(tag))
    }

    @Test
    fun `archived tags stored by earlier versions are read`() {
        assertEquals(listOf("docs", "design system"), decodeTags("docs,design system"))
        assertEquals(emptyList(), decodeTags(""))
    }

    @Test
    fun `a failed load is told apart from having no tags`() = runTest(testDispatcher) {
        stubCli.exportResult = Result.failure(Exception("broken"))
        val errors = mutableListOf<String>()
        val vm = TagViewModel(stubCli, testDispatcher) { errors += it.english }
        advanceUntilIdle()

        assertTrue(vm.loadFailed)
        assertEquals(null, vm.usage)
        assertEquals(listOf("broken"), errors)

        stubCli.exportResult = Result.success(emptyList())
        vm.refreshTags()
        advanceUntilIdle()
        assertFalse(vm.loadFailed)
        assertEquals(emptyList(), vm.usage)
    }
}
