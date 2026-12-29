package me.haroldmartin.risocalendar.diagnostics

import android.content.Context
import me.haroldmartin.risocalendar.data.CalendarInfo
import me.haroldmartin.risocalendar.data.CalendarRepository
import me.haroldmartin.risocalendar.data.DeviceCalendar
import me.haroldmartin.risocalendar.data.EditScope
import me.haroldmartin.risocalendar.data.EditTarget
import me.haroldmartin.risocalendar.data.EventDetail
import me.haroldmartin.risocalendar.data.EventDraft
import me.haroldmartin.risocalendar.data.EventInstance
import me.haroldmartin.risocalendar.data.Rsvp
import me.haroldmartin.risocalendar.data.TimeRange
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

private val sampleSwitch = MutableStateFlow(false)

/** Whether the sample stands in for the device's calendars. Switched from the diagnostics screen. */
internal val sampleMode: StateFlow<Boolean> = sampleSwitch.asStateFlow()

/** Swaps between the device's calendars and the sample. */
internal fun useSample(isOn: Boolean) {
    sampleSwitch.value = isOn
}

/** The calendars the app works with: the device's, or the sample while it is switched on. */
internal fun calendarRepository(context: Context): CalendarRepository =
    SwitchedCalendar(device = DeviceCalendar(context), sample = SampleCalendar())

private class SwitchedCalendar(private val device: CalendarRepository, private val sample: CalendarRepository) :
    CalendarRepository {
    private val active get() = if (sampleSwitch.value) sample else device

    override val changes: Flow<Unit> = merge(device.changes, sample.changes, sampleSwitch.drop(1).map { })

    override suspend fun calendars(): List<CalendarInfo> = active.calendars()

    override suspend fun instances(range: TimeRange, query: String): List<EventInstance> =
        active.instances(range, query)

    override suspend fun detail(instance: EventInstance): EventDetail? = active.detail(instance)

    override suspend fun knownGuests(): List<String> = active.knownGuests()

    override suspend fun save(draft: EventDraft, target: EditTarget?): Boolean = active.save(draft, target)

    override suspend fun delete(instance: EventInstance, scope: EditScope): Boolean = active.delete(instance, scope)

    override suspend fun respond(instance: EventInstance, rsvp: Rsvp): Boolean = active.respond(instance, rsvp)

    override suspend fun sync() = active.sync()
}
