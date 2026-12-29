package me.haroldmartin.risocalendar

import android.content.Context
import android.content.Intent
import java.time.DateTimeException
import java.time.LocalDate
import java.time.Year
import java.time.ZoneOffset

/** What a widget or a reminder notification asks the app to show when it opens. */
internal sealed interface LaunchRequest {
    /** Show [date] in the calendar view. */
    data class Day(val date: LocalDate) : LaunchRequest

    /** Open the occurrence of the event [eventId] that runs from [begin] to [end], in epoch milliseconds. */
    data class Event(val eventId: Long, val begin: Long, val end: Long) : LaunchRequest

    /** Open the new event dialog. */
    data object NewEvent : LaunchRequest
}

private const val EXTRA_KIND = "launch"
private const val EXTRA_DAY = "day"
private const val EXTRA_EVENT = "event"
private const val EXTRA_BEGIN = "begin"
private const val EXTRA_END = "end"
private const val KIND_DAY = "day"
private const val KIND_EVENT = "event"
private const val KIND_NEW = "new"
private const val MISSING = Long.MIN_VALUE
private const val FIRST_YEAR = 1900
private const val LAST_YEAR = 2200

/**
 * An intent that opens the app on [request]. The data URI makes two requests distinct to PendingIntent, which
 * ignores extras when it compares intents.
 */
internal fun Context.launchIntent(request: LaunchRequest): Intent {
    val intent = Intent(this, MainActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    return when (request) {
        is LaunchRequest.Day -> {
            val day = request.date.toEpochDay()
            intent.putExtra(EXTRA_KIND, KIND_DAY).putExtra(EXTRA_DAY, day).setIdentifier("day/$day")
        }
        is LaunchRequest.Event -> {
            intent
                .putExtra(EXTRA_KIND, KIND_EVENT)
                .putExtra(EXTRA_EVENT, request.eventId)
                .putExtra(EXTRA_BEGIN, request.begin)
                .putExtra(EXTRA_END, request.end)
                .setIdentifier("event/${request.eventId}/${request.begin}")
        }
        LaunchRequest.NewEvent -> {
            intent.putExtra(EXTRA_KIND, KIND_NEW).setIdentifier(KIND_NEW)
        }
    }
}

// Days and moments outside these years are nothing a calendar shows, and the far ends of what the extras can hold
// cannot be turned into dates at all.
private val YEARS = FIRST_YEAR..LAST_YEAR
private val FIRST_MOMENT = Year.of(FIRST_YEAR).atDay(1).utcMillis()
private val AFTER_LAST_MOMENT = Year.of(LAST_YEAR + 1).atDay(1).utcMillis()

private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Intent.day(): LaunchRequest? = try {
    val epochDay = getLongExtra(EXTRA_DAY, MISSING)
    val date = if (epochDay != MISSING) LocalDate.ofEpochDay(epochDay) else null
    date?.takeIf { it.year in YEARS }?.let(LaunchRequest::Day)
} catch (_: DateTimeException) {
    null
}

private fun Intent.event(): LaunchRequest? {
    val eventId = getLongExtra(EXTRA_EVENT, MISSING)
    val begin = getLongExtra(EXTRA_BEGIN, MISSING)
    val end = getLongExtra(EXTRA_END, MISSING)
    val isComplete = eventId >= 0 && begin != MISSING && end != MISSING
    // An event begins inside the years. It may end at the first moment after them, because an end is exclusive.
    val isShowable = begin in FIRST_MOMENT until AFTER_LAST_MOMENT && end in begin..AFTER_LAST_MOMENT
    return if (isComplete && isShowable) LaunchRequest.Event(eventId, begin, end) else null
}

/**
 * Reads a request back from an intent. Anything missing, unreadable or out of range is ignored, whoever sent it.
 * Extras another app packed can fail to unpack, and before Android 13 not every such failure has a type of its own.
 */
internal fun Intent.toLaunchRequest(): LaunchRequest? = try {
    when (getStringExtra(EXTRA_KIND)) {
        KIND_DAY -> day()
        KIND_EVENT -> event()
        KIND_NEW -> LaunchRequest.NewEvent
        else -> null
    }
} catch (_: RuntimeException) {
    null
}
