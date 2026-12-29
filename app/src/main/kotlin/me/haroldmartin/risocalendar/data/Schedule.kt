package me.haroldmartin.risocalendar.data

/**
 * The times and rule to store for a draft, in epoch milliseconds. A null rule is a single event. A blank one is a
 * series that only lists its dates.
 */
internal data class Schedule(val begin: Long, val end: Long, val rule: String?)

/**
 * What to store for this draft when it replaces [target]. A start, an end or a repeat the user left alone keeps
 * exactly what the calendar holds. Working them out again from the fields could move an event in the hour a clock
 * change repeats, or drop a part of the rule the fields cannot show.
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
        begin = if (isStartKept) stored.instance.begin else fresh.begin,
        end = if (opened.end == end) stored.instance.end else fresh.end,
        rule = if (isRuleKept) stored.rule else fresh.rule,
    )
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
