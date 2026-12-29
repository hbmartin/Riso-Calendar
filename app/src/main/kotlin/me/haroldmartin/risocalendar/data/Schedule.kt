package me.haroldmartin.risocalendar.data

import java.time.DateTimeException
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

// All-day events are stored as whole UTC days so they stay on the same date in every time zone. The calendar storage
// asks for the zone by this name, where a fixed offset of zero would be called "Z".
private val ALL_DAY_ZONE = ZoneId.of("UTC")

private fun String.toZone(): ZoneId? = try {
    ZoneId.of(this)
} catch (_: DateTimeException) {
    null
}

/** The zone the draft's times are stored in. */
internal fun EventDraft.storedZone(): ZoneId = if (isAllDay) ALL_DAY_ZONE else zone

/** The zone the event's times are stored in, or [fallback] when it names none that is known here. */
internal fun EventDetail.storedZone(fallback: ZoneId): ZoneId =
    if (instance.isAllDay) ALL_DAY_ZONE else zone.toZone() ?: fallback

/**
 * The times and rule to store for a draft, in epoch milliseconds. A null rule is a single event. A blank one is a
 * series that only lists its dates.
 */
internal data class Schedule(val begin: Long, val end: Long, val rule: String?)

/**
 * What to store for this draft when it replaces [target]. A start, an end or a repeat the user left alone keeps
 * exactly what the calendar holds. Working them out again from the fields could move an event in the hour a clock
 * change repeats, or drop a part of the rule the fields cannot show. The end only counts as left alone while the
 * start is: moving the start sets the end again, even where it reads the same as before.
 */
internal fun EventDraft.schedule(target: EditTarget? = null): Schedule {
    val fresh = Schedule(begin = beginMillis(), end = endMillis(), rule = ruleFromFields())
    // The stored times only stand for the fields while the fields still mean the same kind of time.
    val opened = target?.opened?.takeIf { it.isAllDay == isAllDay && it.zone == zone }
    val times = if (target == null || opened == null) fresh else kept(fresh, target.detail, opened)
    // An end before the start can still be right in the hour a clock change repeats. It is then the second time
    // the clock shows it.
    return if (times.end < times.begin) times.copy(end = secondEndMillis()) else times
}

// [fresh], with what the user left as it was in [opened] taken from [stored] instead.
private fun EventDraft.kept(fresh: Schedule, stored: EventDetail, opened: EventDraft): Schedule {
    val isStartKept = opened.start == start
    val isRuleKept = isStartKept && repeat is Repeat.Rule && opened.repeat == repeat && stored.rule.isNotBlank()
    return Schedule(
        begin = if (isStartKept) stored.instance.begin else beginMillisPreferring(stored.instance.begin),
        end = if (isStartKept && opened.end == end) stored.instance.end else fresh.end,
        rule = if (isRuleKept) stored.rule else fresh.rule,
    )
}

// When an edited start falls in a repeated fall-back hour, keep the stored offset if it is still valid.
private fun EventDraft.beginMillisPreferring(storedMillis: Long): Long {
    val offsets = if (isAllDay) emptyList() else zone.rules.getValidOffsets(start)
    val storedOffset = Instant.ofEpochMilli(storedMillis).atZone(zone).offset
    return if (offsets.size > 1 && storedOffset in offsets) {
        start.toInstant(storedOffset).toEpochMilli()
    } else {
        beginMillis()
    }
}

// The end, read as the later of the two moments its clock time has when a clock change repeats it. Any other time
// has one moment.
private fun EventDraft.secondEndMillis(): Long = if (isAllDay) {
    endMillis()
} else {
    end.atZone(zone).withLaterOffsetAtOverlap().toInstant().toEpochMilli()
}

private fun EventDraft.ruleFromFields(): String? = when (val choice = repeat) {
    Repeat.None -> null
    is Repeat.Raw -> choice.rule
    is Repeat.Rule -> choice.recurrence.toRule(storedZone())
}

/** Whether this draft, stored to begin at [begin], keeps the start and the time zone of the event in [detail]. */
internal fun EventDraft.isStartKept(detail: EventDetail, begin: Long): Boolean =
    begin == detail.instance.begin &&
        isAllDay == detail.instance.isAllDay &&
        storedZone() == detail.storedZone(zone)

/** Where the series in [detail] starts once this draft, stored to begin at [begin], replaces one of its occurrences. */
internal fun EventDraft.seriesStart(detail: EventDetail, begin: Long): Long =
    if (isStartKept(detail, begin)) detail.seriesStart else movedSeriesStart(detail)

// Every occurrence moves by as many days as the edited one and takes its time of day. Counting milliseconds instead
// would shift the series by an hour whenever the clocks changed between its first occurrence and the edited one.
private fun EventDraft.movedSeriesStart(detail: EventDetail): Long {
    val own = detail.storedZone(zone)
    val days = ChronoUnit.DAYS.between(detail.instance.firstDay(own), start.toLocalDate())
    val moved = Instant.ofEpochMilli(detail.seriesStart).atZone(own).toLocalDate().plusDays(days)
    val first = (repeat as? Repeat.Rule)?.run { recurrence.firstDayFrom(moved) } ?: moved
    return copy(start = first.atTime(start.toLocalTime())).beginMillis()
}
