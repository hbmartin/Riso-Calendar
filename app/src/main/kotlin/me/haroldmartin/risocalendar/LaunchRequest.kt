package me.haroldmartin.risocalendar

import android.content.Context
import android.content.Intent
import java.time.DateTimeException
import java.time.LocalDate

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
private const val MISSING = -1L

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

private fun Intent.day(): LaunchRequest? = try {
    getLongExtra(EXTRA_DAY, MISSING).takeIf { it >= 0 }?.let { LaunchRequest.Day(LocalDate.ofEpochDay(it)) }
} catch (_: DateTimeException) {
    null
}

private fun Intent.event(): LaunchRequest? {
    val eventId = getLongExtra(EXTRA_EVENT, MISSING)
    val begin = getLongExtra(EXTRA_BEGIN, MISSING)
    val end = getLongExtra(EXTRA_END, MISSING)
    return if (eventId >= 0 && begin >= 0 && end >= begin) LaunchRequest.Event(eventId, begin, end) else null
}

/** Reads a request back from an intent. Anything missing or out of range is ignored, whoever sent it. */
internal fun Intent.toLaunchRequest(): LaunchRequest? = when (getStringExtra(EXTRA_KIND)) {
    KIND_DAY -> day()
    KIND_EVENT -> event()
    KIND_NEW -> LaunchRequest.NewEvent
    else -> null
}
