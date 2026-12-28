package com.timewgui.domain.model

import kotlinx.datetime.LocalDate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Less time than this between two entries doesn't interrupt the work. */
val MIN_GAP = 5.minutes

/** Work with the same tags and without a gap. */
data class Block(val start: Instant, val end: Instant, val tags: Set<String>)

/** At least [MIN_GAP] between two entries of a day. */
data class Gap(val start: Instant, val end: Instant)

/** How the work of a day is spread over it. */
data class DayPattern(
    val date: LocalDate,
    /** In whole minutes, as in the reports. Everything else is exact. */
    val worked: Duration,
    val blocks: List<Block>,
    /** How often a block follows one with other tags. */
    val switches: Int,
    val longestBlock: Duration,
    val gaps: List<Gap>,
    /** All time between the entries, also what is too short for a gap. */
    val untracked: Duration
)

/** The pattern of each day that has [entries] with a length, by date. A running entry ends at [now]. */
fun dayPatterns(entries: List<ReportEntry>, now: Instant): List<DayPattern> =
    entries.filter { it.start < (it.end ?: now) }
        .groupBy { it.date }
        .toSortedMap()
        .map { (date, ofDay) -> dayPattern(date, ofDay.sortedBy { it.start }, now) }

private fun dayPattern(date: LocalDate, entries: List<ReportEntry>, now: Instant): DayPattern {
    val blocks = mutableListOf<Block>()
    val pauses = mutableListOf<Gap>()
    // Entries can overlap, so the one before isn't always the one that ends last
    var trackedUntil = entries.first().start
    for (entry in entries) {
        val end = entry.end ?: now
        val tags = entry.tags.toSet()
        if (entry.start > trackedUntil) pauses += Gap(trackedUntil, entry.start)
        trackedUntil = maxOf(trackedUntil, end)

        val block = blocks.lastOrNull()
        if (block != null && block.tags == tags && entry.start - block.end < MIN_GAP) {
            blocks[blocks.lastIndex] = block.copy(end = maxOf(block.end, end))
        } else {
            blocks += Block(entry.start, end, tags)
        }
    }
    return DayPattern(
        date = date,
        worked = entries.sumDurations { it.worked },
        blocks = blocks,
        switches = blocks.zipWithNext().count { (one, next) -> one.tags != next.tags },
        longestBlock = blocks.maxOf { it.end - it.start },
        gaps = pauses.filter { it.end - it.start >= MIN_GAP },
        untracked = pauses.sumDurations { it.end - it.start }
    )
}
