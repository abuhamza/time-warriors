package com.timewgui.domain

import com.timewgui.domain.cli.TimewCli
import com.timewgui.domain.model.Interval
import com.timewgui.domain.model.TimewarriorDateFormat
import kotlin.time.Instant

/**
 * Gives [interval] these values, sending only what changed. [end] is null while it is running. Steps run one at a time
 * and stop at the first failure, so the ones before it stay. Call within [TimewCli.onInterval], which knows the [id].
 */
suspend fun TimewCli.applyChanges(
    id: Int, interval: Interval, start: Instant, end: Instant?, tags: List<String>, annotation: String?
): Result<Unit> {
    val oldEnd = interval.end
    val steps = mutableListOf<suspend () -> Result<Unit>>()
    if (start != interval.start) steps += { modifyStart(id, TimewarriorDateFormat.format(start)) }
    if (end != null && end != oldEnd) steps += { modifyEnd(id, TimewarriorDateFormat.format(end)) }
    // timew rejects a start past the current end, so when moving later the end goes first
    if (oldEnd != null && start >= oldEnd) steps.reverse()
    if (tags != interval.tags) {
        // `timew retag` refuses an empty tag list
        steps += { if (tags.isEmpty()) removeTags(id, interval.tags) else replaceTags(id, tags) }
    }
    if (annotation.orEmpty() != interval.annotation.orEmpty()) steps += { annotate(id, annotation.orEmpty()) }
    return steps.firstNotNullOfOrNull { step -> step().takeIf { it.isFailure } } ?: Result.success(Unit)
}
