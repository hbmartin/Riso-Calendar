package me.haroldmartin.risocalendar.data

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.OperationApplicationException
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.RemoteException
import android.provider.CalendarContract

/** One read of the calendar storage. */
internal data class Query(
    val uri: Uri,
    val columns: List<String>,
    val where: String? = null,
    val args: List<String> = emptyList(),
    val order: String? = null,
)

internal fun Cursor.text(column: String): String {
    val index = getColumnIndex(column)
    return if (index >= 0 && !isNull(index)) getString(index).orEmpty() else ""
}

internal fun Cursor.long(column: String): Long {
    val index = getColumnIndex(column)
    return if (index >= 0) getLong(index) else 0L
}

internal fun Cursor.int(column: String): Int {
    val index = getColumnIndex(column)
    return if (index >= 0) getInt(index) else 0
}

internal fun Cursor.flag(column: String): Boolean = int(column) != 0

/** Runs [query] and maps each row, leaving out rows that [transform] turns into `null`. */
internal fun <T : Any> ContentResolver.rows(query: Query, transform: (Cursor) -> T?): List<T> {
    val cursor = query(
        query.uri,
        query.columns.toTypedArray(),
        query.where,
        query.args.toTypedArray(),
        query.order,
    )
    return cursor?.use { rows ->
        generateSequence { rows.takeIf { it.moveToNext() } }.mapNotNull(transform).toList()
    }.orEmpty()
}

/**
 * Runs [block] and returns [fallback] when the calendar storage refuses or fails, for example because calendar
 * access was withdrawn while the app was open or the device has no calendar storage.
 */
internal fun <T> ContentResolver.guarded(fallback: T, block: ContentResolver.() -> T): T = try {
    block()
} catch (_: SecurityException) {
    fallback
} catch (_: IllegalArgumentException) {
    fallback
} catch (_: IllegalStateException) {
    fallback
} catch (_: SQLiteException) {
    fallback
} catch (_: RemoteException) {
    fallback
} catch (_: OperationApplicationException) {
    fallback
}

/**
 * Applies [operations] as one change. Returns whether there was anything to apply and it succeeded. The platform
 * only accepts an ArrayList here.
 */
@Suppress("AvoidMutableCollections")
internal fun ContentResolver.applyAll(operations: List<ContentProviderOperation>): Boolean =
    operations.isNotEmpty() && applyBatch(CalendarContract.AUTHORITY, ArrayList(operations)).isNotEmpty()
