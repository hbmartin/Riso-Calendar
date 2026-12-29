package me.haroldmartin.risocalendar.data

import android.accounts.Account
import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.os.Bundle
import android.provider.CalendarContract
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

/** The calendars Android keeps on the device, including those an account syncs. */
internal class DeviceCalendar(context: Context, private val io: CoroutineDispatcher = Dispatchers.IO) :
    CalendarRepository {
    private val resolver: ContentResolver = context.applicationContext.contentResolver

    // Storage tells observers about every change, so nothing ever needs to poll.
    override val changes: Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.guarded(Unit) { registerContentObserver(CalendarContract.CONTENT_URI, true, observer) }
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    override suspend fun calendars(): List<CalendarInfo> = withContext(io) {
        resolver.guarded(emptyList()) { queryCalendars() }
    }

    override suspend fun instances(range: TimeRange, query: String): List<EventInstance> = withContext(io) {
        resolver.guarded(emptyList()) { queryInstances(range, query) }
    }

    override suspend fun detail(instance: EventInstance): EventDetail? = withContext(io) {
        resolver.guarded(null) { queryDetail(instance) }
    }

    override suspend fun knownGuests(): List<String> = withContext(io) {
        resolver.guarded(emptyList()) { queryGuests() }
    }

    override suspend fun save(draft: EventDraft, target: EditTarget?): Boolean = withContext(io) {
        resolver.guarded(false) {
            val isOneOfSeries = target?.scope == EditScope.ThisEvent && target.detail.instance.isRecurring
            when {
                target == null -> insertEvent(draft)
                isOneOfSeries -> insertException(draft, target)
                else -> updateEvent(draft, target)
            }
        }
    }

    override suspend fun delete(instance: EventInstance, scope: EditScope): Boolean = withContext(io) {
        resolver.guarded(false) { deleteEvent(instance, scope) }
    }

    override suspend fun respond(instance: EventInstance, rsvp: Rsvp): Boolean = withContext(io) {
        resolver.guarded(false) { respondTo(instance, rsvp) }
    }

    override suspend fun sync() {
        val accounts = calendars()
            .asSequence()
            .filter { it.accountName.isNotBlank() && it.accountType != CalendarContract.ACCOUNT_TYPE_LOCAL }
            .map { Account(it.accountName, it.accountType) }
            .distinct()
            .toList()
        val extras = Bundle().apply {
            putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)
            putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
        }
        accounts.forEach { account -> ContentResolver.requestSync(account, CalendarContract.AUTHORITY, extras) }
    }
}
