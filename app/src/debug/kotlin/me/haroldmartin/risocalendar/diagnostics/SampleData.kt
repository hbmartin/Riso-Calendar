package me.haroldmartin.risocalendar.diagnostics

import me.haroldmartin.risocalendar.data.Attendee
import me.haroldmartin.risocalendar.data.CalendarInfo
import me.haroldmartin.risocalendar.data.EventDetail
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Rsvp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

internal const val SAMPLE_OWNER = "ada@example.com"
private const val PERSONAL = 1L
private const val TEAM = 2L
private const val HOLIDAYS = 3L
private const val FAMILY = 4L
private const val ACCOUNT_TYPE = "com.example"
private const val STANDUP = 100L
private const val YOGA = 101L
private const val PAST_DAYS = -21
private const val FUTURE_DAYS = 42
private const val TEN_MINUTES = 10
private const val INDIGO = 0xFF3F51B5
private const val GREEN = 0xFF0B8043
private const val RED = 0xFFD50000
private const val PURPLE = 0xFF8E24AA

/** Made-up calendars and events for trying the app without an account. */
internal data class SampleData(val calendars: List<CalendarInfo>, val events: List<EventDetail>)

// One event in shorthand. A blank time makes it all day; the day counts from today.
private data class Sketch(
    val id: Long,
    val calendar: Long,
    val title: String,
    val day: Int,
    val at: String = "",
    val minutes: Int = 60,
    val days: Int = 1,
    val place: String = "",
    val rsvp: Rsvp = Rsvp.None,
    val guests: List<Attendee> = emptyList(),
    val rule: String = "",
    val note: String = "",
    val organizer: String = SAMPLE_OWNER,
)

private fun Sketch.toDetail(today: LocalDate, zone: ZoneId): EventDetail {
    val date = today.plusDays(day.toLong())
    val isAllDay = at.isBlank()
    val start = if (isAllDay) LocalTime.MIDNIGHT else LocalTime.parse(at)
    val begin = date.atTime(start).atZone(if (isAllDay) ZoneOffset.UTC else zone)
    val end = if (isAllDay) begin.plusDays(days.toLong()) else begin.plusMinutes(minutes.toLong())
    val instance = EventInstance(
        eventId = id,
        calendarId = calendar,
        title = title,
        location = place,
        begin = begin.toInstant().toEpochMilli(),
        end = end.toInstant().toEpochMilli(),
        isAllDay = isAllDay,
        rsvp = rsvp,
        isRecurring = rule.isNotBlank(),
        organizer = organizer,
    )
    return EventDetail(
        instance = instance,
        description = note,
        zone = zone.id,
        rule = rule,
        attendees = guests,
        reminders = listOf(TEN_MINUTES),
        isEditable = calendar != HOLIDAYS && organizer == SAMPLE_OWNER,
        isAnswerable = rsvp != Rsvp.None,
    )
}

private fun calendars(): List<CalendarInfo> = listOf(
    Triple(PERSONAL, "Personal", INDIGO),
    Triple(TEAM, "Team", GREEN),
    Triple(HOLIDAYS, "Holidays", RED),
    Triple(FAMILY, "Family", PURPLE),
).map { (id, name, color) ->
    CalendarInfo(
        id = id,
        name = name,
        accountName = SAMPLE_OWNER,
        accountType = ACCOUNT_TYPE,
        ownerAccount = SAMPLE_OWNER,
        color = color.toInt(),
        isWritable = id != HOLIDAYS,
        isPrimary = id == PERSONAL,
    )
}

private fun guest(name: String, rsvp: Rsvp, isOrganizer: Boolean = false) = Attendee(
    name = name,
    email = "${name.lowercase()}@example.com",
    rsvp = rsvp,
    isOrganizer = isOrganizer,
)

// A repeating event is spelled out as its occurrences, which is all the screens ever ask for.
private fun repeating(today: LocalDate, days: Set<DayOfWeek>, sketch: Sketch): List<Sketch> =
    (PAST_DAYS..FUTURE_DAYS)
        .filter { today.plusDays(it.toLong()).dayOfWeek in days }
        .map { sketch.copy(day = it) }

private fun workEvents(): List<Sketch> {
    val me = guest("Ada", Rsvp.Accepted, isOrganizer = true)
    val omar = guest("Omar", Rsvp.Accepted, isOrganizer = true)
    val team = listOf(me, guest("Mira", Rsvp.Accepted), guest("Sam", Rsvp.Tentative), guest("Lena", Rsvp.Invited))
    val invited = listOf(omar, guest("Ada", Rsvp.Invited), guest("Mira", Rsvp.Declined))
    val planning = Sketch(
        id = 7,
        calendar = PERSONAL,
        title = "Quarterly planning",
        day = 2,
        at = "14:00",
        minutes = 90,
        rsvp = Rsvp.Invited,
        guests = invited,
        organizer = omar.email,
        note = "Bring last quarter's numbers.",
    )
    val review = Sketch(id = 1, calendar = TEAM, title = "Design review", day = 0, at = "11:00", place = "Room 4")
    val budget = Sketch(id = 9, calendar = TEAM, title = "Budget review", day = 1, at = "10:00", rsvp = Rsvp.Tentative)
    val offsite = Sketch(id = 10, calendar = TEAM, title = "Team offsite", day = 4, rsvp = Rsvp.Declined)
    return listOf(
        review.copy(guests = team),
        Sketch(id = 2, calendar = TEAM, title = "1:1 with Sam", day = 0, at = "11:30", minutes = 30),
        planning,
        budget.copy(organizer = omar.email),
        offsite.copy(organizer = omar.email),
    )
}

private fun homeEvents(): List<Sketch> {
    val club = Sketch(id = 8, calendar = PERSONAL, title = "Book club", day = 8, at = "18:30", rsvp = Rsvp.Invited)
    val flight = Sketch(id = 11, calendar = FAMILY, title = "Flight to Lisbon", day = 12, at = "06:45", minutes = 205)
    return listOf(
        Sketch(id = 3, calendar = PERSONAL, title = "Lunch with Mira", day = 0, at = "12:30", place = "Café Luna"),
        Sketch(id = 4, calendar = PERSONAL, title = "Dentist", day = 1, at = "15:00", place = "12 Elm Street"),
        Sketch(id = 5, calendar = FAMILY, title = "Board game night", day = 3, at = "19:00", minutes = 180),
        Sketch(id = 6, calendar = HOLIDAYS, title = "Winter break", day = 2, days = 2),
        club.copy(organizer = "omar@example.com"),
        flight.copy(place = "Gate B7"),
        Sketch(id = 12, calendar = PERSONAL, title = "Rent due", day = -6),
        Sketch(id = 13, calendar = FAMILY, title = "Mum's birthday", day = 16),
        Sketch(id = 14, calendar = PERSONAL, title = "Haircut", day = -3, at = "16:30", minutes = 45),
    )
}

/** Sample calendars with events placed around [today], so every view has something to show. */
internal fun sampleData(today: LocalDate, zone: ZoneId): SampleData {
    val workdays = DayOfWeek.entries.filter { it < DayOfWeek.SATURDAY }.toSet()
    val standup = Sketch(
        id = STANDUP,
        calendar = TEAM,
        title = "Standup",
        day = 0,
        at = "09:30",
        minutes = 15,
        rule = "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR",
    )
    val yoga = Sketch(
        id = YOGA,
        calendar = PERSONAL,
        title = "Yoga",
        day = 0,
        at = "07:00",
        rule = "FREQ=WEEKLY;BYDAY=TU,TH",
    )
    val sketches = workEvents() + homeEvents() +
        repeating(today, workdays, standup) +
        repeating(today, setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY), yoga)
    return SampleData(calendars = calendars(), events = sketches.map { it.toDetail(today, zone) })
}
