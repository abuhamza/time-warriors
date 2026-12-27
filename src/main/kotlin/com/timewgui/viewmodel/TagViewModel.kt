package com.timewgui.viewmodel

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.TagUsage
import com.timewgui.domain.model.tagUsage
import com.timewgui.ui.theme.AppTheme
import com.timewgui.ui.theme.TAG_COLOR_SLOTS
import java.util.UUID
import java.util.prefs.Preferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val ARCHIVED_TAGS_KEY = "archived_tags"

/** Tags may contain any character, so they are stored as JSON. */
internal fun encodeTags(tags: Collection<String>): String = Json.encodeToString(tags)

/** Also reads the comma-separated list that versions up to 1.3 stored. */
internal fun decodeTags(stored: String): List<String> =
    runCatching { Json.decodeFromString<List<String>>(stored) }
        .getOrElse { stored.split(",").filter { it.isNotBlank() } }

class TagViewModel(
    private val timewCli: TimewCli,
    /** Where all entries are added up. */
    private val worker: CoroutineDispatcher = Dispatchers.Default,
    private val onError: (String) -> Unit = {}
) {
    /** Every tag that was ever used, with what was tracked. Null until it was loaded once. */
    var usage: List<TagUsage>? by mutableStateOf(null)
        private set

    var loadFailed: Boolean by mutableStateOf(false)
        private set

    val availableTags: List<String> by derivedStateOf { usage.orEmpty().map { it.name } }

    /** Color slot per tag. The slot is stored and stays with the tag; the theme decides which color it has. */
    private var tagSlots: Map<String, Int> by mutableStateOf(emptyMap())

    private var palette: List<Color> by mutableStateOf(AppTheme.DEFAULT.light.tagColors)

    val tagColors: Map<String, Color> by derivedStateOf { tagSlots.mapValues { (_, slot) -> palette[slot] } }

    var archivedTags: Set<String> by mutableStateOf(loadArchivedTags())
        private set

    /** The tags to suggest for new entries. */
    val activeTags: List<String> by derivedStateOf { availableTags.filter { it !in archivedTags } }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val refresher = Refresher(scope, ::load)

    init {
        refreshTags()
    }

    fun refreshTags() {
        refresher.request()
    }

    /** Loads the tags again if [intervals] have one that isn't known yet, for example added in the terminal. */
    fun noticeTags(intervals: List<Interval>) {
        if (usage == null && !loadFailed) return // the first load brings them
        val known = availableTags.toSet()
        if (intervals.any { interval -> interval.tags.any { it !in known } }) refreshTags()
    }

    private suspend fun load() {
        timewCli.exportIntervals(range = null, tags = emptyList())
            .onSuccess { intervals ->
                usage = withContext(worker) { tagUsage(intervals) }
                loadFailed = false
                assignSlots(availableTags)
            }
            .onFailure { e ->
                // Once is enough when every refresh fails
                if (!loadFailed) onError(e.message ?: "Failed to load tags")
                loadFailed = true
            }
    }

    /** Switches all tags to the colors of another theme. */
    fun usePalette(colors: List<Color>) {
        palette = colors
    }

    fun getColorForTag(tag: String): Color = palette[tagSlots[tag] ?: assignSlots(listOf(tag)).getValue(tag)]

    fun archiveTag(tag: String) {
        archivedTags = archivedTags + tag
        persistArchivedTags()
    }

    fun unarchiveTag(tag: String) {
        archivedTags = archivedTags - tag
        persistArchivedTags()
    }

    fun isTagArchived(tag: String): Boolean = tag in archivedTags

    /** Gives every tag without a slot its stored one or else the least used, and returns all slots. */
    private fun assignSlots(tags: List<String>): Map<String, Int> {
        val slots = tagSlots.toMutableMap()
        val missing = tags.filter { it !in slots }
        if (missing.isEmpty()) return slots
        val prefs = Preferences.userNodeForPackage(TagViewModel::class.java)
        val (stored, new) = missing.partition { prefs.getInt(slotKey(it), -1) in 0 until TAG_COLOR_SLOTS }
        stored.forEach { slots[it] = prefs.getInt(slotKey(it), 0) }
        new.forEach { tag ->
            val slot = (0 until TAG_COLOR_SLOTS).minBy { candidate -> slots.values.count { it == candidate } }
            slots[tag] = slot
            prefs.putInt(slotKey(tag), slot)
        }
        tagSlots = slots
        return slots
    }

    /** Preference keys are limited to 80 characters, tags are not. */
    private fun slotKey(tag: String): String {
        val key = "tag_slot_$tag"
        return if (key.length <= Preferences.MAX_KEY_LENGTH) key else "tag_slot#" + UUID.nameUUIDFromBytes(tag.toByteArray())
    }

    private fun persistArchivedTags() {
        val prefs = Preferences.userNodeForPackage(TagViewModel::class.java)
        prefs.put(ARCHIVED_TAGS_KEY, encodeTags(archivedTags))
        runCatching { prefs.flush() } // Java tries again later
    }

    private fun loadArchivedTags(): Set<String> {
        val prefs = Preferences.userNodeForPackage(TagViewModel::class.java)
        return decodeTags(prefs.get(ARCHIVED_TAGS_KEY, "")).toSet()
    }
}
